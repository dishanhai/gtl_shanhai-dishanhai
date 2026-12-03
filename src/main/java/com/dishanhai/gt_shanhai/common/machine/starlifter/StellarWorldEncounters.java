package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.culture.CultureEvents;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.entity.player.PlayerWakeUpEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Comparator;
import java.util.Map;
import java.util.stream.Stream;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
final class StellarWorldEncounters {
    private static final double RANGE_SQUARED = 6 * 6;
    private static final Map<EntityType<?>, String> SUBJECTS = Map.of(
            EntityType.CREEPER, "creeper",
            EntityType.ENDERMAN, "enderman",
            EntityType.IRON_GOLEM, "iron_golem",
            EntityType.CHICKEN, "chicken",
            EntityType.CAT, "cat",
            EntityType.PIG, "pig"
    );

    private record Site(BlockPos controller, Vec3 center) {}

    private StellarWorldEncounters() {}

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void inspect(PlayerInteractEvent.EntityInteract event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !eligible(player)
                || event.getHand() != InteractionHand.MAIN_HAND) return;
        var subject = event.getTarget();
        var target = SUBJECTS.get(subject.getType());
        if (target != null && subject.isAlive() && player.distanceToSqr(subject) <= RANGE_SQUARED) {
            CultureEvents.emit(player, "entity_interaction", target);
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void death(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !eligible(player)) return;
        var position = player.position();
        formedControllers(player.serverLevel())
                .map(machine -> new Site(machine.getPos(), StarLifterStructure.center(machine.getPos(), machine.getFrontFacing())))
                .filter(site -> StarLifterInstallation.boundsAt(site.center(), StarLifterInstallation.DEFAULT_RADIUS).contains(position))
                .min(Comparator.comparingDouble(site -> site.center().distanceToSqr(position)))
                .ifPresent(site -> CultureEvents.emit(player, "stellar_environment", "death", site.controller(), Map.of()));
    }

    @SubscribeEvent
    public static void residence(PlayerWakeUpEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !eligible(player) || !player.isSleepingLongEnough()) return;
        var level = player.serverLevel();
        var bed = player.getSleepingPos().orElse(null);
        if (bed == null || !bed.equals(player.getRespawnPosition()) || !level.dimension().equals(player.getRespawnDimension())
                || level.canSeeSky(bed.above())) return;
        var position = Vec3.atCenterOf(bed);
        formedControllers(level)
                .map(StarLifterControllerMachine::getPos)
                .filter(controller -> StellarLegacy.within(Vec3.atCenterOf(controller), position))
                .min(Comparator.comparingDouble(controller -> Vec3.atCenterOf(controller).distanceToSqr(position)))
                .ifPresent(controller -> CultureEvents.emit(player, "stellar_environment", "residence", controller, Map.of()));
    }

    private static Stream<StarLifterControllerMachine> formedControllers(ServerLevel level) {
        return MultiblockWorldSavedData.getOrCreate(level).mapping.keySet().stream()
                .map(pos -> {
                    var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                    return chunk == null ? null : MetaMachine.getMachine(chunk, pos);
                })
                .filter(StarLifterControllerMachine.class::isInstance)
                .map(StarLifterControllerMachine.class::cast)
                .filter(StarLifterControllerMachine::isStructureAvailable);
    }

    private static boolean eligible(ServerPlayer player) {
        return !player.isSpectator() && !(player instanceof FakePlayer) && StellarEvolutionSavedData.canMutate();
    }
}
