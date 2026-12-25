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
import java.util.List;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;

/** Temporary creative placement jobs. Authentication and site safety are checked every tick. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class MillenniumCreativeBuild {
    private static final int PLACEMENTS = 192, CHECKS = 1536, REPORT_INTERVAL = 5;
    private static final Map<MillenniumControllerMachine, MillenniumCreativeBuild> JOBS = new IdentityHashMap<>();
    private final MillenniumControllerMachine host;
    private final ServerPlayer player;
    private final int target;
    private final Direction facing;
    private final long previousWork;
    private final BooleanSupplier bound;
    private final Consumer<MillenniumOrderFrame> report;
    private final Plan plan;
    private int ticks;

    private MillenniumCreativeBuild(MillenniumControllerMachine host, ServerPlayer player, int target,
                                   BooleanSupplier bound, Consumer<MillenniumOrderFrame> report) {
        this.host = host;
        this.player = player;
        this.target = target;
        this.plan = new Plan(host.archive().work().grade(), target);
        this.facing = host.getFrontFacing();
        this.previousWork = host.archive().work().id();
        this.bound = bound;
        this.report = report;
    }

    static boolean eligible(boolean creative, boolean editable, int current, int target) {
        return creative && editable && target > current && target <= 6;
    }

    static boolean active(MillenniumControllerMachine host) { return JOBS.containsKey(host); }

    static boolean start(MillenniumControllerMachine host, ServerPlayer user, int target,
                         BooleanSupplier bound, Consumer<MillenniumOrderFrame> report) {
        if (active(host) || !bound.getAsBoolean() || !host.canBuildLayer()
                || !eligible(user.gameMode.isCreative(), "write".equals(host.archive().access(user, host)),
                host.archive().work().grade(), target)) return false;
        var job = new MillenniumCreativeBuild(host, user, target, bound, report);
        JOBS.put(host, job);
        report.accept(job.plan.progress());
        return true;
    }

    enum CellResult { EXISTING, PLACED, UNLOADED, BLOCKED }

    /** The scan can cross a layer boundary, but neither budget resets at the seam. */
    static final class Plan {
        private final int target, total;
        private int layer, cursor, checked, placed;

        Plan(int installed, int target) {
            this.target = target;
            layer = installed + 1;
            int count = 0;
            for (int i = layer; i <= Math.min(4, target); i++) count += MillenniumStructure.additions(i).size();
            total = count;
        }

        MillenniumOrderFrame progress() {
            return new MillenniumOrderFrame(target, "building", checked, total, List.of());
        }

        MillenniumOrderFrame receipt(String state) {
            return new MillenniumOrderFrame(target, state, placed, 0, List.of());
        }

        boolean complete() { return checked == total; }

        String batch(Function<MillenniumStructure.Cell, CellResult> visit) {
            int end = Math.min(total, checked + CHECKS), limit = placed + PLACEMENTS;
            while (checked < end && placed < limit) {
                var cells = MillenniumStructure.additions(layer);
                while (cursor < cells.size() && checked < end && placed < limit) {
                    switch (visit.apply(cells.get(cursor))) {
                        case BLOCKED -> { return "blocked"; }
                        case UNLOADED -> { return "unloaded"; }
                        case PLACED -> placed++;
                        case EXISTING -> { }
                    }
                    cursor++;
                    checked++;
                }
                if (cursor == cells.size()) {
                    layer++;
                    cursor = 0;
                }
            }
            return "";
        }
    }

    private CellResult place(ServerLevel level, MillenniumStructure.Cell cell) {
        var pos = cell.world(host.getPos(), facing);
        if (!level.isInWorldBounds(pos) || !level.getWorldBorder().isWithinBounds(pos)) return CellResult.BLOCKED;
        if (!level.hasChunkAt(pos)) return CellResult.UNLOADED;
        var wanted = DShanhaiBlocks.MILLENNIUM_SHELL.get(cell.symbol()).get().defaultBlockState();
        var found = level.getBlockState(pos);
        if (found == wanted) return CellResult.EXISTING;
        if (!found.isAir() || !MachineEditAccess.allowed(player, pos)
                || !player.mayUseItemAt(pos, Direction.UP, new ItemStack(wanted.getBlock()))
                || !level.isUnobstructed(wanted, pos, CollisionContext.empty())
                || !MillenniumAssembly.placeChecked(level, player, pos, wanted)) return CellResult.BLOCKED;
        return CellResult.PLACED;
    }

    private String advance(ServerLevel level) {
        if (!bound.getAsBoolean() || !player.gameMode.isCreative() || host.getFrontFacing() != facing
                || !host.canBuildLayer() || host.archive().work().id() != previousWork
                || !"write".equals(host.archive().access(player, host))) return "target_changed";
        String failure = plan.batch(cell -> place(level, cell));
        if (!failure.isEmpty()) return failure;
        if (!plan.complete()) {
            if (++ticks % REPORT_INTERVAL == 0) report.accept(plan.progress());
            return "";
        }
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
                job.report.accept(job.plan.receipt(result));
            }
        }
    }

    @SubscribeEvent
    public static void stopped(ServerStoppedEvent event) { JOBS.clear(); }
}
