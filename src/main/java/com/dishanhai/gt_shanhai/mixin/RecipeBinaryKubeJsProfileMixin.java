package com.dishanhai.gt_shanhai.mixin;

import com.dishanhai.gt_shanhai.common.recipe.ForgeRecipeBinaryLoader;
import com.dishanhai.gt_shanhai.common.recipe.RecipeBinaryProfile;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.latvian.mods.kubejs.event.EventHandler;
import dev.latvian.mods.kubejs.event.EventJS;
import dev.latvian.mods.kubejs.event.EventResult;
import dev.latvian.mods.kubejs.script.ScriptTypeHolder;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

@Pseudo
@Mixin(targets = "dev.latvian.mods.kubejs.recipe.RecipesEventJS", remap = false)
public abstract class RecipeBinaryKubeJsProfileMixin {
    @WrapOperation(method = "post", at = @At(value = "INVOKE", target = "Ldev/latvian/mods/kubejs/event/EventHandler;post(Ldev/latvian/mods/kubejs/script/ScriptTypeHolder;Ldev/latvian/mods/kubejs/event/EventJS;)Ldev/latvian/mods/kubejs/event/EventResult;"), remap = false, require = 0)
    private EventResult gtsh$recipes(EventHandler handler, ScriptTypeHolder type, EventJS event, Operation<EventResult> original) {
        if (!ForgeRecipeBinaryLoader.PROFILE) return original.call(handler, type, event);
        long started = System.nanoTime();
        try {
            return original.call(handler, type, event);
        } finally {
            RecipeBinaryProfile.SCRIPT_EVENT.finish(started);
        }
    }
}
