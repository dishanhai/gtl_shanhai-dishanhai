package com.dishanhai.gt_shanhai.common.machine.millennium;

import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionSource;
import com.dishanhai.gt_shanhai.common.shop.ShopAutoCraft;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.Map;
import net.minecraft.world.item.Item;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Per-menu requests. The client can name a stage and a reviewed plan, never a material or quantity. */
public final class MillenniumBuildOrders {
    public static final int PREVIEW = 0, SUBMIT = 1, CANCEL = 2, CREATIVE = 3;
    private final MillenniumControllerMachine host;
    private final Consumer<MillenniumOrderFrame> report;
    private Target target;
    private UUID offered;
    private int received;

    MillenniumBuildOrders(MillenniumControllerMachine host, Consumer<MillenniumOrderFrame> report) {
        this.host = host;
        this.report = report;
    }

    boolean accept(int number) {
        if (number <= received) return false;
        received = number;
        return true;
    }

    void reset(ServerPlayer player) {
        if (target != null) ShopAutoCraft.cancelExternal(player, target);
        target = null;
        offered = null;
    }

    void handle(ServerPlayer player, BooleanSupplier bound, int action, int stage, UUID plan) {
        if (action == CANCEL) {
            if (target != null && target.stage == stage) {
                reset(player);
                report.accept(new MillenniumOrderFrame(stage, "cancelled", 0, 0, List.of()));
            }
            return;
        }
        if (action == SUBMIT) {
            if (target == null || target.stage != stage || offered == null || !offered.equals(plan)) return;
            offered = null;
            ShopAutoCraft.confirmExternal(player, plan, target);
            return;
        }
        if (action == CREATIVE) {
            boolean started = MillenniumCreativeBuild.start(host, player, stage, bound,
                    (state, placed) -> {
                        if (bound.getAsBoolean()) report.accept(new MillenniumOrderFrame(stage, state, placed, 0, List.of()));
                    });
            if (started) reset(player);
            report.accept(new MillenniumOrderFrame(stage, started ? "building"
                    : MillenniumCreativeBuild.active(host) ? "build_busy" : "target_changed", 0, 0, List.of()));
            return;
        }
        if (target != null) return;
        var next = new Target(stage, bound, host.archive().work().grade(), host.archive().work().id(), host.getFrontFacing());
        if (!next.eligible(player)) {
            next.receipt(player, "target_changed", 0, 0, List.of());
            return;
        }
        try {
            var paths = new MillenniumTerminalSupply(player).connections();
            if (paths.isEmpty()) {
                next.receipt(player, "no_network", 0, 0, List.of());
                return;
            }
            var draft = next.draft(player);
            if (draft == null) {
                next.receipt(player, "input_unreadable", 0, 0, List.of());
                return;
            }
            var quote = next.reckon(draft, paths, paths.getFirst().grid());
            next.connection = paths.stream().filter(link ->
                    quote.shortages().keySet().stream().anyMatch(link.grid().getCraftingService()::isCraftable))
                    .findFirst().orElse(paths.getFirst());
            next.paths = paths;
            next.initial = next.connection.grid() == paths.getFirst().grid() ? quote : next.reckon(draft, paths, next.connection.grid());
            target = next;
            report.accept(new MillenniumOrderFrame(stage, "planning", 0, 0, List.of()));
            if (!ShopAutoCraft.beginExternal(player, next.connection.grid(), next)) {
                next.receipt(player, "busy", 0, 0, List.of());
            }
        } catch (RuntimeException invalidated) {
            if (target == next) reset(player);
            next.receipt(player, "target_changed", 0, 0, List.of());
        }
    }

    private record Draft(MillenniumBuildQuote.Need need, Map<Item, Long> local) {}
    private final class Target implements ShopAutoCraft.ExternalTarget {
        final int stage, installed;
        final long workId;
        final BooleanSupplier bound;
        final net.minecraft.core.Direction facing;
        MillenniumTerminalSupply.Connection connection;
        List<MillenniumTerminalSupply.Connection> paths = List.of();
        ShopAutoCraft.ExternalStock initial;

        Target(int stage, BooleanSupplier bound, int installed, long workId, net.minecraft.core.Direction facing) {
            this.stage = stage;
            this.bound = bound;
            this.installed = installed;
            this.workId = workId;
            this.facing = facing;
        }

        boolean eligible(ServerPlayer player) {
            var work = host.archive().work();
            return bound.getAsBoolean() && !player.gameMode.isCreative() && host.canBuildLayer()
                    && !MillenniumCreativeBuild.active(host) && "write".equals(host.archive().access(player, host))
                    && work.grade() == installed && work.id() == workId && host.getFrontFacing() == facing
                    && MillenniumBuildQuote.eligible(installed, stage);
        }

        @Override
        public IActionSource live(ServerPlayer player, IGrid grid) {
            try {
                return eligible(player) && connection != null && connection.grid() == grid && connection.live(player)
                        ? connection.source() : null;
            } catch (RuntimeException invalidTerminal) {
                return null;
            }
        }

        Draft draft(ServerPlayer player) {
            var level = (ServerLevel) host.getLevel();
            var need = MillenniumBuildQuote.survey(host, level, player, stage);
            var local = MillenniumAssembly.available(host, level, player, need.open());
            return local == null ? null : new Draft(need, local);
        }

        ShopAutoCraft.ExternalStock reckon(Draft draft, List<MillenniumTerminalSupply.Connection> links, IGrid grid) {
            var sampled = MillenniumBuildQuote.account(draft.need, draft.local, links, grid);
            return new ShopAutoCraft.ExternalStock(sampled.missing(), sampled.reserved(), sampled.notes());
        }

        @Override
        public ShopAutoCraft.ExternalStock stock(ServerPlayer player, IGrid grid) {
            if (initial != null) {
                var stock = initial;
                initial = null;
                return stock;
            }
            try {
                var links = new MillenniumTerminalSupply(player).connections();
                if (links.size() != paths.size()) return null;
                for (int i = 0; i < links.size(); i++) if (links.get(i).grid() != paths.get(i).grid()) return null;
                var draft = draft(player);
                return draft == null ? null : reckon(draft, links, grid);
            } catch (RuntimeException unavailable) {
                return null;
            }
        }

        @Override
        public void offer(ServerPlayer player, UUID plan, int count, int total,
                          List<Component> outputs, List<Component> inputs, List<Component> notes) {
            if (target != this || !bound.getAsBoolean()) return;
            if (!MillenniumOrderFrame.fits(outputs) || !MillenniumOrderFrame.fits(inputs) || !MillenniumOrderFrame.fits(notes)) {
                ShopAutoCraft.cancelExternal(player, this);
                receipt(player, "plan_limit", 0, 0, List.of());
                return;
            }
            offered = count > 0 ? plan : null;
            if (offered == null) target = null;
            report.accept(new MillenniumOrderFrame(stage, "offer", offered, count, total, outputs, inputs, notes));
        }

        @Override
        public void receipt(ServerPlayer player, String state, int count, int total, List<Component> notes) {
            if (target == this) {
                target = null;
                offered = null;
            }
            if (bound.getAsBoolean()) report.accept(new MillenniumOrderFrame(stage, state, count, total,
                    MillenniumOrderFrame.fits(notes) ? notes : List.of()));
        }
    }
}
