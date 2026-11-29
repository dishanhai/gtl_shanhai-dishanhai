package com.shanhai.client.render.blackhole;

import com.shanhai.ShanhaiMod;
import com.shanhai.client.render.blackhole.kerr.KerrLensRenderer;

import net.minecraft.client.Minecraft;

/**
 * 山海重构 · 黑洞渲染的<b>唯一分派入口</b>（<b>我们侧只改这一处</b>）。
 *
 * <h2>为什么必须"单点分派"</h2>
 * 我们的注入面只有 {@code ShanhaiBlackHoleGameRendererMixin} 那三处，它们最终都收敛到
 * {@code BlackHoleLensRenderer.drawAfterComposite(...)}。如果给克尔那套<b>再挂一个注入点</b>，
 * 同一帧会有两套全屏覆盖 + 两次 {@code _glCopyTexSubImage2D}
 * —— 画面会闪（我们自己的 {@code warnIfDoubleDrawn} 就是为这个写的）。
 * ⇒ 只在<b>收敛点</b>分叉：{@code mixin} 里那一行由 {@code BlackHoleLensRenderer.} 改成
 * {@code BlackHoleModeRouter.}（<b>这是一行改动</b>）。
 *
 * <h2>失败语义（任务书硬要求，这里落成三种出口）</h2>
 * <ol>
 *   <li>克尔画成功 ⇒ 返回 {@code true}；</li>
 *   <li>克尔<b>失败</b>（{@link KerrLensRenderer#usable()} 落闩）⇒ <b>本帧什么都不画、返回 false</b>
 *       —— 任务书原文「那一帧不画，下一帧回落到我们这套」。
 *       ⚠️ 不从同一个帧里接着调我们的渲染器：避免"半帧克尔 + 整帧我们的"叠在一起；</li>
 *   <li>克尔只是<b>跳过</b>（没中心 / 总开关关 / 洞在画面外，不算失败）⇒ 落到我们这套去画
 *       （它自己会用同一个理由再跳过，代价只是几次比较）。</li>
 * </ol>
 *
 * <h2>两级显存释放的触发点（这三个 if 就是全部）</h2>
 * <ul>
 *   <li><b>切走</b>（上一帧是克尔、这一帧不是）⇒ {@link KerrLensRenderer#releaseTargets()}：
 *       放掉 FBO+纹理（省那 96 MiB 级别的渲染目标），<b>保留着色器程序</b> ⇒ 切回来不重编译；</li>
 *   <li><b>关特效 / 卸载</b>（{@code BlackHoleTuning.enabled()==false} 或世界卸载）⇒
 *       {@link KerrLensRenderer#closeAll()}：靶子 + 程序全关；</li>
 *   <li><b>切进</b>（这一帧是克尔、上一帧不是）⇒ {@link KerrLensRenderer#reset()} 清失败闩，
 *       让玩家"切出去再切回来"能重新尝试一次（否则一次失败就整局作废）。</li>
 * </ul>
 * 这三个判断都在 {@link #drawAfterComposite} 的入口，<b>每帧最多一次字符串比较级别的成本</b>。
 */
public final class BlackHoleModeRouter {

    private BlackHoleModeRouter() {}

    /** 上一帧真正执行过的模式（{@code -1} = 还没画过）。 */
    private static int previousEffectiveMode = -1;
    private static boolean previousLevelPresent;

