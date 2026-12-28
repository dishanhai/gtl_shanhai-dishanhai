package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/**
 * One synchronous transfer per project. An unacknowledged request fences the whole account:
 * the gross quantities still include its reservation and cannot be spent a second time.
 */
final class HelioliftExchange {
    enum Flow { SUPPLY, REFUND, PRODUCT, COMPUTE }
    record Ticket(UUID project, long connection, long number, Flow flow, int key, long quantity) {
        Ticket {
            if (number <= 0 || number > HelioliftLedger.LIMIT || connection <= 0 || connection > HelioliftLedger.LIMIT
                    || quantity <= 0 || key < 0) throw new IllegalArgumentException();
            switch (flow) {
                case COMPUTE -> {
                    if (key != 0 || quantity % 4 != 0 || quantity > 352) throw new IllegalArgumentException();
                }
                case PRODUCT -> {
                    if (key >= LiftProduct.values().length || quantity > 64) throw new IllegalArgumentException();
                }
                case SUPPLY, REFUND -> {
                    if (key >= LiftSupply.values().length || quantity > batch(LiftSupply.values()[key], true))
                        throw new IllegalArgumentException();
                }
            }
        }

        CompoundTag save() {
            var t = new CompoundTag();
            t.putUUID("Project", project);
            t.putLong("Connection", connection);
            t.putLong("Number", number);
            t.putString("Flow", flow.name());
            t.putInt("Key", key);
            t.putLong("Quantity", quantity);
            return t;
        }

        static Ticket load(CompoundTag t) {
            return new Ticket(t.getUUID("Project"), t.getLong("Connection"), t.getLong("Number"),
                    Flow.valueOf(t.getString("Flow")), t.getInt("Key"), t.getLong("Quantity"));
        }

        boolean canReserve(HelioliftAccount a) {
            return switch (flow) {
                case SUPPLY -> quantity <= a.room(LiftSupply.values()[key]);
                case REFUND -> a.getMode() == HelioliftAccount.Mode.PAUSED && quantity <= a.balance(LiftSupply.values()[key]);
                case PRODUCT -> quantity <= a.pending(LiftProduct.values()[key]);
                case COMPUTE -> quantity <= 4L * (a.getUnlocked() - a.getPrice().getBeams())
                        && (a.getMode() == HelioliftAccount.Mode.RUN || a.getMode() == HelioliftAccount.Mode.DRAIN);
            };
        }
    }

    private Ticket pending;
    private Ticket confirmed;
    private long accepted;
    private boolean conflict;

    static int batch(LiftSupply key) {
        return switch (key) {
            case WATER, POLYETHYLENE, EU -> Integer.MAX_VALUE;
            default -> 64;
        };
    }

    /** One whole GTCEu 1.4.4 MAX packet is one EU larger than the legacy transfer ceiling. */
    static long batch(LiftSupply key, boolean unified) {
        return unified && key == LiftSupply.EU ? 1L << 31 : batch(key);
    }

    private static boolean withinLimit(Station station, Ticket ticket) {
        return ticket.flow != Flow.SUPPLY && ticket.flow != Flow.REFUND
                || ticket.quantity <= batch(LiftSupply.values()[ticket.key], station.site.unified);
    }

    private static boolean permitted(Station station, Flow flow) {
        return switch (flow) {
            case PRODUCT -> station.export;
            case REFUND -> station.refund;
            case SUPPLY, COMPUTE -> true;
        };
    }

