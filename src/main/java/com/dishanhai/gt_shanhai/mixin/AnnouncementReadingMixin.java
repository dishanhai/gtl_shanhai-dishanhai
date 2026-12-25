package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.gt_shanhai.client.gui.terminal.AnnouncementTypeface;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_better_ui.client.gui.scaled.DarkModeTheme;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.api.MaterialsApi;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@org.spongepowered.asm.mixin.Pseudo
@Mixin(targets = {"com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementText",
        "com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementOutline"}, remap = false)
abstract class AnnouncementReadingMixin {
    @Shadow(remap = false) @Final private UiScreen owner;
    @Shadow(remap = false) @Final private Bounds area;

    // Set the face and size before wrapping so hit tests, caret positions and search use the same advances.
    @ModifyArg(method = "layout", index = 0, at = @At(value = "INVOKE", ordinal = 0, target =
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementText;add(" +
            "Lnet/minecraft/network/chat/Component;FILcom/dishanhai/sh_better_ui/client/gui/display/GraphicIcon;" +
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementText$Tone;" +
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementText$Action;)V"), require = 0)
    private Component gtShanhai$heading(Component text) {
        if (!AnnouncementEdition.reader(owner) || owner.context().preferences().highContrast()) return text;
        return AnnouncementTypeface.heading(text).copy().withStyle(style -> style.withColor(AnnouncementEdition.INK & 0xffffff));
    }

    @ModifyVariable(method = "add", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 0)
    private float gtShanhai$typeScale(float scale, @Local(argsOnly = true) Component heading, @Local(argsOnly = true) int indent) {
        if (scale <= 1f || !AnnouncementEdition.reader(owner) || owner.context().preferences().highContrast()) return scale;
        int width = Math.max(1, Minecraft.getInstance().font.width(heading));
        float limit = (area.width() - 25 - indent) / (float) width;
        float preferred = scale > 1.3f ? (owner.height < 280 ? 1.75f : 2.34f) : scale > 1.2f ? 1.53f : scale;
        return Math.clamp(limit, 1f, preferred);
    }

    @WrapOperation(method = {"renderWidget", "m_87963_"}, at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_better_ui/client/gui/scaled/DarkModeTheme;dragHandle(Lnet/minecraft/client/gui/GuiGraphics;" +
            "IIIILcom/dishanhai/sh_better_ui/client/gui/scaled/DarkModeTheme$State;)V"), require = 0)
    private void gtShanhai$scrollbar(GuiGraphics gui, int x, int y, int width, int height,
                                     DarkModeTheme.State state, Operation<Void> draw) {
        if (!AnnouncementEdition.reader(owner) || state.highContrast()) {
            draw.call(gui, x, y, width, height, state);
            return;
        }
        int center = x + width / 2;
        int half = state.hover() > 0 || state.press() > 0 ? 2 : 1;
        gui.fill(center - half, y, center + half, y + height, half == 2 ? AnnouncementEdition.CLAY : 0xff928e82);
    }

    // Leave product names in the text stream without SHCLIB's automatic bitmap prefixes.
    @WrapOperation(method = "layout", at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementIcons;decorate(Lnet/minecraft/network/chat/Component;)Lnet/minecraft/network/chat/Component;"),
            require = 0)
    private Component gtShanhai$plainNames(Component text, Operation<Component> decorate) {
        if (AnnouncementEdition.reader(owner) && !text.getString().contains("<quote:")) return text;
        return decorate.call(text);
    }

    @WrapOperation(method = {"renderWidget", "m_87963_"}, at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_better_ui/client/api/MaterialsApi;roundedRect(Lnet/minecraft/client/gui/GuiGraphics;FFFFFFII)V"),
            require = 0)
    private void gtShanhai$focus(MaterialsApi materials, GuiGraphics gui, float x, float y, float width, float height,
            float radius, float stroke, int edge, int fill, Operation<Void> draw) {
        if (!AnnouncementEdition.reader(owner) || owner.context().preferences().highContrast()) {
            draw.call(materials, gui, x, y, width, height, radius, stroke, edge, fill);
        } else if (owner.getFocused() == (Object) this && Minecraft.getInstance().getLastInputType().isKeyboard()) {
            gui.fill((int) x, (int) y + 5, (int) x + 1, (int) (y + height) - 5, AnnouncementEdition.CLAY);
        }
    }

    // Keep the text scroll and the outline marker in sync with GTSH's own accessibility preference.
    @ModifyExpressionValue(method = {"renderWidget", "m_87963_"}, at = @At(value = "INVOKE",
            target = "Lcom/dishanhai/sh_better_ui/client/gui/scaled/UiPreferences;reducedMotion()Z"), require = 0)
    private boolean gtShanhai$reduceScroll(boolean reduced) {
        return AnnouncementEdition.reduceReaderMotion(owner, reduced);
    }

    // Only AnnouncementText builds rows. Change the measured row, not the glyph transform,
    // so selection, search, anchors and narration continue to refer to the same line.
    @ModifyConstant(method = "add", constant = @Constant(intValue = 3), require = 0)
    private int gtShanhai$leading(int gap) {
        return AnnouncementEdition.reader(owner) ? (owner.height < 280 ? 5 : 6) : gap;
    }
}
