package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.gui.AnnouncementEdition;
import com.dishanhai.gt_shanhai.client.gui.AnnouncementLayout;
import com.dishanhai.gt_shanhai.client.gui.AnnouncementPrint;
import com.dishanhai.gt_shanhai.client.gui.terminal.AnnouncementTypeface;
import com.dishanhai.sh_better_ui.client.api.UiFrame;
import com.dishanhai.sh_better_ui.client.api.UiScreen;
import com.dishanhai.sh_better_ui.client.gui.display.GraphicDisplayLayout.Bounds;
import com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementCatalog;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "com.dishanhai.sh_common_lib.api.client.announcement.FullscreenAnnouncements$AnnouncementPage", remap = false)
abstract class AnnouncementPageMixin {
    @Shadow private boolean english;
    @Shadow @Final private AnnouncementCatalog.Document document;
    @Unique private Component gtShanhai$display;
    @Unique private Component gtShanhai$subtitle;

    @Inject(method = "layout", at = @At("RETURN"), require = 0)
    private void gtShanhai$typeset(UiScreen screen, CallbackInfo ci) {
        if (!AnnouncementEdition.reader(screen)) return;
        String sourceTitle = document.title(english);
        Component heading = sourceTitle.isBlank() ? screen.getTitle() : Component.literal(sourceTitle);
        String title = heading.getString();
        int split = title.startsWith("GTSH ") ? title.indexOf(' ', 5) : -1;
        gtShanhai$display = AnnouncementTypeface.heading(split > 5 ? Component.literal(title.substring(0, split)) : heading);
        gtShanhai$subtitle = split > 5 ? AnnouncementTypeface.heading(Component.literal(title.substring(split + 1))) : null;
    }

    @Inject(method = "layout", at = @At("HEAD"), require = 0)
    private void gtShanhai$prepareReader(UiScreen screen, CallbackInfo ci) {
        AnnouncementEdition.prepare(screen, document);
    }

    // Change the areas before SHCLIB wraps any lines or computes the scroll range.
    @ModifyArg(method = "layout", at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementText;<init>(" +
            "Lcom/dishanhai/sh_better_ui/client/api/UiScreen;" +
            "Lcom/dishanhai/sh_better_ui/client/gui/display/GraphicDisplayLayout$Bounds;" +
            "Lnet/minecraft/network/chat/Component;Ljava/lang/String;Z" +
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementText;" +
            "Ljava/util/function/Supplier;Ljava/util/function/Predicate;)V"), index = 1, require = 0)
    private Bounds gtShanhai$body(Bounds area, @Local(argsOnly = true) UiScreen screen) {
        var layout = AnnouncementLayout.forReader(screen);
        return layout == null ? area : layout.body(area);
    }

    @ModifyArg(method = "layout", at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_common_lib/api/client/announcement/AnnouncementOutline;<init>(" +
            "Lcom/dishanhai/sh_better_ui/client/api/UiScreen;" +
            "Lcom/dishanhai/sh_better_ui/client/gui/display/GraphicDisplayLayout$Bounds;" +
            "Ljava/util/List;Ljava/util/function/IntSupplier;Ljava/util/function/Consumer;)V"), index = 1, require = 0)
    private Bounds gtShanhai$outline(Bounds area, @Local(argsOnly = true) UiScreen screen) {
        var layout = AnnouncementLayout.forReader(screen);
        return layout == null ? area : layout.outline(area);
    }

    @WrapOperation(method = "render", at = @At(value = "INVOKE", target =
            "Lcom/dishanhai/sh_better_ui/client/api/UiFrame;clipped(Lcom/dishanhai/sh_better_ui/client/gui/display/GraphicDisplayLayout$Bounds;Ljava/lang/Runnable;)V"), require = 0)
    private void gtShanhai$headline(UiFrame frame, Bounds area, Runnable draw, Operation<Void> original, UiScreen page) {
        if (!AnnouncementEdition.reader(page) || frame.preferences().highContrast() || gtShanhai$display == null) {
            original.call(frame, area, draw);
            return;
        }
        var font = Minecraft.getInstance().font;
        int left = area.x() + (area.width() >= 436 ? 7 : 0);
        int lift = Math.clamp((area.y() - 16) * 3 / 4, 0, 20);
        int center = area.y() + area.height() / 2 - lift;
        int width = font.width(gtShanhai$display);
        int subWidth = gtShanhai$subtitle == null ? 0 : font.width(gtShanhai$subtitle);
        int size = area.width() >= 436 ? 22 : 16;
        float room = area.width() * .49f - size - 6 - (subWidth > 0 ? 20 : 0);
        float scale = Math.clamp(room / Math.max(1, width + subWidth * .64f), 1f, 2.1f);
        frame.clipped(new Bounds(area.x(), area.y() - lift, area.width(), area.height()), () -> {
            int x = left;
            if (AnnouncementPrint.stamp(page, frame.graphics(), x, center - size / 2, size, frame.preferences())) x += size + 6;
            frame.drawScaledText(font, gtShanhai$display, x, center - Math.round(4.5f * scale), AnnouncementEdition.INK, scale);
            if (subWidth > 0) {
                int line = x + Math.round(width * scale) + 9;
                frame.graphics().fill(line, center - 6, line + 1, center + 6, 0x99e9d3ae);
                float small = Math.max(1f, scale * .64f);
                frame.drawScaledText(font, gtShanhai$subtitle, line + 10, center - Math.round(4.5f * small), AnnouncementEdition.INK, small);
            }
        });
    }
}
