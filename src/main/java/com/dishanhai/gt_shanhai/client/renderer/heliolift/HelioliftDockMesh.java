package com.dishanhai.gt_shanhai.client.renderer.heliolift;

import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterMeshUpload;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftHatches;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Solid, star-relative geometry beyond the terminal model. One static VBO, no world edits. */
final class HelioliftDockMesh implements AutoCloseable {
    static final int ARMOR = 0, FRAME = 1, DARK = 2, CLARET = 3, FIN = 4,
            RAIL = 5, BEACON = 6, CONSOLE = 8, EXPANSION = 9, PORT = 16;
    private final HelioliftLayout layout;
    private final List<BlockPos> ports;
    private final BlockPos.MutableBlockPos probe = new BlockPos.MutableBlockPos();
    private final int[] installed = new int[4];
    private long sampled = Long.MIN_VALUE;
    private VertexBuffer buffer;

    HelioliftDockMesh(HelioliftLayout layout) {
        this.layout = layout;
        var sockets = new ArrayList<BlockPos>();
        for (int i = layout.size(); i < layout.buildSize(); i++) {
            if (layout.hatch(i)) sockets.add(new BlockPos(layout.x(i), layout.y(i), layout.z(i)));
        }
        ports = List.copyOf(sockets);
    }

    private int service(BlockState state) {
        if (!HelioliftHatches.accepts(state, layout.universal())) return 0;
        var block = state.getBlock();
        if (PartAbility.IMPORT_ITEMS.isApplicable(block)) return 1;
        if (PartAbility.EXPORT_ITEMS.isApplicable(block)) return 2;
        if (PartAbility.IMPORT_FLUIDS.isApplicable(block)) return 3;
        if (PartAbility.EXPORT_FLUIDS.isApplicable(block)) return 4;
        if (PartAbility.INPUT_ENERGY.isApplicable(block)) return 5;
        return 6;
    }

    // Ten 3-bit fields per signed int. An unloaded socket is never reported as a live GT port.
    static void pack(int[] status, int index, int role) {
        status[index / 10] |= role << (3 * (index % 10));
    }

    void draw(ClientLevel level, BlockPos center, Matrix4f view, Matrix4f projection,
              ShaderInstance shader, float seconds) {
        long tick = level.getGameTime();
        if (sampled != tick) {
            sampled = tick;
            Arrays.fill(installed, 0);
            for (int i = 0; i < ports.size(); i++) {
                probe.setWithOffset(center, ports.get(i));
                var chunk = level.getChunkSource().getChunkNow(probe.getX() >> 4, probe.getZ() >> 4);
                if (chunk != null) pack(installed, i, service(chunk.getBlockState(probe)));
            }
        }
        draw(view, projection, shader, seconds);
    }

    // A miniature has its own mesh with empty sockets and never queries world chunks.
    void draw(Matrix4f view, Matrix4f projection, ShaderInstance shader, float seconds) {
        if (buffer == null) buffer = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_COLOR_TEX, this::write);
        // Reflected starlight on dark hulls in display space, after the terminal's colour curve.
        var light = shader.safeGetUniform("DockLight");
        switch (layout.tier()) {
            case STANDARD -> light.set(.24f, .086f, .051f);
            case AB -> light.set(.073f, .145f, .24f);
            case O -> light.set(.11f, .07f, .24f);
        }
        shader.safeGetUniform("DockTime").set(seconds);
        shader.safeGetUniform("Services").set(installed[0], installed[1], installed[2], installed[3]);
        buffer.bind();
        try {
            buffer.drawWithShader(view, projection, shader);
        } finally {
            VertexBuffer.unbind();
        }
    }

    @Override public void close() {
        if (buffer != null) buffer.close();
        buffer = null;
        sampled = Long.MIN_VALUE;
    }

    void write(BufferBuilder out) {
        var g = new HelioliftLightMesh(out);
        int x = layout.controller().getX();
        g.landing(x);
        layout.forEachPort(g::couplerSeat);
        if (layout.universal()) {
            g.collar();
            if (layout.buildSize() > layout.dockStart()) {
                g.coupling(layout.dockKey());
                g.bay(-26);
                g.bay(26);
            }
        }
        for (int i = 0; i < ports.size(); i++) {
            BlockPos p = ports.get(i);
            // Both exposed faces of the landing's lower rail address the same five blocks.
            g.socket(Vec3.atLowerCornerOf(p), false, PORT + i);
            if (p.getX() == x + 3) g.socket(Vec3.atLowerCornerOf(p), true, PORT + i);
        }
    }
}
