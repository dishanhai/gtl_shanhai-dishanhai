package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.client.branding.BrandClient;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.client.gui.starlifter.EngineeringMarks;
import com.dishanhai.sh_better_ui.client.glass.GlassPalette;
import com.dishanhai.sh_better_ui.client.glass.GlassBlur;
import com.dishanhai.sh_better_ui.client.glass.GuiRect;
import com.dishanhai.sh_better_ui.client.blur.GaussBlur;
import com.dishanhai.sh_better_ui.kernel.api.richtext.RichTextLayout;
import com.dishanhai.gt_shanhai.client.gui.shop.ShopTheme;
import com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexSorting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL30;
import java.util.ArrayList;
import java.util.List;
import static com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingText.text;

/** 山海：商店透明玻璃主題；全程使用原生 GUI 座標，文字不跟隨整頁縮放。 */
public final class ShanhaiLoadingRenderer {
    private static int pageOffset;
    private static boolean manualPage;
    private static boolean blurAttempted;
    private static boolean genesisUnavailable;
    private static final float GENESIS_MARK_OPACITY = .39f;
    private static final ArrayList<TextRun> STARTUP_TEXT = new ArrayList<>();
    private static final ShanhaiLoadingRichText WORLD_TEXT = new ShanhaiLoadingRichText();
    private static final float[] FAR_DEPTH = {1f, 0f, 0f, 0f};

    private ShanhaiLoadingRenderer() {}
    public static void scroll(int direction) { pageOffset += direction; manualPage = true; }
    public static void resetPage() { pageOffset = 0; manualPage = false; releaseBackdrop(); }
    public static void releaseBackdrop() {
        WORLD_TEXT.clear();
        SponsorMeteor.clearCaptions();
        SponsorIllustration.release();
        ShanhaiLoadingBackdrop.release();
        StarHarvesterBackdrop.release();
    }

    static void releaseWorldBackdrop() {
        WORLD_TEXT.clear();
        SponsorMeteor.clearCaptions();
        SponsorIllustration.release();
        ShanhaiLoadingBackdrop.release(StarHarvesterBackdrop.WORLD);
        StarHarvesterBackdrop.release(StarHarvesterBackdrop.WORLD);
    }

    static void endStartup() {
        genesisUnavailable = false;
        STARTUP_TEXT.clear();
    }

