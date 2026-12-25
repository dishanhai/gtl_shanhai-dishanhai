package com.dishanhai.gt_shanhai.client.renderer.asteria;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.terminal.StellarTerminalVisibility;
import com.dishanhai.gt_shanhai.client.renderer.StellarLoadView;
import com.dishanhai.gt_shanhai.client.time.ShanhaiClientClock;
import com.dishanhai.gt_shanhai.client.renderer.TextureUnpack2D;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaLayout;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaPlatform;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaShell;
import com.dishanhai.gt_shanhai.network.AsteriaSyncPacket;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.client.renderer.texture.MissingTextureAtlasSprite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.lwjgl.system.MemoryUtil;

import java.io.IOException;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

import static com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaAssets.Part;
import static org.lwjgl.opengl.GL31.*;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class AsteriaRenderer {
    private static final Map<BlockPos, Site> SITES = new HashMap<>();
    private static final Map<Part, Integer> TEXTURES = new EnumMap<>(Part.class);
    private static final Matrix4f IDENTITY = new Matrix4f();
    private static final ResourceLocation ATLAS = AsteriaAssets.asset("atlas.png");
    private static ShaderInstance shader;
    private static AsteriaAssets assets;
    private static int vao;

    private AsteriaRenderer() {}

    @SubscribeEvent
    public static void shaders(RegisterShadersEvent event) {
        AsteriaDeck.register(event);
        AsteriaFlux.register(event);
        shader = null;
        try {
            event.registerShader(new ShaderInstance(event.getResourceProvider(),
                    new ResourceLocation(GTDishanhaiMod.MOD_ID, "asteria"), DefaultVertexFormat.POSITION),
                    loaded -> shader = loaded);
        } catch (IOException | RuntimeException error) {
            GTDishanhaiMod.LOGGER.warn("ASTERIA shader unavailable, keeping assembled blocks", error);
        }
    }

    @SubscribeEvent
    public static void resources(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener(new SimplePreparableReloadListener<AsteriaAssets>() {
            @Override protected AsteriaAssets prepare(ResourceManager resources, ProfilerFiller profiler) {
                try {
                    return AsteriaAssets.load(resources);
                } catch (IOException | RuntimeException ex) {
                    GTDishanhaiMod.LOGGER.warn("Invalid ASTERIA geometry, keeping assembled blocks", ex);
                    return null;
                }
            }

            @Override protected void apply(AsteriaAssets prepared, ResourceManager resources, ProfilerFiller profiler) {
                release();
                assets = prepared;
            }
        });
    }

    private static final class Site {
        final ClientLevel level;
        final AsteriaLayout layout;
        final BlockPos controller;
        final AsteriaCycle cycle = new AsteriaCycle();
        final AsteriaDeck deck;
        boolean moving;

        Site(ClientLevel level, AsteriaLayout layout) {
            this.level = level;
            this.layout = layout;
            controller = layout.controller();
            deck = new AsteriaDeck(layout);
        }

        void display(boolean active) {
            if (moving == active) return;
            moving = active;
            AsteriaShell.show(level, layout, active);
            var renderer = Minecraft.getInstance().levelRenderer;
            for (long id : layout.sections()) {
                int x = SectionPos.x(id), z = SectionPos.z(id);
                if (level.hasChunk(x, z)) renderer.setSectionDirty(x, SectionPos.y(id), z);
            }
        }
    }

    public static void receive(AsteriaSyncPacket packet) {
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null || !packet.dimension().equals(level.dimension().location())) return;
        var site = SITES.get(packet.controller());
        if (site != null && (packet.front() != site.layout.front() || site.level != level)) {
            site.display(false);
            AsteriaPlatform.show(site.level, site.layout, false);
            SITES.remove(packet.controller());
            site = null;
        }
        if (packet.front() == null) {
            StellarLoadView.remove(level, packet.controller());
            return;
        }
        if (site == null) {
            site = new Site(level, AsteriaLayout.at(packet.controller(), packet.front()));
            SITES.put(packet.controller(), site);
            AsteriaPlatform.show(level, site.layout, true);
        }
        AsteriaPlatform.rotate(level, site.layout, packet.ticks());
        site.cycle.update(packet, level.getGameTime() + (double) game.getFrameTime());
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
    public static final class World {
        @SubscribeEvent
        public static void unload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ClientLevel level) {
                SITES.values().removeIf(site -> site.level == level);
                if (SITES.isEmpty()) release();
            }
        }

        @SubscribeEvent
        public static void render(RenderLevelStageEvent event) {
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || SITES.isEmpty()) return;
            var game = Minecraft.getInstance();
            var eye = event.getCamera().getPosition();
            boolean covered = StellarTerminalVisibility.coversWorld();
            for (var site : SITES.values()) {
                if (site.level != game.level) continue;
                var center = Vec3.atCenterOf(site.layout.center());
                boolean nearby = center.distanceToSqr(eye) < 640 * 640;
                boolean available = assets != null && shader != null && nearby;
                // Keep the replacement shell installed. Hiding the GUI must not rebuild its sections.
                site.display(available);
                if (covered || !nearby || !event.getFrustum().isVisible(AABB.ofSize(center, 368, 368, 368))) continue;
                var pose = new Matrix4f(event.getPoseStack().last().pose())
                        .translate((float) (center.x - eye.x), (float) (center.y - eye.y), (float) (center.z - eye.z))
                        .rotateY((float) Math.toRadians(-site.layout.front().toYRot()));
                double worldTick = site.level.getGameTime() + (ShanhaiClientClock.frozen() ? 0. : event.getPartialTick());
                var frame = site.cycle.frame(worldTick,
                        UiPreferences.configured().reducedMotion(), StellarLoadView.sample(site.level, site.controller));
                if (available) try (var ignored = new State()) {
                    draw(new AsteriaBeams(assets.body(), frame), pose, event.getProjectionMatrix());
                } catch (RuntimeException error) {
                    GTDishanhaiMod.LOGGER.error("ASTERIA drawing failed, restoring blocks", error);
                    shader = null;
                    site.display(false);
                }
                if (event.getFrustum().isVisible(site.deck.bounds)) try (var ignored = new State()) {
                    site.deck.draw(site.level, pose, event.getProjectionMatrix(), event.getPartialTick(), frame.reduced(), vao);
                }
            }
        }
    }

    private static void release() {
        AsteriaPreview.release();
        TEXTURES.values().forEach(GlStateManager::_deleteTexture);
        TEXTURES.clear();
        if (vao != 0) glDeleteVertexArrays(vao);
        vao = 0;
    }

    private static int upload(Part part) {
        var words = assets.faces().get(part);
        int height = (words.length + 4095) / 4096;
        var buffer = MemoryUtil.memCallocInt(height * 4096);
        int previous = glGetInteger(GL_TEXTURE_BINDING_2D);
        int texture = GlStateManager._genTexture();
        try (var unpack = new TextureUnpack2D()) {
            buffer.put(words).rewind();
            GlStateManager._bindTexture(texture);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            glTexImage2D(GL_TEXTURE_2D, 0, GL_RGBA32UI, 1024, height, 0, GL_RGBA_INTEGER, GL_UNSIGNED_INT, buffer);
            return texture;
        } finally {
            GlStateManager._bindTexture(previous);
            MemoryUtil.memFree(buffer);
        }
    }

    /** Render the loading illustration in block units without creating a site or consuming a server sample. */
    public static void drawLoading(Matrix4f view, Matrix4f projection, double seconds, boolean reduced,
                                   int atlasOverride, boolean showStructure, boolean showAsteroid, boolean showFlux) {
        if (!showStructure && !showAsteroid && !showFlux) return;
        if (shader == null || assets == null) throw new IllegalStateException("Missing ASTERIA shader or geometry");
        var frame = AsteriaCycle.loadingFrame(seconds, reduced);
        try (var ignored = new State()) {
            int atlas = atlasOverride;
            if (atlas <= 0) {
                var texture = Minecraft.getInstance().getTextureManager().getTexture(ATLAS);
                if (texture == MissingTextureAtlasSprite.getTexture()) throw new IllegalStateException("Missing " + ATLAS);
                atlas = texture.getId();
            }
            draw(new AsteriaBeams(assets.body(), frame), view, projection, atlas,
                    new Layers(showStructure, showStructure, showStructure, showAsteroid, showFlux, showFlux), false);
        }
    }

    private static void draw(AsteriaBeams scene, Matrix4f pose, Matrix4f projection) {
        draw(scene, pose, projection, Minecraft.getInstance().getTextureManager().getTexture(ATLAS).getId(), Layers.ALL, true);
    }

    record Layers(boolean equator, boolean oblique, boolean bridge, boolean asteroid, boolean cutters, boolean transfer) {
        static final Layers ALL = new Layers(true, true, true, true, true, true);
        static final Layers EQUATOR = new Layers(true, false, false, false, false, true);
        static final Layers OBLIQUE = new Layers(false, true, false, false, true, false);
        static final Layers ORE = new Layers(false, false, false, true, true, true);
        static final Layers BRIDGE = new Layers(false, false, true, false, false, false);
    }

    static boolean drawPreview(AsteriaCycle.Frame frame, Matrix4f pose, Matrix4f projection, Layers layers) {
        if (shader == null || assets == null) return false;
        var texture = Minecraft.getInstance().getTextureManager().getTexture(ATLAS);
        if (texture == MissingTextureAtlasSprite.getTexture()) return false;
        draw(new AsteriaBeams(assets.body(), frame), pose, projection, texture.getId(), layers, false);
        return true;
    }

    private static void draw(AsteriaBeams scene, Matrix4f pose, Matrix4f projection, int atlas,
                             Layers layers, boolean world) {
        if (vao == 0) vao = glGenVertexArrays();
        var frame = scene.frame;
        shader.setSampler("Atlas", atlas);
        shader.safeGetUniform("ModelViewMat").set(pose);
        shader.safeGetUniform("ProjMat").set(projection);
        shader.safeGetUniform("Work").set(frame.clock(), (float) frame.cut(), frame.emission(), frame.gate());
        var hits = new Matrix4f().zero();
        for (int i = 0; i < 8; i++) {
            var beam = scene.beams[i];
            if (layers.cutters && beam != null && beam.hit() != null)
                hits.setColumn(i % 4, new org.joml.Vector4f(beam.hit().point(), beam.weight()));
            if (i % 4 == 3) {
                shader.safeGetUniform(i == 3 ? "HitsA" : "HitsB").set(hits);
                hits.zero();
            }
        }
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(GL_LEQUAL);
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        try {
            if (layers.equator) {
                bindPart(Part.EQUATOR, scene.equator);
                assets.equator().draw(pose, projection, scene.equator, AsteriaRenderer::drawRange);
            }
            if (layers.oblique) {
                bindPart(Part.OBLIQUE, scene.oblique);
                assets.oblique().draw(pose, projection, scene.oblique, AsteriaRenderer::drawRange);
            }
            if (layers.equator) drawPart(Part.CAPTURE, scene.equator);
            if (layers.bridge) {
                bindPart(Part.BRIDGE, IDENTITY);
                drawRange(0, world ? assets.worldBridgeFaces() : assets.faces().get(Part.BRIDGE).length / 4);
            }
            if (layers.asteroid && frame.cut() < 65535 && frame.intake() > 0) {
                // Seat the next ore before its cutters light. This never advances excavation or the rings.
                float scale = Math.min(1f, frame.intake() / .80f);
                bindPart(Part.ASTEROID, scale == 1 ? IDENTITY : new Matrix4f().scaling(scale));
                assets.ore().draw(frame.cut(), AsteriaRenderer::drawRange);
            }
            shader.clear();
            VertexBuffer.unbind();
            if (layers.cutters || layers.transfer)
                AsteriaFlux.draw(assets.body(), scene, pose, projection, layers.cutters, layers.transfer);
            if (layers.equator) drawPart(Part.GLASS, scene.equator);
            if (layers.bridge) drawPart(Part.WINDOWS, IDENTITY);
            if (layers.equator) glow(Part.EQUATOR, scene.equator);
            if (layers.oblique) glow(Part.OBLIQUE, scene.oblique);
            if (layers.equator) glow(Part.CAPTURE, scene.equator);
            if (layers.bridge) glow(Part.BRIDGE, IDENTITY);
        } finally {
            VertexBuffer.unbind();
            shader.clear();
        }
    }

    private static void glow(Part part, Matrix4f transform) {
        int count = assets.lights().getOrDefault(part, 0);
        if (count == 0) return;
        shader.safeGetUniform("Part").set(8 + part.ordinal());
        shader.safeGetUniform("Rotation").set(transform);
        shader.setSampler("Faces", TEXTURES.get(part));
        shader.apply();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE, GL_ZERO, GL_ONE);
        glBindVertexArray(vao);
        glDrawArraysInstanced(GL_TRIANGLE_STRIP, 0, 4, count);
    }

    private static void drawRange(int first, int count) {
        // Encode the first texel in gl_VertexID. No per-range uniform upload or base-instance extension.
        glDrawArraysInstanced(GL_TRIANGLE_STRIP, first * 4, 4, count);
    }

    private static void drawPart(Part part, Matrix4f transform) {
        bindPart(part, transform);
        drawRange(0, assets.faces().get(part).length / 4);
    }

    private static void bindPart(Part part, Matrix4f transform) {
        shader.safeGetUniform("Part").set(part.ordinal());
        shader.safeGetUniform("Rotation").set(transform);
        shader.setSampler("Faces", TEXTURES.computeIfAbsent(part, AsteriaRenderer::upload));
        shader.apply();
        if (part == Part.GLASS || part == Part.WINDOWS) {
            RenderSystem.depthMask(false);
            RenderSystem.enableCull();
            RenderSystem.enableBlend();
            // The terminal composites this target as premultiplied RGBA. Replacing
            // destination alpha here would show sky through solid metal behind glass.
            RenderSystem.blendFuncSeparate(GL_SRC_ALPHA, GL_ONE_MINUS_SRC_ALPHA, GL_ONE, GL_ONE_MINUS_SRC_ALPHA);
        } else RenderSystem.disableBlend();
        glBindVertexArray(vao);
    }

    static final class State implements AutoCloseable {
        final boolean depth = glIsEnabled(GL_DEPTH_TEST), write = glGetBoolean(GL_DEPTH_WRITEMASK);
        final boolean blend = glIsEnabled(GL_BLEND), cull = glIsEnabled(GL_CULL_FACE);
        final int func = glGetInteger(GL_DEPTH_FUNC), src = glGetInteger(GL_BLEND_SRC_RGB);
        final int dst = glGetInteger(GL_BLEND_DST_RGB), srcA = glGetInteger(GL_BLEND_SRC_ALPHA), dstA = glGetInteger(GL_BLEND_DST_ALPHA);
        final int active = glGetInteger(GL_ACTIVE_TEXTURE), array = glGetInteger(GL_VERTEX_ARRAY_BINDING);
        final int tex0 = binding(GL_TEXTURE0), tex1 = binding(GL_TEXTURE1);

        int binding(int unit) {
            GlStateManager._activeTexture(unit);
            return glGetInteger(GL_TEXTURE_BINDING_2D);
        }

        @Override public void close() {
            RenderSystem.depthMask(write);
            RenderSystem.depthFunc(func);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (cull) RenderSystem.enableCull(); else RenderSystem.disableCull();
            RenderSystem.blendFuncSeparate(src, dst, srcA, dstA);
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            GlStateManager._activeTexture(GL_TEXTURE0);
            GlStateManager._bindTexture(tex0);
            GlStateManager._activeTexture(GL_TEXTURE1);
            GlStateManager._bindTexture(tex1);
            GlStateManager._activeTexture(active);
            glBindVertexArray(array);
        }
    }
}
