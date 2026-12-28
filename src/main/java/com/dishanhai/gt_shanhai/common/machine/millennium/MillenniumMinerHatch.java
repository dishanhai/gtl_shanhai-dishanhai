package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.item.DShanhaiItems;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.time.ShanhaiClockHooks;
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.IMachineBlock;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.IInteractedMachine;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.trait.IRecipeHandlerTrait;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/** Separate front-side GT receiver. Neither power nor installed boards are production recipe inputs. */
public final class MillenniumMinerHatch extends EnergyHatchPartMachine implements IInteractedMachine, IMachineLife {
    public static final int BOARD_SLOTS = 4;
    private static final String TEXT = "gt_shanhai.millennium_miner_hatch.";
    private final Rack rack = new Rack();

    public MillenniumMinerHatch(IMachineBlockEntity holder) {
        super(holder, GTValues.OpV, IO.IN, 1);
    }

    // Neither installed boards nor stored power may be restored by a copied BlockEntityTag.
    static final class HatchItem extends MetaMachineItem {
        HatchItem(IMachineBlock block, Item.Properties properties) { super(block, properties); }

        @Override protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, @Nullable Player player,
                                                               ItemStack stack, BlockState state) {
            return false;
        }
    }

    @Override public boolean canShared() { return false; }
    @Override public boolean replacePartModelWhenFormed() { return false; }
    @Override public List<IRecipeHandlerTrait> getRecipeHandlers() { return List.of(); }

    public int boards() { return rack.boards.size(); }

    public long storedEU() {
        long stored = energyContainer.getEnergyStored();
        return isWorkingEnabled() && stored >= 0 && stored <= energyContainer.getEnergyCapacity() ? stored : 0;
    }

    /** Called on the server thread after reserving this tick's CWU. Never debit a partial request. */
    public boolean consumeEU(long amount) {
        if (!(getLevel() instanceof ServerLevel) || isInValid() || !isFormed() || !ReplaySaveGuard.allowsMutation()) {
            return false;
        }
        long available = storedEU();
        if (amount <= 0 || amount > available) return false;
        energyContainer.setEnergyStored(available - amount);
        markDirty();
        return true;
    }

    @Override
    public InteractionResult onUse(BlockState state, Level level, BlockPos pos, Player player,
                                   InteractionHand hand, BlockHitResult hit) {
        if (hand != InteractionHand.MAIN_HAND || player.isSpectator()) return InteractionResult.PASS;
        var stack = player.getItemInHand(hand);
        var board = DShanhaiItems.MILLENNIUM_MINER_BOARD.get();
        if (!stack.isEmpty() && !stack.is(board)) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer server)) return InteractionResult.FAIL;
        if (!ReplaySaveGuard.allowsMutation()) {
            player.displayClientMessage(Component.translatable("gt_shanhai.star_lifter.terminal.action.replay_locked"), true);
        } else if (!canEdit(server) || !player.mayUseItemAt(pos, hit.getDirection(), stack)) {
            player.displayClientMessage(Component.translatable(TEXT + "denied"), true);
        } else if (stack.isEmpty()) {
            var removed = rack.take();
            if (removed.isEmpty()) player.displayClientMessage(Component.translatable(TEXT + "empty"), true);
            else {
                player.setItemInHand(hand, removed);
                changed(player);
            }
        } else if (rack.install(stack, board)) {
            changed(player);
        } else {
            player.displayClientMessage(Component.translatable(TEXT + "full"), true);
        }
        return InteractionResult.CONSUME;
    }

    private void changed(Player player) {
        markDirty();
        player.displayClientMessage(Component.translatable(TEXT + "installed", boards()), true);
    }

    private boolean canEdit(ServerPlayer player) {
        var level = player.serverLevel();
        if (level != getLevel() || controllerPositions.size() != 1 || !MachineEditAccess.allowed(player, getPos())) {
            return false;
        }
        var host = controllerPositions.iterator().next();
        return level.hasChunkAt(host) && MetaMachine.getMachine(level, host) instanceof MillenniumControllerMachine machine
                && machine.isFormed() && machine.canSchedule(player);
    }

    @Override public void onMachineRemoved() {
        if (!(getLevel() instanceof ServerLevel level) || ShanhaiClockHooks.inReplayWrite()) return;
        while (!rack.boards.isEmpty()) Block.popResource(level, getPos(), rack.take());
    }

    @Override public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        rack.save(tag, forDrop);
    }

    @Override public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        rack.load(tag, DShanhaiItems.MILLENNIUM_MINER_BOARD.get());
    }

    // Private physical inventory. No Forge item handler, no inventory transfer via the dropped block.
    static final class Rack {
        private static final String KEY = "MillenniumMiningBoards";
        private final List<ItemStack> boards = new ArrayList<>(BOARD_SLOTS);

        boolean install(ItemStack held, Item board) {
            if (held.isEmpty() || !held.is(board) || boards.size() >= BOARD_SLOTS) return false;
            boards.add(held.split(1));
            return true;
        }

        ItemStack take() { return boards.isEmpty() ? ItemStack.EMPTY : boards.removeLast(); }

        void save(CompoundTag tag, boolean forDrop) {
            tag.remove(KEY);
            if (forDrop || boards.isEmpty()) return;
            var list = new ListTag();
            for (var board : boards) list.add(board.save(new CompoundTag()));
            tag.put(KEY, list);
        }

        void load(CompoundTag tag, Item board) {
            boards.clear();
            var list = tag.getList(KEY, Tag.TAG_COMPOUND);
            for (int i = 0; i < Math.min(BOARD_SLOTS, list.size()); i++) {
                var stack = ItemStack.of(list.getCompound(i));
                if (stack.getCount() == 1 && stack.is(board)) boards.add(stack);
            }
        }
    }
}
