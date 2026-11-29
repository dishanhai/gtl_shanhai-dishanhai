package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Shared presentation of a real tier, or a tier explicitly selected by a preview. */
public enum StellarMaterialTier {
    STELLAR(0x53c3e8), GRAVITATIONAL(0x54ded4), SPACETIME(0xa492ff), IMAGINARY(0xffe7aa);

    private static final StellarMaterialTier[] TIERS = values();
    public final int color;

    StellarMaterialTier(int color) { this.color = color; }

    public static StellarMaterialTier of(int tier) { return TIERS[Math.clamp(tier, 1, TIERS.length) - 1]; }
    public int tier() { return ordinal() + 1; }

    public Component title() {
        return Component.translatable("gt_shanhai.star_lifter.material." + tier()).withStyle(style -> style.withColor(color));
    }

    public ItemStack model(StellarTierBlock sample) { return sample.stackForTier(tier()); }
}
