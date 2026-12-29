package com.dishanhai.gt_shanhai.common.block;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

/** A display owns only its pedestal, selectable outline and playback state. */
public abstract class StellarMiniatureBlock extends Block implements EntityBlock {
    public static final BooleanProperty DYNAMIC = BooleanProperty.create("dynamic");
    public static final VoxelShape BASE = box(1, 0, 1, 15, 3, 15);
    private final VoxelShape outline;
    private final String key;

    protected StellarMiniatureBlock(Properties properties, VoxelShape outline, String id) {
        super(properties.noOcclusion().strength(0.7F).sound(SoundType.METAL));
        this.outline = outline;
        this.key = "gt_shanhai." + id;
        registerDefaultState(stateDefinition.any().setValue(DYNAMIC, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DYNAMIC);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof StellarMiniatureBlockEntity model) {
            model.rebase(level.getGameTime(), false);
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                 BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player.isSpectator() || !level.mayInteract(player, pos) ||
                !(level.getBlockEntity(pos) instanceof StellarMiniatureBlockEntity model)) {
            return InteractionResult.FAIL;
        }
        BlockState next = state.cycle(DYNAMIC);
        if (!level.setBlock(pos, next, UPDATE_CLIENTS)) return InteractionResult.FAIL;
        model.rebase(level.getGameTime(), state.getValue(DYNAMIC));
        player.displayClientMessage(Component.translatable(
                "message." + key + (next.getValue(DYNAMIC) ? ".dynamic" : ".static")), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip." + key).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return outline;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BASE;
    }
}
