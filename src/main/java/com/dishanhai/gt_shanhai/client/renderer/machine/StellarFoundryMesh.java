package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterMeshUpload;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;

import java.util.List;

/** One shared direct-draw mesh for every loaded foundry. No world or block renderer is called per cell. */
final class StellarFoundryMesh implements AutoCloseable {
    private static final ResourceLocation STARFORGE = part("starforge");

    final VertexBuffer frame, star;

    private static ResourceLocation part(String name) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/stellar_foundry/" + name);
    }

    static void register(ModelEvent.RegisterAdditional event) {
        event.register(STARFORGE);
    }

    StellarFoundryMesh() {
        var original = quads(STARFORGE);
        var format = DefaultVertexFormat.POSITION_TEX_COLOR;
        frame = StarLifterMeshUpload.upload(format, builder -> {
            // The visible hull is the original Kuat Starforge asset. It already
            // contains the complete polar array and the central capture chamber.
            emitMaterial(builder, original, new Matrix4f());
        });
        try {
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

    /** Convert baked atlas coordinates back to local UVs for the three source material maps. */
    private static void emitMaterial(BufferBuilder builder, List<BakedQuad> quads, Matrix4f transform) {
        int stride = DefaultVertexFormat.BLOCK.getIntegerSize();
        for (var quad : quads) {
            var sprite = quad.getSprite();
            float u0 = sprite.getU0(), v0 = sprite.getV0();
            float uScale = 1f / (sprite.getU1() - u0), vScale = 1f / (sprite.getV1() - v0);
            int[] data = quad.getVertices();
            for (int i = 0; i < data.length; i += stride) {
                builder.vertex(transform, Float.intBitsToFloat(data[i]), Float.intBitsToFloat(data[i + 1]),
                                Float.intBitsToFloat(data[i + 2]))
                        .uv((Float.intBitsToFloat(data[i + 4]) - u0) * uScale,
                                (Float.intBitsToFloat(data[i + 5]) - v0) * vScale)
                        .color(255, 255, 255, 255).endVertex();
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
        if (star != null) star.close();
    }
}
