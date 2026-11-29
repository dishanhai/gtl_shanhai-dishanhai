package com.shanhai.client.render.blackhole.kerr;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;


import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;

import com.shanhai.ShanhaiMod;
import com.shanhai.client.render.blackhole.BlackHoleFallbackQuad;
import com.shanhai.client.render.blackhole.BlackHoleIris;
import com.shanhai.client.render.blackhole.BlackHoleLensMath;
import com.shanhai.client.render.blackhole.BlackHoleLensRenderer;
import com.shanhai.client.render.blackhole.BlackHoleLensSpec;
import com.shanhai.client.render.blackhole.BlackHoleTuning;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.lwjgl.opengl.GL11;


import java.nio.IntBuffer;
import java.util.Locale;

/**
 * 山海重构 · <b>克尔渲染的宿主（他那边没有这一层，这是本次移植唯一"新写"的大件）</b>。
 *
 * <h2>0. 为什么必须有它（问题的形状）</h2>
 * 上游的克尔渲染<b>没有独立入口</b>：它整个织在 {@code BlackHoleLensRenderer}（3630 行）里。
 * 一帧的克尔数据流是<B>三段分散的代码</B>：
 * <pre>
 *   {@code capture()}            他 844-1142   → 建 {@code Frame}，判闸门、算屏幕矩形（KERR 走 1010 行分叉）
 *   {@code captureKerrGeometry()} 他 1187-1236  → 16 参数平滑、自旋轴/赤道方向、rsBlocks、洞内判据
 *   {@code captureKerrVolume()}   他 1144-1185  → 把球的屏幕包围盒算出来（含"洞心投影不出"的近场情形）
 *   {@code drawExterior()}       他 2036-2164   → 非 legacy 那一支：beginFrame → 拷背景/深度 → KERR_PASS.draw
 *                                                → resolveFootprints → 画合成 quad → finishTiming
 * </pre>
 * 我们的 {@code BlackHoleLensRenderer}（3359 行）是它的 fork，那三段<b>全是 private</b>，
 * 而本次写入范围<b>不允许改我们的渲染器</b>（只允许把 mixin 那一行改到分派器上）。
 * ⇒ 只能新写一个等价宿主：<b>把"这一段要的 Frame 状态"自己采一遍，再按同样的顺序调 KerrRenderPass</b>。
 *
 * <h2>1. 逐方法对照表（审这段代码时按这张表跳）</h2>
 * <table border="1">
 *   <tr><th>本类方法</th><th>对应的上游代码</th><th>保真度</th></tr>
 *   <tr><td>{@link #drawAfterComposite(String, boolean)}</td>
 *       <td>{@code drawAfterComposite} 他 772-805 + {@code renderFrame} 他 1245-1355 的非 inside 部分</td>
 *       <td>闸门顺序一致；去掉了"legacy / inside / 白洞 demo"三条与本模式无关的分支</td></tr>
 *   <tr><td>{@link #capture(String, boolean)}</td><td>他 844-1142 的 <b>KERR 一支</b></td>
 *       <td>G1~G6 闸门逐条对应；G7~G11 是 LEGACY 专用，KERR 走 {@code captureKerrVolume}</td></tr>
 *   <tr><td>{@link #captureKerrGeometry(HttpCall)}</td><td>他 1187-1236</td>
 *       <td><b>逐行</b>；只把 {@code f.mode == WHITE_HOLE ? WHITE : KERR} 固定成 KERR</td></tr>
 *   <tr><td>{@link #captureKerrVolume}</td><td>他 1144-1185</td><td><b>逐行</b></td></tr>
 *   <tr><td>{@link #renderFrame}</td><td>他 2036-2164 的非 legacy 一支</td>
 *       <td>uniform 顺序与 KERR_PASS 调用序列一致；去掉了白洞/主机接管相关三行</td></tr>
 *   <tr><td>{@link #projectVolume} + {@link #ClippedSphere}</td><td>他 {@code BlackHoleLensMath} 152-212</td>
 *       <td>逐行搬（我们的 {@code BlackHoleLensMath} 是 232 行的精简版，没有这两个）</td></tr>
 *   <tr><td>{@link #copyBackground} / {@link #ensureBgTexture} /
 *           {@link #ensureDepthTexture} / {@link #copyDepthRect}</td>
 *       <td>他 2618-2769</td><td>逐行搬，去掉了"洞内探针"与"深度回读探针"两段诊断</td></tr>
 *   <tr><td>{@link #drawCompositeQuad}</td><td>他 2243-2321 + {@code lensType} 他 3097-3124</td>
 *       <td>同样的 RenderType 三件套；只保留 lequal/always 两档</td></tr>
 *   <tr><td>{@link #releaseTargets()} / {@link #closeAll()}</td><td><b>上游没有（本移植新增）</b></td>
 *       <td>两级显存释放，见方法注释</td></tr>
 * </table>
 *
 * <h2>2. 🔴 失败语义（任务书硬要求）</h2>
 * <ul>
 *   <li><b>装载失败 ⇒ 那一帧不画</b>：所有会失败的动作（建合成器、{@code beginFrame} 里编译
 *       trace 程序、FBO 建不出来）都在<b>往主目标写第一个像素之前</b>做完；
 *       任何 {@code Throwable} 都被 {@link #drawAfterComposite} 吞掉并记 {@link #lastFailure()}。</li>
 *   <li><b>下一帧回落我们这套</b>：失败会置 {@link #fallbackLatched()}，
 *       分派器（{@code BlackHoleModeRouter}）看到它就直接走我们原来的渲染器
 *       —— <b>不重试、不抖</b>。面板上切回"我们的"会清掉这个闩（{@link #reset()}）。</li>
 *   <li><b>不黑屏、不出紫黑方块</b>：本方法不绑定任何缺像素的纹理到 SceneColor；
 *       {@code copyScene=false} 时按上游语义把 {@code uSampleBackground=0}（只出黑洞本体，
 *       世界原样留在主目标里）。</li>
 * </ul>
 *
 * <h2>3. 洞内视角怎么办（诚实说明）</h2>
 * 克尔这一路<b>不接管洞内视角</b>（上游洞内走的是另一套 {@code drawInside} + {@code blackhole_inside.*}，
 * 而那份着色器我们本来就有、逐字节相同）。所以相机进洞时本类<b>直接把这一帧让给我们原来的渲染器</b>
 * （{@link BlackHoleLensRenderer#drawAfterComposite}）—— 它那一帧的 {@code pending} 一直是新鲜的
 * （{@code AFTER_WEATHER} 每帧都在采，见 {@code BlackHoleLensRenderer#onRenderLevelStage}），
 * 且它自己会判"我在洞里"从而只画洞内那一层。
 * 这条不需要改我们的渲染器任何一行，也不需要重复实现洞内那套。
 */
public final class KerrLensRenderer {

    private KerrLensRenderer() {}

    // ==========================================================================================
    // 常量（全部来自上游，来源写在每条后面）
    // ==========================================================================================

    /** 日志前缀（与上游 {@code [SHANHAI-BH]} 区分开：一眼能看出"这一刻走的是克尔那一路"）。 */
    public static final String PREFIX = "[SHANHAI-BH-KERR]";

    /** 合成器（他的 {@code SHADER_ID}，他 295 行；命名空间换成我们的）。 */
    private static final ResourceLocation COMPOSITE_ID = new ResourceLocation("shanhai", "guixu_blackhole");

    /** 全屏透镜半边长 = {@code rsBlocks × LENS_RANGE_RS}（我们 {@code BlackHoleLensSpec#LENS_RANGE_RS}）。 */
    private static final double LENS_RANGE_RS = BlackHoleLensSpec.LENS_RANGE_RS;

