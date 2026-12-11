
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.config.OrbitalClientConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.client.event.RegisterShadersEvent;

import java.io.IOException;
import java.util.function.BooleanSupplier;

final class OrbitalCoreHologram {
    // Site poses are centered on the origin block; approved blueprint coordinates are corner-based.
    private static final AABB BOUNDS = new AABB(4.21, 34.01, OrbitalCoreRelief.NEAR_Z, 6.79, 35.89, OrbitalCoreRelief.FAR_Z).move(-.5,-.5,-.5);
    private static final double DISTANCE = 27;
    private static ShaderInstance shader;
    private static VertexBuffer geometry;
    private static int vertices;
    private static final ResourceLocation[] IDS = OrbitalCoreHologramMap.PARTS.stream()
            .map(part -> new ResourceLocation(GTDishanhaiMod.MOD_ID, part.id())).toArray(ResourceLocation[]::new);

    private OrbitalCoreHologram() {}

    static void register(RegisterShadersEvent event) {
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "chaos_core_hologram"),
                    DefaultVertexFormat.POSITION_COLOR_TEX), loaded -> shader = loaded);
        } catch (IOException error) {
            GTDishanhaiMod.LOGGER.warn("Could not load the optional Chaos core hologram shader", error);
        }
    }

    /**
     * No structure scan: verify only the six optional blocks, at most once per four client ticks per site.
     * This cache is per live world Site (origin and seed), not static cross-dimension state.
     */
    static final class Fixture {
        private long epoch = Long.MIN_VALUE;
        private boolean installed;
        boolean installed(long tick, BooleanSupplier check) {
            long next = Math.floorDiv(tick, 4);
            if (epoch != next) {
                installed = check.getAsBoolean();
                epoch = next;
            }
            return installed;
        }
        void forget() { epoch = Long.MIN_VALUE; installed = false; }
    }

    static void draw(ClientLevel level, OrbitalRenderer.Site site, OrbitalRenderer.View camera,
                     VisualState state, boolean reducedMotion, boolean lowDetail) {
        if (shader == null || !state.rift() || !state.formed()) {
            site.coreHologram.forget();
            return;
        }
        double range = camera.distance(BOUNDS);
        double frontal = BOUNDS.minZ - camera.localEye().z;
        if (range < .42 || camera.detail(BOUNDS, DISTANCE, 2.5) > 4) return;
        boolean installed = site.coreHologram.installed(level.getGameTime(), () -> matches(level, state.origin(), state.orientation()));
        var mode = mode(state, level.getGameTime(), installed, reducedMotion, lowDetail);
        if (mode == OrbitalCoreHologramMap.Mode.OFF) return;

        var opacity = (float) OrbitalClientConfig.coreHologramOpacity();
        float rangeFade = (float) Math.clamp((DISTANCE - range) / 8,0,1);
        if (opacity <= 0 || rangeFade <= 0) return;
        if (geometry == null) upload();
        // A relief chart is front-readable. The three physical die images and their mounts remain
        // visible from both sides. Fade the graphic before the near-grazing/back-face case.
        shader.safeGetUniform("ChartFacing").set(OrbitalCoreHologramMap.chartFacing(frontal));
        shader.safeGetUniform("HologramOpacity").set(opacity * rangeFade);
        shader.safeGetUniform("HologramTime").set((float)(site.state.seconds(reducedMotion) % 600));
        shader.safeGetUniform("HologramActivity").set(OrbitalCoreHologramMap.signal(mode,state.branchesProcessed()));
        shader.safeGetUniform("SealedHall").set(state.sealedHall() ? 1.0f : 0.0f);
        try (var profile = StarLifterProfile.begin("Chaos.CoreHologram", true)) {
            geometry.bind();
            geometry.drawWithShader(site.pose, RenderSystem.getProjectionMatrix(), shader);
            StarLifterProfile.draw(profile, 1, vertices, 0);
        } finally {
            VertexBuffer.unbind();
        }
    }

    static OrbitalCoreHologramMap.Mode mode(VisualState state, long worldTick, boolean installed,
                                             boolean reducedMotion, boolean lowDetail) {
        return OrbitalCoreHologramMap.mode(state.rift(), state.formed(), installed,
                state.energized(), state.hasRecentWork(worldTick), reducedMotion, lowDetail);
    }

    private static boolean matches(ClientLevel level, BlockPos origin, OrbitalOrientation orientation) {
        for(int i=0;i<IDS.length;i++) {
            var part = OrbitalCoreHologramMap.PARTS.get(i);
            BlockPos pos = orientation.world(origin, part.x(),part.y(),part.z());
            if (!level.hasChunkAt(pos) || !BuiltInRegistries.BLOCK.getKey(level.getBlockState(pos).getBlock()).equals(IDS[i]))
                return false;
        }
        return true;
    }

    private static void upload() {
        var builder = new BufferBuilder(32 * 1024);
        builder.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_TEX);
        OrbitalCoreHologramMap.draw((x,y,z,c,u,v) -> builder.vertex(x-.5f,y-.5f,z-.5f)
                .color(c>>>24, c>>>16&255, c>>>8&255, c&255).uv(u,v).endVertex());
        var data = builder.end();
        vertices = data.drawState().vertexCount();
        var prepared = new VertexBuffer(VertexBuffer.Usage.STATIC);
        try {
            prepared.bind();
            prepared.upload(data);
            geometry = prepared;
        } catch (RuntimeException error) {
            prepared.close();
            throw error;
        } finally {
            VertexBuffer.unbind();
        }
    }

    static void close() {
        if (geometry != null) {
            geometry.close();
            geometry = null;
            vertices = 0;
        }
    }
}
