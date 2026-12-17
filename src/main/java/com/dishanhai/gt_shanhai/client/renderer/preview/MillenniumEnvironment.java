package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumShellBlock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.Arrays;

import static org.lwjgl.opengl.GL33.*;

/**
 * A 64³ colour volume around the observer, including blocks behind the camera.
 * The last eight rows contain occupancy and average colour of each 4³ brick.
 * Shared by every visible installation; never requests a missing client chunk.
 */
final class MillenniumEnvironment {
    static final int WIDTH = 512, HEIGHT = 520, FINE = 64 * 64 * 64;
    private final int[] cells = new int[WIDTH * HEIGHT];
    private final BlockPos.MutableBlockPos cursor = new BlockPos.MutableBlockPos();
    private Vec3 sky = Vec3.ZERO;
    private BlockPos origin, pending;
    private long last = Long.MIN_VALUE;
    private int next, texture;
    private boolean occupied;
    private boolean ready;

    static int index(int x, int y, int z) { return x + (y << 6) + (z << 12); }
    static int brick(int x, int y, int z) { return FINE + (x >> 2) + ((y >> 2) << 4) + ((z >> 2) << 8); }

    static BlockPos aligned(Vec3 eye) {
        var p = BlockPos.containing(eye.subtract(24, 24, 24));
        return new BlockPos(p.getX() & -16, p.getY() & -16, p.getZ() & -16);
    }

    // World and terminal can share a completed volume but not their eye-space transforms.
    // The virtual camera orbits hundreds of blocks away, usually outside loaded terrain.
    Matrix4f update(ClientLevel level, StarLifterRenderer.WorldView view, Vec3 eye) {
        long tick = level.getGameTime();
        if (last != tick) {
            last = tick;
            sky = level.getSkyColor(eye, (float) (view.gameTick() - Math.floor(view.gameTick())));
            // The GPU keeps the previous complete volume until the eighth slice is ready.
            if (next == 0 || eye.distanceToSqr(pending.getX()+32, pending.getY()+32, pending.getZ()+32) > 24 * 24) {
                pending = aligned(eye);
                next = 0;
                occupied = false;
                Arrays.fill(cells, 0);
            }
            for (int stop = next + 8; next < stop; next++) scan(level, next);
            if (next == 64) {
                if (occupied) upload();
                ready = occupied;
                origin = pending;
                next = 0;
            }
        }
        return ready ? basis(view.pose().last().pose(), view.eye(), origin) : null;
    }

    static Matrix4f basis(Matrix4f view, Vec3 eye, BlockPos origin) {
        var basis = new Matrix4f(view).invert();
        return basis.m30(basis.m30() + (float)(eye.x - origin.getX()))
                .m31(basis.m31() + (float)(eye.y - origin.getY()))
                .m32(basis.m32() + (float)(eye.z - origin.getZ()));
    }

    private void scan(ClientLevel level, int i) {
        int dx = (i & 3) * 16, dy = (i >> 4) * 16, dz = ((i >> 2) & 3) * 16;
        int x = pending.getX() + dx, y = pending.getY() + dy, z = pending.getZ() + dz;
        if (level.isOutsideBuildHeight(y)) return;
        var chunk = level.getChunkSource().getChunk(x >> 4, z >> 4, ChunkStatus.FULL, false);
        if (chunk == null) return;
        var section = chunk.getSection(level.getSectionIndex(y));
        if (section.hasOnlyAir()) return;
        for (int k = 0; k < 16; k++) for (int j = 0; j < 16; j++) for (int h = 0; h < 16; h++) {
            var state = section.getBlockState(h, j, k);
            if (state.isAir() || state.getRenderShape() == RenderShape.INVISIBLE && state.getFluidState().isEmpty()) continue;
            cursor.set(x + h, y + j, z + k);
            if (state.getBlock() instanceof MillenniumShellBlock && MillenniumWorld.isReplaced(level, cursor, state)) continue;
            var color = state.getMapColor(level, cursor);
            if (color == MapColor.NONE) continue;
            int rgb = color.col;
            // GL_UNSIGNED_INT_8_8_8_8_REV places red in the low byte. Alpha also identifies emissive blocks.
            cells[index(dx + h, dy + j, dz + k)] = (rgb >> 16 & 255) | (rgb & 65280) | (rgb & 255) << 16
                    | (128 + 8 * state.getLightEmission(level, cursor)) << 24;
            occupied = true;
        }
        summarize(cells, dx, dy, dz);
    }

    static void summarize(int[] data, int dx, int dy, int dz) {
        for (int z = dz; z < dz + 16; z += 4) for (int y = dy; y < dy + 16; y += 4) for (int x = dx; x < dx + 16; x += 4) {
            int r = 0, g = 0, b = 0, count = 0;
            int base = index(x, y, z);
            for (int k = 0; k < 4; k++) for (int j = 0; j < 4; j++) for (int h = 0; h < 4; h++) {
                int c = data[base + index(h, j, k)];
                if (c == 0) continue;
                r += c & 255;
                g += c >> 8 & 255;
                b += c >> 16 & 255;
                count++;
            }
            if (count > 0) data[brick(x, y, z)] = r / count | (g / count) << 8 | (b / count) << 16
                    | Math.min(255, count * 8) << 24;
        }
    }

    void bind(ShaderInstance program, boolean world, Matrix4f basis) {
        if (program.getUniform("ProbeSky") == null) return;
        boolean valid = world && ready && basis != null;
        program.safeGetUniform("ProbeSky").set((float)sky.x, (float)sky.y, (float)sky.z, !world ? 0f : valid ? 2f : 1f);
        if (valid) program.safeGetUniform("ProbeBasis").set(basis);
        program.setSampler("LocalBlocks", valid ? texture : null);
    }

    private void upload() {
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        try (var unpack = new TextureUnpack2D()) {
            if (texture == 0) {
                texture = GlStateManager._genTexture();
                RenderSystem.bindTexture(texture);
                glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, WIDTH, HEIGHT, 0, GL_RGBA, GL_UNSIGNED_BYTE, 0L);
                // A sampler left bound by a shader pack may request mipmaps even for texelFetch.
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAX_LEVEL, 0);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
                glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            } else RenderSystem.bindTexture(texture);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, WIDTH, HEIGHT, GL_RGBA, GL_UNSIGNED_INT_8_8_8_8_REV, cells);
        } finally {
            RenderSystem.bindTexture(previous);
        }
    }

    void reset() {
        next = 0;
        ready = false;
        last = Long.MIN_VALUE;
        sky = Vec3.ZERO;
    }

    void release() {
        reset();
        if (texture != 0) GlStateManager._deleteTexture(texture);
        texture = 0;
    }
}