    /** 矩形下限（他 172 行 {@code MIN_LENS_RADIUS_PX}）：太小也画，抬到这个值。 */
    private static final double MIN_LENS_RADIUS_PX = BlackHoleLensRenderer.MIN_LENS_RADIUS_PX;

    /** 盘法线（世界空间），与他共用我们同一个来源 {@code BlackHoleLensSpec#diskNormal()}。 */
    private static final float[] WORLD_DISK_NORMAL = BlackHoleLensSpec.diskNormal();

    /** 采样侧深度门的容差下限（他 2002 行 {@code GATE_EPS_MIN}）。 */
    private static final double GATE_EPS_MIN = 1.0e-5D;

    /** 采样侧深度门的"按格"容差（他 2005 行 {@code GATE_EPS_BLOCKS}，0.75 格）。 */
    private static final double GATE_EPS_BLOCKS = 0.75D;

    /** 判据行节流（1 秒一行，与他 {@code FRAME_LOG_MS} 同口径）。 */
    private static final long LOG_MS = 1_000L;

    private static final int GL_TEXTURE_2D = 3553;
    private static final int GL_TEXTURE_MIN_FILTER = 10241;
    private static final int GL_TEXTURE_MAG_FILTER = 10240;
    private static final int GL_TEXTURE_WRAP_S = 10242;
    private static final int GL_TEXTURE_WRAP_T = 10243;
    private static final int GL_LINEAR = 9729;
    private static final int GL_NEAREST = 9728;
    private static final int GL_CLAMP_TO_EDGE = 33071;
    private static final int GL_RGBA8 = 32856;
    private static final int GL_RGBA = 6408;
    private static final int GL_UNSIGNED_BYTE = 5121;
    private static final int GL_UNSIGNED_INT = 5125;
    private static final int GL_DEPTH_COMPONENT24 = 33190;
    private static final int GL_DEPTH_COMPONENT = 6402;
    private static final int GL_LEQUAL = 515;
    private static final int GL_ALWAYS = 519;

    // ==========================================================================================
    // 状态（只在渲染线程读写；MC 里渲染线程 = 主线程）
    // ==========================================================================================

    /** 克尔总管线（9 个 Target + 2 个 HDR + 粒子网格 + 3~5 个程序）。构造只 new 空壳，不碰 GL。 */
    private static final KerrRenderPass PASS = new KerrRenderPass();

    private static KerrExteriorShader composite;
    private static boolean compositeTried;

    /** 背景拷贝贴图（RGBA8；他 2618 起那一套）。 */
    private static int bgTexId = -1;
    private static int bgTexWidth;
    private static int bgTexHeight;

    /** 深度拷贝贴图（DEPTH_COMPONENT24；采样侧深度门的数据来源）。 */
    private static int depthTexId = -1;
    private static int depthTexWidth;
    private static int depthTexHeight;
    private static boolean depthTextureBroken;
    private static boolean copyVerified;

    private static RenderType depthQuadType;
    private static RenderType noDepthQuadType;

    /** 失败闩：一旦置位就不再试克尔，直接让我们这套顶上（面板切回"我们的"会清它）。 */
    private static boolean fallbackLatched;
    private static String lastFailure = "";
    private static long failureNanos;

    private static long lastLogMs;
    private static String lastSkip = "none";
    private static String lastStatus = "";
    private static int completedFrames;
    private static long lastResetLogMs;

    // ==========================================================================================
    // 查询口（给分派器 / 面板 / 命令用）
    // ==========================================================================================

    /** 这一帧还该不该走克尔（失败闩落下 ⇒ {@code false}，分派器就会走我们这套）。 */
    public static boolean usable() {
        return !fallbackLatched;
    }

    /** 最近一次失败的原文（空串 = 没失败过）。 */
    public static String lastFailure() {
        return lastFailure;
    }

    /** 上一帧为什么不画（{@code none} = 画了）。 */
    public static String lastSkip() {
        return lastSkip;
    }

    /** 一行读数（进日志/命令回话）。 */
    public static String statusLine() {
        return "mode=kerr fallbackLatched=" + fallbackLatched
                + " frames=" + completedFrames
                + " skip=" + lastSkip
                + " pass=[" + lastStatus + "]"
                + (lastFailure.isEmpty() ? "" : " lastFailure=" + lastFailure);
    }

    /**
     * 🔴 <b>一级释放</b>：切走克尔模式时调用（= 省那 96 MiB 级别的渲染目标，
     * 但<b>保留着色器程序</b>，所以切回来不重编译）。
     *
     * <p>委托给 {@link KerrRenderPass#releaseTargets()} + 本类自己的两张拷贝贴图。
     * 本类持有的 {@code composite}（{@code guixu_blackhole} 程序）<b>刻意不关</b>。
     */
    public static void releaseTargets() {
        try {
            PASS.releaseTargets();
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.warn("{} release_targets_failed err={}", PREFIX, t.toString());
        }
        releaseCopyTextures();
        lastStatus = "released";
        if (System.currentTimeMillis() - lastResetLogMs > 2_000L) {
            lastResetLogMs = System.currentTimeMillis();
            ShanhaiMod.LOGGER.info("{} release_targets note=已释放克尔渲染目标（FBO+纹理）与背景/深度拷贝贴图，"
                    + "着色器程序保留 ⇒ 再切回克尔不重编译", PREFIX);
        }
    }

    /**
     * <b>二级释放</b>：卸载 / 关特效时调用 —— 靶子 + <b>所有着色器程序</b>全关
     * （含 {@link KerrRenderPass#close()} 里那两个 trace 程序与 white cache）。
     */
    public static void closeAll() {
        try {
            PASS.close();
        } catch (Throwable t) {
            ShanhaiMod.LOGGER.warn("{} close_pass_failed err={}", PREFIX, t.toString());
        }
        releaseCopyTextures();
        if (composite != null) {
            try {
                composite.close();
            } catch (Throwable ignored) {
                // 关不掉就算了：它不再被采用
            }
            composite = null;
        }
        compositeTried = false;
        depthQuadType = noDepthQuadType = null;
        lastStatus = "closed";
        ShanhaiMod.LOGGER.info("{} close_all note=克尔渲染件整件释放（含全部着色器程序）", PREFIX);
    }

    /** 面板切回"我们的"时调：清失败闩 + 作废历史（不动已分配的目标，下次进来直接复用）。 */
    public static void reset() {
        fallbackLatched = false;
        lastFailure = "";
        failureNanos = 0L;
        PASS.invalidateHistory();
        lastStatus = "reset";
    }

    /** 资源重载（F3+T / shader 热重载）：合成器与 trace 程序都要重编。 */
    public static void onResourceReload() {
        closeAll();
    }

    private static void releaseCopyTextures() {
        if (bgTexId != -1) {
            GlStateManager._deleteTexture(bgTexId);
            bgTexId = -1;
            bgTexWidth = bgTexHeight = 0;
        }
        if (depthTexId != -1) {
            GlStateManager._deleteTexture(depthTexId);
            depthTexId = -1;
            depthTexWidth = depthTexHeight = 0;
        }
        depthTextureBroken = false;
        copyVerified = false;
    }

    // ==========================================================================================
    // 入口
    // ==========================================================================================

