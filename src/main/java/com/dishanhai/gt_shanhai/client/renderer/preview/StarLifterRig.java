package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialLayout;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.io.IOException;

import static org.lwjgl.opengl.GL11.GL_LEQUAL;
import static org.lwjgl.opengl.GL11.GL_TRIANGLES;
import static org.lwjgl.opengl.GL31.glDrawArraysInstanced;
import static org.lwjgl.opengl.GL33.glBindSampler;
import static com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry.Surface.*;

/** Solid SERS equipment. Both passes use shared immutable triangle meshes and hardware instance IDs. */
final class StarLifterRig {
    private record Box(float x, float y, float z, float dx, float dy, float dz,
                       StarLifterGeometry.Surface finish, int tier, int motion) {
        Inlet inlet() { return new Inlet(x + .5f * dx, motion == 3 ? 1 : 0); }
    }

    record Inlet(float depth, float sliding) {
        static final Inlet BARE = new Inlet(.001f, 0);
    }

    // The outer catches pivot on the mounting pins; the aperture and constraints advance toward the star.
    private static final Box[] COLLECTOR = {
            new Box(.003f, 0, 0, .018f, .034f, .050f, ARMOR, 1, 0),
            new Box(.015f, 0, -.022f, .026f, .046f, .008f, SOCKET, 1, 1),
            new Box(.015f, 0, .022f, .026f, .046f, .008f, SOCKET, 1, 2),
            new Box(.011f, 0, 0, .008f, .026f, .032f, EXTRACTOR, 1, 0),
            new Box(.028f, -.017f, 0, .032f, .007f, .040f, CERAMIC, 1, 3),
            new Box(.028f, .017f, 0, .032f, .007f, .040f, CERAMIC, 1, 3),
            new Box(.020f, .023f, 0, .015f, .005f, .025f, CONDUIT, 1, 0),
            new Box(.027f, -.013f, -.020f, .028f, .012f, .006f, MAGNET, 2, 3),
            new Box(.027f, .013f, .020f, .028f, .012f, .006f, MAGNET, 2, 3),
            new Box(.043f, -.004f, 0, .012f, .004f, .032f, CONDUIT, 2, 3),
            new Box(.043f, .004f, 0, .012f, .004f, .032f, CONDUIT, 2, 3),
            new Box(.036f, .023f, -.014f, .020f, .011f, .009f, SOCKET, 3, 3),
            new Box(.036f, -.023f, .014f, .020f, .011f, .009f, SOCKET, 3, 3),
            new Box(.039f, 0, 0, .012f, .013f, .012f, STELLAR, 3, 3),
            new Box(.031f, .021f, -.017f, .028f, .006f, .021f, ARMOR, 4, 3),
            new Box(.031f, .021f, .017f, .028f, .006f, .021f, ARMOR, 4, 3),
            new Box(.031f, -.021f, -.017f, .028f, .006f, .021f, ARMOR, 4, 3),
            new Box(.031f, -.021f, .017f, .028f, .006f, .021f, ARMOR, 4, 3),
            new Box(.050f, 0, 0, .009f, .011f, .025f, STELLAR, 4, 3)
    };
    private static final Box[] PANEL = {
            new Box(0, .545f, 0, .40f, .047f, .18f, ARMOR, 1, 0),
            new Box(0, -.545f, 0, .40f, .047f, .18f, ARMOR, 1, 0),
            new Box(-.31f, .505f, -.012f, .14f, .095f, .16f, SOCKET, 1, 0),
            new Box(.31f, -.505f, .012f, .14f, .095f, .16f, SOCKET, 1, 0),
            new Box(-.20f, .585f, 0, .13f, .105f, .10f, MAGNET, 2, 0),
            new Box(.20f, -.585f, 0, .13f, .105f, .10f, MAGNET, 2, 0),
            new Box(0, .579f, 0, .29f, .043f, .065f, CONDUIT, 2, 0),
            new Box(-.16f, .635f, -.050f, .15f, .12f, .04f, CERAMIC, 3, 0),
            new Box(.16f, .635f, .050f, .15f, .12f, .04f, CERAMIC, 3, 0),
            new Box(0, .628f, 0, .17f, .10f, .051f, STELLAR, 3, 0),
            new Box(0, .71f, 0, .54f, .062f, .14f, ARMOR, 4, 0),
            new Box(0, .754f, 0, .28f, .030f, .090f, CERAMIC, 4, 0),
            new Box(0, -.588f, 0, .30f, .048f, .089f, STELLAR, 4, 0)
    };
    private static final int[] COLLECTOR_COUNTS = {7, 11, 14, 19};
    // T1 has a fixed extractor plate. T2–T4 each end their mesh range with the active cap.
    private static final Inlet[] INLETS = {COLLECTOR[3].inlet(), COLLECTOR[COLLECTOR_COUNTS[1] - 1].inlet(),
            COLLECTOR[COLLECTOR_COUNTS[2] - 1].inlet(), COLLECTOR[COLLECTOR_COUNTS[3] - 1].inlet()};
    private static final int[] PANEL_COUNTS = {4, 7, 10, 13};
    private static final int[][] FACES = {{0, 2, 3, 1}, {4, 5, 7, 6}, {0, 1, 5, 4},
            {2, 6, 7, 3}, {0, 4, 6, 2}, {1, 3, 7, 5}};
    private static final int[] TRIANGLES = {0, 1, 2, 0, 2, 3};
    private static final VertexFormat FORMAT = DefaultVertexFormat.POSITION_TEX_COLOR;
    private static final Matrix4f MODEL_VIEW = new Matrix4f(), ROTATION = new Matrix4f();
    private static final Quaternionf RING = new Quaternionf();
    private static final String[] RING_UNIFORMS = {"Ring0", "Ring1", "Ring2", "Ring3"};
    private static ShaderInstance shader;
    private static VertexBuffer collector, panel;
    private static final RenderType LAYER = RenderType.create("shanhai_stellar_equipment", FORMAT,
            VertexFormat.Mode.QUADS, 256, false, false, RenderType.CompositeState.builder()
                    .setShaderState(new RenderStateShard.ShaderStateShard(() -> shader))
                    .setDepthTestState(new RenderStateShard.DepthTestStateShard("lequal", GL_LEQUAL))
                    .setCullState(new RenderStateShard.CullStateShard(false)).createCompositeState(false));

