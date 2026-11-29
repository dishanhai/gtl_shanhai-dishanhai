package com.shanhai.mixin;

import com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget;

import net.minecraft.client.gui.components.EditBox;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * <b>让 LDLib 的输入框「永远同步显示值」，从而让 gtlcore 那个会吞同步的 mixin 彻底不生效。</b>
 *
 * <h2>为什么要写这一刀（用户原话：「把所有山海 mod 的输入框对 gtlcore 那条 mixin 全部无效化」）</h2>
 * gtlcore 1.2.3.3-fix4 新增了
 * {@code org.gtlcore.gtlcore.mixin.ldlib.gui.widget.TextFieldWidgetMixin}，它在
 * {@code TextFieldWidget#setCurrentString} 的 <b>HEAD</b> 处注入并 {@code cancel()}，条件是 {@code isFocus()}：
 * <pre>
 *   if (isFocus()) { currentString = newText; cir.setReturnValue(this); return; }   // ← 吞
 * </pre>
 * ⇒ 被 cancel 之后，LDLib 原本那句 {@code EditBox.setValue(...)} <b>整段不执行</b>，
 * 于是出现「框里留着上一个格/上一处的字、内部值已经正确」的假象（用户说的"虚拟的数字"），
 * 而且两侧值从此一致 ⇒ 服务端再也不推 ⇒ <b>永久卡住</b>。
 * 它影响的不只是配方编辑器的数量框 —— <b>山海所有用 LDLib 输入框的界面</b>都会中招
 * （用户明确说过「这个输入框的bug在我们改字体那里也会出现」）。
 *
 * <h2>这一刀怎么做到"无效化"</h2>
 * 运行期是<b>无法移除</b>已经织入字节码的 mixin。但可以让它<b>永远执行不到</b>：
 * 我们在同一方法的 <b>HEAD</b> 处注入、并且 {@code priority = 900}
 * （Mixin 官方文档：<i>lower priority mixins being applied first</i> ⇒ 排在 gtlcore 的默认 1000 之前），
 * 自己把正确的行为完整做一遍后 {@code setReturnValue} 提前返回
 * ⇒ 方法体后面那些指令（含 gtlcore 的注入点）<b>一条都不会执行</b>。
 *
 * <h2>🔴 2026-11-29 修：第一版<b>整个类被 Mixin 拒收</b>，功能是摆设</h2>
 * 实机日志原文（用户报「你反 gtlcore 的注入一点效果都没有」，这是取证结果）：
 * <pre>
 *   WARN [mixin/]: Mixin apply failed shanhai.ldlib.mixin.json:ShanhaiTextFieldAlwaysSyncMixin
 *     -> com.lowdragmc.lowdraglib.gui.widget.TextFieldWidget:
 *     InvalidMixinException @Shadow method isRemote in … was not located in the target class
 * </pre>
 * 两个错，任一个都足以让整类作废：
 * <ol>
 *   <li>{@code @Shadow isRemote()} <b>根本定位不到</b> —— 它不是 {@code TextFieldWidget} 自己声明的方法。</li>
 *   <li>{@code @Shadow} 上<b>没有 {@code remap = false}</b> —— LDLib 不在 MC 映射里，
 *       Mixin 会按 MC 映射去查这些成员，必然查不到。</li>
 * </ol>
 * ⇒ 现在的做法：<b>不再 shadow {@code isRemote()}</b>，改用 {@code textField != null} 判断
 * （服务端本来就没有 EditBox）—— 少一个 Shadow 就少一个失败点；
 * 并且类级与每个 {@code @Shadow} 上都显式写 {@code remap = false}。
 *
 * <h2>「正确行为」就是 LDLib 原样（javap 偏移 0-41 逐条对照）</h2>
 * <pre>
 *   currentString = newValue.toString();
 *   if (isRemote()) {                                  // 客户端那一侧
 *       if (!textField.getValue().equals(newValue))
 *           textField.setValue(newValue.toString());
 *   }
 *   return this;
 * </pre>
 * ⇒ <b>唯一删掉的就是"看焦点"这一步</b> —— 而那一步只存在于 gtlcore 的 mixin 里，不是 LDLib 的行为。
 * 也就是说：<b>我们恢复的是上游原本的语义，不是发明新行为。</b>
 *
 * <p>⚠️ 本类必须 {@code abstract}（{@code @Shadow} 的要求）。Mixin 类不会被实例化，这不影响功能。
 * <p>⚠️ 包名务必是 {@code com.lowdragmc.lowdraglib}（<b>不是</b> {@code com.lowdragmc.lowdragmc.lowdraglib}）。
 */
@Mixin(value = TextFieldWidget.class, priority = 900, remap = false)
public abstract class ShanhaiTextFieldAlwaysSyncMixin {

    /** LDLib 自己的字段：当前字符串（{@code protected String currentString}，javap 实证）。 */
    @Shadow(remap = false)
    protected String currentString;

    /** LDLib 内部真正的输入框（{@code protected EditBox textField}，javap 实证）。服务端为 null。 */
    @Shadow(remap = false)
    protected EditBox textField;

    /**
     * 抢在 gtlcore 那个 mixin 之前，把 {@code setCurrentString} 正确实现并提前返回。
     *
     * @param newValue 新值（LDLib 的签名是 {@code Object}，不是 {@code String}）
     * @param cir      mixin 回调：{@code setReturnValue} 之后原方法体不再执行
     */
    @Inject(method = "setCurrentString", at = @At("HEAD"), cancellable = true, remap = false)
    private void shanhai$alwaysSyncCurrentString(final Object newValue,
                                                 final CallbackInfoReturnable<TextFieldWidget> cir) {
        try {
            // 与 LDLib 原实现逐条一致（它直接用 newValue.toString()；这里用 String.valueOf 免 NPE）
            final String text = String.valueOf(newValue);
            this.currentString = text;
            // 🔴 用 textField != null 代替 isRemote()：服务端没有 EditBox，客户端有；
            //    这样既保住语义，又不用去 Shadow 一个定位不到的父类方法。
            final EditBox box = this.textField;
            if (box != null && !box.getValue().equals(text)) {
                box.setValue(text);
            }
        } catch (Throwable ignored) {
            // 任何意外都不许把界面打断：退回"不接管"，让原方法体（以及 gtlcore 的注入）照常跑
            return;
        }
        cir.setReturnValue((TextFieldWidget) (Object) this);
    }
}
