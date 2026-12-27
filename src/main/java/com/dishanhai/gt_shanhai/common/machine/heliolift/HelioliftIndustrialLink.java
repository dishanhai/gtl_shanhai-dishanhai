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

    /** Output grid inventory, or -1 if unavailable. */
    long stock(String id, boolean fluid);

    /** Powered extraction quote on the input grid, or -1 if unavailable. */
    long available(String id, boolean fluid);

    /** True if the powered output grid can currently accept any part of this batch. Reserves nothing. */
    boolean accepts(String id, boolean fluid, long amount);

    long extract(String id, boolean fluid, long amount);
    long insert(String id, boolean fluid, long amount);

    BigInteger energy();
    boolean debit(BigInteger amount);

    /** Only a charge actually made through this same link can be reversed. */
    void refund(BigInteger amount);
}
