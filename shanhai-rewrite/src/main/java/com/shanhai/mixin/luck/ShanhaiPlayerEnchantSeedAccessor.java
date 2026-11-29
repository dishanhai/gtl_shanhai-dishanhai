package com.shanhai.mixin.luck;

import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/**
 * {@code Player#enchantmentSeed}（{@code protected int}，SRG {@code f_36081_}）的读写通道。
 *
 * <p>这是<b>整条附魔功能的唯一写点</b>：我们只写这一个 int，
 * 三行报价（{@code EnchantmentMenu:97}）与每行列表（{@code :196-197}）都由原版用它算出来。
 * 读它只是为了"失败时回滚成原值"。
 */
@Mixin(Player.class)
public interface ShanhaiPlayerEnchantSeedAccessor {

    @Accessor("enchantmentSeed")
    int shanhai$getEnchantSeed();

    @Accessor("enchantmentSeed")
    void shanhai$setEnchantSeed(int value);
}
