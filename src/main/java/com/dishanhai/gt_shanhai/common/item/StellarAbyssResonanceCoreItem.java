package com.dishanhai.gt_shanhai.common.item;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftProduction;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuStarLiftingModule;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResonanceLinks;
import com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.ChatFormatting;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.List;

public final class StellarAbyssResonanceCoreItem extends Item {
    private static final String SOURCE = "ShanhaiStellarResonanceSource";
    private static final String TEXT = "gt_shanhai.item.stellar_abyss_resonance_core.";

    public StellarAbyssResonanceCoreItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        var player = context.getPlayer();
        if (player == null) return InteractionResult.PASS;
        var level = context.getLevel();
        var pos = context.getClickedPos();
        var machine = MetaMachine.getMachine(level, pos);
        boolean endpoint = machine instanceof StarLifterControllerMachine || machine instanceof GuixuStarLiftingModule
                || machine instanceof HelioliftControllerMachine lift && lift.unified();
        boolean sneaking = player.isShiftKeyDown();
        if (!endpoint && !(sneaking && hasSource(stack))) return InteractionResult.PASS;
        if (!(player instanceof ServerPlayer serverPlayer)) return InteractionResult.SUCCESS;
        if (!ReplaySaveGuard.allowsMutation()) {
            player.displayClientMessage(Component.translatable("gt_shanhai.star_lifter.terminal.action.replay_locked")
                    .withStyle(ChatFormatting.RED), true);
            return InteractionResult.CONSUME;
        }

        if (machine instanceof HelioliftControllerMachine lift && lift.unified()) {
            var star = source(stack);
            if (!sneaking && star == null) {
                send(player, "no_source", ChatFormatting.RED);
                return InteractionResult.CONSUME;
            }
            switch (HelioliftProduction.linkHarvester(serverPlayer, lift, sneaking ? null : star)) {
                case LINKED -> {
                    stack.removeTagKey(SOURCE);
                    send(player, "lift_linked", ChatFormatting.GREEN);
                }
                case UNLINKED -> send(player, "lift_unlinked", ChatFormatting.YELLOW);
                case ALREADY_LINKED -> send(player, "already_linked", ChatFormatting.YELLOW);
                case NOT_LINKED -> send(player, "not_linked", ChatFormatting.YELLOW);
                case OCCUPIED -> send(player, "lift_occupied", ChatFormatting.RED);
                case UNAVAILABLE -> send(player, "lift_unavailable", ChatFormatting.RED);
                case DENIED -> send(player, "denied", ChatFormatting.RED);
            }
            return InteractionResult.CONSUME;
        }
        var address = GlobalPos.of(level.dimension(), pos);
        if (endpoint && !StellarResonanceLinks.canConfigure(serverPlayer, address)) {
            send(player, "denied", ChatFormatting.RED);
            return InteractionResult.CONSUME;
        }
        var server = serverPlayer.serverLevel().getServer();
        var links = StellarResonanceLinks.get(server);
        if (sneaking) {
            if (endpoint && links.unlink(address)) {
                send(player, "unlinked", ChatFormatting.YELLOW);
            } else if (hasSource(stack)) {
                stack.removeTagKey(SOURCE);
                send(player, "cleared", ChatFormatting.YELLOW);
            } else {
                send(player, "not_linked", ChatFormatting.YELLOW);
            }
        } else if (machine instanceof StarLifterControllerMachine) {
            if (StellarResonanceLinks.starReady(server, address)) {
                stack.getOrCreateTag().put(SOURCE, GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, address).result().orElseThrow());
                send(player, "recorded", ChatFormatting.GREEN, address.dimension().location(), pos.toShortString());
            } else {
                send(player, "unavailable", ChatFormatting.RED);
            }
        } else if (machine instanceof GuixuStarLiftingModule) {
            var star = source(stack);
            if (star == null) {
                send(player, "no_source", ChatFormatting.RED);
            } else {
                switch (links.connect(serverPlayer, star, address)) {
                    case LINKED -> {
                        stack.removeTagKey(SOURCE);
                        send(player, "linked", ChatFormatting.GREEN);
                    }
                    case ALREADY_LINKED -> send(player, "already_linked", ChatFormatting.YELLOW);
                    case STAR_OCCUPIED -> send(player, "star_occupied", ChatFormatting.RED);
                    case MODULE_OCCUPIED -> send(player, "module_occupied", ChatFormatting.RED);
                    case UNAVAILABLE -> send(player, "unavailable", ChatFormatting.RED);
                    case DENIED -> send(player, "denied", ChatFormatting.RED);
                }
            }
        }
        return InteractionResult.CONSUME;
    }

    @Override
    public void appendHoverText(ItemStack stack, @Nullable Level level, List<Component> tooltip, TooltipFlag flag) {
        for (int line = 0; line < 5; line++) {
            tooltip.add(Component.translatable(TEXT + "tooltip." + line).withStyle(ChatFormatting.GRAY));
        }
        var address = source(stack);
        if (address != null) {
            tooltip.add(Component.translatable(TEXT + "recorded", address.dimension().location(),
                    address.pos().toShortString()).withStyle(ChatFormatting.AQUA));
        }
    }

    private static boolean hasSource(ItemStack stack) {
        return stack.getTag() != null && stack.getTag().contains(SOURCE, Tag.TAG_COMPOUND);
    }

    @Nullable
    private static GlobalPos source(ItemStack stack) {
        return hasSource(stack) ? GlobalPos.CODEC.parse(NbtOps.INSTANCE, stack.getTag().get(SOURCE)).result().orElse(null) : null;
    }

    private static void send(Player player, String key, ChatFormatting color, Object... args) {
        player.displayClientMessage(Component.translatable(TEXT + key, args).withStyle(color), true);
    }
}
