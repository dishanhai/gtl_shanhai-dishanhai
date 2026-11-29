package com.shanhai.mixin.luck;

import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.inventory.EnchantmentMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

import java.util.List;

/**
 * {@code EnchantmentMenu} 上三个 <b>private</b> 成员的只读通道（附魔那条功能要用）。
 *
 * <p>为什么必须走 mixin 而不是反射：这三样每 tick 都被问（{@code slotsChanged} 里算书架等级、
 * 应用时读槽位、复核时调私有重算），反射每次都要查方法表，而且混淆后名字还会变。
 * mixin 的 {@code @Accessor}/{@code @Invoker} 由注解处理器走 refmap，生产环境同样有效。
 *
 * <pre>
 *   enchantSlots  Container             ← 附魔台那两格（0 = 物品，1 = 青金石）
 *   access        ContainerLevelAccess  ← 用它拿到 level + pos（书架等级/触发条件都要）
 *   seedSlot      DataSlot              ← 那个 enchantmentSeed 镜像槽（写种子后要让客户端也看到）
 *   getEnchantmentList  private 方法    ← 复核"真实 cost 下这一行到底出什么"（不自己造第二份）
 * </pre>
 */
@Mixin(EnchantmentMenu.class)
public interface ShanhaiEnchantMenuAccessor {

    @Accessor("enchantSlots")
    Container shanhai$enchantSlots();

    @Accessor("access")
    ContainerLevelAccess shanhai$access();

    @Accessor("enchantmentSeed")
    DataSlot shanhai$seedSlot();

    @Invoker("getEnchantmentList")
    List<EnchantmentInstance> shanhai$getEnchantmentList(ItemStack stack, int slot, int cost);
}