    /**
     * 主入口（由 {@code BlackHoleModeRouter} 在克尔/白洞档调用）。
     *
     * @param stage          注入点字符串（进日志）
     * @param depthPreserved 注入点是否还在 vanilla 清深度之前（同我们渲染器的同名参数）
     * @return 这一帧是否真的画了克尔
     */
    public static boolean drawAfterComposite(String stage, boolean depthPreserved) {
        // 🔴 [kerr] enabled —— 一票否决（默认 true）。**只在克尔这一档被读到**：
        //    本方法只会由 BlackHoleModeRouter 在 effectiveMode()==KERR 时调用
        //    ⇒ mode=0（默认档）永远走不到这里，也就永远不读 [kerr] 段（见实现报告 §7 自证）。
        if (!com.shanhai.client.config.ShanhaiClientConfig.kerrEnabled()) {
            lastSkip = "config-disabled";
            return false;                                  // 不落闩：只是跳过 ⇒ 分派器当帧回落我们那套
        }
        // 从这里开始才可能分配 GL 资源 ⇒ 才需要"资源重载要重建"这件事
        // （只在置一个布尔；未见克尔时 KerrReloadHook 一个字节都不碰本类）。
        KerrReloadHook.noteEngaged();
        KerrReloadHook.flushIfPending(stage);              // 上一次重载被推迟到渲染线程的补做
        if (fallbackLatched) {
            return false;                                  // 已经判过死：本帧不画，分派器走我们这套
        }
        final KerrFrame frame;
        try {
            frame = capture(stage, depthPreserved);
        } catch (Throwable t) {
            fail("capture", t);
            return false;
        }
        if (frame == null) {
            return false;                                  // 原因在 lastSkip（与上游同一套口径）
        }
        remember(frame);                                    // 只是给节流的日志行留读数，不影响绘制
        // 🔴 洞内视角不归克尔管（见类注释 §3）：把这一帧原样让给我们原来的渲染器。
        if (insideCamera()) {
            lastSkip = "inside-delegate";
            return BlackHoleLensRenderer.drawAfterComposite(stage, depthPreserved);
        }
        try {
            final boolean drew = renderFrame(frame, depthPreserved);
            noteFrame(drew, stage);
            return drew;
        } catch (Throwable t) {
            fail("render:" + stage, t);
            return false;
        }
    }