    boolean busy() { return conflict || pending != null; }
    Ticket outstanding() { return pending; }
    HelioliftStatus.Receipt receipt(long connection) {
        var ticket = pending != null ? pending : confirmed;
        if (ticket == null || ticket.connection != connection) return null;
        String key = switch (ticket.flow) {
            case PRODUCT -> LiftProduct.values()[ticket.key].getId();
            case REFUND, SUPPLY -> LiftSupply.values()[ticket.key].getId();
            case COMPUTE -> "cwu";
        };
        var state = conflict ? HelioliftStatus.ReceiptState.CONFLICT :
                pending == null ? HelioliftStatus.ReceiptState.CONFIRMED : HelioliftStatus.ReceiptState.PENDING;
        return new HelioliftStatus.Receipt(ticket.number, ticket.flow.name(), key, ticket.quantity,
                state == HelioliftStatus.ReceiptState.CONFIRMED ? accepted : null, state);
    }
    long watermark() { return confirmed == null ? 0 : confirmed.number; }
    long inFlight(LiftProduct key) {
        return pending != null && pending.flow == Flow.PRODUCT && pending.key == key.ordinal() ? pending.quantity : 0;
    }

    Ticket begin(Station station, Flow flow, int key, long quantity) {
        if (busy() || station.exchange != this) throw new IllegalStateException("Transfer in progress");
        var t = new Ticket(station.id, station.connection, watermark() + 1, flow, key, quantity);
        if (!permitted(station, flow) || !withinLimit(station, t) || !t.canReserve(station.account))
            throw new IllegalArgumentException("Transfer not permitted or exceeds balance");
        return pending = t;
    }

    /** Idempotent for the last matching receipt. Stale generations cannot touch the current account. */
    boolean finish(Station station, Ticket ticket, long actual) {
        if (conflict || station.exchange != this || !station.id.equals(ticket.project)
                || station.connection != ticket.connection || ticket.number < watermark()) return false;
        if (ticket.number == watermark()) {
            if (ticket.equals(confirmed) && accepted == actual) return true;
            conflict = true;
            return false;
        }
        if (pending == null || ticket.number != pending.number) return false;
        if (!ticket.equals(pending) || actual < 0 || actual > ticket.quantity
                || ticket.flow == Flow.COMPUTE && actual != 0 && actual != ticket.quantity) {
            conflict = true;
            return false;
        }
        if (actual > 0) {
            switch (ticket.flow) {
                case SUPPLY -> station.account.deposit(LiftSupply.values()[ticket.key], actual);
                case REFUND -> station.account.refund(LiftSupply.values()[ticket.key], actual);
                case PRODUCT -> station.account.deliver(LiftProduct.values()[ticket.key], actual);
                case COMPUTE -> { /* The exact reservation is consumed inside the paid tick. */ }
            }
        }
        confirmed = pending;
        accepted = actual;
        pending = null;
        return true;
    }

    CompoundTag save() {
        var data = new CompoundTag();
        if (pending != null) data.put("Pending", pending.save());
        if (confirmed != null) data.put("Last", confirmed.save());
        data.putLong("Accepted", accepted);
        data.putBoolean("Conflict", conflict);
        return data;
    }

    void validate(Station station) {
        for (var t : new Ticket[] {pending, confirmed}) {
            if (t != null && (!t.project.equals(station.id) || !withinLimit(station, t) || t.connection > station.connection
                    || t.connection < station.generation)) throw new IllegalArgumentException("Stale endpoint");
        }
        if (pending != null && (pending.connection != station.connection || !permitted(station, pending.flow)))
            throw new IllegalArgumentException();
    }

    static HelioliftExchange load(CompoundTag data, HelioliftAccount a) {
        var exchange = new HelioliftExchange();
        exchange.conflict = data.getBoolean("Conflict");
        exchange.accepted = data.getLong("Accepted");
        if (data.contains("Last")) exchange.confirmed = Ticket.load(data.getCompound("Last"));
        var last = exchange.confirmed;
        if (exchange.accepted < 0 || exchange.accepted > (last == null ? 0L : last.quantity)
                || last != null && last.flow == Flow.COMPUTE && exchange.accepted != 0
                && exchange.accepted != last.quantity) throw new IllegalArgumentException("Invalid receipt");
        if (data.contains("Pending")) {
            exchange.pending = Ticket.load(data.getCompound("Pending"));
            if (exchange.pending.number != exchange.watermark() + 1 || !exchange.pending.canReserve(a))
                throw new IllegalArgumentException("Invalid pending transaction");
        }
        return exchange;
    }
}
