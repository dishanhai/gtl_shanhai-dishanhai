package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.HitResult;

import java.util.List;

public class StellarTierBlock extends Block {
    public static final IntegerProperty TIER = IntegerProperty.create("stellar_tier", 1, 4);
    public static final String TIER_TOOLTIP_KEY = "gt_shanhai.star_lifter.evolution.tier";
    private static final String STATE_TAG = "BlockStateTag";

    public StellarTierBlock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(TIER, 1));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        super.createBlockStateDefinition(builder);
        builder.add(TIER);
    }

    @Override
    public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(TIER, itemTier(context.getItemInHand()));
    }

    @Override
    public ItemStack getCloneItemStack(BlockState state, HitResult target, BlockGetter level, BlockPos pos, Player player) {
        return stackForTier(state.getValue(TIER));
    }

    ItemStack stackForTier(int tier) {
        var stack = new ItemStack(this);
        if (tier > 1) stack.getOrCreateTagElement(STATE_TAG).putString(TIER.getName(), TIER.getName(tier));
        return stack;
    }

    @Override
    public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        super.appendHoverText(stack, level, tooltip, flag);
        tooltip.add(Component.translatable("gt_shanhai.star_lifter.dossier.eyebrow"));
        tooltip.add(Component.translatable(dossierKey() + "overview"));
        tooltip.add(Component.translatable(TIER_TOOLTIP_KEY, StellarMaterialTier.of(itemTier(stack)).title()));
    }

    public String dossierKey() {
        return getDescriptionId() + ".dossier.";
    }

    public static int itemTier(ItemStack stack) {
        var state = stack.getTagElement(STATE_TAG);
        return state == null ? 1 : TIER.getValue(state.getString(TIER.getName())).orElse(1);
    }
}
