package com.dishanhai.gt_shanhai.common.item;

import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearchHatch;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTransmitter;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTransmitter.Address;
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class MillenniumComputationTunerItem extends Item {
    private static final String SOURCE = "MillenniumSource";
    private static final String TEXT = "gt_shanhai.item.millennium_computation_tuner.";

    public MillenniumComputationTunerItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        if (player == null || player.isSpectator()) return InteractionResult.PASS;
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var target = MetaMachine.getMachine(level, pos);
        if (!(target instanceof MillenniumTransmitter || target instanceof MillenniumResearchHatch)) {
            return InteractionResult.PASS;
        }
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        if (!ReplaySaveGuard.allowsMutation()) {
            player.displayClientMessage(Component.translatable("gt_shanhai.star_lifter.terminal.action.replay_locked"), true);
        } else if (!MachineEditAccess.allowed(serverPlayer, pos)
                || !player.mayUseItemAt(pos, context.getClickedFace(), stack)) {
            player.displayClientMessage(Component.translatable(TEXT + "denied"), true);
        } else if (target instanceof MillenniumTransmitter transmitter) {
            if (player.isShiftKeyDown()) {
                stack.removeTagKey(SOURCE);
                player.displayClientMessage(Component.translatable(TEXT + "cleared"), true);
            } else {
                var source = transmitter.address();
                stack.getOrCreateTag().put(SOURCE, source.save());
                player.displayClientMessage(description(source), true);
            }
        } else if (target instanceof MillenniumResearchHatch receiver) {
            String result = configure(serverPlayer, receiver, stack);
            player.displayClientMessage(Component.translatable(TEXT + result), true);
        }
        return InteractionResult.CONSUME;
    }

    private static String configure(ServerPlayer player, MillenniumResearchHatch receiver, ItemStack stack) {
        if (player.isShiftKeyDown()) {
            return receiver.unbind() ? "unlinked" : "not_linked";
        }
        if (receiver.hasInvalidLink()) return "invalid_link";
        if (receiver.isBound()) return "occupied";
        var source = Address.read(stack.getTagElement(SOURCE));
        if (source == null) return "select_first";
        var level = player.serverLevel();
        if (!level.dimension().location().equals(source.dimension())) return "dimension";
        var transmitter = source.resolve(level);
        if (transmitter == null) return "unavailable";
        if (!MachineEditAccess.allowed(player, source.pos())) return "denied";
        receiver.bind(transmitter);
        stack.removeTagKey(SOURCE);
        return "linked";
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable(TEXT + "use").withStyle(ChatFormatting.AQUA));
        lines.add(Component.translatable(TEXT + "range").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(TEXT + "reset").withStyle(ChatFormatting.GRAY));
        lines.add(Component.translatable(TEXT + "clear").withStyle(ChatFormatting.GRAY));
        var source = Address.read(stack.getTagElement(SOURCE));
        if (source != null) lines.add(description(source).withStyle(ChatFormatting.GOLD));
    }

    private static MutableComponent description(Address source) {
        return Component.translatable(TEXT + "selected", source.dimension().toString(), source.pos().toShortString());
    }
}
