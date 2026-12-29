package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.client.ftbq.QuestMarkdown;

import dev.ftb.mods.ftbquests.quest.Quest;
import net.minecraft.network.chat.Component;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import java.util.function.Function;

@Mixin(value = Quest.class, remap = false)
public abstract class FtbQuestMarkdownMixin {
    // FTBQ 2001.4.22 caches this map's result and invalidates it when the raw description changes.
    @ModifyArg(method = "getDescription", at = @At(value = "INVOKE",
            target = "Ljava/util/stream/Stream;map(Ljava/util/function/Function;)Ljava/util/stream/Stream;"), index = 0)
    private Function<String, Component> shanhai$description(Function<String, Component> original) {
        return QuestMarkdown.appliesTo((Quest) (Object) this)
                ? raw -> QuestMarkdown.parse(raw, original) : original;
    }
}