    static void renderStartup(GuiGraphics graphics, ShanhaiLoadingState.Phase phase, float progress, float visual,
                              List<ShanhaiLoadingState.Task> tasks, int modCount, boolean resourceReload,
                              boolean reloadDone, float construction, float exit, float opacity, float fadeTime,
                              boolean still, boolean minimal, boolean reduced, GenesisSettings settings, BrandMotion motion, long elapsed) {
        int width = graphics.guiWidth(), height = graphics.guiHeight();
        if (width < 1 || height < 1) return;
        graphics.flush();
        var previousProjection = RenderSystem.getProjectionMatrix();
        var sorting = RenderSystem.getVertexSorting();
        var modelView = RenderSystem.getModelViewStack();
        var previousShader = RenderSystem.getShader();
        int previousTexture = RenderSystem.getShaderTexture(0);
        var previousColor = RenderSystem.getShaderColor().clone();
        boolean depth = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
        boolean blend = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        modelView.pushPose();
        modelView.setIdentity();
        modelView.translate(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();
        try {
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, width, height, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            boolean handoff = fadeTime >= 1;
            var mc = Minecraft.getInstance();
            if (handoff && mc.screen != null) {
                mc.screen.render(graphics, 0, 0, 0);
                graphics.flush();
            }
            if (opacity <= .01f) return;
            var layout = ShanhaiLoadingLayout.genesis(width, height, settings.legacyStyle());
            float reported = phase == ShanhaiLoadingState.Phase.COMPLETED ? 1f
                    : Float.isFinite(progress) && progress >= 0 ? Math.min(progress, 1) : BrandLoading.UNKNOWN;
            double seconds = motion.seconds();
            var atlas = ShanhaiLoadingFont.get();
            boolean ready = GenesisPass.ready();
            if (ready && !genesisUnavailable) {
                try {
                    GenesisPass.draw(layout, width, height, construction, exit, visual, opacity, seconds, still, minimal,
                            reduced, settings, motion.getPointerX(), motion.getPointerY(), still ? 0 : motion.getPointerStrength());
                } catch (RuntimeException failure) {
                    genesisUnavailable = true;
                    GenesisPass.release();
                    org.apache.logging.log4j.LogManager.getLogger("gt_shanhai:loading")
                            .warn("Universal Genesis GL path unavailable", failure);
                }
            }
            if (!ready || genesisUnavailable) {
                graphics.fill(0, 0, width, height, BrandLoading.ink(GenesisTheme.VOID, opacity));
                BrandLoading.bar(graphics, BrandLoading.Theme.GROUP, layout.gaugeLeft(), layout.gaugeY(),
                        layout.gaugeWidth(), 2, visual, opacity, still, (long) (seconds * 1000));
            }
            var runs = STARTUP_TEXT;
            runs.clear();
            int size = layout.size();
            boolean complete = phase == ShanhaiLoadingState.Phase.COMPLETED;
            var visualStage = BrandMotion.stage(construction, complete, handoff);
            float titleAlpha = opacity * (.20f + .80f * BrandMotion.ramp(construction, 0, .17f));
            centered(runs, text(complete ? "brand.complete" : "brand.genesis"), layout, layout.titleY(), size,
                    GenesisTheme.BLUE, titleAlpha, atlas);
            if (!minimal) {
                var group = BrandRegistry.GROUP;
                float stage = layout.stageBottom() - layout.stageTop();
                float side = layout.markSide(width);
                if (side > 0 && (!ready || genesisUnavailable || !GenesisPass.hasMark() || settings.legacyStyle())) {
                    BrandClient.drawAnimated(graphics, group, layout.centerX() - side * .5f,
                            layout.stageTop() + (stage - side) / 2, side, construction,
                            (settings.legacyStyle() ? GENESIS_MARK_OPACITY : .88f) * opacity);
                }
                float wordmark = opacity * BrandMotion.ramp(construction, .77f, .94f);
                var tone = BrandClient.Tone.DARK_SURFACE;
                if (wordmark > .025f && !BrandClient.drawSignature(graphics, group, BrandRegistry.Asset.CHINESE, layout.contentLeft() + layout.contentWidth() * .08f,
                        layout.nameY(), layout.contentWidth() * .84f, layout.nameSize() * 1.22f, tone, wordmark)) {
                    centered(runs, text("brand.group"), layout, layout.nameY(), layout.nameSize(),
                            GenesisTheme.SILVER, wordmark, atlas);
                }
                float english = opacity * BrandMotion.ramp(construction, .81f, .97f);
                if (english > .025f && !BrandClient.drawSignature(graphics, group, BrandRegistry.Asset.ENGLISH, layout.contentLeft() + layout.contentWidth() * .05f,
                        layout.englishY(), layout.contentWidth() * .90f, size * (1.35f + .045f * (1 - english)), tone, english)) {
                    centered(runs, text("brand.group_en"), layout, layout.englishY(), Math.round(size * 1.24f),
                            GenesisTheme.SILVER, english, atlas);
                }
                centered(runs, text(complete ? "brand.protocol" : "brand.era"), layout, layout.eraY(), size,
                        GenesisTheme.GOLD, opacity * BrandMotion.ramp(construction, .85f, .98f), atlas);
                if (ShanhaiUiClientConfig.humanisticPrompts()) {
                    centered(runs, ShanhaiLoadingText.translated("gt_shanhai.humanistic.message.future.short"),
                            layout, layout.creedY(), size,
                            GenesisTheme.MUTED, opacity * BrandMotion.ramp(construction, .91f, 1), atlas);
                }
                int cultureY = layout.creedY() + size + 3;
                if (cultureY + size < layout.stageTop()) {
                    centered(runs, ShanhaiLoadingText.culture("forge"), layout, cultureY, size,
                            GenesisTheme.MUTED, opacity * BrandMotion.ramp(construction, .91f, 1), atlas);
                }
                if (settings.terminalInformation() && !complete && construction > .01f && construction < 1
                        && layout.stageTop() > layout.titleY() + size * 3) {
                    centered(runs, text("brand.phase." + visualStage.getLabel()), layout, layout.titleY() + size * 2,
                            size, GenesisTheme.MUTED, opacity * .88f, atlas);
                }
            }
            String message = text(complete ? "brand.ready" : reloadDone ? "brand.applying"
                    : resourceReload ? "brand.reloading" : "brand.initializing");
            var reading = ShanhaiLoadingRichText.startupReading(reported, complete);
            int left = layout.gaugeLeft(), right = left + layout.gaugeWidth();
            int footer = layout.gaugeY() + Math.max(3, size / 2);
            int readingX = right - width(reading.text(), size, atlas);
            String theme = complete ? message : text(reloadDone ? "brand.theme.finalizing" : "brand.theme.resources");
            add(runs, fit(theme, readingX - left - size, size, atlas), left, layout.gaugeY() - Math.round(size * 1.50f), size,
                    BrandLoading.ink(GenesisTheme.BLUE, opacity));
            if (!reading.text().isEmpty() && readingX > left) {
                add(runs, reading.text(), readingX, layout.gaugeY() - Math.round(size * 1.50f), size,
                        BrandLoading.ink(reading.style().color(), opacity));
            }
            if (footer + size <= height) {
                String mods = modCount >= 0 && !resourceReload ? text("brand.mods", modCount) : "";
                if (settings.detailedLoadingInformation()) {
                    String timing = text("brand.elapsed", elapsed / 1000);
                    mods = mods.isEmpty() ? timing : mods + "  ·  " + timing;
                }
                int modsX = right - width(mods, size, atlas);
                if (!mods.isEmpty() && modsX > left) {
                    add(runs, mods, modsX, footer, size, BrandLoading.ink(GenesisTheme.MUTED, opacity));
                } else {
                    modsX = right;
                }
                if (!complete) {
                    add(runs, fit(message, modsX - left - size, size, atlas), left, footer, size,
                            BrandLoading.ink(GenesisTheme.MUTED, opacity));
                }
                if (settings.detailedLoadingInformation() && !reloadDone && footer + size * 2 + 2 <= height) {
                    for (var task : tasks) {
                        if (task.done()) continue;
                        String label = task.detail().isBlank() ? task.label() : task.detail();
                        String counts = task.total() > 0 ? "  " + task.current() + "/" + task.total() : "";
                        int limit = right - left - width(counts, size, atlas);
                        String clipped = fit(label, limit, size, atlas);
                        if (!clipped.isEmpty()) {
                            add(runs, clipped + counts, left, footer + size + 2, size, BrandLoading.ink(GenesisTheme.MUTED, opacity));
                            break;
                        }
                    }
                }
            }
            graphics.flush();
            if (!runs.isEmpty()) drawText(graphics, runs, atlas, 1);
        } finally {
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(previousProjection, sorting);
            RenderSystem.setShader(() -> previousShader);
            RenderSystem.setShaderTexture(0, previousTexture);
            RenderSystem.setShaderColor(previousColor[0], previousColor[1], previousColor[2], previousColor[3]);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }

    private static String fit(String value, int available, int size, ShanhaiLoadingFont atlas) {
        return RichTextLayout.ellipsize(value, text("brand.ellipsis"), available, s -> width(s, size, atlas));
    }

    private static void centered(List<TextRun> runs, String value, ShanhaiLoadingLayout.Genesis layout, int y, int size,
                                 int color, float opacity, ShanhaiLoadingFont atlas) {
        if (opacity < .025f || y < 0) return;
        while (size > 5 && width(value, size, atlas) > layout.contentWidth() - 12) size--;
        value = fit(value, layout.contentWidth(), size, atlas);
        int left = Math.round(layout.centerX() - width(value, size, atlas) * .5f);
        if (!value.isEmpty()) add(runs, value, left, y, size, BrandLoading.ink(color, opacity));
    }

    public static void render(GuiGraphics graphics, ShanhaiLoadingState.Frame frame, float opacity, boolean reduceMotion) {
        Minecraft mc = Minecraft.getInstance();
        graphics.flush();
        Matrix4f previousProjection = new Matrix4f(RenderSystem.getProjectionMatrix());
        VertexSorting previousSorting = RenderSystem.getVertexSorting();
        var modelView = RenderSystem.getModelViewStack();
        boolean depth = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_DEPTH_TEST);
        boolean depthWrite = GL30.glGetBoolean(GL30.GL_DEPTH_WRITEMASK);
        boolean blend = org.lwjgl.opengl.GL11.glIsEnabled(org.lwjgl.opengl.GL11.GL_BLEND);
        float[] previousColor = RenderSystem.getShaderColor().clone();
        modelView.pushPose();
        modelView.setIdentity();
        modelView.translate(0, 0, -11000);
        RenderSystem.applyModelViewMatrix();
        try {
            int width = mc.getWindow().getGuiScaledWidth(), height = mc.getWindow().getGuiScaledHeight();
            if (width < 1 || height < 1) return;
            RenderSystem.setProjectionMatrix(new Matrix4f().setOrtho(0, width, height, 0, 1000, 21000), VertexSorting.ORTHOGRAPHIC_Z);
            // The wait loop reuses the previous frame's depth. GUI batches re-enable depth testing
            // and the previous glyphs then punch holes through the translucent panel. Never clear the HUD.
            if (frame.active() && opacity >= 1f) {
                RenderSystem.depthMask(true);
                GL30.glClearBufferfv(GL30.GL_DEPTH, 0, FAR_DEPTH);
            }
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            boolean artwork = StarHarvesterBackdrop.drawWorld(frame, reduceMotion, opacity);
            var panel = ShanhaiLoadingLayout.glassPanel(width, height, artwork);
            if (artwork) {
                ShanhaiLoadingBackdrop.release();
                themedPanel(graphics, panel.x(), panel.y(), panel.width(), panel.height(), opacity);
                graphics.flush();
            } else if (!ShanhaiLoadingBackdrop.draw(width, height, StarHarvesterBackdrop.WORLD, opacity)) {
                drawBackground(width, height, 0, opacity, true);
                warmGlass();
                RenderSystem.setShaderColor(1, 1, 1, opacity);
                glassRoot(graphics, panel, opacity);
                graphics.flush();
                // 淡出首幀不快取；只保存無文字的完整底圖，進度與分頁每幀另畫。
                if (opacity >= .999f) ShanhaiLoadingBackdrop.capture(width, height, StarHarvesterBackdrop.WORLD);
            }
            RenderSystem.setShaderColor(1, 1, 1, opacity);
            if (panel.railWidth() > 0) {
                int railX = panel.x() + panel.padding();
                ShopTheme.GLASS.box(graphics, railX, panel.contentTop() - 5, panel.railWidth(), 50,
                        GlassPalette.BUTTON_EDGE, ShopTheme.GLASS.panelInner);
                ShopTheme.GLASS.box(graphics, railX, panel.contentTop() + 53, panel.railWidth(), 50,
                        GlassPalette.ACCENT, ShopTheme.GLASS.selectBg);
            }
            graphics.flush();
            RenderSystem.setShaderColor(1, 1, 1, 1);
            SponsorMeteor.draw(graphics, mc.font, panel, frame, opacity, reduceMotion);
            ShanhaiLoadingFont atlas = null;
            List<TextRun> text = new ArrayList<>();
            add(text, text("title"), panel.x() + panel.padding(), panel.y() + 8, 18, GlassPalette.TEXT);
            add(text, text("world.subtitle"),
                    panel.x() + panel.padding(), panel.y() + 31, 9, GlassPalette.TEXT_MUTED);
            String badge = text("world.badge");
            int badgeX = panel.x() + panel.width() - panel.padding() - width(badge, 9, atlas);
            if (badgeX > panel.x() + panel.padding() + width(text("title"), 18, atlas) + 8) {
                add(text, badge, badgeX, panel.y() + 15, 9, GlassPalette.ACCENT);
            } else if (artwork) {
                add(text, badge, panel.x() + panel.padding(), panel.y() + 43, 8, GlassPalette.ACCENT);
            }
            if (panel.contentTop() > panel.y() + 53 &&
                    (!artwork || badgeX > panel.x() + panel.padding() + width(text("title"), 18, atlas) + 8)) {
                add(text, fit(ShanhaiLoadingText.culture("world"), panel.width() - 2 * panel.padding(), 8, atlas),
                        panel.x() + panel.padding(), panel.y() + 43, 8, GlassPalette.TEXT_MUTED);
            }
            if (panel.railWidth() > 0) {
                int railX = panel.x() + panel.padding() + 10;
                add(text, text("startup.rail"), railX, panel.contentTop() + 5, 9, GlassPalette.TEXT);
                add(text, text("done"), railX, panel.contentTop() + 23, 9, GlassPalette.OK);
                add(text, text("world.rail"), railX, panel.contentTop() + 63, 9, GlassPalette.TEXT);
                add(text, text(frame.phase() == ShanhaiLoadingState.Phase.COMPLETED ? "done" : "working"),
                        railX, panel.contentTop() + 81, 9, GlassPalette.ACCENT);
            }
            boolean technical = ShanhaiLoadingPreferences.worldDetails();
            var details = WORLD_TEXT.prepare(frame.tasks(), mc.font, panel.contentWidth() - 16, frame.elapsedMs(), technical);
            int pages = Math.max(1, (details.size() + panel.rowCapacity() - 1) / panel.rowCapacity());
            if (!manualPage) pageOffset = technical && !reduceMotion ? (int) (frame.elapsedMs() / 6000) : 0;
            int page = Math.floorMod(pageOffset, pages);
            var stage = frame.stageTask();
            String heading = frame.phase() == ShanhaiLoadingState.Phase.COMPLETED ? text("outcome.ready")
                    : stage == null ? text("preparing") : stage.label();
            boolean paged = technical && pages > 1;
            String reading = paged ? (page + 1) + " / " + pages
                    : technical && frame.active() && stage != null ? WORLD_TEXT.stageDuration(frame.stageElapsedMs()) : "";
            int readingWidth = width(reading, 9, atlas);
            int headingWidth = panel.contentWidth() - readingWidth - 12;
            add(text, mc.font.plainSubstrByWidth(heading, Math.max(1, headingWidth)), panel.contentX() + 4,
                    panel.contentTop() + 2, 9, GenesisTheme.ORIGIN | 0xff000000);
            if (!reading.isEmpty()) {
                add(text, reading, panel.contentX() + panel.contentWidth() - readingWidth - 4,
                        panel.contentTop() + 2, 9, GlassPalette.TEXT_MUTED);
            }
            int barLeft = panel.x() + panel.padding(), barRight = panel.x() + panel.width() - panel.padding();
            int barY = panel.footerY() - 7;
            float fraction = frame.stageFraction();
            BrandLoading.bar(graphics, BrandLoading.Theme.ENGINEERING, barLeft, barY, barRight - barLeft,
                    2, fraction, opacity, reduceMotion, frame.elapsedMs());
            add(text, WORLD_TEXT.duration(frame.elapsedMs()), barLeft, panel.footerY(), 9, GlassPalette.TEXT_HEAD);
            String footer = text(paged ? "pages.hint" : "footer");
            add(text, footer, barRight - width(footer, 9, atlas), panel.footerY(), 9, GlassPalette.TEXT_MUTED);
            graphics.flush();
            drawText(graphics, text, atlas, opacity);
            int clipLeft = panel.contentX() + 4, clipTop = panel.contentTop() + 20;
            int clipRight = panel.contentX() + panel.contentWidth() - 4;
            if (clipRight > clipLeft && panel.contentBottom() > clipTop) {
                graphics.enableScissor(clipLeft, clipTop, clipRight, panel.contentBottom());
                try {
                    int first = page * panel.rowCapacity();
                    for (int i = first; i < Math.min(details.size(), first + panel.rowCapacity()); i++) {
                        details.get(i).draw(graphics, clipLeft, clipTop + (i - first) * panel.lineHeight(),
                                frame.elapsedMs(), opacity, reduceMotion);
                    }
                } finally {
                    graphics.disableScissor();
                }
            }
        } finally {
            RenderSystem.depthMask(depthWrite);
            modelView.popPose();
            RenderSystem.applyModelViewMatrix();
            RenderSystem.setProjectionMatrix(previousProjection, previousSorting);
            RenderSystem.setShaderColor(previousColor[0], previousColor[1], previousColor[2], previousColor[3]);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
        }
    }

    private static void glassRoot(GuiGraphics graphics, ShanhaiLoadingLayout.GlassPanel panel, float opacity) {
        int ix = panel.contentX() - 6, iy = panel.contentTop() - 5;
        int iw = panel.contentWidth() + 12, ih = panel.contentBottom() - panel.contentTop() + 8;
        if (opacity >= .999f) {
            ShopTheme.GLASS.rootPanel(graphics, panel.x(), panel.y(), panel.width(), panel.height(), ix, iy, iw, ih);
            return;
        }
        // 後處理不吃 shaderColor，模糊強度也須同步淡出，避免結尾突然清晰。
        ShopTheme.GLASS.rootShadow(graphics, panel.x(), panel.y(), panel.width(), panel.height());
        GlassBlur.backdrop(graphics, new GuiRect(panel.x(), panel.y(), panel.width(), panel.height()), opacity);
        ShopTheme.GLASS.box(graphics, panel.x(), panel.y(), panel.width(), panel.height(), GlassPalette.ROOT_EDGE, ShopTheme.GLASS.panelBg);
        ShopTheme.GLASS.box(graphics, ix, iy, iw, ih, GlassPalette.DISPLAY_EDGE, ShopTheme.GLASS.panelInner);
    }

    static void themedPanel(GuiGraphics graphics, int x, int y, int width, int height, float opacity) {
        RenderSystem.setShaderColor(1, 1, 1, opacity);
        ShopTheme.GLASS.rootShadow(graphics, x, y, width, height);
        graphics.flush();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        ShopTheme.GLASS.box(graphics, x, y, width, height,
                alpha(GlassPalette.ROOT_EDGE, opacity), alpha(0xb5071421, opacity));
    }

    /** 報告畫面亦使用同一正式背景。 */
    static void drawBackground(int width, int height, long elapsed, float opacity, boolean reduceMotion) {
        RenderSystem.disableDepthTest();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1, 1, 1, 1);
        BufferBuilder buffer = Tesselator.getInstance().getBuilder();
        buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        for (var quad : ShanhaiLoadingScene.frame(width, height, elapsed, opacity, reduceMotion)) {
            buffer.vertex(quad.x1(), quad.y1(), 0).color(quad.bottomColor()).endVertex();
            buffer.vertex(quad.x2(), quad.y2(), 0).color(quad.bottomColor()).endVertex();
            buffer.vertex(quad.x3(), quad.y3(), 0).color(quad.topColor()).endVertex();
            buffer.vertex(quad.x4(), quad.y4(), 0).color(quad.topColor()).endVertex();
        }
        BufferUploader.drawWithShader(buffer.end());
    }

