package com.dishanhai.gt_shanhai.client.renderer.machine;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterMeshUpload;
import com.dishanhai.gt_shanhai.common.machine.foundry.StellarFoundryStructure;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.data.ModelData;
import org.joml.Matrix4f;

import java.util.List;

import static org.lwjgl.opengl.GL13.GL_TEXTURE0;

/** One shared direct-draw mesh for every loaded foundry. No world or block renderer is called per cell. */
final class StellarFoundryMesh implements AutoCloseable {
    private static final ResourceLocation CHAMBER = part("starforge");
    private static final ResourceLocation DOCK = part("starforge_dock");
    static final int COLUMNS = 10;

    final VertexBuffer frame, dock, star;
    final AbstractTexture diffuse, normal, specular;

    private static ResourceLocation part(String name) {
        return new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/stellar_foundry/" + name);
    }

    static void register(ModelEvent.RegisterAdditional event) {
        event.register(CHAMBER);
        event.register(DOCK);
    }

    private static AbstractTexture map(String layer) {
        var id = new ResourceLocation(GTDishanhaiMod.MOD_ID,
                "textures/model/stellar_foundry/starforge_" + layer + ".png");
        var textures = Minecraft.getInstance().getTextureManager();
        // On the first failed load 1.20.1 returns a new SimpleTexture, but caches the missing sprite instead.
        textures.getTexture(id);
        var missing = MissingTextureAtlasSprite.getTexture();
        var texture = textures.getTexture(id, missing);
        if (texture == missing) throw new IllegalStateException("Missing " + id);
        texture.setFilter(true, false);
        return texture;
    }

    // These are formed model placements. The GT pattern and its 12 construction sectors stay intact.
    static Matrix4f chamberPose(float radius, int column, boolean upper) {
        return new Matrix4f().rotateY(-column * Mth.TWO_PI / COLUMNS)
                .rotateX((upper ? 24.8f : -24f) * Mth.DEG_TO_RAD)
                .translate(0, 0, -radius - 2.2f)
                .scale(upper ? .95f : .98f, upper ? 1 : 14f / 16.2f, 1);
    }

    StellarFoundryMesh() {
        var chamber = quads(CHAMBER);
        var fascia = quads(DOCK);
        // Texture loading and setFilter bind on the active unit. Stay within OrbitMeshState's saved units.
        RenderSystem.activeTexture(GL_TEXTURE0);
        diffuse = map("diffuse");
        normal = map("normal");
        specular = map("specular");
        // PARTICLE supplies Position/UV0/Color/UV2. The two shorts hold rest-space coordinates.
        frame = StarLifterMeshUpload.upload(DefaultVertexFormat.PARTICLE, builder -> {
            for (int i = 0; i < COLUMNS; i++) {
                emitMaterial(builder, chamber, chamberPose(StellarFoundryStructure.RADIUS, i, true), true);
                emitMaterial(builder, chamber, chamberPose(StellarFoundryStructure.RADIUS, i, false), true);
            }
        });
        try {
            // The local socket row is centred on y=-.5, z=-6 in the service dock.
            var offset = StellarFoundryStructure.CENTER;
            var mount = new Matrix4f().translate(-offset.getX(), .5f - offset.getY(), 6 - offset.getZ());
            dock = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION_TEX_COLOR,
                    builder -> emitMaterial(builder, fascia, mount, false));
            star = StarLifterMeshUpload.upload(DefaultVertexFormat.POSITION, StellarFoundryMesh::volume);
        } catch (RuntimeException | LinkageError failure) {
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
    private static void emitMaterial(BufferBuilder builder, List<BakedQuad> quads, Matrix4f transform, boolean chamber) {
        int stride = DefaultVertexFormat.BLOCK.getIntegerSize();
        for (var quad : quads) {
            var sprite = quad.getSprite();
            float u0 = sprite.getU0(), v0 = sprite.getV0();
            float uScale = 1f / (sprite.getU1() - u0), vScale = 1f / (sprite.getV1() - v0);
            int[] data = quad.getVertices();
            for (int i = 0; i < data.length; i += stride) {
                int tint = data[i + 3];
                int light = (data[i + 6] >> 4) & 15;
                float x = Float.intBitsToFloat(data[i]), y = Float.intBitsToFloat(data[i + 1]);
                builder.vertex(transform, x, y, Float.intBitsToFloat(data[i + 2]))
                        .uv((Float.intBitsToFloat(data[i + 4]) - u0) * uScale,
                                (Float.intBitsToFloat(data[i + 5]) - v0) * vScale)
                        .color(tint & 255, (tint >> 8) & 255, (tint >> 16) & 255, light * 17);
                if (chamber) builder.uv2(Math.round(x * 2048f), Math.round(y * 2048f));
                builder.endVertex();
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
        if (dock != null) dock.close();
        if (star != null) star.close();
    }
}
