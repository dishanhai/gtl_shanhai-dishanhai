package com.dishanhai.gt_shanhai.client.loading;

import net.minecraft.Util;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.GenericDirtMessageScreen;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.ReceivingLevelScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.commands.Commands;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ReloadInstance;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.ScreenEvent;
import net.minecraftforge.client.event.RegisterClientCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.GameShuttingDownEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.progress.StartupNotificationManager;
import org.apache.logging.log4j.LogManager;
import org.joml.Matrix4f;
import static org.lwjgl.opengl.GL11.*;
import static org.lwjgl.opengl.GL30.*;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Function;
import com.google.gson.JsonElement;
import net.minecraft.world.item.crafting.Recipe;
import static com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingText.text;
import static com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingState.Phase;
import static org.lwjgl.glfw.GLFW.*;

/** 山海：資料適配與客戶端生命週期。所有 GL 工作限定在渲染執行緒。 */
@Mod.EventBusSubscriber(modid = "gt_shanhai", value = Dist.CLIENT)
public final class ShanhaiLoadingClient {
    private static final ShanhaiLoadingState WORLD = new ShanhaiLoadingState(Util::getMillis);
    private static final ShanhaiLoadingJournal STARTUP_JOURNAL = new ShanhaiLoadingJournal();
    private static final ThreadLocal<RecipeWork> RECIPE_WORK = new ThreadLocal<>();
    private static long startupStarted = -1;
    private static Object startupOwner;
    private static final BrandMotion STARTUP_MOTION = new BrandMotion();
    private static boolean paused, pauseKey;
    private static boolean startupTransition;
    private static boolean startupReload, startupMinimal;
    private static int startupModCount;
    private static Phase startupResult = Phase.LOADING;
    private static boolean startupRenderFailed;
    private static long nextStartupSample;
    private static List<ShanhaiLoadingState.Task> startupTasks = List.of();
    private static long lastWaitingFrame;
    private static boolean rendering;
    private static boolean pumping;
    private static boolean renderFailed;
    private static boolean sawTerrain;
    private static boolean playerJoined;
    private static boolean worldBackdropPending;

    private ShanhaiLoadingClient() {}

