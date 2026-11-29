package com.shanhai.client.render.blackhole.kerr;

import com.mojang.blaze3d.systems.RenderSystem;
import com.shanhai.ShanhaiMod;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * 山海重构 · <b>克尔渲染件的资源重载挂勾</b>（{@code F3+T} / 换资源包 / 启动各来一次）。
 *
 * <h2>为什么需要它</h2>
 * 克尔这一路的 3 个着色器程序（{@code guixu_kerr_trace} / {@code guixu_kerr_black_trace} /
 * {@code guixu_white_cache}）和合成器（{@code guixu_blackhole}）都是<b>第一次真要画的时候自己
 * {@code new ShaderInstance(...)}</b>，<b>不在原版的 shader 列表里</b>
 * ⇒ {@code F3+T} 重载资源时<b>没有人会替我们重建它们</b>。
 * 不挂这个钩子的后果：{@code F3+T} 之后旧的 GL 程序继续被使用 —— 改过的 {@code .fsh} 看不到变化，
 * 换资源包时可能拿到已失效的对象（配合 {@code ResourceManager} 重新打开失败 ⇒ 黑屏/花屏）。
 *
 * <h2>与 {@code client/render/blackhole/BlackHoleReloadHook} 是同一套写法</h2>
 * 两个包各有一份、互不引用（黑洞那份只管它自己的 {@code blackhole.*}，本类只管克尔这一套）。
 * 事件选的是同一个：{@link RegisterShadersEvent}（"原版 shader 刚注册完"的唯一官方时机，
 * {@code F3+T} 与启动各来一次；{@code bus = Bus.MOD}）。
 *
 * <h2>🔴 三条纪律</h2>
 * <ol>
 *   <li><b>不许因为挂勾破坏"默认档零影响"</b>：本进程<b>从没进过克尔</b>时，
 *       这里<b>一个字节都不碰</b> {@link KerrLensRenderer}（{@link #engaged} 为 false 就不调它）
 *       ⇒ `mode=0` 时连 {@code KerrLensRenderer} 这个类都不会被类初始化，
 *       与"没加这个功能"完全一致。</li>
 *   <li><b>必须立刻打一行日志</b>，前缀固定 {@code [SHANHAI-KERR]}、事件名固定 {@code resource_reload}：
 *       以后排查"F3+T 之后克尔花屏"时，先看这一行在不在 ——
 *       不在 = 挂勾没生效（那时任何"重建了"的说法都是假的）。</li>
 *   <li><b>线程兜底</b>：正常情况 {@code RegisterShadersEvent} 就跑在渲染线程上（本工程已有的
 *       {@code BlackHoleReloadHook} / {@code HostFxPillarBeamReloadHook} 都这么用）。
 *       万一哪天不是，就只立 {@link #pendingReload} 旗、下一次克尔帧再重建，照样打日志。</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = ShanhaiMod.MOD_ID, value = Dist.CLIENT,
        bus = Mod.EventBusSubscriber.Bus.MOD)
public final class KerrReloadHook {

    /** 本进程有没有真的启用过克尔（= {@link KerrLensRenderer#drawAfterComposite} 进过一次）。 */
    private static volatile boolean engaged;

    /** 重载发生时不在渲染线程 ⇒ 立旗，等下一次克尔帧再重建。 */
    private static volatile boolean pendingReload;

    private static long lastReloadMs;

    private KerrReloadHook() {}

    /** 由 {@link KerrLensRenderer#drawAfterComposite} 在"确定要画克尔"之后调（只置一个布尔）。 */
    static void noteEngaged() {
        engaged = true;
    }

    /** 资源重载（{@code F3+T} / 换资源包 / 启动各一次）。 */
    @SubscribeEvent
    public static void onRegisterShaders(RegisterShadersEvent event) {
        reload("RegisterShadersEvent");
    }

    /**
     * 重载主体（抽出来是为了让"测试/命令"将来能直接调同一条路径）。
     *
     * @param trigger 触发者（只进日志）
     */
    static void reload(String trigger) {
        lastReloadMs = System.currentTimeMillis();
        final boolean onRenderThread = RenderSystem.isOnRenderThread();
        if (!engaged) {
            // 本进程从没用过克尔 ⇒ 没有要重建的东西，也【不许】在这里类初始化 KerrLensRenderer
            //（那会破坏"mode=0 时连类都不加载"）。
            ShanhaiMod.LOGGER.info("[SHANHAI-KERR] resource_reload trigger={} engaged=false"
                            + " action=none note=本进程从未启用克尔，无需重建（默认档「我们的」完全不受影响）",
                    trigger);
            return;
        }
        if (!onRenderThread) {
            pendingReload = true;
            ShanhaiMod.LOGGER.info("[SHANHAI-KERR] resource_reload trigger={} engaged=true onRenderThread=false"
                            + " action=deferred note=不在渲染线程，等到下一次克尔帧再重建"
                            + "（否则在错误的线程上删 GL 对象）",
                    trigger);
            return;
        }
        pendingReload = false;
        ShanhaiMod.LOGGER.info("[SHANHAI-KERR] resource_reload trigger={} engaged=true onRenderThread=true"
                        + " action=rebuild note=作废克尔的合成器与全部 trace 程序，下一次绘制走\"首次加载\"那条路重新读资源"
                        + "（含 [kerr] 段在内的 toml 需要重启游戏才重新加载，与这里无关）",
                trigger);
        KerrLensRenderer.onResourceReload();
    }

    /**
     * 克尔帧开头的兜底：上一次重载是"非渲染线程"发生的 ⇒ 在这里补做。
     *
     * @return 是否真的做了重建（日志已经在 {@link #reload(String)} 里打过）
     */
    static void flushIfPending(String trigger) {
        if (!pendingReload) {
            return;
        }
        pendingReload = false;
        ShanhaiMod.LOGGER.info("[SHANHAI-KERR] resource_reload trigger={} engaged=true action=flush_deferred"
                + " note=补做上一次被推迟的重建（原触发时不在渲染线程）", trigger);
        KerrLensRenderer.onResourceReload();
    }

    /** 读数（命令/日志用）：本进程用过克尔没有 / 有没有待办的重建。 */
    public static String describe() {
        return "engaged=" + engaged + " pendingReload=" + pendingReload
                + " lastReloadMs=" + lastReloadMs;
    }
}
