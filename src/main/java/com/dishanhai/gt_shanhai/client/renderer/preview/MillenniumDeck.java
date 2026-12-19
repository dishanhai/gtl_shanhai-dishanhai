package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.DeckContacts;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumPlatform;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.client.event.RegisterShadersEvent;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumPlatform.*;

/** The fixed floor belongs to the controller frame, independent of animated shell transforms. */
final class MillenniumDeck {
    private static ShaderInstance field;
    private static VertexBuffer surface;
    private static final LinkedHashMap<BlockPos, Landing> LANDINGS = new LinkedHashMap<>(16, .75f, true);
    private static final HashSet<Integer> GROUNDED = new HashSet<>();
    private record Landing(long start, Direction front, DeckContacts contacts) {}

    private MillenniumDeck() {}

    static void register(RegisterShadersEvent event) {
        field = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "millennium_deck"), DefaultVertexFormat.POSITION_COLOR),
                    shader -> field = shader);
        } catch (IOException | RuntimeException e) {
            GTDishanhaiMod.LOGGER.warn("Millennium floor shader unavailable, using plain deck", e);
        }
    }

    static void release() {
        LANDINGS.clear();
        GROUNDED.clear();
        if (surface != null) surface.close();
        surface = null;
    }

    interface Sink {
        void vertex(double x, double y, double z, int argb);
    }

    // Both shaders use this exact silhouette. A single two-sided top avoids double tinting the glass.
    static void emit(Sink sink) {
        int segments = MillenniumCradle.SECTORS * 4;
        int rim = 0x707ecbdf, side = 0xb79ae4fa;
        double x = RX, z = 0, bottom = BOTTOM - TOP;
        for (int i = 1; i <= segments; ++i) {
            double angle = Math.TAU * (i % segments) / segments;
            double nx = RX * Math.cos(angle), nz = RZ * Math.sin(angle);
            sink.vertex(0, 0, 0, 0x454384b1);
            sink.vertex(nx, 0, nz, rim);
            sink.vertex(x, 0, z, rim);
            sink.vertex(x, 0, z, side);
            sink.vertex(nx, 0, nz, side);
            sink.vertex(nx, bottom, nz, side);
            sink.vertex(x, 0, z, side);
            sink.vertex(nx, bottom, nz, side);
            sink.vertex(x, bottom, z, side);
            x = nx;
            z = nz;
        }
    }

    static float localX(Direction front, double x, double z) {
        return (float) (x * front.getStepX() + z * front.getStepZ() - CENTER);
    }

    static float localZ(Direction front, double x, double z) {
        return (float) (z * front.getStepX() - x * front.getStepZ());
    }

    private static void contacts(ClientLevel level, MillenniumWorld.Installation site, double time, boolean reduced) {
        var front = site.front();
        var landing = LANDINGS.get(site.controller());
        if (landing == null || landing.start != site.startTick() || landing.front != front) {
            landing = new Landing(site.startTick(), front, new DeckContacts());
            LANDINGS.put(site.controller(), landing);
            if (LANDINGS.size() > 128) LANDINGS.pollFirstEntry();
        }
        var contacts = landing.contacts;
        contacts.begin(time, reduced);
        GROUNDED.clear();
        double partial = ShanhaiClientClock.frozen() ? 1. : time - Math.floor(time);
        for (var player : level.players()) {
            if (!MillenniumPlatform.touches(site, player)) continue;
            double x = Mth.lerp(partial, player.xOld, player.getX()) - site.center().x;
            double z = Mth.lerp(partial, player.zOld, player.getZ()) - site.center().z;
            contacts.touch(player.getId(), localX(front, x, z), localZ(front, x, z));
            GROUNDED.add(player.getId());
        }
        contacts.finish(GROUNDED);
        contacts.bind(field);
    }

    /** Called on the resolved world colour and depth, with the pose translated to the star centre. */
    static void draw(StarLifterRenderer.WorldView view, MillenniumWorld.Installation site, boolean reduced) {
        var level = Minecraft.getInstance().level;
        var shader = field == null ? GameRenderer.getPositionColorShader() : field;
        if (level == null || shader == null) return;
        if (surface == null) {
            surface = StarLifterMeshUpload.upload(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR,
                    out -> emit((x, y, z, color) -> out.vertex(x, y, z).color(color).endVertex()));
        }
        var pose = new Matrix4f(view.pose().last().pose()).rotateY((float) Math.toRadians(site.heading()))
                .translate((float) CENTER, (float) TOP, 0f);
        try {
            shader.safeGetUniform("ModelViewMat").set(pose);
            shader.safeGetUniform("ProjMat").set(view.projection());
            if (field != null) {
                double time = ShanhaiClientClock.frozen() ? level.getGameTime() : view.gameTick();
                contacts(level, site, time, reduced);
                shader.safeGetUniform("Radii").set((float) RX, (float) RZ);
                shader.safeGetUniform("Seconds").set(reduced ? 0f : (float) ((time % 160) / 20.));
            } else {
                shader.safeGetUniform("ColorModulator").set(1f, 1f, 1f, 1f);
            }
            shader.apply();
            RenderSystem.enableDepthTest();
            RenderSystem.depthFunc(GL11.GL_LEQUAL);
            RenderSystem.depthMask(false);
            RenderSystem.disableCull();
            RenderSystem.enableBlend();
            RenderSystem.blendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ZERO, GL11.GL_ONE);
            surface.bind();
            surface.draw();
        } finally {
            shader.clear();
            VertexBuffer.unbind();
            RenderSystem.defaultBlendFunc();
            RenderSystem.disableBlend();
            RenderSystem.enableCull();
            RenderSystem.depthMask(true);
        }
    }
}