    @SubscribeEvent
    public static void onTitleInit(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof TitleScreen title) {
            event.addListener(Button.builder(Component.translatable("gui.gt_shanhai.loading.report.open"), button ->
                    Minecraft.getInstance().setScreen(new ShanhaiLoadingReportScreen(title, true)))
                    .bounds(title.width - 100, 6, 94, 20).build());
        }
    }

    @SubscribeEvent
    public static void onCommands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("shloading").executes(context -> {
            Minecraft mc = Minecraft.getInstance();
            mc.tell(() -> mc.setScreen(new ShanhaiLoadingReportScreen(null, false)));
            return 1;
        }));
    }

    public static void renderReloadOverlay(Object overlay, GuiGraphics graphics, ReloadInstance reload,
                                           Phase phase, long fadeOutStart, boolean resourceReload) {
        if (Minecraft.getInstance().getOverlay() != overlay) {
            if (startupOwner == overlay) endStartup(phase);
            return;
        }
        if (startupOwner != overlay) {
            if (startupOwner != null) endStartup(startupResult.waiting() ? Phase.CANCELLED : startupResult);
            startupOwner = overlay;
        }
        float fadeTime = fadeOutStart < 0 ? -1 : (Util.getMillis() - fadeOutStart) / 1000f;
        float opacity = 1 - Math.clamp(fadeTime - 1, 0, 1);
        if (!phase.waiting()) startupResult = phase;
        if (phase == Phase.FAILED || phase == Phase.CANCELLED) {
            endStartup(phase);
            return;
        }
        renderStartup(graphics, reload.getActualProgress(), phase, reload.isDone(), opacity, fadeTime, resourceReload);
    }

    private static void renderStartup(GuiGraphics graphics, float progress, Phase phase, boolean reloadDone, float opacity, float fadeTime,
                                      boolean resourceReload) {
        if (!ShanhaiLoadingPreferences.startup() || startupRenderFailed || opacity <= 0) return;
        long now = Util.getMillis();
        var settings = ShanhaiLoadingPreferences.genesis();
        boolean reduced = ShanhaiLoadingPreferences.reduceMotion() || settings.reducedMotion()
                || ShanhaiLoadingPreferences.brandQuality() == BrandMotion.Quality.REDUCED;
        if (startupStarted < 0) {
            startupStarted = now;
            STARTUP_JOURNAL.clear();
            STARTUP_JOURNAL.record(0, ShanhaiLoadingJournal.Kind.INIT, text("brand.genesis"), "");
            paused = pauseKey = false;
            startupReload = resourceReload;
            var intro = ShanhaiLoadingPreferences.takeBrandIntro();
            startupMinimal = intro == BrandMotion.Intro.MINIMAL;
            if (!settings.startupAnimation() && !startupMinimal) intro = BrandMotion.Intro.SKIP;
            if (resourceReload && intro != BrandMotion.Intro.SKIP && !startupMinimal) intro = BrandMotion.Intro.QUICK;
            STARTUP_MOTION.begin(now, intro);
            GenesisPass.prepare(Util.backgroundExecutor());
            var mods = ModList.get();
            startupModCount = mods == null ? -1 : mods.size();
            ShanhaiLoadingProfiler.brandMilestone("brand.loading.start", System.nanoTime(), false);
        }
        if (now >= nextStartupSample && phase.waiting()) {
            nextStartupSample = now + 180;
            ShanhaiLoadingProfiler.observeStartup();
            var tasks = new ArrayList<ShanhaiLoadingState.Task>();
            var previous = new java.util.HashMap<String, ShanhaiLoadingState.Task>();
            for (var task : startupTasks) previous.put(task.label(), task);
            for (var meter : StartupNotificationManager.getCurrentProgress()) {
                if (meter.name().equals("Minecraft Progress")) continue;
                var task = new ShanhaiLoadingState.Task(meter.name(), meter.label() == null ? "" : meter.label().getText(),
                        Math.max(0, meter.current()), meter.steps(), meter.steps() > 0 && meter.current() >= meter.steps());
                tasks.add(task);
                STARTUP_JOURNAL.task(now - startupStarted, previous.get(task.label()), task);
            }
            startupTasks = List.copyOf(tasks);
        }
        if (!phase.waiting() && !startupTransition) {
            startupTransition = true;
            ShanhaiLoadingProfiler.brandMilestone("brand.loading.task.complete", System.nanoTime(), phase == Phase.FAILED);
        }
        var client = Minecraft.getInstance();
        var surface = client.getWindow();
        long window = surface.getWindow();
        if (!startupMinimal && glfwGetKey(window, GLFW_KEY_F8) == GLFW_PRESS) STARTUP_MOTION.skip();
        boolean complete = phase == Phase.COMPLETED;
        boolean animateCompletion = complete && settings.completionAnimation() && !reduced && !startupMinimal;
        float construction = STARTUP_MOTION.construction(now, animateCompletion, reduced || startupMinimal
                || (complete && !animateCompletion));
        boolean pause = !startupMinimal && glfwGetKey(window, GLFW_KEY_F9) == GLFW_PRESS;
        if (pause && !pauseKey) {
            paused = !paused;
            STARTUP_MOTION.pause(paused);
        }
        pauseKey = pause;
        float exit = animateCompletion ? STARTUP_MOTION.contraction(now) : 0;
        float visual = STARTUP_MOTION.progress(now, progress, complete, reduced || (complete && !animateCompletion));
        if (settings.mouseInteraction() && !reduced && !paused && !startupMinimal) {
            float x = (float) (client.mouseHandler.xpos() / Math.max(1, surface.getScreenWidth()));
            float y = (float) (1 - client.mouseHandler.ypos() / Math.max(1, surface.getScreenHeight()));
            boolean active = glfwGetWindowAttrib(window, GLFW_FOCUSED) == GLFW_TRUE && x >= 0 && x <= 1 && y >= 0 && y <= 1;
            STARTUP_MOTION.pointer(now, x, y, active && fadeTime < 1);
        } else {
            STARTUP_MOTION.pointer(now, .5f, .5f, false);
        }
        try {
            ShanhaiLoadingRenderer.renderStartup(graphics, phase, progress, visual, startupTasks, startupModCount,
                    resourceReload, reloadDone, construction, exit, opacity, fadeTime, reduced || paused,
                    startupMinimal, reduced, settings, STARTUP_MOTION, now - startupStarted);
        } catch (RuntimeException | LinkageError failure) {
            startupRenderFailed = true;
            STARTUP_JOURNAL.failure(now - startupStarted, text("brand.genesis"), failure);
            LogManager.getLogger("gt_shanhai:loading").error("Unable to render Universal Genesis", failure);
        }
    }

    private static void endStartup(Phase result) {
        if (startupStarted >= 0) {
            STARTUP_JOURNAL.record(Util.getMillis() - startupStarted, ShanhaiLoadingJournal.kind(result),
                    text("brand.genesis"), text("outcome." + (result == Phase.COMPLETED ? "ready"
                            : result == Phase.FAILED ? "failed" : "cancelled")));
            ShanhaiLoadingProfiler.brandMilestone("brand.loading.handoff", System.nanoTime(), result == Phase.FAILED);
            if (result == Phase.COMPLETED && !startupReload && !startupRenderFailed) ShanhaiLoadingPreferences.rememberBrandIntro();
            ShanhaiLoadingFont.release();
            GenesisPass.release();
            ShanhaiLoadingRenderer.endStartup();
            startupStarted = -1;
            startupTransition = false;
            nextStartupSample = 0;
            startupTasks = List.of();
        }
        startupOwner = null;
        startupResult = Phase.LOADING;
        startupRenderFailed = false;
        ShanhaiLoadingProfiler.finishStartup(result == Phase.COMPLETED ? "ready"
                : result == Phase.FAILED ? "failed" : "cancelled");
    }

    public static void beginWorld() {
        beginWorld(false);
    }

    public static void beginWorld(boolean continuation) {
        ShanhaiLoadingProfiler.beginWorld();
        startSession(continuation);
        WORLD.update("data", text("data"), text("data.preparing"), 0, -1);
    }

    public static void loadingWorldData() {
        // 僅接續已由玩家選擇的世界；建立世界設定頁的預讀不啟動第二段動畫。
        if (WORLD.active()) {
            WORLD.phase(Phase.LOADING);
            WORLD.update("data", text("data"), text("data.preparing"), 0, -1);
        }
    }

    public static boolean asyncWorldData() { return WORLD.active() && ShanhaiLoadingPreferences.asyncWorldData(); }

    /** JEI Optimizer 保留 PARALLEL_FULL；等待背景索引時持續服務視窗與主執行緒回呼。 */
    public static Object awaitJei(java.util.concurrent.ForkJoinTask<?> task)
            throws java.util.concurrent.ExecutionException, InterruptedException {
        Minecraft mc = Minecraft.getInstance();
        if (!mc.isSameThread() || !WORLD.active() || mc.screen == null || !isLoadingScreen(mc.screen)) return task.get();
        return ShanhaiLoadingAsync.await(task, () -> {
            checkpoint(text("jei.background"));
            mc.pollTask();
        });
    }

    /** JEI 等必須留在主執行緒的工作，在可中斷邊界限速補幀，不執行遊戲 tick。 */
    public static void checkpoint(String detail) {
        Minecraft mc = Minecraft.getInstance();
        if (!WORLD.active() || !mc.isSameThread() || mc.screen == null || !isLoadingScreen(mc.screen)) return;
        long now = Util.getMillis();
        if (now - lastWaitingFrame < 50) return;
        WORLD.update("client", text("client"), detail, 0, -1);
        renderWhileWaiting(mc);
    }

    private static void startSession(boolean continuation) {
        WORLD.begin(Util.getMillis());
        sawTerrain = false;
        playerJoined = false;
        renderFailed = false;
        lastWaitingFrame = 0;
        ShanhaiLoadingRenderer.resetPage();
        worldBackdropPending = false;
        if (!continuation) StarHarvesterBackdrop.beginWorld();
    }

    static ShanhaiLoadingJournal journal(boolean startup) {
        return startup ? STARTUP_JOURNAL : WORLD.journal();
    }

    public static void beginPreparedWorld(int recipes) {
        ShanhaiLoadingProfiler.beginWorld();
        startSession(false);
        WORLD.complete(WORLD.session(), "data", text("data"), text("data.reused"), -1);
        WORLD.complete(WORLD.session(), "recipes", text("recipes.world"), text("recipes.prepared"), recipes);
    }

    public static void dataReady() {
        WORLD.complete(WORLD.session(), "data", text("data"), text("data.ready"), -1);
    }

    public static void connectionStatus(ConnectScreen owner, Component status) {
        if (WORLD.active() && Minecraft.getInstance().screen == owner) {
            WORLD.update("connect", text("connect"), status.getString(), 0, -1);
        }
    }

    public static Map<ResourceLocation, JsonElement> trackRecipes(Map<ResourceLocation, JsonElement> recipes) {
        if (!WORLD.active()) return recipes;
        RecipeWork work = new RecipeWork(WORLD.session(), recipes.size(), "recipes",
                "gui.gt_shanhai.loading.recipes", "gui.gt_shanhai.loading.recipes.reading");
        RECIPE_WORK.set(work);
        work.begin();
        return ShanhaiLoadingProgress.trackMap(recipes, entry -> work.processed(entry.getKey()));
    }

    public static void recipesReady() {
        RecipeWork work = RECIPE_WORK.get();
        if (work != null) WORLD.complete(work.session, "recipes", work.label,
                Component.translatable("gui.gt_shanhai.loading.recipes.ready", work.total).getString(), work.total);
    }

    public static void endRecipes() {
        RECIPE_WORK.remove();
    }

    public static <T> void registerStructurePreviews(Collection<T> definitions, Function<T, ResourceLocation> id,
                                                      Consumer<Iterable<T>> register) {
        if (!WORLD.active()) {
            register.accept(definitions);
            return;
        }
        var work = new RecipeWork(WORLD.session(), definitions.size(), "structures",
                "gui.gt_shanhai.loading.brand.structure_previews", "gui.gt_shanhai.loading.brand.structure_previews.detail");
        work.begin();
        register.accept(ShanhaiLoadingProgress.track(definitions, definition -> work.processed(id.apply(definition))));
        WORLD.completeExisting(work.session, work.key);
    }

    public static Iterable<Recipe<?>> trackSyncedRecipes(ClientPacketListener listener, Iterable<Recipe<?>> recipes, int count) {
        Minecraft mc = Minecraft.getInstance();
        if (!WORLD.active() || !mc.isSameThread() || listener != mc.getConnection()) return recipes;
        WORLD.phase(Phase.SYNCHRONIZING);
        RecipeWork work = new RecipeWork(WORLD.session(), count, "sync",
                "gui.gt_shanhai.loading.sync", "gui.gt_shanhai.loading.sync.applying");
        work.begin();
        return ShanhaiLoadingProgress.track(recipes, recipe -> work.processed(recipe.getId()));
    }

    public static void syncRecipes(ClientPacketListener listener, int count, boolean done) {
        Minecraft mc = Minecraft.getInstance();
        if (!WORLD.active() || !mc.isSameThread() || listener != mc.getConnection()) return;
        if (done) WORLD.complete(WORLD.session(), "sync", Component.translatable("gui.gt_shanhai.loading.sync").getString(),
                Component.translatable("gui.gt_shanhai.loading.sync.ready").getString(), count);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onOpening(ScreenEvent.Opening event) {
        if (event.isCanceled()) return;
        Screen next = event.getNewScreen();
        if (next instanceof ConnectScreen) {
            if (!WORLD.active()) { ShanhaiLoadingProfiler.beginWorld(); startSession(false); }
            WORLD.phase(Phase.SYNCHRONIZING);
            WORLD.update("connect", text("connect"), text("connect.waiting"), 0, -1);
        } else if (next instanceof LevelLoadingScreen || next instanceof ReceivingLevelScreen) {
            if (WORLD.active()) sawTerrain = true;
            if (WORLD.active() && next instanceof ReceivingLevelScreen) {
                WORLD.phase(Phase.FINALIZING);
                WORLD.completeExisting(WORLD.session(), "terrain");
                WORLD.complete(WORLD.session(), "connect", text("connect"), text("connect.ready"), -1);
            }
        } else if (WORLD.active() && next != null && !isLoadingScreen(next)) {
            if (ShanhaiLoadingScreens.awaitsPackChoice(next.getClass(), next.getTitle())) return;
            Minecraft client = Minecraft.getInstance();
            Phase result = next instanceof DisconnectedScreen ? Phase.FAILED
                    : worldArrived(client) ? Phase.COMPLETED : Phase.CANCELLED;
            WORLD.end(Util.getMillis(), result);
            releaseWorldBackdrop();
            ShanhaiLoadingProfiler.finishWorld(result == Phase.FAILED ? "failed" : result == Phase.COMPLETED ? "ready" : "cancelled");
        }
    }

    @SubscribeEvent
    public static void onPlayerJoin(ClientPlayerNetworkEvent.LoggingIn event) {
        if (WORLD.active()) playerJoined = true;
    }

    private static boolean worldArrived(Minecraft client) {
        return playerJoined && client.level != null && client.player != null;
    }

    public static boolean entryPresentationReady() {
        if (WORLD.active() || startupOwner != null) return false;
        return !ShanhaiLoadingPreferences.world()
                || WORLD.snapshot(Util.getMillis(), BrandLoading.reducedMotion()).opacity() <= .02f;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onScreenRender(ScreenEvent.Render.Post event) {
        Minecraft mc = Minecraft.getInstance();
        StarHarvesterBackdrop.releaseIfStartupEnded();
        Screen screen = event.getScreen();
        if (mc.screen != screen || !WORLD.active() || !isLoadingScreen(screen)
                || !ShanhaiLoadingPreferences.world()) return;
        updateTerrain(screen);
        render(event.getGuiGraphics(), WORLD.snapshot(Util.getMillis(), BrandLoading.reducedMotion()), 1);
        // 原畫面仍執行 render（包括結束／錯誤處理）；將取消等原生控制項畫回最上層。
        if (!renderFailed) {
            for (var child : screen.renderables) child.render(event.getGuiGraphics(), event.getMouseX(), event.getMouseY(), event.getPartialTick());
        }
    }

    @SubscribeEvent
    public static void onShutdown(GameShuttingDownEvent event) {
        endStartup(Phase.CANCELLED);
        GenesisPass.release();
        ShanhaiLoadingRenderer.releaseBackdrop();
    }

    @SubscribeEvent
    public static void onScroll(ScreenEvent.MouseScrolled.Pre event) {
        if (!WORLD.active() || !isLoadingScreen(event.getScreen()) || !ShanhaiLoadingPreferences.world()
                || !ShanhaiLoadingPreferences.worldDetails()) return;
        ShanhaiLoadingRenderer.scroll(event.getScrollDelta() < 0 ? 1 : -1);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        SponsorRoster.INSTANCE.tick(Util.getMillis());
        Minecraft mc = Minecraft.getInstance();
        if (startupOwner != null && startupOwner != mc.getOverlay()) {
            endStartup(startupResult.waiting() ? Phase.CANCELLED : startupResult);
        }
        if (!WORLD.active()) {
            // F1 and cancelled HUD events can suppress every post-render callback after joining.
            if (worldBackdropPending && WORLD.snapshot(Util.getMillis(), BrandLoading.reducedMotion()).opacity() <= .02f)
                releaseWorldBackdrop();
            return;
        }
        if ((sawTerrain || playerJoined) && mc.level != null && mc.player != null && mc.screen == null && mc.getOverlay() == null) {
            WORLD.finish(Util.getMillis());
            ShanhaiLoadingProfiler.finishWorld("ready");
        }
    }

    @SubscribeEvent
    public static void onHud(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.screen != null || mc.getOverlay() != null || !ShanhaiLoadingPreferences.world()) return;
        var frame = WORLD.snapshot(Util.getMillis(), BrandLoading.reducedMotion());
        if (!frame.active() && frame.opacity() > .02f) render(event.getGuiGraphics(), frame, frame.opacity());
        else if (!frame.active() && worldBackdropPending) releaseWorldBackdrop();
    }

    private static void releaseWorldBackdrop() {
        worldBackdropPending = false;
        ShanhaiLoadingRenderer.releaseWorldBackdrop();
    }

    /** Vanilla managedBlock 不播放 UI；僅在讀取單人資料包時限速更新畫面，不 tick 遊戲。 */
    public static void renderWhileWaiting(Object eventLoop) {
        Minecraft mc = Minecraft.getInstance();
        if (eventLoop != mc || !mc.isSameThread() || !WORLD.active() || rendering || pumping || renderFailed
                || mc.screen == null || !isLoadingScreen(mc.screen) || mc.getOverlay() != null
                || !ShanhaiLoadingPreferences.world()) return;
        long now = Util.getMillis();
        if (now - lastWaitingFrame < 50) return;
        lastWaitingFrame = now;
        pumping = true;
        int drawFramebuffer = glGetInteger(GL_DRAW_FRAMEBUFFER_BINDING);
        int readFramebuffer = glGetInteger(GL_READ_FRAMEBUFFER_BINDING);
        int[] viewport = new int[4];
        glGetIntegerv(GL_VIEWPORT, viewport);
        boolean depth = glIsEnabled(GL_DEPTH_TEST), blend = glIsEnabled(GL_BLEND), depthMask = glGetBoolean(GL_DEPTH_WRITEMASK);
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        var sorting = RenderSystem.getVertexSorting();
        var shader = RenderSystem.getShader();
        int texture = RenderSystem.getShaderTexture(0);
        try {
            mc.getMainRenderTarget().bindWrite(true);
            GuiGraphics graphics = new GuiGraphics(mc, mc.renderBuffers().bufferSource());
            updateTerrain(mc.screen);
            render(graphics, WORLD.snapshot(now, BrandLoading.reducedMotion()), 1);
            mc.getMainRenderTarget().unbindWrite();
            mc.getMainRenderTarget().blitToScreen(mc.getWindow().getWidth(), mc.getWindow().getHeight());
            mc.getWindow().updateDisplay();
        } finally {
            glBindFramebuffer(GL_DRAW_FRAMEBUFFER, drawFramebuffer);
            glBindFramebuffer(GL_READ_FRAMEBUFFER, readFramebuffer);
            RenderSystem.viewport(viewport[0], viewport[1], viewport[2], viewport[3]);
            RenderSystem.setProjectionMatrix(projection, sorting);
            RenderSystem.setShader(() -> shader);
            RenderSystem.setShaderTexture(0, texture);
            RenderSystem.depthMask(depthMask);
            if (depth) RenderSystem.enableDepthTest(); else RenderSystem.disableDepthTest();
            if (blend) RenderSystem.enableBlend(); else RenderSystem.disableBlend();
            pumping = false;
        }
    }

    private static boolean isLoadingScreen(Screen screen) {
        return ShanhaiLoadingScreens.contains(screen.getClass());
    }

    private static void updateTerrain(Screen screen) {
        Minecraft mc = Minecraft.getInstance();
        if (screen instanceof LevelLoadingScreen && mc.getProgressListener() != null) {
            int progress = Math.max(0, Math.min(100, mc.getProgressListener().getProgress()));
            WORLD.update("terrain", Component.translatable("gui.gt_shanhai.loading.terrain").getString(),
                    Component.translatable("gui.gt_shanhai.loading.terrain.preparing").getString(), progress, 100);
        } else if (screen instanceof ReceivingLevelScreen) {
            WORLD.update("chunks", Component.translatable("gui.gt_shanhai.loading.chunks").getString(),
                    Component.translatable("gui.gt_shanhai.loading.chunks.waiting").getString(), 0, -1);
        }
    }

    private static void render(GuiGraphics graphics, ShanhaiLoadingState.Frame frame, float opacity) {
        if (rendering || renderFailed) return;
        rendering = true;
        try {
            worldBackdropPending = true;
            ShanhaiLoadingRenderer.render(graphics, frame, opacity, BrandLoading.reducedMotion());
        } catch (RuntimeException error) {
            renderFailed = true;
            WORLD.journal().failure(frame.elapsedMs(), text("world.rail"), error);
            LogManager.getLogger("gt_shanhai:loading").error("山海載入動畫繪製失敗，本次啟動回退原生載入畫面", error);
        } finally { rendering = false; }
    }

    private static final class RecipeWork {
        private final long session;
        private final int total;
        private final String key, label, initialDetail;
        private int current;
        private long lastPublished;
        private RecipeWork(long session, int total, String key, String labelKey, String detailKey) {
            this.session = session; this.total = total; this.key = key;
            this.label = Component.translatable(labelKey).getString();
            this.initialDetail = Component.translatable(detailKey).getString();
        }
        private void begin() { WORLD.update(session, key, label, initialDetail, 0, total); }
        private synchronized void processed(ResourceLocation id) {
            current++;
            if (current != 1 && current % 128 != 0 && current != total) return;
            long now = Util.getMillis();
            if (current != total && now - lastPublished < 50) return;
            lastPublished = now;
            WORLD.update(session, key, label, id == null ? initialDetail : id.toString(), current, total);
            renderWhileWaiting(Minecraft.getInstance());
        }
    }
}
