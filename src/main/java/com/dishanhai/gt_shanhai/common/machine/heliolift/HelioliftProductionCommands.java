package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Star;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Port;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.rcon.RconConsoleSource;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Separate from the operator's decorative /heliolift builder. No command deposits or grants resources. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class HelioliftProductionCommands {
    private static final String ROOT = "heliolift_production";
    private static final String PREFIX = "gt_shanhai.heliolift.production.";

    private HelioliftProductionCommands() {}

    /** Command acknowledgments describe the control request, not the delivery of its products. */
    enum Outcome {
        PREVIEW("…"), APPLIED("✓"), UNCHANGED("="), DENIED("×"), UNCERTAIN("?");
        final String mark;
        Outcome(String mark) { this.mark = mark; }

        static Outcome after(boolean success, boolean healthy) {
            return !healthy ? UNCERTAIN : success ? APPLIED : DENIED;
        }
    }

    private static int receipt(CommandSourceStack source, String action, Outcome result, Component message) {
        var line = Component.literal("[" + action + " " + result.mark + "] ").append(message);
        if (result == Outcome.DENIED || result == Outcome.UNCERTAIN) {
            source.sendFailure(line);
            return 0;
        }
        source.sendSuccess(() -> line, false);
        return 1;
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        var root = Commands.literal(ROOT).executes(c -> say(c.getSource(), "help"));
        for (var action : List.of("enable", "disable"))
            root.then(Commands.literal(action).requires(s -> s.hasPermission(2)).executes(c -> admin(c, action)));
        var issue = Commands.argument("star", StringArgumentType.word());
        for (String spectrum : List.of("F", "G", "K", "M", "A", "B", "O"))
            issue.then(Commands.literal(spectrum).executes(c -> admin(c, spectrum)));
        root.then(Commands.literal("issue").requires(s -> s.hasPermission(2)).then(system().then(issue)));
        var external = Commands.literal("external").requires(s -> s.hasPermission(2));
        for (var action : List.of("claim", "release"))
            external.then(Commands.literal(action).then(system().then(revision()
                    .then(Commands.argument("installation", StringArgumentType.word()).executes(c -> admin(c, action))))));
        root.then(external);
        root.then(Commands.literal("list").executes(c -> list(c.getSource(), 1))
                .then(Commands.argument("page", IntegerArgumentType.integer(1, HelioliftLedger.MAX_STARS))
                        .executes(c -> list(c.getSource(), IntegerArgumentType.getInteger(c, "page")))));
        root.then(Commands.literal("status").then(system().executes(c -> report(c, false))));
        root.then(Commands.literal("ports").then(system().executes(c -> report(c, true))));
        root.then(Commands.literal("bind").then(system().then(revision()
                .then(Commands.argument("anchor", BlockPosArgument.blockPos()).executes(HelioliftProductionCommands::bind)))));
        for (var action : Control.values()) {
            var version = revision();
            switch (action) {
                case CAP -> version.then(Commands.argument("slots", IntegerArgumentType.integer(0, 96))
                        .executes(c -> control(c, action, IntegerArgumentType.getInteger(c, "slots"), true)));
                case UPGRADE -> version.then(Commands.argument("slots", IntegerArgumentType.integer(1, 96))
                        .executes(c -> control(c, action, IntegerArgumentType.getInteger(c, "slots"), false))
                        .then(Commands.literal("confirm")
                                .executes(c -> control(c, action, IntegerArgumentType.getInteger(c, "slots"), true))));
                case EXPORT, REFUND -> version.then(Commands.argument("allow", BoolArgumentType.bool())
                        .executes(c -> control(c, action, BoolArgumentType.getBool(c, "allow") ? 1 : 0, true)));
                case RETIRE, UNBIND -> version.executes(c -> control(c, action, 0, false))
                        .then(Commands.literal("confirm").executes(c -> control(c, action, 0, true)));
                default -> version.executes(c -> control(c, action, 0, true));
            }
            root.then(Commands.literal(id(action)).then(system().then(version)));
        }
        event.getDispatcher().register(root);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, String> system() {
        return Commands.argument("system", StringArgumentType.word());
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Long> revision() {
        return Commands.argument("revision", LongArgumentType.longArg(0, HelioliftLedger.LIMIT));
    }

    private static String system(CommandContext<CommandSourceStack> c) { return StringArgumentType.getString(c, "system"); }
    private static long revision(CommandContext<CommandSourceStack> c) { return LongArgumentType.getLong(c, "revision"); }
    private static String id(Enum<?> kind) { return kind.name().toLowerCase(Locale.ROOT); }
    private static Component text(String key, Object... values) { return Component.translatable(PREFIX + key, values); }
    private static Component toggle(boolean on) { return text(on ? "on" : "off"); }

    private static int say(CommandSourceStack source, String key, Object... values) {
        source.sendSuccess(() -> text(key, values), false);
        return 1;
    }

    private static int reject(CommandSourceStack source, String key, Object... values) {
        source.sendFailure(text(key, values));
        return 0;
    }

    private static ServerPlayer player(CommandSourceStack source) {
        if (source.source instanceof ServerPlayer p && source.getEntity() == p && source.getLevel() == p.serverLevel()
                && p.isAlive() && p.connection != null && p.connection.isAcceptingMessages() && !p.isSpectator()
                && source.getServer().getPlayerList().getPlayer(p.getUUID()) == p) return p;
        return null;
    }

    private static boolean operator(CommandSourceStack s) {
        if (!s.hasPermission(2)) return false;
        var p = player(s);
        return p != null ? p.hasPermissions(2) : s.getEntity() == null
                && (s.source == s.getServer() || s.source instanceof RconConsoleSource);
    }

    private static int admin(CommandContext<CommandSourceStack> c, String action) {
        var source = c.getSource();
        if (!operator(source)) return reject(source, "denied");
        var runtime = HelioliftProduction.get(source.getServer());
        if (runtime == null || !runtime.store.healthy()) return reject(source, "recovery");
        if (!runtime.live()) return reject(source, "frozen");
        if (action.equals("enable") || action.equals("disable")) {
            boolean enable = action.equals("enable");
            if (runtime.ledger.enabled == enable)
                return receipt(source, action, Outcome.UNCHANGED, text("switch", toggle(enable)));
            if (!runtime.change(() -> {
                runtime.ledger.enabled = enable;
                for (var star : runtime.ledger.bound())
                    if (!star.station.site.unified) runtime.invalidateSample(star.station);
                return true;
            })) return receipt(source, action, Outcome.UNCERTAIN, text("recovery"));
            return receipt(source, action, Outcome.APPLIED, text("switch", toggle(enable)));
        }
        String system = system(c);
        boolean ok;
        if (action.equals("claim") || action.equals("release")) {
            var view = HelioliftStarRegistry.lookup(source.getServer(), system).orElse(null);
            if (view == null) return reject(source, "unknown");
            if (revision(c) != view.key().revision()) return reject(source, "stale", view.key().revision());
            String installation = StringArgumentType.getString(c, "installation");
            ok = action.equals("release") ? HelioliftStarRegistry.releaseExternal(source.getServer(), view.key(), installation)
                    : HelioliftStarRegistry.claimExternal(source.getServer(), view.key(), installation);
        } else {
            String star = StringArgumentType.getString(c, "star");
            ok = runtime.change(() -> runtime.ledger.issue(system, star, action));
        }
        String operation = action.equals("claim") || action.equals("release") ? "external " + action : "issue";
        if (!ok) return receipt(source, operation, Outcome.after(false, runtime.store.healthy()),
                text(runtime.store.healthy() ? "conflict" : "recovery"));
        return receipt(source, operation, Outcome.APPLIED, summary(runtime, runtime.ledger.get(system)));
    }

    private static int bind(CommandContext<CommandSourceStack> c) {
        var source = c.getSource();
        var p = player(source);
        if (p == null) return reject(source, "denied");
        var runtime = HelioliftProduction.get(source.getServer());
        if (runtime == null || !runtime.store.healthy()) return reject(source, "recovery");
        if (!runtime.live()) return reject(source, "frozen");
        var star = runtime.ledger.get(system(c));
        if (star == null) return reject(source, "unknown");
        if (!star.current(revision(c))) return reject(source, "stale", star.revision);
        if (!star.vacant() || star.free() == 0) return reject(source, "conflict");
        var anchor = BlockPosArgument.getBlockPos(c, "anchor");
        var level = p.serverLevel();
        if (!HelioliftInspection.access(p, level, anchor)) return reject(source, "site");
        var tier = HelioliftFlare.tier(level.getBlockState(anchor));
        if (tier != null && !HelioliftPorts.available(HelioliftTariff.of(tier))) return reject(source, "registry");
        if (!runtime.bind(p, star, revision(c), anchor))
            return receipt(source, "bind", Outcome.after(false, runtime.store.healthy()),
                    text(runtime.store.healthy() ? "site" : "recovery"));
        receipt(source, "bind", Outcome.APPLIED, summary(runtime, star));
        return ports(source, star);
    }

    /** Check previews and explicit confirmations alike. Only the industrial terminal can authorize fresh spending. */
    @Nullable
    static String restriction(Station station, Control action) {
        var industry = station.industry;
        if (industry.selected() >= 0) {
            if (action == Control.RUN) return "industrial.run";
            if (action == Control.UPGRADE) return "industrial.upgrade";
        }
        if (action != Control.RETIRE && action != Control.UNBIND && action != Control.UPGRADE) return null;
        if (station.mode() != HelioliftAccount.Mode.PAUSED) return "pause";
        if (action == Control.RETIRE && station.account.getActive() == 0 && industry.active() == 0)
            return "industrial.idle";
        if (action == Control.UNBIND) {
            if (!industry.empty()) return "industrial.empty";
            if (!station.account.empty()) return "empty";
        }
        return null;
    }

    static Component loss(Station station, Control action) {
        var account = station.account;
        var industry = station.industry;
        if (action == Control.RETIRE) {
            return industry.active() > 0
                    ? text("industrial.retire", industry.active(), industry.atRisk(), industry.started(), account.getFree())
                    : text("retire", account.getActive(), account.getWorkAtRisk());
        }
        if (action != Control.UNBIND) throw new IllegalArgumentException("Not a destructive station control");
        var line = text("unbind", account.getCredit(), account.getPaidConstruction(), account.getFree());
        // A classic station can still own saved plans, calibrations and unused stabilizer credits.
        return line.copy().append(" ").append(text("industrial.unbind", industry.started(), industry.active(),
                industry.calibrated().size(), industry.credit()));
    }

    private static int control(CommandContext<CommandSourceStack> c, Control action, int value, boolean confirmed) {
        var source = c.getSource();
        var p = player(source);
        if (p == null) return reject(source, "denied");
        var runtime = HelioliftProduction.get(source.getServer());
        if (runtime == null || !runtime.store.healthy()) return reject(source, "recovery");
        if (!runtime.live()) return reject(source, "frozen");
        var star = runtime.ledger.get(system(c));
        if (star == null) return reject(source, "unknown");
        var station = star.station;
        if (station == null || !station.owner.equals(p.getUUID()) || !runtime.near(p, station.site))
            return reject(source, "denied");
        if (!runtime.ledger.online(station)) return reject(source, "frozen");
        if (!star.current(revision(c))) return reject(source, "stale", star.revision);
        var a = station.account;
        if (station.exchange.busy()) return reject(source, "recovery");
        var reason = restriction(station, action);
        if (reason != null) return receipt(source, id(action), Outcome.DENIED, text(reason));
        if (!confirmed) {
            String command = "/" + ROOT + " " + id(action) + " " + star.system + " " + star.revision;
            if (action == Control.UPGRADE) {
                if (!station.acceptsTarget(value) || a.getActive() != 0 || a.needsOutput() || a.getFree() == 0)
                    return reject(source, "order");
                var price = a.getPrice();
                say(source, "bill", value, price.powerBill(value) - a.getPaidConstruction());
                for (var key : LiftSupply.values()) {
                    if (key == LiftSupply.EU) continue;
                    long cost = price.installation(key, value)
                            - (a.getBuilt() ? price.installation(key, a.getUnlocked()) : 0L);
                    if (cost > 0) say(source, "material", key.getId(), cost, Math.max(0L, cost - a.balance(key)));
                }
                command += " " + value;
            } else {
                source.sendSuccess(() -> loss(station, action), false);
            }
            String line = command + " confirm";
            return receipt(source, id(action), Outcome.PREVIEW, text("confirm", Component.literal(line).withStyle(style ->
                    style.withUnderlined(true).withClickEvent(new ClickEvent(ClickEvent.Action.SUGGEST_COMMAND, line)))));
        }
        var outcome = Outcome.after(runtime.control(p, star, revision(c), action, value), runtime.store.healthy());
        if (outcome != Outcome.APPLIED) {
            String failure = station.industry.selected() >= 0 ? "industrial.order" :
                    action == Control.UNBIND ? "empty" : "order";
            return receipt(source, id(action), outcome, text(outcome == Outcome.UNCERTAIN ? "recovery" : failure));
        }
        receipt(source, id(action), outcome, summary(runtime, star));
        if (star.station == null) return 1;
        return action == Control.RELINK ? ports(source, star) : details(source, star);
    }

    private static int list(CommandSourceStack source, int page) {
        var runtime = HelioliftProduction.get(source.getServer());
        if (runtime == null || !runtime.store.healthy()) return reject(source, "recovery");
        if (!runtime.publishing()) return reject(source, "frozen");
        boolean admin = operator(source);
        var player = player(source);
        if (!admin && player == null) return reject(source, "denied");
        var visible = runtime.ledger.catalog().stream().filter(star -> admin || star.vacant() && star.free() > 0
                || star.station != null && star.station.owner.equals(player.getUUID())).toList();
        int pages = Math.max(1, (visible.size() + 7) / 8);
        if (page > pages) return reject(source, "range", pages);
        say(source, "catalog", page, pages, visible.size(), toggle(runtime.ledger.enabled));
        visible.stream().skip((page - 1L) * 8).limit(8)
                .forEach(star -> source.sendSuccess(() -> summary(runtime, star), false));
        return 1;
    }

    private static Component summary(HelioliftProduction runtime, Star star) {
        Component occupancy = star.station != null ? text("bound")
                : star.vacant() ? text("vacant") : text("external", star.external);
        return text("summary", star.system, star.uid, star.spectrum, star.revision, occupancy,
                star.free(), star.price.getQuota(), toggle(runtime.ledger.enabled(star)));
    }

    private static int ports(CommandSourceStack source, Star star) {
        var s = star.station;
        boolean industrial = s.industry.selected() >= 0;
        String prefix = industrial ? "industrial.port." : "port.";
        if (industrial) say(source, "industrial.ports");
        for (var role : Port.values()) {
            var pos = s.site.ports.get(role);
            String key = switch (HelioliftStatusService.portState(source.getLevel(), s, role)) {
                case UNKNOWN -> "state.unloaded";
                case LINKED -> "linked";
                case UNLINKED, ABSENT -> "missing";
            };
            say(source, "port", text(prefix + id(role)), pos.toShortString(), text(key));
        }
        return 1;
    }

    private static int report(CommandContext<CommandSourceStack> c, boolean addresses) {
        var source = c.getSource();
        var runtime = HelioliftProduction.get(source.getServer());
        if (runtime == null || !runtime.store.healthy()) return reject(source, "recovery");
        if (!runtime.publishing()) return reject(source, "frozen");
        var star = runtime.ledger.get(system(c));
        if (star == null) return reject(source, "unknown");
        var p = player(source);
        if (p == null && !operator(source)) return reject(source, "denied");
        if (!addresses) source.sendSuccess(() -> summary(runtime, star), false);
        if (star.station == null || !operator(source) && !star.station.owner.equals(p.getUUID()))
            return addresses ? reject(source, "denied") : 1;
        if (!addresses) return details(source, star);
        if (!source.getLevel().dimension().location().equals(star.station.site.dimension)) return reject(source, "denied");
        return ports(source, star);
    }

    /** Industrial jobs may span multiple beams and draw more than Long.MAX_VALUE EU/t. Don't project D1 here. */
    static List<Component> industrialDetails(Star star) {
        var s = star.station;
        var i = s.industry;
        var lines = new ArrayList<Component>(4);
        lines.add(text("industrial.station", i.selected() + 1, text("mode." + id(s.mode())),
                s.account.getUnlocked(), s.account.getPrice().getSlots(), s.account.getCap(), i.active(), i.credit()));
        lines.add(text("industrial.quota", i.started(), i.atRisk(), i.calibrated().size(), star.done(), star.lost()));
        lines.add(text("industrial.goods", i.held(), i.pending(), toggle(s.export), toggle(s.refund)));
        if (!i.limit().isEmpty()) lines.add(text("industrial.limit", Component.translatable(i.limit())));
        return lines;
    }

    private static int details(CommandSourceStack source, Star star) {
        if (star.station.industry.selected() >= 0) {
            for (var line : industrialDetails(star)) source.sendSuccess(() -> line, false);
            return 1;
        }
        var snapshot = HelioliftStarRegistry.lookup(source.getServer(), star.system).orElse(null);
        if (snapshot == null || snapshot.operation().isEmpty()) return reject(source, "recovery");
        var op = snapshot.operation().orElseThrow();
        var a = star.station.account;
        boolean measured = HelioliftProduction.get(source.getServer()).sample(star.station).step() != null;
        say(source, "station", text("mode." + id(a.getMode())), text("state." + op.condition().toLowerCase(Locale.ROOT)),
                op.unlocked(), a.getPrice().getSlots(), op.target(), op.cap(), measured ? op.parallel() : "—", snapshot.active(), op.credit());
        say(source, "rates", Integer.toHexString(op.openMask()), Integer.toHexString(op.unknownMask()),
                measured ? op.euPerTick() : "—", measured ? op.waterPerTick() : "—",
                measured ? op.cwuPerTick() : "—", op.constructionEu());
        say(source, "goods", op.products().get(LiftProduct.IRON).waiting(),
                op.products().get(LiftProduct.NICKEL).waiting(), op.products().get(LiftProduct.COPPER).waiting(),
                toggle(star.station.export), toggle(star.station.refund), snapshot.completed(), snapshot.lost());
        for (var key : LiftSupply.values()) {
            if (a.balance(key) != 0 || a.room(key) != 0) say(source, "balance", key.getId(), a.balance(key), a.room(key));
        }
        return 1;
    }
}