    /**
     * 相机是否在视界里（只用来决定"这一帧让给洞内那套"）。
     *
     * <p>⚠️ 用的是<b>我们自己的</b>洞内判据 {@link BlackHoleLensSpec#insideThresholdBlocks}
     * —— 与 {@code BlackHoleLensRenderer} 完全同源，所以"什么时候让过去"和
     * "它会不会真画洞内"是同一个判据，不会出现"让过去了但它认为不在洞内"的空档。
     */
    private static boolean insideCamera() {
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            return false;
        }
        final double[] center = resolveCenter();
        if (center == null) {
            return false;
        }
        final Vec3 cam = mc.gameRenderer.getMainCamera().getPosition();
        final double dx = center[0] - cam.x, dy = center[1] - cam.y, dz = center[2] - cam.z;
        final double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return dist <= BlackHoleLensSpec.insideThresholdBlocks(BlackHoleLensRenderer.rsBlocks());
    }

    // ==========================================================================================
    // 采样（对应他 capture() 的 KERR 一支，844-1142）
    // ==========================================================================================

    private static KerrFrame capture(String stage, boolean depthPreserved) {
        // ---- G2（他 846）：总开关
        if (!BlackHoleTuning.enabled()) {
            lastSkip = "disabled";
            return null;
        }
        // ---- G4（他 851）：没有世界
        final Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null) {
            lastSkip = "no-level";
            return null;
        }
        // ---- G3（他 870）：没有中心
        final Camera camera = mc.gameRenderer.getMainCamera();
        final double[] center = resolveCenter();
        if (center == null || camera == null) {
            lastSkip = "no-center";
            return null;
        }
        // ---- G6（他 900）：屏幕尺寸
        final RenderTarget main = mc.getMainRenderTarget();
        if (main == null || main.width <= 0 || main.height <= 0) {
            lastSkip = "no-main";
            return null;
        }

        final Vec3 camPos = camera.getPosition();
        final KerrFrame f = new KerrFrame();
        f.screenW = main.width;
        f.screenH = main.height;
        f.camPos = new double[]{camPos.x, camPos.y, camPos.z};
        f.center = center;
        final double dx = center[0] - camPos.x;
        final double dy = center[1] - camPos.y;
        final double dz = center[2] - camPos.z;
        f.dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
        f.diskHeat = 0f;                                    // 阶段一不读机器吸积温度（他 878-899 那段是主机接管）
        f.whiteDemo = false;
        f.whiteMode = false;                                // 🔴 阶段一：白洞不接渲染
        f.whitePreview = true;
        f.white = WhiteHoleRenderState.Frame.NONE;          // 白洞权重恒 0 ⇒ 走纯克尔那一支

        final double worldSeconds = (mc.level.getGameTime()
                + (double) mc.getFrameTime()) / 20.0;        // ≈ 他 924 的 renderTick+partialTick
        final double referenceRs = BlackHoleLensRenderer.rsBlocks();
        double lensRange = LENS_RANGE_RS;
        captureKerrGeometry(new HttpCall(f, worldSeconds, referenceRs, dx, dy, dz));
        if (f.kerr.quality() != KerrRenderConfig.Quality.COMPATIBILITY) {
            // 他 940-941：屏幕矩形要包含盘的"大气"与偏折余量
            lensRange = Math.max(lensRange, .55 * f.kerr.value(KerrRenderConfig.Parameter.OUTER_RADIUS)
                    * Math.hypot(1, 5 * f.kerr.value(KerrRenderConfig.Parameter.THICKNESS)) + 2);
        }
        final double rs0 = f.rsBlocks;
        final double shadowR = BlackHoleLensMath.B_CRIT * rs0;

        // ---- 洞心在相机空间（他 1004-1009）
        //    🔴 事件矩阵只含旋转、必须自己减 camPos —— 见 BlackHoleLensMath §2。
        //    🔴 2026-11-29：优先用 AFTER_WEATHER 采到的那份（与旧路径同源、已验收），
        //       取不到才退回手拼三基向量。手拼版实测会让洞心在屏幕上偏位。
        final float[] sampled = BlackHoleLensRenderer.peekCameraView();
        final float[] view = sampled != null ? sampled : viewMatrix(camera);
        f.view = view;
        final float[] bhView = new float[3];
        BlackHoleLensMath.toView(view, center, f.camPos, bhView);
        f.bhView = bhView;
        f.viewSource = sampled != null ? "sampled" : "manual";
        // 他 1010：KERR 一律走 captureKerrVolume
        return captureKerrVolume(f, lensRange * rs0, shadowR, depthPreserved);
    }

    /**
     * 相机旋转矩阵（列主序 {@code float[16]}）。
     *
     * <h2>为什么不能像上游那样用 {@code event.getPoseStack()}</h2>
     * 上游在 {@code RenderLevelStageEvent} 里拿 poseStack，那时矩阵<b>就是</b>相机旋转矩阵。
     * 我们在 {@code GameRenderer.renderLevel} 之后被调（同一个注入点），那一刻 poseStack 停在
     * 哪一步<b>没有任何保证</b>（vanilla 已经不保证它回到相机旋转）。
     * ⇒ 这里<b>用相机的三个基向量直接拼</b>：列 0 = left、列 1 = up、列 2 = −forward（相机看 −z），
     * 与 {@code RenderSystem.getModelViewMatrix()} 在同一帧里的语义一致。
     *
     * <p>⚠️ 这是本类里<b>唯一一处没有逐行对应上游代码</b>的地方，所以写清判据：
     * {@link BlackHoleLensMath#toView} 的输入只需要"世界→相机"的旋转，而
     * {@link Camera#getLeftVector()} / {@link Camera#getUpVector()} / {@link Camera#getLookVector()}
     * 正是同一帧 {@code GameRenderer} 用来算 modelview 的那三个基
     * （{@code GameRenderer.renderLevel} 里 {@code camera.getLookVector()} 一转就是它）。
     */
    private static float[] viewMatrix(Camera camera) {
        final var left = camera.getLeftVector();
        final var up = camera.getUpVector();
        final var forward = camera.getLookVector();
        // 列主序：m[col*4 + row]
        return new float[]{
                left.x(), up.x(), -forward.x(), 0f,
                left.y(), up.y(), -forward.y(), 0f,
                left.z(), up.z(), -forward.z(), 0f,
                0f, 0f, 0f, 1f};
    }

    /**
     * 他 1187-1236 <b>逐行</b>：(16 参数平滑 → 自旋轴/赤道方向 → {@code rsBlocks} → 洞内判据)。
     *
     * <p>与他唯一的差别：他按 {@code mode} 选 {@code KerrControls.KERR / WHITE} 两套平滑状态，
     * 我们阶段一恒定 KERR（白洞不接渲染）。
     *
     * <p>用一个小 record 当参数袋（{@code HttpCall}）是为了不改上游那 7 个形参的语义 ——
     * 见 record 上的注释。
     */
    private record HttpCall(KerrFrame f, double worldSeconds, double referenceRs,
                            double dx, double dy, double dz) {}

    private static void captureKerrGeometry(HttpCall call) {
        final KerrFrame f = call.f();
        f.kerr = KerrControls.sample(System.nanoTime(), call.worldSeconds(), f.dist, call.referenceRs());
        final double initialRs = f.dist > 1e-8
                ? 2 * f.dist / Math.max(1e-8, f.kerr.value(KerrRenderConfig.Parameter.DISTANCE))
                : call.referenceRs() * f.kerr.value(KerrRenderConfig.Parameter.MASS);
        // 白洞宿主缩放：阶段一 white.mix()==0 ⇒ 这一项乘出来就是 1，逐位等于 initialRs
        final double size = f.white.massRatio();            // Frame.NONE 的 massRatio() = 1
        final double rs = initialRs * Math.fma(f.white.mix(), size - 1, 1);
        final double tilt = Math.toRadians(f.kerr.value(KerrRenderConfig.Parameter.TILT));
        final double inclinationWeight = f.kerr.inclinationWeight();
        final double azimuth = Math.toRadians(f.kerr.value(KerrRenderConfig.Parameter.AZIMUTH));
        final Vector3d axis = new Vector3d(Math.sin(tilt) * Math.sin(azimuth), Math.cos(tilt),
                Math.sin(tilt) * Math.cos(azimuth));
        final Vector3d equatorialX = new Vector3d(Math.cos(azimuth), 0, -Math.sin(azimuth));
        if (inclinationWeight > 0 && f.dist > 1e-8) {
            final double dx = call.dx(), dy = call.dy(), dz = call.dz();
            final Vector3d towardObserver = new Vector3d(-dx / f.dist, -dy / f.dist, -dz / f.dist);
            final Vector3d tangent = new Vector3d(axis).fma(-axis.dot(towardObserver), towardObserver);
            if (tangent.lengthSquared() < 1e-8) {
                tangent.set(equatorialX).fma(-equatorialX.dot(towardObserver), towardObserver);
            }
            final double naturalAngle = Math.acos(KerrMath.clamp(axis.dot(towardObserver), -1, 1));
            final double inclination = Math.fma(
                    Math.toRadians(f.kerr.value(KerrRenderConfig.Parameter.INCLINATION)) - naturalAngle,
                    inclinationWeight, naturalAngle);
            axis.set(towardObserver).mul(Math.cos(inclination)).fma(Math.sin(inclination), tangent.normalize());
            if (Math.abs(equatorialX.dot(axis)) > .999) {
                equatorialX.set(towardObserver).cross(tangent).normalize();
            }
        }
        f.spinAxis = new float[]{(float) axis.x, (float) axis.y, (float) axis.z};
        f.equatorialX = new float[]{(float) equatorialX.x, (float) equatorialX.y, (float) equatorialX.z};
        f.geometry = f.kerr.geometry();
        final KerrGeometry geometry = f.geometry;
        final double radialHeight = -(axis.x * call.dx() + axis.y * call.dy() + axis.z * call.dz()) * 2 / rs;
        final double radialPlane = Math.sqrt(Math.max(0,
                4 * f.dist * f.dist / (rs * rs) - radialHeight * radialHeight));
        final double radialCoordinate = geometry.radialCoordinate(radialPlane, 0, radialHeight);
        f.rsBlocks = rs;
    }

    /** 他 1144-1185 <b>逐行</b>：球在屏幕上的包围盒（含"洞心投影不出"的近场情形）。 */
    private static KerrFrame captureKerrVolume(KerrFrame f, double extent, double shadowRadius,
                                               boolean depthPreserved) {
        // 🔴 2026-11-29：投影优先用 AFTER_WEATHER 采到的那份（与旧路径同源），
        //   取不到才直取 RenderSystem。两者若不同源，tanHalfFov 会跟着偏，
        //   半径与洞心一起错位（切到克尔后"黑洞位置偏了"就是这两处叠加）。
        final float[] sampledProj = BlackHoleLensRenderer.peekProjection();
        f.proj = sampledProj != null ? sampledProj : projectionMatrix();
        f.tanHalfFov = BlackHoleLensMath.tanHalfFovY(f.proj);
        if (!(f.tanHalfFov >= .02) || f.tanHalfFov > 20) {
            lastSkip = "bad-projection";
            return null;
        }
        final BlackHoleLensMath.Rect rect = projectVolume(f.proj, f.bhView, extent, f.screenW, f.screenH);
        if (rect == null) {
            lastSkip = "out-of-frustum";
            return null;
        }
        f.forwardDist = -f.bhView[2];
        f.holeScreen = new double[3];
        final boolean nearField = f.forwardDist <= .05F
                || !BlackHoleLensMath.projectToScreen(f.proj, f.bhView, f.screenW, f.screenH, f.holeScreen);
        f.nearField = nearField;
        float depthZ = f.bhView[2];
        if (nearField) {
            // 体积可能压进视口，而它的中心投影不出来（相机贴着/在球里）
            depthZ = -(float) f.dist;
            f.holeScreen[0] = f.screenW * .5;
            f.holeScreen[1] = f.screenH * .5;
            f.holeScreen[2] = 2 * windowDepth(f.proj, depthZ) - 1;
        }
        f.holeScreen[2] = KerrMath.clamp(f.holeScreen[2], -.9999, .9999);
        f.holeDepthWin = f.holeScreen[2] * .5 + .5;
        f.depthEpsPerBlock = Math.abs(windowDepth(f.proj, depthZ - 1) - windowDepth(f.proj, depthZ));
        f.gateEps = Math.max(GATE_EPS_MIN, GATE_EPS_BLOCKS * f.depthEpsPerBlock);
        final double scaleDistance = Math.max(f.dist * .5, f.forwardDist);
        f.screenR = BlackHoleFallbackQuad.clampScreenR(
                BlackHoleLensMath.screenRadiusPx(shadowRadius, scaleDistance, f.tanHalfFov, f.screenH),
                f.screenH);
        final double lensHalfPx = Math.max(MIN_LENS_RADIUS_PX,
                BlackHoleLensMath.screenRadiusPx(extent, scaleDistance, f.tanHalfFov, f.screenH));
        f.rectX0 = rect.x0;
        f.rectY0 = rect.y0;
        f.rectW = rect.w;
        f.rectH = rect.h;
        f.stampNanos = System.nanoTime();
        f.depthPreserved = depthPreserved;
        // 记一下"抬过下限"，进日志（不回退）
        f.lensHalfPx = lensHalfPx;
        return f;
    }

    /** 投影矩阵（列主序）。上游取自事件；我们取自 {@link RenderSystem#getProjectionMatrix()}。 */
    private static float[] projectionMatrix() {
        final float[] out = new float[16];
        RenderSystem.getProjectionMatrix().get(out);
        return out;
    }

    /** 他 2017-2019：相机空间 z → 窗口深度。 */
    private static double windowDepth(float[] proj, float viewZ) {
        final double cz = (double) proj[10] * viewZ + proj[14];
        final double cw = (double) proj[11] * viewZ + proj[15];
        return cz / cw;
    }

    /** 他 {@code BlackHoleLensMath#copyStart}（他 243-245）。我们的精简版 {@code BlackHoleLensMath} 没有它。 */
    private static int copyStart(int start, int end, int size, double center) {
        return KerrMath.clamp((int) Math.round(center - size * 0.5), start, end - size);
    }

    /**
     * 他 {@code BlackHoleLensMath#projectVolume}（他 152-176）+ {@code ClippedSphere}（178-208）
     * <b>逐行照搬</b>。
     *
     * <h2>为什么必须搬（不能退回 {@code rectAround}）</h2>
     * {@code rectAround} 的前提是"洞心能投影到屏幕上"。克尔这一路的球体<b>可以压进近平面</b>
     * （相机贴着黑洞飞），那时洞心投影不出来，但它<b>仍然占据视口的一大块</b> ——
     * 用 {@code rectAround} 会得到"整块在画面外"⇒ 这一帧不画 ⇒ 玩家看到黑洞在眼前消失。
     * 所以他专门写了一个"球被近平面切掉后仍给出保守屏幕包围盒"的版本，这里原样搬。
     *
     * <p>算法要点：对裁剪空间的每一条轴，求"球（或它与近平面的交圆）在
     * {@code clipAxis − bound·clipW ≥ 0} 下的支撑点"，再对 bound 二分到像素精度。
     */
    private static BlackHoleLensMath.Rect projectVolume(float[] proj, float[] center, double radius,
                                                       int width, int height) {
        final double cx = clipCoordinate(proj, 0, center[0], center[1], center[2]);
        final double cy = clipCoordinate(proj, 1, center[0], center[1], center[2]);
        final double cz = clipCoordinate(proj, 2, center[0], center[1], center[2]);
        final double cw = clipCoordinate(proj, 3, center[0], center[1], center[2]);
        final double nx = (double) proj[3] + proj[2];
        final double ny = (double) proj[7] + proj[6];
        final double nz = (double) proj[11] + proj[10];
        final double nearLength = Math.sqrt(nx * nx + ny * ny + nz * nz);
        final double nearDistance = (cw + cz) / nearLength;
        final double fx = (double) proj[3] - proj[2];
        final double fy = (double) proj[7] - proj[6];
        final double fz = (double) proj[11] - proj[10];
        if (nearDistance < -radius
                || cw - cz < -radius * Math.sqrt(fx * fx + fy * fy + fz * fz)) {
            return null;
        }

        final double capRadius = Math.sqrt(Math.max(0, radius * radius - nearDistance * nearDistance));
        final ClippedSphere volume = new ClippedSphere(radius, nx / nearLength, ny / nearLength,
                nz / nearLength, nearDistance, capRadius);
        final double left = -volume.screenBound(proj, 0, -1, -cx, cw, width);
        final double right = volume.screenBound(proj, 0, 1, cx, cw, width);
        final double bottom = -volume.screenBound(proj, 1, -1, -cy, cw, height);
        final double top = volume.screenBound(proj, 1, 1, cy, cw, height);
        // Keep the resolve filter and distant glint inside the submitted region.
        final double x0 = Math.max(0, Math.floor((left + 1) * width * .5) - 4);
        final double y0 = Math.max(0, Math.floor((bottom + 1) * height * .5) - 4);
        final double x1 = Math.min(width, Math.ceil((right + 1) * width * .5) + 4);
        final double y1 = Math.min(height, Math.ceil((top + 1) * height * .5) + 4);
        final double w = x1 - x0;
        final double h = y1 - y0;
        return w > 0 && h > 0 ? new BlackHoleLensMath.Rect(x0, y0, w, h, Math.min(w, h) * .5) : null;
    }

    /** 他 178-208 的 {@code record ClippedSphere}，逐行照搬（含两段英文注释的语义）。 */
    private record ClippedSphere(double radius, double nx, double ny, double nz,
                                 double nearDistance, double capRadius) {
        double screenBound(float[] proj, int row, int sign, double numerator, double denominator, int pixels) {
            double high = 1 + 8.0 / pixels;
            double low = -high;
            if (support(proj, row, sign, numerator, denominator, low) < 0) {
                return Double.NEGATIVE_INFINITY;
            }
            if (support(proj, row, sign, numerator, denominator, high) >= 0) {
                return high;
            }
            // The support of clipAxis - bound * clipW is monotone for the visible cap.
            while ((high - low) * pixels > .5) {
                final double bound = (low + high) * .5;
                if (support(proj, row, sign, numerator, denominator, bound) >= 0) {
                    low = bound;
                } else {
                    high = bound;
                }
            }
            return high;
        }

        private double support(float[] proj, int row, int sign, double numerator, double denominator,
                               double bound) {
            final double x = sign * proj[row] - bound * proj[3];
            final double y = sign * proj[row + 4] - bound * proj[7];
            final double z = sign * proj[row + 8] - bound * proj[11];
            final double lengthSquared = x * x + y * y + z * z;
            final double length = Math.sqrt(lengthSquared);
            final double alongNearNormal = x * nx + y * ny + z * nz;
            // When the sphere's support point is behind the near plane, its
            // replacement lies on the circular intersection with that plane.
            final double extent = nearDistance * length + radius * alongNearNormal >= 0
                    ? radius * length
                    : capRadius * Math.sqrt(Math.max(0, lengthSquared - alongNearNormal * alongNearNormal))
                            - nearDistance * alongNearNormal;
            return numerator - bound * denominator + extent;
        }
    }

    /** 他 210-212 {@code clipCoordinate}。 */
    private static double clipCoordinate(float[] proj, int row, double x, double y, double z) {
        return proj[row] * x + proj[row + 4] * y + proj[row + 8] * z + proj[row + 12];
    }

    // ==========================================================================================
    // 绘制（对应他 drawExterior 的非 legacy 一支，2036-2164）
    // ==========================================================================================

    private static boolean renderFrame(KerrFrame f, boolean depthPreserved) {
        final KerrExteriorShader shader = ensureComposite();
        if (shader == null) {
            return false;
        }
        final Minecraft mc = Minecraft.getInstance();
        final RenderTarget main = mc == null ? null : mc.getMainRenderTarget();
        if (main == null || main.width != f.screenW || main.height != f.screenH) {
            lastSkip = "main-resized";
            return false;                                   // 分辨率换过 ⇒ 这一帧的像素读数作废
        }
        final boolean sampleBackground = BlackHoleTuning.effectiveLensMode()
                != BlackHoleTuning.LensMode.OFF;            // 他 1283
        final boolean shaderpack = BlackHoleIris.update(completedFrames);
        final boolean depthOk = !shaderpack && depthPreserved;   // 他 1280
        // 他 2042-2043：克尔合成器的背景来自主目标 ⇒ 只有 worldSky>0 时才拷
        final boolean copyWorld = sampleBackground && f.kerr.worldSky() > 0.0F;
        final boolean copyScene = copyWorld;
        if (copyScene && !ensureBgTexture((int) Math.ceil(f.rectW), (int) Math.ceil(f.rectH))) {
            lastSkip = "bg-tex";
            return false;
        }
        // 他 2053-2060：盘法线换到相机空间
        final float[] diskN = directionToView(f.view, f.spinAxis);
        final float nlen = (float) Math.sqrt(diskN[0] * diskN[0] + diskN[1] * diskN[1] + diskN[2] * diskN[2]);
        if (!(nlen > 1e-4F)) {
            lastSkip = "bad-disk-normal";
            return false;
        }
        final Matrix4f inverseProjection = new Matrix4f().set(f.proj).invert();
        boolean gate = false;
        try {
            // 他 2094-2096：Feedback needs the cost of the scene copies as well as the Kerr passes.
            PASS.beginFrame(f);
            if (copyScene && !copyBackground(main, f, copyWorld)) {
                lastSkip = "copy-bg";
                return false;                               // finishTiming 在 finally 里
            }
            // 他 2100-2105：采样侧深度门
            if (copyScene && depthOk && BlackHoleTuning.depthGate() && ensureDepthTexture()) {
                copyDepthRect(f.copyX0, f.copyY0, f.copyW, f.copyH);
                gate = !depthTextureBroken;
            }
            // 🔬 2026-11-29 诊断（限流 5 秒一行；用户报"移植的黑洞会穿墙"，要靠这行定位是哪道闸没开）：
            //    copyScene=false ⇒ 背景没拷、深度也没采 ⇒ gate 恒 false ⇒ 黑洞直接叠在最上层（看起来就是穿墙）
            //    worldSky 是配置值不是运行时天空可见度；depthOk = !shaderpack && depthPreserved
            if ((completedFrames % 100) == 0) {
                com.shanhai.ShanhaiMod.LOGGER.info(
                        "[SHANHAI-BH] kerr_depth_probe copyScene={} worldSky={} sampleBg={} depthOk={} shaderpack={} "
                                + "depthPreserved={} abSwitch={} gate={} broken={}",
                        copyScene, f.kerr.worldSky(), sampleBackground, depthOk, shaderpack,
                        f.depthPreserved, BlackHoleTuning.depthGate(), gate, depthTextureBroken);
            }
            // 他 2106-2112
            shader.safeGetUniform("uWhiteSceneDepth").set(0f);      // 白洞不接 ⇒ 恒 0
            shader.setSampler("SceneDepth", gate ? depthTexId : null);
            if (copyScene) {
                shader.safeGetUniform("uBgRect").set((float) f.copyX0, (float) f.copyY0,
                        (float) f.copyW, (float) f.copyH);
            }
            final float diskGain = (float) (BlackHoleLensRenderer.DISK_GAIN * BlackHoleTuning.disk());
            final float[] equatorialX = directionToView(f.view, f.equatorialX);
            // 他 2118-2119
            PASS.draw(main, shader, f, inverseProjection, diskN, equatorialX, diskGain,
                    gate ? depthTexId : 0, sampleBackground);
            // 他 2120-2123
            shader.safeGetUniform("uEquatorialX").set(equatorialX);
            shader.safeGetUniform("uStrength").set(
                    (float) (BlackHoleTuning.strength() * BlackHoleLensSpec.DEFLECT_GAIN));
            shader.safeGetUniform("uShadowPixels").set((float) f.screenR);
            // 他 2124-2131
            shader.safeGetUniform("uDiskNormal").set(diskN[0] / nlen, diskN[1] / nlen, diskN[2] / nlen);
            shader.safeGetUniform("uScreenSize").set((float) f.screenW, (float) f.screenH);
            shader.setSampleBackground(sampleBackground);
            shader.safeGetUniform("uDepthGate").set(gate && BlackHoleTuning.depthGate() ? 1.0F : 0.0F);
            shader.safeGetUniform("uHoleDepth").set((float) f.holeDepthWin);
            shader.safeGetUniform("uGateEps").set((float) f.gateEps);
            // 他 2134-2144
            final boolean kerrDepth = depthOk;
            shader.safeGetUniform("uKerrDepth").set(kerrDepth ? 1f : 0f);
            if (copyScene || kerrDepth) {
                shader.safeGetUniform("uProjMat").set(new Matrix4f().set(f.proj));
            }
            if (copyScene) {
                shader.safeGetUniform("uBgTexel").set(1.0F / (float) bgTexWidth, 1.0F / (float) bgTexHeight);
                shader.setSampler("SceneColor", copyWorld ? bgTexId : null);
            } else {
                shader.setSampler("SceneColor", null);
                main.bindWrite(false);
            }
            // 他 2145-2147
            PASS.resolveFootprints(main, shader, f);
            // 他 2149
            drawCompositeQuad(f, depthOk && !gate, gate);
            lastSkip = "none";
            completedFrames++;
            lastStatus = PASS.status();
            return true;
        } catch (Throwable t) {
            // 他 2154-2158 的 catch：degradeTo(LEVEL_QUAD) + WARN + invalidateHistory。
            // 🔴 我们不降级到静态贴图，而是【落闩】—— 下一帧起分派器整帧交回我们那套
            //    （任务书硬要求："那一帧不画，下一帧回落到我们这套"）。
            PASS.invalidateHistory();
            lastSkip = "exception";
            fail("draw", t);
            return false;
        } finally {
            PASS.finishTiming();
        }
    }

    /**
     * 他 2243-2321 + {@code lensType} 他 3097-3124：把合成器画进那块 NDC 矩形。
     *
     * <p>⚠️ 与上游的差别只有一处：<b>本方法不走 {@code RenderType} 的深度态 "always/lequal" 选择</b>
     * 之外任何逻辑，仍然显式再设一遍 GL 状态（他 2250-2253 也是这么做的，两份幂等）。
     */
    private static void drawCompositeQuad(KerrFrame f, boolean depthOk, boolean gate) {
        final float x0 = (float) (f.rectX0 / f.screenW * 2.0D - 1.0D);
        final float x1 = (float) ((f.rectX0 + f.rectW) / f.screenW * 2.0D - 1.0D);
        final float y0 = (float) (f.rectY0 / f.screenH * 2.0D - 1.0D);
        final float y1 = (float) ((f.rectY0 + f.rectH) / f.screenH * 2.0D - 1.0D);
        final float z = (float) f.holeScreen[2];
        final RenderType type = compositeType(depthOk);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(depthOk ? GL_LEQUAL : GL_ALWAYS);
        RenderSystem.depthMask(false);
        final MultiBufferSource.BufferSource buffers =
                MultiBufferSource.immediate(Tesselator.getInstance().getBuilder());
        try {
            final VertexConsumer vc = buffers.getBuffer(type);
            vc.vertex(x0, y0, z).endVertex();
            vc.vertex(x1, y0, z).endVertex();
            vc.vertex(x1, y1, z).endVertex();
            vc.vertex(x0, y1, z).endVertex();
        } finally {
            buffers.endBatch(type);
            RenderSystem.depthMask(true);
            RenderSystem.depthFunc(GL_LEQUAL);
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }
    }

    private static final RenderStateShard.ShaderStateShard KERR_SHADER_STATE =
            new RenderStateShard.ShaderStateShard(KerrLensRenderer::shaderForState);
    /** 与上游 {@code BODY_BLEND} 同款：预乘 alpha（{@code ONE / 1-SRC_ALPHA}）。 */
    private static final RenderStateShard.TransparencyStateShard BODY_BLEND =
            new RenderStateShard.TransparencyStateShard("shanhai_kerr_body_blend",
                    () -> {
                        RenderSystem.enableBlend();
                        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE,
                                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
                    },
                    () -> {
                        RenderSystem.disableBlend();
                        RenderSystem.defaultBlendFunc();
                    });

    /** RenderType 里的 shader 供应者：拿不到就抛（RenderType 状态机要求非 null）。 */
    private static net.minecraft.client.renderer.ShaderInstance shaderForState() {
        final net.minecraft.client.renderer.ShaderInstance sh = composite;
        if (sh == null) {
            throw new IllegalStateException("kerr composite shader not loaded");
        }
        return sh;
    }

    /** 他 3097-3124：两档（深度可用 = lequal / 不可用 = always，绝不伪造遮挡）。 */
    private static RenderType compositeType(boolean depthOk) {
        final RenderType cached = depthOk ? depthQuadType : noDepthQuadType;
        if (cached != null) {
            return cached;
        }
        final RenderType made = RenderType.create(
                depthOk ? "shanhai_kerr_composite" : "shanhai_kerr_composite_nodepth",
                DefaultVertexFormat.POSITION,
                VertexFormat.Mode.QUADS,
                256,
                false,
                false,
                RenderType.CompositeState.builder()
                        .setShaderState(KERR_SHADER_STATE)
                        .setTransparencyState(BODY_BLEND)
                        .setDepthTestState(depthOk
                                ? new RenderStateShard.DepthTestStateShard("lequal", GL_LEQUAL)
                                : new RenderStateShard.DepthTestStateShard("always", GL_ALWAYS))
                        .setWriteMaskState(new RenderStateShard.WriteMaskStateShard(true, false))
                        .setCullState(new RenderStateShard.CullStateShard(false))
                        .createCompositeState(false));
        if (depthOk) {
            depthQuadType = made;
        } else {
            noDepthQuadType = made;
        }
        return made;
    }

    // ==========================================================================================
    // 资源：合成器 / 背景贴图 / 深度贴图 / 拷贝（他 2499-2769）
    // ==========================================================================================

    /** 他 2529-2567：加载合成器 + 校验必须的 uniform（缺一个就整帧不画，绝不上屏半坏的程序）。 */
    private static KerrExteriorShader ensureComposite() {
        if (BlackHoleTuning.consumeSimulatedFailure()) {
            compositeTried = true;
            fail("shader:simulated_by_command", null);
            return null;
        }
        if (compositeTried) {
            return composite;
        }
        compositeTried = true;
        try {
            final KerrExteriorShader candidate = new KerrExteriorShader(COMPOSITE_ID);
            final String missing = firstMissingUniform(candidate);
            if (missing != null) {
                try {
                    candidate.close();
                } catch (Throwable ignored) {
                    // 关不掉就算了：它没被采用
                }
                fail("uniform_missing:" + missing, null);
                return null;
            }
            composite = candidate;
            ShanhaiMod.LOGGER.info("{} shader_ok id={} uniforms_checked={}",
                    PREFIX, COMPOSITE_ID, REQUIRED_UNIFORMS.length);
            return candidate;
        } catch (Throwable t) {
            fail("shader_load", t);
            return null;
        }
    }

    /**
     * 合成器必须的 uniform（= 他 313-318 的 {@code REQUIRED_UNIFORMS} <b>整表照搬</b>）。
     *
     * <p>⚠️ 这张表是<b>上游的</b>，不是我们 {@code blackhole.json} 的 ——
     * 两套合成器的契约完全不同（我们 18 uniform / 他 60 uniform）。写错表的后果是
     * "永远降级"，所以这张表只允许按 {@code guixu_blackhole.json} 现改。
     */
    private static final String[] REQUIRED_UNIFORMS = {
            "uProjMat", "uInvProj", "uDiskNormal", "uEquatorialX", "uScreenSize", "uBgRect", "uBgTexel",
            "uTraceRect", "uRayJitter", "uPreviousProjection", "uPreviousToView", "uPreviousRect", "uPreviousJitter",
            "uHistoryWeight", "uDisplay", "uSkyMix", "uStrength", "uShadowPixels", "uSampleBackground", "uDepthGate",
            "uGateEps", "uWhitePrimary", "uWhiteSceneDepth"
    };

    private static String firstMissingUniform(net.minecraft.client.renderer.ShaderInstance sh) {
        for (String name : REQUIRED_UNIFORMS) {
            if (sh.getUniform(name) == null) {
                return name;
            }
        }
        return null;
    }

    /** 他 2618-2648：建/复用背景拷贝贴图（RGBA8，边长按 256 量化增长）。 */
    private static boolean ensureBgTexture(int needW, int needH) {
        if (bgTexId != -1 && bgTexWidth >= needW && bgTexHeight >= needH) {
            return true;
        }
        try {
            final int maxSize = GL11.glGetInteger(GL11.GL_MAX_TEXTURE_SIZE);
            final int width = Math.min(maxSize, Math.max(bgTexWidth, (needW + 255) & ~255));
            final int height = Math.min(maxSize, Math.max(bgTexHeight, (needH + 255) & ~255));
            if (bgTexId != -1 && width == bgTexWidth && height == bgTexHeight) {
                return true;
            }
            final int id = GlStateManager._genTexture();
            GlStateManager._bindTexture(id);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            // 只分配存储（data = null）：内容由每帧的 glCopyTexSubImage2D 灌进去
            GlStateManager._texImage2D(GL_TEXTURE_2D, 0, GL_RGBA8, width, height, 0,
                    GL_RGBA, GL_UNSIGNED_BYTE, (IntBuffer) null);
            GlStateManager._bindTexture(0);
            if (bgTexId != -1) {
                GlStateManager._deleteTexture(bgTexId);
            }
            bgTexId = id;
            bgTexWidth = width;
            bgTexHeight = height;
            return true;
        } catch (Throwable t) {
            fail("bgtex", t);
            return false;
        }
    }

    /** 他 2660-2721：建深度拷贝贴图（DEPTH_COMPONENT24 / UNSIGNED_INT，纯 NEAREST）。 */
    private static boolean ensureDepthTexture() {
        if (depthTextureBroken) {
            return false;
        }
        if (depthTexId != -1 && depthTexWidth == bgTexWidth && depthTexHeight == bgTexHeight) {
            return true;
        }
        try {
            final int id = GlStateManager._genTexture();
            GlStateManager._bindTexture(id);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_NEAREST);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_NEAREST);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
            GlStateManager._texParameter(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
            drainGlErrors();                             // 先排干历史错误，之后读到的才归因于这一次分配
            // 🔴 type 必须是 GL_UNSIGNED_INT：GL 4.6 表 8.2 里 DEPTH_COMPONENT24 × DEPTH_COMPONENT
            //    只允许 UNSIGNED_INT。写 GL_FLOAT 的错误【不会抛异常】，只有 glGetError 看得见。
            GlStateManager._texImage2D(GL_TEXTURE_2D, 0, GL_DEPTH_COMPONENT24, bgTexWidth, bgTexHeight, 0,
                    GL_DEPTH_COMPONENT, GL_UNSIGNED_INT, (IntBuffer) null);
            final int allocErr = GlStateManager._getError();
            GlStateManager._bindTexture(0);
            if (allocErr != 0) {
                // 分配失败 ⇒ 立刻关掉门并回收这张空纹理（绝不拿"恒 0"的深度去拦画面）
                GlStateManager._deleteTexture(id);
                depthTextureBroken = true;
                ShanhaiMod.LOGGER.warn("{} depth_tex_alloc gl={} ⇒ 采样侧深度门关闭"
                        + "（背景照旧弯折，但前景颜色可能被搬动；这条是诚实的降级）", PREFIX, allocErr);
                return false;
            }
            if (depthTexId != -1) {
                GlStateManager._deleteTexture(depthTexId);
            }
            depthTexId = id;
            depthTexWidth = bgTexWidth;
            depthTexHeight = bgTexHeight;
            return true;
        } catch (Throwable t) {
            depthTextureBroken = true;
            ShanhaiMod.LOGGER.warn("{} depth_tex_failed err={} ⇒ 采样侧深度门关闭", PREFIX, t.toString());
            return false;
        }
    }

    /** 他 2920-2992：把主目标那块矩形拷进背景贴图，并把<b>真正拷进去的整数矩形</b>记进这一帧。 */
    private static boolean copyBackground(RenderTarget main, KerrFrame f, boolean copyColor) {
        final int left = (int) Math.floor(f.rectX0);
        final int bottom = (int) Math.floor(f.rectY0);
        final int right = (int) Math.ceil(f.rectX0 + f.rectW);
        final int top = (int) Math.ceil(f.rectY0 + f.rectH);
        final int w = Math.min(right - left, bgTexWidth);
        final int h = Math.min(top - bottom, bgTexHeight);
        final int x = copyStart(left, right, w, f.holeScreen[0]);
        final int y = copyStart(bottom, top, h, f.holeScreen[1]);
        if (w <= 0 || h <= 0 || x < 0 || y < 0 || x + w > main.width || y + h > main.height) {
            return false;
        }
        try {
            // GL_FRAMEBUFFER 同时绑读/写 ⇒ bindWrite 之后 READ framebuffer 就是主目标
            main.bindWrite(false);
            f.copyX0 = x;
            f.copyY0 = y;
            f.copyW = w;
            f.copyH = h;
            if (!copyColor) {
                return true;
            }
            GlStateManager._bindTexture(bgTexId);
            GlStateManager._glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, x, y, w, h);
            GlStateManager._bindTexture(0);
            if (!copyVerified) {
                copyVerified = true;
                drainGlErrors();
                GlStateManager._bindTexture(bgTexId);
                GlStateManager._glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, x, y, w, h);
                GlStateManager._bindTexture(0);
                final int err = GlStateManager._getError();
                if (err != 0) {
                    ShanhaiMod.LOGGER.warn("{} bgcopy_failed gl={} ⇒ 这一次之后不再校验"
                            + "（画面照旧，但背景弯折的采样源可能不可信）", PREFIX, err);
                } else {
                    ShanhaiMod.LOGGER.info("{} bgcopy_ok kind=glCopyTexSubImage2D max_side={}",
                            PREFIX, bgTexWidth);
                }
            }
            return true;
        } catch (Throwable t) {
            fail("copy-bg", t);
            return false;
        }
    }

    /** 他 2730-2769：把同一块矩形的<b>深度</b>拷进深度贴图（与颜色共用同一套 uv）。 */
    private static void copyDepthRect(int x, int y, int w, int h) {
        if (depthTexId == -1 || depthTextureBroken) {
            return;
        }
        try {
            GlStateManager._bindTexture(depthTexId);
            GlStateManager._glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, x, y, w, h);
            GlStateManager._bindTexture(0);
            if (!depthCopyVerified) {
                depthCopyVerified = true;
                drainGlErrors();
                GlStateManager._bindTexture(depthTexId);
                GlStateManager._glCopyTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, x, y, w, h);
                GlStateManager._bindTexture(0);
                final int err = GlStateManager._getError();
                if (err != 0) {
                    depthTextureBroken = true;
                    ShanhaiMod.LOGGER.warn("{} depth_copy_failed gl={} ⇒ 采样侧深度门关闭", PREFIX, err);
                } else {
                    ShanhaiMod.LOGGER.info("{} depth_copy_ok kind=glCopyTexSubImage2D(depth→tex{}) side={}",
                            PREFIX, depthTexId, depthTexWidth);
                }
            }
        } catch (Throwable t) {
            depthTextureBroken = true;
            ShanhaiMod.LOGGER.warn("{} depth_copy_exception err={} ⇒ 采样侧深度门关闭", PREFIX, t.toString());
        }
    }

    private static boolean depthCopyVerified;

    private static void drainGlErrors() {
        for (int i = 0; i < 32; i++) {
            if (GlStateManager._getError() == 0) {
                return;
            }
        }
    }

    // ==========================================================================================
    // 小工具
    // ==========================================================================================

    /** 他 2212-2217：方向向量（世界空间）→ 相机空间。 */
    private static float[] directionToView(float[] view, float[] direction) {
        return new float[]{
                view[0] * direction[0] + view[4] * direction[1] + view[8] * direction[2],
                view[1] * direction[0] + view[5] * direction[1] + view[9] * direction[2],
                view[2] * direction[0] + view[6] * direction[1] + view[10] * direction[2]};
    }

    /** 这一帧的中心：命令覆盖优先（与 {@code BlackHoleLensRenderer#resolveCenter} 同源）。 */
    private static double[] resolveCenter() {
        return BlackHoleTuning.centerOverride();
    }

    private static void noteFrame(boolean drew, String stage) {
        final long now = System.currentTimeMillis();
        if (now - lastLogMs < LOG_MS) {
            return;
        }
        lastLogMs = now;
        ShanhaiMod.LOGGER.info("{} path={} stage={} draw={} rect=[{},{} {}x{}] rsBlocks={} dist={} screenR={}"
                        + " quality={} {}",
                PREFIX, drew ? "kerr-composite" : "none", stage, drew ? "yes" : "no",
                f1(lastRectX0), f1(lastRectY0), f1(lastRectW), f1(lastRectH),
                f3(lastRsBlocks), f1(lastDist), f1(lastScreenR), lastQuality, statusLine());
    }

    // noteFrame 要用的"最近一帧读数"（避免为了打一行日志把 frame 传进所有路径）
    private static double lastRectX0, lastRectY0, lastRectW, lastRectH, lastRsBlocks, lastDist, lastScreenR;
    private static String lastQuality = "?";

    private static void remember(KerrFrame f) {
        lastRectX0 = f.rectX0;
        lastRectY0 = f.rectY0;
        lastRectW = f.rectW;
        lastRectH = f.rectH;
        lastRsBlocks = f.rsBlocks;
        lastDist = f.dist;
        lastScreenR = f.screenR;
        lastQuality = String.valueOf(f.kerr == null ? "?" : f.kerr.quality());
    }

    /** 失败：落闩 + 一行 WARN（含原文）。<b>不重试</b>；面板切回"我们的"再进克尔会重新开闸。 */
    private static void fail(String reason, Throwable t) {
        fallbackLatched = true;
        lastFailure = reason + (t == null ? "" : (":" + t.getClass().getSimpleName() + ":" + t.getMessage()));
        failureNanos = System.nanoTime();
        lastSkip = "failed:" + reason;
        ShanhaiMod.LOGGER.warn("{} failed reason={} err={} ⇒ 本帧不画，下一帧起回落我们这套"
                        + "（面板切回「我们的」再点一下会重新尝试克尔）",
                PREFIX, reason, t == null ? "none" : t.toString());
        if (t != null) {
            ShanhaiMod.LOGGER.warn("{} failed_stack", PREFIX, t);
        }
    }

    private static String f1(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    private static String f3(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }
}