    /**
     * @param stage          注入点字符串（原样进日志）
     * @param depthPreserved 注入点是否还在 vanilla 清深度之前
     * @return 这一帧是否真的提交了黑洞效果
     */
    public static boolean drawAfterComposite(String stage, boolean depthPreserved) {
        final int requested = BlackHoleModes.effectiveMode();
        // 🔴 失败闩在这里兑现成"下一帧回落到我们这套"：
        //    克尔一旦落闩，requested 仍是 KERR（机器字段没变），但本帧真正执行的是 OURS。
        final int frameMode = (requested == BlackHoleModes.KERR && !KerrLensRenderer.usable())
                ? BlackHoleModes.OURS : requested;
        try {
            noteLifecycle(frameMode);
            if (frameMode == BlackHoleModes.KERR) {
                if (KerrLensRenderer.drawAfterComposite(stage, depthPreserved)) {
                    return true;
                }
                if (!KerrLensRenderer.usable()) {
                    // 刚失败（本帧已落闩）：本帧不画。下一帧 frameMode 会算成 OURS ⇒ 自动回落。
                    return false;
                }
                // 只是跳过（不是失败）⇒ 让我们这套去画（它同样会跳过，行为等价于原来）
            }
        } catch (Throwable t) {
            // 分派器自己不许抛（渲染线程上抛异常 = 直接崩游戏）
            ShanhaiMod.LOGGER.warn("[SHANHAI-BH] router_exception stage={} mode={} err={}",
                    stage, frameMode, t.toString());
        } finally {
            // 🔴 2026-11-29 修 bug（用户报「山海移植的黑洞会…关闭我们 ar 的显示」）：
            //    AR 玻璃面板与灰色遮罩是 TESR 画的，必须"在透镜之后"提交一次
            //    （见 HostFxGlassArDeferred 的类注释）。
            //    原来这条 flush 只写在 BlackHoleLensRenderer.drawAfterComposite 的 finally 里，
            //    而克尔分支在上面就 return true 了 ⇒ **整条 flush 没机会执行** ⇒ AR 不画。
            //    放在分派器的 finally 里，两条路都会经过；
            //    flushAfterLens() 自己是幂等的（先 model = null 再画），所以回落时多调一次是空操作。
            try {
                com.shanhai.client.render.hostfx.HostFxGlassArDeferred.flushAfterLens();
            } catch (Throwable t) {
                ShanhaiMod.LOGGER.warn("[SHANHAI-BH] ar_flush_exception stage={} err={}", stage, t.toString());
            }
        }
        return BlackHoleLensRenderer.drawAfterComposite(stage, depthPreserved);
    }

    private static void noteLifecycle(int mode) {
        final boolean levelPresent = Minecraft.getInstance() != null && Minecraft.getInstance().level != null;
        final boolean levelJustLost = previousLevelPresent && !levelPresent;
        if (levelJustLost) {
            final boolean weWereKerr = previousEffectiveMode == BlackHoleModes.KERR;
            previousEffectiveMode = -1;
            previousLevelPresent = levelPresent;
            if (weWereKerr) {
                KerrLensRenderer.closeAll();           // 卸载：全关（含着色器程序）
                ShanhaiMod.LOGGER.info("[SHANHAI-BH] kerr_close reason=level_unload");
            }
            return;
        }
        previousLevelPresent = levelPresent;

        // 总开关关掉 = "关特效" ⇒ 二级释放（连程序一起关）；否则切走只需要一级释放
        if (!BlackHoleTuning.enabled() && previousEffectiveMode == BlackHoleModes.KERR) {
            KerrLensRenderer.closeAll();
            previousEffectiveMode = BlackHoleModes.OURS;
            ShanhaiMod.LOGGER.info("[SHANHAI-BH] kerr_close reason=disabled_by_switch");
            return;
        }
        if (mode == previousEffectiveMode) {
            return;
        }
        if (previousEffectiveMode == BlackHoleModes.KERR) {
            // 切走：只放靶子，留程序（切回来不重编译）
            KerrLensRenderer.releaseTargets();
            ShanhaiMod.LOGGER.info("[SHANHAI-BH] kerr_leave {}->{} note=已一级释放（FBO+纹理），着色器程序保留",
                    previousEffectiveMode, mode);
        }
        if (mode == BlackHoleModes.KERR) {
            KerrLensRenderer.reset();                  // 清失败闩：切回来重新试一次
            ShanhaiMod.LOGGER.info("[SHANHAI-BH] kerr_enter from={} mode={}（黑洞渲染=克尔）",
                    previousEffectiveMode, mode);
        }
        previousEffectiveMode = mode;
    }

    /** 只读读数（命令/日志用）。 */
    public static String describe() {
        return "mode=" + BlackHoleModes.name(BlackHoleModes.current())
                + " effective=" + BlackHoleModes.name(BlackHoleModes.effectiveMode())
                + " previous=" + (previousEffectiveMode < 0 ? "none" : BlackHoleModes.name(previousEffectiveMode))
                + " | " + KerrLensRenderer.statusLine();
    }
}
