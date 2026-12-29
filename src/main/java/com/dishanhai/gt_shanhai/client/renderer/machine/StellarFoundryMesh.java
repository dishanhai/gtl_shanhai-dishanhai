package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterMeshUpload;
import com.dishanhai.gt_shanhai.common.machine.foundry.StellarFoundryStructure;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;

import java.util.List;

/** One shared direct-draw mesh for every loaded foundry. No world or block renderer is called per cell. */
final class StellarFoundryMesh implements AutoCloseable {
    private static final ResourceLocation CHAMBER = part("chamber");
    private static final ResourceLocation BRACKETS = part("brackets");
    private static final ResourceLocation PRESS = part("press");
    private static final ResourceLocation RAM = part("ram");
    private static final ResourceLocation BILLET = part("billet");

    private static final ResourceLocation PISTONS = part("pistons");
    private static final ResourceLocation ROTOR = part("rotor");

    final VertexBuffer frame, ram, pistons, billet, rotor, star;
    final Matrix4f deck;

    private static ResourceLocation part(String name) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/stellar_foundry/" + name);
    }

    static void register(ModelEvent.RegisterAdditional event) {
        for (var id : List.of(CHAMBER, BRACKETS, PRESS, RAM, BILLET, PISTONS, ROTOR)) event.register(id);
    }

    StellarFoundryMesh() {
        var chamber = quads(CHAMBER);
        var brackets = quads(BRACKETS);
        var press = quads(PRESS);
        var slide = quads(RAM);
        var workpiece = quads(BILLET);
        var cylinders = quads(PISTONS);
        var shaper = quads(ROTOR);
        var center = StellarFoundryStructure.CENTER;
        deck = new Matrix4f().translate(-center.getX(), .5f - center.getY(), 6 - center.getZ());
        var format = DefaultVertexFormat.POSITION_TEX_COLOR;
        frame = StarLifterMeshUpload.upload(format, builder -> {
            for (var mount : StellarFoundryStructure.CHAMBERS) {
                var pose = new Matrix4f().rotateY(-Mth.DEG_TO_RAD * mount.azimuth())
                        .rotateX(Mth.DEG_TO_RAD * mount.latitude()).translate(0, 0, -mount.distance())
                        .scale(mount.width() / 8.4f, mount.length() / 22f, 1);
                emit(builder, chamber, pose);
            }
            emit(builder, brackets, new Matrix4f());
            emit(builder, press, deck);
        });
        try {
            ram = StarLifterMeshUpload.upload(format, builder -> emit(builder, slide, deck));
            var local = new Matrix4f();
            pistons = StarLifterMeshUpload.upload(format, builder -> emit(builder, cylinders, local));
            billet = StarLifterMeshUpload.upload(format, builder -> emit(builder, workpiece, local));
            rotor = StarLifterMeshUpload.upload(format, builder -> emit(builder, shaper,
                    new Matrix4f().translate(0, 6.96f - center.getY(), 0)));
            star = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION, StellarFoundryMesh::volume);
        } catch (RuntimeException failure) {
            close();
            throw failure;
        }
    }

    private static List<BakedQuad> quads(ResourceLocation id) {
        var models = Minecraft.getInstance().getModelManager();
        var model = models.getModel(id);
        if (model == models.getMissingModel()) throw new IllegalStateException("Missing foundry model " + id);
        var quads = model.getQuads(null, null, RandomSource.create(0), ModelData.EMPTY, null);
        if (quads.isEmpty()) throw new IllegalStateException("Empty foundry model " + id);
        return quads;
    }

    private static void emit(BufferBuilder builder, List<BakedQuad> quads, Matrix4f transform) {
        // Forge bakes OBJ Kd into BLOCK's ABGR and Ka into UV2. Keep the latter as an emission mask.
        int stride = DefaultVertexFormat.BLOCK.getIntegerSize();
        for (var quad : quads) {
            // Recover the local machining coordinates. The assembled shader uses no block texture atlas.
            var sprite = quad.getSprite();
            float u0 = sprite.getU0(), v0 = sprite.getV0();
            float uScale = 1f / (sprite.getU1() - u0), vScale = 1f / (sprite.getV1() - v0);
            int[] data = quad.getVertices();
            for (int i = 0; i < data.length; i += stride) {
                int color = data[i + 3];
                int light = (data[i + 6] >> 4) & 15;
                builder.vertex(transform, Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i + 1]),
                                Float.intBitsToFloat(data[i + 2]))
                        .uv((Float.intBitsToFloat(data[i + 4]) - u0) * uScale,
                                (Float.intBitsToFloat(data[i + 5]) - v0) * vScale)
                        .color(color & 255, (color >> 8) & 255, (color >> 16) & 255, light * 17).endVertex();
            }
        }
    }

    /** Inward faces cover each viewing ray once, including cameras inside the corona. */
    private static void volume(BufferBuilder builder) {
        float[] point = new float[3];
        for (int axis = 0; axis < 3; axis++) {
            for (int side : new int[]{-1, 1}) {
                point[axis] = side;
                for (int i = 0; i < 4; i++) {
                    point[(axis + 1) % 3] = i == 0 || i == 3 ? side : -side;
                    point[(axis + 2) % 3] = i < 2 ? -1 : 1;
                    builder.vertex(point[0], point[1], point[2]).endVertex();
                }
            }
        }
    }

    @Override
    public void close() {
        frame.close();
        if (ram != null) ram.close();
        if (pistons != null) pistons.close();
        if (billet != null) billet.close();
        if (rotor != null) rotor.close();
        if (star != null) star.close();
    }
}
