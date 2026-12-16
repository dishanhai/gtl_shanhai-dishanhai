package com.dishanhai.gt_shanhai.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import dev.latvian.mods.kubejs.core.EntityKJS;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.fml.ModList;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;

/** Keep the pack's armor-granted speed when the trinket has no flight to revoke. */
@Pseudo
@Mixin(targets = "com.rlcyyg1108.omnitrinket.feature.impl.FlightEvents", remap = false)
public abstract class OmniTrinketArmorFlightMixin {
    // OmniTrinket 0.0.2 compares speed against vanilla even when no trinket is
    // equipped. Its actual revoke clears mayfly before this comparison. Leave
    // that path, its settings sync, and the equipped speed controller intact.
    @ModifyExpressionValue(
            method = "revoke(Lnet/minecraft/world/entity/player/Player;Lcom/rlcyyg1108/omnitrinket/setting/PlayerSettings;)V",
            at = @At(value = "INVOKE", target = "Ljava/lang/Math;abs(F)F", ordinal = 0),
            remap = false, require = 0)
    private static float gtsh$keepArmorSpeed(float difference, Player player) {
        if (difference == 0 || !player.getAbilities().mayfly || player.isCreative() || player.isSpectator()) {
            return difference;
        }
        if (ModList.get().isLoaded("kubejs") && (Object) player instanceof EntityKJS kjs) {
            var state = kjs.kjs$getRawPersistentData();
            if (state != null && state.getInt("fly") == 1 && state.getInt("fspeed") > 1) return 0;
        }
        return difference;
    }
}
