package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.time.ShanhaiWorldClock;
import com.dishanhai.gt_shanhai.common.time.replay.ShanhaiReplayGate;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;

/** Temporary creative placement jobs. Authentication and site safety are checked every tick. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MillenniumCreativeBuild {
    private static final int BUDGET = 192;
    private static final Map<MillenniumControllerMachine, MillenniumCreativeBuild> JOBS = new IdentityHashMap<>();
    private final MillenniumControllerMachine host;
    private final ServerPlayer player;
    private final int target;
    private final Direction facing;
    private final long previousWork;
    private final BooleanSupplier bound;
    private final BiConsumer<String, Integer> finish;
    private int layer, cursor, placed;
    private MillenniumCreativeBuild(MillenniumControllerMachine host, ServerPlayer player, int target,
                                   BooleanSupplier bound, BiConsumer<String, Integer> finish) {
        this.host = host;
        this.player = player;
        this.target = target;
        this.layer = Math.max(2, host.archive().work().grade() + 1);
        this.facing = host.getFrontFacing();
        this.previousWork = host.archive().work().id();
        this.bound = bound;
        this.finish = finish;
    }

    static boolean eligible(boolean creative, boolean editable, int current, int target) {
        return creative && editable && target > current && target <= 6;
    }

    static boolean active(MillenniumControllerMachine host) { return JOBS.containsKey(host); }

    static boolean start(MillenniumControllerMachine host, ServerPlayer user, int target,
                         BooleanSupplier bound, BiConsumer<String, Integer> finish) {
        if (active(host) || !bound.getAsBoolean() || !host.canBuildLayer()
                || !eligible(user.gameMode.isCreative(), "write".equals(host.archive().access(user, host)),
                host.archive().work().grade(), target)) return false;
        JOBS.put(host, new MillenniumCreativeBuild(host, user, target, bound, finish));
        return true;
    }

    private String advance(ServerLevel level) {
        if (!bound.getAsBoolean() || !player.gameMode.isCreative() || host.getFrontFacing() != facing
                || !host.canBuildLayer() || host.archive().work().id() != previousWork
                || !"write".equals(host.archive().access(player, host))) return "target_changed";
        for (int budget = BUDGET; layer <= Math.min(target, 4) && budget > 0; ) {
            var cells = MillenniumStructure.additions(layer);
            if (cursor >= cells.size()) {
                layer++;
                cursor = 0;
                continue;
            }
            budget--;
            var cell = cells.get(cursor++);
            var pos = cell.world(host.getPos(), facing);
            if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) return "blocked";
            if (!level.hasChunkAt(pos)) return "unloaded";
            var wanted = DShanhaiBlocks.MILLENNIUM_SHELL.get(cell.symbol()).get().defaultBlockState();
            var found = level.getBlockState(pos);
            if (found == wanted) continue;
            if (!found.isAir() || !MachineEditAccess.allowed(player, pos)
                    || !player.mayUseItemAt(pos, Direction.UP, new ItemStack(wanted.getBlock()))
                    || !level.isUnobstructed(wanted, pos, CollisionContext.empty())
                    || !MillenniumAssembly.placeChecked(level, player, pos, wanted)) return "blocked";
            placed++;
        }
        if (layer <= Math.min(target, 4)) return "";
        if (!host.verifyLayer(target) || !host.archive().certifiedCreative(target)) return "blocked";
        host.researchChanged();
        return "built";
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || JOBS.isEmpty()
                || ShanhaiReplayGate.frozen(ShanhaiWorldClock.SERVER.getMode())) return;
        var it = JOBS.values().iterator();
        while (it.hasNext()) {
            var job = it.next();
            if (job.player.serverLevel() != level && job.host.getLevel() != level) continue;
            String result;
            try {
                result = job.advance(level);
            } catch (RuntimeException failure) {
                GTDishanhaiMod.LOGGER.warn("Creative Millennium construction stopped", failure);
                result = "blocked";
            }
            if (!result.isEmpty()) {
                it.remove();
                job.finish.accept(result, job.placed);
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { JOBS.clear(); }
}
