package com.dishanhai.gt_shanhai.common.machine.heliolift;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;

import java.math.BigInteger;

/**
 * One station and one server tick. The caller owns consent, reservations and the write-ahead journal.
 * A failed write with an uncertain outcome propagates to that journal and must never be retried here.
 * Quantities are items or Forge mB. Missing inventory information is distinct from known zero stock.
 */
public interface HelioliftIndustrialLink {
    static HelioliftIndustrialLink connect(ServerLevel level, HelioliftLedger.Station station, ServerPlayer owner) {
        return HelioliftIndustrialBridge.open(level, station, owner);
    }

    boolean registered(String id, boolean fluid);

    /** Output grid plus distinct physical outputs. An unreadable connected output makes stock unknown (-1). */
    long stock(String id, boolean fluid);

    /** Extraction quote across physical inputs and the powered input grid, or -1 if neither is observable. */
    long available(String id, boolean fluid);

    /** True if a powered grid or an attached output can accept any part of this batch. Reserves nothing. */
    boolean accepts(String id, boolean fluid, long amount);

    long extract(String id, boolean fluid, long amount);
    long insert(String id, boolean fluid, long amount);

    BigInteger energy();
    boolean debit(BigInteger amount);

    /** Only a charge actually made through this same link can be reversed. */
    void refund(BigInteger amount);
}