    private StarLifterRig() {}

    /** Fixed inspection pose of the same gated equipment used by the GPU rig. */
    static void archiveEquipment(int ringIndex, StarLifterTerminalPreview.ArchiveEquipmentMesh mesh) {
        var ring = StarLifterGeometry.RINGS.get(ringIndex);
        boolean collectorRing = ringIndex == StarLifterGeometry.COLLECTOR;
        int bays = ringIndex == StarLifterGeometry.OUTER_RING ? 15 : StarLifterGeometry.COLLECTOR_COUNT;
        double sector = Math.PI * 2 / bays;
        for (int bay = 0; bay < bays; bay++) {
            archiveBoxes(PANEL, (bay + .05) * sector, ring.radius(), ring.width(), ring.height(),
                    ring.radius() * sector, mesh);
            if (collectorRing) {
                archiveBoxes(COLLECTOR, StarLifterGeometry.collectorFaceAngle(bay),
                        StarLifterGeometry.collectorFaceRadius(), -1, 1, 1, mesh);
            }
        }
    }

    private static void archiveBoxes(Box[] boxes, double angle, double radius, double radialScale, double heightScale,
                                     double tangentScale, StarLifterTerminalPreview.ArchiveEquipmentMesh mesh) {
        double cosine = Math.cos(angle), sine = Math.sin(angle);
        for (var box : boxes) {
            var points = new StarLifterGeometry.Point[8];
            for (int corner = 0; corner < points.length; corner++) {
                double radial = radius + radialScale * (box.x + ((corner & 4) == 0 ? -.5 : .5) * box.dx);
                double height = heightScale * (box.y + ((corner & 2) == 0 ? -.5 : .5) * box.dy);
                double tangent = tangentScale * (box.z + ((corner & 1) == 0 ? -.5 : .5) * box.dz);
                points[corner] = new StarLifterGeometry.Point(radial * cosine - tangent * sine, height,
                        radial * sine + tangent * cosine);
            }
            for (int[] face : FACES) {
                mesh.quad(box.tier, box.finish, points[face[0]], points[face[1]], points[face[2]], points[face[3]]);
            }
        }
    }

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter_rig"), FORMAT), loaded -> {
                shader = loaded;
                var rings = StarLifterGeometry.RINGS;
                loaded.safeGetUniform("RingRadius").set((float) rings.get(0).radius(), (float) rings.get(1).radius(),
                        (float) rings.get(2).radius(), (float) rings.get(3).radius());
                loaded.safeGetUniform("RingWidth").set((float) rings.get(0).width(), (float) rings.get(1).width(),
                        (float) rings.get(2).width(), (float) rings.get(3).width());
                loaded.safeGetUniform("RingHeight").set((float) rings.get(0).height(), (float) rings.get(1).height(),
                        (float) rings.get(2).height(), (float) rings.get(3).height());
                loaded.safeGetUniform("RingOrigins").set(StarLifterMaterialLayout.ringOrigin(0),
                        StarLifterMaterialLayout.ringOrigin(1), StarLifterMaterialLayout.ringOrigin(2), StarLifterMaterialLayout.ringOrigin(3));
                loaded.safeGetUniform("Mount").set((float) StarLifterGeometry.collectorFaceAngle(0),
                        (float) (StarLifterGeometry.collectorFaceAngle(1) - StarLifterGeometry.collectorFaceAngle(0)),
                        (float) StarLifterGeometry.collectorFaceRadius());
            });
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.warn("SERS equipment shader unavailable", failure);
        }
    }

    static void prepare() {
        if (collector == null) collector = mesh(COLLECTOR);
        if (panel == null) panel = mesh(PANEL);
    }

    private static VertexBuffer mesh(Box[] boxes) {
        return StarLifterRenderer.uploadMesh(FORMAT, builder -> {
            for (var box : boxes) writeBox(builder, box);
        });
    }

    private static void writeBox(BufferBuilder builder, Box box) {
        for (int side = 0; side < FACES.length; side++) {
            for (int corner : TRIANGLES) {
                int bits = FACES[side][corner];
                builder.vertex(box.x + ((bits & 4) == 0 ? -.5f : .5f) * box.dx,
                                box.y + ((bits & 2) == 0 ? -.5f : .5f) * box.dy,
                                box.z + ((bits & 1) == 0 ? -.5f : .5f) * box.dz)
                        .uv(box.motion, side).color(box.finish.ordinal(), box.tier, 0, 255).endVertex();
            }
        }
    }

    static Inlet inlet(StarLifterMaterialRender.Reconstruction timeline) {
        return INLETS[(int) Math.ceil(timeline.tier()) - 1];
    }

    static Inlet draw(Matrix4f pose, Matrix4f projection, Quaternionf heading,
                      StarLifterEffects.Activity activity, double ticks, float detail, int rings, float radius,
                      StarLifterMaterialRender.Animation motion) {
        if (shader == null || rings == 0) return Inlet.BARE;
        int atlas = Minecraft.getInstance().getTextureManager().getTexture(InventoryMenu.BLOCK_ATLAS).getId();
        drawWithAtlas(pose, projection, heading, activity, ticks, detail, rings, radius,
                atlas, StarLifterMaterialRender.spriteTexture(), motion);
        return inlet(activity.reconstruction());
    }

    static void drawWithAtlas(Matrix4f pose, Matrix4f projection, Quaternionf heading,
                              StarLifterEffects.Activity activity, double ticks, float detail, int rings, float radius,
                              int atlas, int sprites, StarLifterMaterialRender.Animation motion) {
        if (shader == null || rings == 0) return;
        prepare();
        LAYER.setupRenderState();
        int previousSampler = StarLifterMaterialRender.bindWorldAtlas(atlas);
        try (var profile = StarLifterProfile.begin("SersEquipment", true)) {
            shader.safeGetUniform("ModelViewMat").set(MODEL_VIEW.set(RenderSystem.getModelViewMatrix()).mul(pose));
            shader.safeGetUniform("ProjMat").set(projection);
            for (int i = 0; i < StarLifterGeometry.RINGS.size(); i++) {
                shader.safeGetUniform(RING_UNIFORMS[i]).set(ROTATION.rotation(heading)
                        .rotate(StarLifterGeometry.RINGS.get(i).orientation(activity.ringTicks(), RING)));
            }
            shader.safeGetUniform("FogStart").set(RenderSystem.getShaderFogStart());
            shader.safeGetUniform("FogEnd").set(RenderSystem.getShaderFogEnd());
            shader.safeGetUniform("FogColor").set(RenderSystem.getShaderFogColor());
            shader.safeGetUniform("FogShape").set(RenderSystem.getShaderFogShape().getIndex());
            shader.safeGetUniform("Config").set((float) StarLifterEffects.plasmaPhase(ticks), detail,
                    (float) rings, activity.drivePhase());
            var timeline = activity.reconstruction();
            shader.safeGetUniform("MaterialTimeline").set(timeline.from(), timeline.tier(), timeline.age());
            shader.safeGetUniform("MetricScale").set(radius / 2);
            motion.bind(shader);
            StarLifterEffects.illuminate(shader, activity);
            StarLifterEffects.occluders(shader, activity, heading, -1);
            shader.setSampler("Sampler0", atlas);
            shader.setSampler("MaterialSprites", sprites);
            activity.apply(shader.safeGetUniform("Activity"));
            activity.applyRig(shader.safeGetUniform("Rig"));
            activity.applyWave(shader.safeGetUniform("Wave"));
            activity.applyNodes(shader.safeGetUniform("Nodes"));
            int grade = (int) Math.ceil(timeline.tier()) - 1;
            if ((rings & 1) != 0) submit(collector, COLLECTOR_COUNTS[grade], StarLifterGeometry.COLLECTOR_COUNT, 0, profile);
            submit(panel, PANEL_COUNTS[grade], Integer.bitCount(rings) * 15, 1, profile);
        } finally {
            if (previousSampler >= 0) glBindSampler(0, previousSampler);
            shader.clear();
            VertexBuffer.unbind();
            LAYER.clearRenderState();
        }
    }

    private static void submit(VertexBuffer mesh, int boxes, int instances, float pass, StarLifterProfile profile) {
        shader.safeGetUniform("PanelPass").set(pass);
        shader.apply();
        mesh.bind();
        glDrawArraysInstanced(GL_TRIANGLES, 0, boxes * 36, instances);
        StarLifterProfile.draw(profile, 1, boxes * 36 * instances, 0);
    }

    static void release() {
        if (collector != null) collector.close();
        if (panel != null) panel.close();
        collector = panel = null;
    }
}
