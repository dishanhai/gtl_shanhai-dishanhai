package com.shanhai.client.render.blackhole.kerr;

import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.opengl.GL11;

import java.io.IOException;

/**
 * 山海重构 · 克尔合成器程序（{@code shanhai:guixu_blackhole}）。
 *
 * <p>逐行对应上游 {@code BlackHoleLensRenderer.ExteriorShader}（他 <b>2499-2527</b> 行）。
 * 与上游的差别只有两处，都是<b>搬家</b>不是<b>改动</b>：
 * <ol>
 *   <li>类名 {@code ExteriorShader → KerrExteriorShader}、从 {@code BlackHoleLensRenderer} 的
 *       内部类提升为包内顶层类（{@code KerrRenderPass} 需要它的类型做参数）；</li>
 *   <li>构造器从 {@code private} 变包内可见（同一原因）；资源 id 由调用方给
 *       （我们的是 {@code shanhai:guixu_blackhole}）。</li>
 * </ol>
 *
 * <h2>🔴 {@link #apply()} 为什么要覆盖（这四条是踩过的坑，别删）</h2>
 * <ul>
 *   <li>{@code uTransferPass == 1}（footprint 转移那一遍）<b>必须关混合</b>：
 *       它写的是"射线足迹"数据，不是要贴到屏幕上的图像，混合会把它和上一遍的残留相加；</li>
 *   <li>其余各遍<b>必须</b>用 <b>{@code ONE / ONE_MINUS_SRC_ALPHA}</b>（预乘 alpha），
 *       <b>不是</b> JSON 里写的 {@code srcalpha / 1-srcalpha}。
 *       上游注释原文：<i>"BlendMode caches the first translucent mode after an opaque pass;
 *       caching premultiplied here makes position_tex overwrite the sun's additive factors next frame."</i>
 *       —— 也就是说这里若跟随 JSON，会把原版太阳的加性混合因子改掉（下一帧天空会变亮/变脏）；</li>
 *   <li>所以本类<b>不用</b> JSON 的 blend 段，而是在 {@code apply()} 里显式设一次
 *       （{@code ShaderInstance.apply()} 不会替你应用 JSON 的 blend，那要经过 RenderType 的
 *       {@code TransparencyStateShard}；我们这条是全屏三角形直绘，不走 RenderType）。</li>
 * </ul>
 */
final class KerrExteriorShader extends ShaderInstance {

    /** {@code KerrRenderPass} 用它区分"footprint 转移遍"与"上屏遍"（见类注释）。 */
    private int transferPass;

    KerrExteriorShader(ResourceLocation id) throws IOException {
        super(Minecraft.getInstance().getResourceManager(), id,
                com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION);
    }

    /** 上游 2502-2505：设 {@code uTransferPass} 并记住它（{@link #apply()} 要用）。 */
    void setTransferPass(int pass) {
        transferPass = pass;
        safeGetUniform("uTransferPass").set((float) pass);
    }

    /** 上游 2510-2512：{@code uSampleBackground}（1 = 采样主目标背景，0 = 只出黑洞本体）。 */
    void setSampleBackground(boolean sampleBackground) {
        safeGetUniform("uSampleBackground").set(sampleBackground ? 1.0F : 0.0F);
    }

    /** 上游 2514-2526，逐字一致（只把 GL 常量换成 {@code GL11.GL_*}）。 */
    @Override
    public void apply() {
        super.apply();
        if (transferPass == 1) {
            RenderSystem.disableBlend();
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
    }
}
