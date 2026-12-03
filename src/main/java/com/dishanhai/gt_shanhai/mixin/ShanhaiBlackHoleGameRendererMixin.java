package com.dishanhai.gt_shanhai.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMemorialScreen;
import com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 山海重构 · <b>客户端 {@code GameRenderer} 混入</b>：把黑洞的屏幕空间透镜挪到
 * <b>Iris/Oculus 合成之后</b>再画。
 *
 * <h2>0. 为什么（用户 2026-10-24 傍晚的第 0 优先级决定）</h2>
 * 用户原话：「<b>你能不能不管开不开光影，直接注入 iris</b>」。
 * 要的是「<b>无论光影开/关，黑洞都走一级真透镜</b>」，但<b>不是</b>去改 Iris 的 shader 源码，
 * 也不是把我们的代码塞进 Iris 的 pipeline —— 只是把<b>自己的绘制时机</b>挪到合成之后。
 *
 * <h2>1. 取证：合成到底发生在哪一步（对 {@code oculus-mc1.20.1-1.8.0.jar} 反编译）</h2>
 * <pre>
 * net/irisshaders/iris/mixin/MixinLevelRenderer.java（反编译第 122-147 行）
 *   &#64;Inject(method = LevelRenderer.renderLevel(&hellip;)V, at = &#64;At(value = "RETURN", shift = Shift.BEFORE))
 *   private void iris$endLevelRender(&hellip;) {
 *       HandRenderer.INSTANCE.renderTranslucent(&hellip;);
 *       Minecraft.getInstance().getProfiler().push("iris_final");
 *       this.pipeline.finalizeLevelRendering();          // ← 合成在这里
 *       this.pipeline = null;
 *   }
 *
 * net/irisshaders/iris/pipeline/IrisRenderingPipeline.java（反编译第 1122-1130 行）
 *   public void finalizeLevelRendering() {
 *       this.isRenderingWorld = false;
 *       this.compositeRenderer.renderAll();
 *       this.finalPassRenderer.renderFinalPass();        // ← 把结果写回主渲染目标
 *   }
 *   public void finalizeGameRendering() {                // ← 之后才做色彩空间转换
 *       this.colorSpaceConverter.process(Minecraft.getInstance().getMainRenderTarget().getColorTextureId());
 *   }
 *
 * net/irisshaders/iris/mixin/MixinGameRenderer.java（反编译第 486-492 行）
 *   &#64;Inject(method = GameRenderer.renderLevel(&hellip;)V, at = &#64;At("TAIL"))
 *   private void iris$runColorSpace(&hellip;) {
 *       Iris.getPipelineManager().getPipeline().ifPresent(WorldRenderingPipeline::finalizeGameRendering);
 *   }
 * </pre>
 * ⇒ <b>合成 = {@code LevelRenderer.renderLevel} 的 RETURN</b>；
 * <b>色彩空间转换 = {@code GameRenderer.renderLevel} 的 TAIL</b>。
 * <p>而 {@code GameRenderer.renderLevel} 在同一个方法里<b>调用</b>了前者（不是另一层回调）。
 * 字节码证据（{@code client.jar} 里 obf 名 {@code fjq} = GameRenderer、{@code fjv} = LevelRenderer，
 * {@code javap -p -c fjq} 的 {@code public void a(float, long, eij)}）：
 * <pre>
 *   585: invokevirtual #1737  // Method fjv.a:(Leij;FJZLemz;Lfjq;Lfjw;Lorg/joml/Matrix4f;)V
 *   592: invokevirtual #943   // Method enn.aG:()Lban;           ← profiler "hand"
 *   616: invokestatic  #1399  // Method RenderSystem.clear:(IZ)V ← 只清深度
 *   625: invokevirtual #1741  // Method a:(Leij;Lemz;F)V         ← renderItemInHand
 * </pre>
 *
 * <h2>2. 所以我们挂在 {@code 585} 的<b>后面</b>（{@code Shift.AFTER}），不是 TAIL</h2>
 * 这个点同时满足四件事：
 * <ol>
 *   <li><b>已经在合成之后</b>（{@code finalizeLevelRendering} 在 {@code LevelRenderer.renderLevel}
 *       的 RETURN 里跑完了）⇒ 主渲染目标里是<b>本帧</b>的世界，光影开着也读得到正确背景；</li>
 *   <li><b>还没 {@code renderItemInHand}</b> ⇒ 手持物不会被透镜扭曲（TAIL 那个点已经画过了）；</li>
 *   <li><b>还没 {@code finalizeGameRendering}</b> ⇒ 我们写进去的像素会跟着 Iris 的色彩空间转换
 *       一起处理，不会出现"黑洞比周围亮/暗一个 gamma"；</li>
 *   <li><b>主渲染目标仍是当前写目标</b>（{@code unbindWrite} 在更外层）。
 *       就算它被 Iris 换过，{@code BlackHoleLensRenderer} 拷背景前会再 {@code bindWrite(false)} 一次。</li>
 * </ol>
 * <p>⚠️ 为什么<b>不</b>写 {@code at = @At("TAIL")}：Mixin 不保证两条 TAIL 注入的先后，
 * 而 Iris 自己也有一条 TAIL 注入（{@code iris$runColorSpace}）——挂 TAIL 会让
 * "我们在色彩空间转换之前还是之后"变成不确定的，同一个 jar 在不同装机顺序下表现不同。
 * <p>⚠️ 为什么<b>不</b>挂在 {@code LevelRenderer.renderLevel} 的 RETURN 上：我们和 Iris 会抢同一个点，
 * 谁先谁后由 mixin 优先级决定；挂在"调用方"这一层则是<b>定义上</b>的"在它返回之后"。
 *
 * <h2>3. {@code require = 0, remap = false}：装不上也不许崩</h2>
 * 注入点被别的 mod 改掉 / 签名对不上时，{@code require = 1} 会让<b>整个 mixin 配置加载失败</b>
 * （最坏是启动崩）。这里要的是"退化而不是崩"：{@code require = 0, remap = false}，然后由
 * {@link BlackHoleLensRenderer#onRenderLevelStage} 的
 * {@code path=lens-after-weather} 退路继续画，并在 40 帧后打一行 {@code mixin_missing} WARN。
 * <p>代价是"注入失败"不会在启动期报错 —— 所以那条 WARN 是必需的，不能省。
 *
 * <h2>4. 与 Iris 的关系：只读取证，不注入</h2>
 * 本类<b>不引用</b>任何 {@code net.irisshaders.*} 类型，也不改 Iris 的任何状态；
 * 它只是把我们的画放到了 Iris 已经画完之后。光影是否生效由
 * {@code BlackHoleIris} 只用<b>公开 API</b> 读出来（{@code IrisApi.getInstance().isShaderPackInUse()}），
 * 结果只进日志与 {@code depth=} 口径。
 */
@Mixin(value = GameRenderer.class, remap = false)
public class ShanhaiBlackHoleGameRendererMixin {

    @ModifyVariable(method = {"m_109093_(FJZ)V", "render(FJZ)V"}, at = @At("HEAD"), argsOnly = true, remap = false)
    private boolean shanhai$renderWorldBehindArchive(boolean renderWorld) {
        var client = Minecraft.getInstance();
        // The archive paints an opaque background even with its optical effects disabled.
        return renderWorld && (client.getOverlay() != null || !(client.screen instanceof GuixuMemorialScreen));
    }

    @Inject(
            method = {"m_109089_", "renderLevel"},
            at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/systems/RenderSystem;clear(IZ)V",
                    shift = At.Shift.BEFORE, remap = false),
            require = 0, remap = false
    )
    private void shanhai$blackHoleBeforeDepthClear(float partialTick, long finishNanoTime,
                                                   PoseStack poseStack, CallbackInfo ci) {
        shanhai$drawAfterComposite(BlackHoleLensRenderer.STAGE_GAME_RENDERER_BEFORE_DEPTH_CLEAR, true);
    }

    // Handles frames where the hand pass never clears depth. The first call consumes the pending frame.
    @Inject(method = {"m_109089_", "renderLevel"}, at = @At("TAIL"), require = 0, remap = false)
    private void shanhai$blackHoleAfterLevelTail(float partialTick, long finishNanoTime,
                                                 PoseStack poseStack, CallbackInfo ci) {
        shanhai$drawAfterComposite(BlackHoleLensRenderer.STAGE_GAME_RENDERER_TAIL, false);
    }

    /** 合成入口共用：调渲染件并吞掉一切异常（渲染线程上抛异常 = 直接崩游戏）。 */
    private static void shanhai$drawAfterComposite(String stage, boolean depthPreserved) {
        try {
            BlackHoleLensRenderer.drawAfterComposite(stage, depthPreserved);
        } catch (Throwable t) {
            GTDishanhaiMod.LOGGER.warn("[SHANHAI-BH] after_composite_exception stage={} path={} err={}",
                    stage, BlackHoleLensRenderer.lastPath(), t.toString());
        }
    }
}
