package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.sh_better_ui.client.api.GraphicsApi;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_better_ui.client.gui.display.UiLayout.Horizontal;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyConstant;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@org.spongepowered.asm.mixin.Pseudo
@Mixin(targets = "com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementOutline", remap = false)
abstract class AnnouncementOutlineMixin {
    @Shadow @Final private UiScreen owner;
    @Shadow @Final private Bounds area;
    @Shadow private int first;
    @Shadow private int observed;

    @Unique private boolean gtShanhai$numbered;

    // Enter closes a compact picker before SHCLIB's final reveal(). The context is already
    // closed at that point, so compute the layout policy once while the screen is mounted.
    @Inject(method = "<init>", at = @At("RETURN"), require = 0)
    private void gtShanhai$measure(CallbackInfo ci) {
        gtShanhai$numbered = AnnouncementEdition.owns(owner) && !owner.context().preferences().highContrast();
    }

    // The shared reader uses this same pitch for capacity, marker interpolation, pointer and keys.
    @ModifyConstant(method = {"capacity", "renderWidget", "m_87963_", "mouseClicked", "m_6375_"},
            constant = @Constant(intValue = 18), require = 0)
    private int gtShanhai$pitch(int original) {
        return gtShanhai$numbered ? Math.clamp(area.height() / 7, 18, 24) : original;
    }

    @ModifyConstant(method = {"renderWidget", "m_87963_"}, constant = @Constant(doubleValue = 18), require = 0)
    private double gtShanhai$markerPitch(double original) {
        return gtShanhai$pitch((int) original);
    }

    @WrapOperation(method = {"renderWidget", "m_87963_"}, at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_better_ui/client/api/GraphicsApi;drawText(Lnet/minecraft/client/gui/GuiGraphics;" +
            "Lnet/minecraft/client/gui/Font;Lnet/minecraft/network/chat/Component;" +
            "Lcom/dishanhai/sh_better_ui/client/gui/display/GraphicDisplayLayout$Bounds;" +
            "Lcom/dishanhai/sh_better_ui/client/gui/display/UiLayout$Horizontal;IZ" +
            "Lcom/dishanhai/sh_better_ui/client/gui/scaled/UiPreferences;)V"), require = 0)
    private void gtShanhai$entry(GraphicsApi api, GuiGraphics gui, Font font, Component label, Bounds row,
            Horizontal align, int color, boolean shadow, UiPreferences prefs, Operation<Void> draw) {
        if (!gtShanhai$numbered || area.width() < 80) {
            draw.call(api, gui, font, label, row, align, color, shadow, prefs);
            return;
        }
        int index = first + (row.y() - area.y()) / row.height();
        boolean active = index == Math.max(0, observed);
        int x = area.x() + 6;
        int left = Math.max(x + 18, row.x() + 9);
        if (active && observed < 0) gui.fill(area.x(), row.y() + 4, area.x() + 2, row.bottom() - 4, AnnouncementEdition.CLAY);
        String number = (index < 9 ? "0" : "") + (index + 1);
        gui.drawString(font, number, x, row.y() + (row.height() - font.lineHeight) / 2,
                active ? AnnouncementEdition.CLAY : 0xffafa99f, false);
        var text = new Bounds(left, row.y(), Math.max(1, row.right() - left), row.height());
        int ink = active ? AnnouncementEdition.INK : 0xffd9d4c9;
        if (text.height() >= font.lineHeight * 2 && font.width(label) > text.width()) {
            var lines = font.split(label, text.width());
            if (lines.size() == 2) {
                int y = text.y() + (text.height() - font.lineHeight * 2) / 2;
                gui.drawString(font, lines.getFirst(), left, y, ink, false);
                gui.drawString(font, lines.getLast(), left, y + font.lineHeight, ink, false);
                return;
            }
        }
        draw.call(api, gui, font, label, text, align, ink, shadow, prefs);
    }
}
