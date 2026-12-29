package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.ftbq.QuestMarkdown;
import com.dishanhai.gt_shanhai.client.ftbq.SponsorWallButton;

import dev.ftb.mods.ftblibrary.icon.Color4I;
import dev.ftb.mods.ftblibrary.ui.BlankPanel;
import dev.ftb.mods.ftbquests.client.gui.quests.ViewQuestPanel;
import dev.ftb.mods.ftbquests.quest.Quest;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = ViewQuestPanel.class, remap = false)
public abstract class FtbQuestReadingMixin {
    @Shadow private Quest quest;
    @Shadow private BlankPanel panelText;

    // Only insert the local action while FTBQ is actually showing this quest's description.
    @Inject(method = "addDescriptionText", at = @At("HEAD"))
    private void shanhai$addSponsorWall(CallbackInfo ci) {
        if (QuestMarkdown.appliesTo(quest) && quest.getId() == 0x4A499BD498AD812EL) {
            panelText.add(new SponsorWallButton(panelText));
        }
    }

    @Inject(method = "addWidgets", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftbquests/quest/Quest;getSubtitle()Lnet/minecraft/network/chat/Component;"))
    private void shanhai$inset(CallbackInfo ci) {
        if (QuestMarkdown.appliesTo(quest) && panelText.width >= 240) {
            panelText.setPosAndSize(panelText.posX + 6, panelText.posY, panelText.width - 12, panelText.height);
        }
    }

    // Separate adjacent paragraph widgets. Keep the native wrapped line height for link hit testing.
    @ModifyArg(method = "addWidgets", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftblibrary/ui/WidgetLayout$Vertical;<init>(III)V"), index = 1)
    private int shanhai$paragraphGap(int spacing) {
        return QuestMarkdown.appliesTo(quest) ? 3 : spacing;
    }

    @ModifyArg(method = "addWidgets", at = @At(value = "INVOKE",
            target = "Ldev/ftb/mods/ftblibrary/ui/TextField;setColor(Ldev/ftb/mods/ftblibrary/icon/Color4I;)Ldev/ftb/mods/ftblibrary/ui/TextField;",
            ordinal = 0), index = 0)
    private Color4I shanhai$taskHeading(Color4I original) {
        return QuestMarkdown.appliesTo(quest) ? Color4I.rgb(0x9ECFFF) : original;
    }
}
