package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.function.LongFunction;
import java.util.function.LongUnaryOperator;

final class GuixuSpacetimeSupply {
    private GuixuSpacetimeSupply() {}

    record Source(Object inventory, LongUnaryOperator simulate, LongFunction<Withdrawal> withdraw) {}
    record Withdrawal(long amount, Runnable undo) {}
    private record Quote(Source source, long amount) {}

    static boolean drain(long needed, List<Source> sources) {
        var quotes = new ArrayList<Quote>();
        var byInventory = new IdentityHashMap<Object, Integer>();
        for (Source source : sources) {
            long amount = source.simulate().applyAsLong(needed);
            if (amount <= 0L) continue;
            Integer index = byInventory.putIfAbsent(source.inventory(), quotes.size());
            if (index == null) {
                quotes.add(new Quote(source, amount));
            } else if (amount > quotes.get(index).amount()) {
                quotes.set(index, new Quote(source, amount));
            }
        }

        long uncovered = needed;
        for (Quote quote : quotes) uncovered -= Math.min(uncovered, quote.amount());
        if (uncovered != 0L) return false;

        long remaining = needed;
        var withdrawals = new ArrayList<Withdrawal>();
        try {
            for (Quote quote : quotes) {
                long requested = Math.min(remaining, quote.amount());
                Withdrawal debit = quote.source().withdraw().apply(requested);
                if (debit.amount() > 0L) withdrawals.add(debit);
                if (debit.amount() != requested) return false;
                remaining -= requested;
                if (remaining == 0L) return true;
            }
            return false;
        } finally {
            if (remaining != 0L) {
                for (var applied : withdrawals.reversed()) applied.undo().run();
            }
        }
    }
}
