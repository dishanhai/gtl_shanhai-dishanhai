package com.dishanhai.gt_shanhai.common.machine.part;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.dishanhai.gt_shanhai.network.ShanhaiStructureHighlightPacket;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.error.PatternError;
import com.gregtechceu.gtceu.integration.ae2.machine.MEPatternBufferPartMachine;
import com.gregtechceu.gtceu.integration.ae2.machine.MEPatternBufferProxyPartMachine;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.gtlcore.gtlcore.api.machine.trait.MEPart.IMEPatternPartMachine;
import org.gtlcore.gtlcore.api.pattern.PatternRetryController;

import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class StellarPatternBufferAdmission {
    private static final String PREFIX = "message.gt_shanhai.stellar_pattern_admission.";
    private static final int ALERT_RADIUS_SQUARED = 32 * 32;
    private static final Map<ServerLevel, Set<MultiblockControllerMachine>> PENDING_RECHECKS = new IdentityHashMap<>();

    private StellarPatternBufferAdmission() {}

    public static boolean appliesTo(MultiblockControllerMachine controller) {
        return GTDishanhaiMod.MOD_ID.equals(controller.getDefinition().getId().getNamespace())
                && DShanhaiConfig.COMMON.requireStellarPatternBuffer.get();
    }

    public static void recheckSavedStructure(ServerLevel level, MultiblockControllerMachine controller) {
        if (!tryRecheckSavedStructure(level, controller)) {
            PENDING_RECHECKS.computeIfAbsent(level, ignored -> new HashSet<>()).add(controller);
        }
    }

    private static boolean tryRecheckSavedStructure(ServerLevel level, MultiblockControllerMachine controller) {
        var retry = (PatternRetryController) controller;
        if (controller.getLevel() != level || controller.isInValid() || !retry.gtlcore$getPatternRetryState().isActive()) {
            return true;
        }
        // The async pattern matcher can hold this lock while waiting for a chunk from this thread.
        var lock = controller.getPatternLock();
        if (!lock.tryLock()) return false;
        try {
            retry.gtlcore$onStructureBlockChanged(false);
            return true;
        } finally {
            lock.unlock();
        }
    }

    @SubscribeEvent
    public static void onLevelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        var pending = PENDING_RECHECKS.get(level);
        if (pending == null) return;
        pending.removeIf(controller -> tryRecheckSavedStructure(level, controller));
        if (pending.isEmpty()) PENDING_RECHECKS.remove(level);
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) PENDING_RECHECKS.remove(level);
    }

    public static boolean check(ServerLevel level, MultiblockState state, PatternError previousError) {
        var controller = state.getController();
        if (controller == null || !appliesTo(controller.self())) return true;

        Set<IMultiPart> parts = state.getMatchContext().getOrDefault("parts", Set.of());
        List<Conflict> conflicts = parts.stream().map(IMultiPart::self)
                .filter(StellarPatternBufferAdmission::isIncompatible)
                .map(part -> new Conflict(part.getPos().immutable(), part.getBlockState().getBlock().getDescriptionId()))
                .sorted(Comparator.comparing(Conflict::pos))
                .toList();
        if (conflicts.isEmpty()) return true;

        var error = new IncompatibleBuffers(conflicts);
        state.setError(error);
        if (state == controller.getMultiblockState()
                && !(previousError instanceof IncompatibleBuffers previous && previous.conflicts.equals(conflicts))) {
            // Structure scanning can run on GTCEu's asynchronous matcher.
            level.getServer().execute(() -> {
                if (MetaMachine.getMachine(level, state.controllerPos) != controller.self()) return;
                for (ServerPlayer player : level.players()) {
                    if (isNearby(player, state.controllerPos)
                            || conflicts.stream().anyMatch(conflict -> isNearby(player, conflict.pos()))) {
                        error.alert(player, level, state.controllerPos);
                    }
                }
            });
        }
        return false;
    }

    private static boolean isIncompatible(MetaMachine part) {
        if (part instanceof RecipeTypePatternBufferPartMachine || part instanceof RecipeTypePatternBufferProxyPartMachine) {
            return false;
        }
        return part instanceof IMEPatternPartMachine || part instanceof MEPatternBufferPartMachine
                || part instanceof MEPatternBufferProxyPartMachine;
    }

    @SubscribeEvent
    public static void onControllerUse(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player)
                || event.getHand() != InteractionHand.MAIN_HAND
                || !(event.getLevel() instanceof ServerLevel level)
                || !(MetaMachine.getMachine(level, event.getPos()) instanceof MultiblockControllerMachine controller)
                || !appliesTo(controller)) {
            return;
        }
        var lock = controller.getPatternLock();
        if (!lock.tryLock()) return;
        try {
            if (controller.getMultiblockState().error instanceof IncompatibleBuffers error) {
                error.alert(player, level, event.getPos());
            }
        } finally {
            lock.unlock();
        }
    }

    private static boolean isNearby(ServerPlayer player, BlockPos pos) {
        return player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= ALERT_RADIUS_SQUARED;
    }

    private record Conflict(BlockPos pos, String nameKey) {}

    private static final class IncompatibleBuffers extends PatternError {
        private final List<Conflict> conflicts;

        private IncompatibleBuffers(List<Conflict> conflicts) {
            this.conflicts = conflicts;
        }

        @Override
        public BlockPos getPos() {
            return conflicts.get(0).pos();
        }

        @Override
        public Component getErrorInfo() {
            return Component.translatable(PREFIX + "blocked", conflicts.size(),
                    Component.translatable(conflicts.get(0).nameKey())).withStyle(ChatFormatting.RED);
        }

        private void alert(ServerPlayer player, ServerLevel level, BlockPos controller) {
            player.sendSystemMessage(Component.translatable(PREFIX + "location",
                    controller.toShortString(), getErrorInfo()));
            player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 0.5f, 1.25f);
            var markers = conflicts.stream().limit(256)
                    .map(conflict -> new ShanhaiStructureHighlightPacket.Marker(conflict.pos(), 0xFF4040))
                    .toList();
            ShanhaiStructureHighlightPacket.sendTo(player, level.dimension(), System.currentTimeMillis() + 15000, markers);
        }
    }
}
