package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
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
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.List;

public final class MillenniumMiniatureBlock extends Block implements EntityBlock {
    public static final BooleanProperty DYNAMIC = BooleanProperty.create("dynamic");
    static final VoxelShape BASE = box(1, 0, 1, 15, 3, 15);
    static final VoxelShape OUTLINE = Shapes.or(BASE, box(6, 3, 6, 10, 4.5, 10),
            box(3, 4.5, 3, 13, 14.5, 13), box(0.4, 6.5, 0.4, 15.6, 12.5, 15.6));

    public MillenniumMiniatureBlock(Properties properties) {
        super(properties.noOcclusion().strength(0.7F).sound(SoundType.METAL));
        registerDefaultState(stateDefinition.any().setValue(DYNAMIC, true));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(DYNAMIC);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return DShanhaiBlocks.MILLENNIUM_MINIATURE_ENTITY.create(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
        if (!level.isClientSide && level.getBlockEntity(pos) instanceof MillenniumMiniatureBlockEntity model) {
            model.rebase(level.getGameTime(), false);
        }
    }

    @Override
    public InteractionResult use(BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
                                 BlockHitResult hit) {
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (player.isSpectator() || !level.mayInteract(player, pos) ||
                !(level.getBlockEntity(pos) instanceof MillenniumMiniatureBlockEntity model)) {
            return InteractionResult.FAIL;
        }
        BlockState next = state.cycle(DYNAMIC);
        if (!level.setBlock(pos, next, UPDATE_CLIENTS)) return InteractionResult.FAIL;
        model.rebase(level.getGameTime(), state.getValue(DYNAMIC));
        player.displayClientMessage(Component.translatable(next.getValue(DYNAMIC) ?
                "message.gt_shanhai.millennium_miniature.dynamic" : "message.gt_shanhai.millennium_miniature.static"), true);
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, BlockGetter level, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.gt_shanhai.millennium_miniature").withStyle(ChatFormatting.GRAY));
    }

    @Override
    public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return OUTLINE;
    }

    @Override
    public VoxelShape getCollisionShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return BASE;
    }
}