    static void warmGlass() {
        if (GaussBlur.isReady()) return;
        if (blurAttempted) return;
        blurAttempted = true;
        GaussBlur.warmUp();
    }

    private static void drawText(GuiGraphics graphics, List<TextRun> text, ShanhaiLoadingFont atlas, float opacity) {
        if (atlas != null) {
            RenderSystem.disableDepthTest();
            RenderSystem.enableBlend();
            RenderSystem.defaultBlendFunc();
            RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
            RenderSystem.setShaderTexture(0, atlas.texture);
            BufferBuilder buffer = Tesselator.getInstance().getBuilder();
            buffer.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
            var window = Minecraft.getInstance().getWindow();
            float scaleX = (float) Math.max(1, window.getWidth()) / window.getGuiScaledWidth();
            float scaleY = (float) Math.max(1, window.getHeight()) / window.getGuiScaledHeight();
            for (var run : text) atlas.append(buffer, run.text(), run.x(), run.y(), run.size(), alpha(run.color(), opacity), scaleX, scaleY);
            BufferUploader.drawWithShader(buffer.end());
            return;
        }
        for (var run : text) {
            graphics.pose().pushPose();
            graphics.pose().translate(run.x(), run.y(), 0);
            int scale = run.size() >= 18 ? 2 : 1;
            graphics.pose().scale(scale, scale, 1);
            graphics.drawString(Minecraft.getInstance().font, run.text(), 0, 0, alpha(run.color(), opacity), false);
            graphics.pose().popPose();
        }
        graphics.flush();
    }

    private static int width(String value, int size, ShanhaiLoadingFont atlas) {
        return atlas == null ? Minecraft.getInstance().font.width(value) * (size >= 18 ? 2 : 1) : (int) Math.ceil(atlas.width(value, size));
    }
    private static void add(List<TextRun> text, String value, int x, int y, int size, int color) { text.add(new TextRun(value, x, y, size, color)); }
    private static int alpha(int color, float opacity) { return ((int) ((color >>> 24) * Math.max(0, Math.min(1, opacity))) << 24) | (color & 0xffffff); }
    private record TextRun(String text, int x, int y, int size, int color) {}
}
