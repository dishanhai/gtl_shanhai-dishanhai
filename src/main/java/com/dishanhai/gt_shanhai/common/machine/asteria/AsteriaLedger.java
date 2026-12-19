package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.Comparator;
import java.util.HashMap;
import java.util.Map;

/** Statistics are committed on delivery. A paid recipe carries its own order id and full manifest. */
final class AsteriaLedger {
    private static final int MAX_PRODUCTS = 8192;
    private static final int VISIBLE_PRODUCTS = 32;
    private static final int VERSION = 1;
    private static final Product NONE = new Product(0, 0);

    private record Product(long count, long energy) {
        Product add(Product delta) {
            return new Product(sum(count, delta.count), sum(energy, delta.energy));
        }
    }

    private final Map<String, Product> products = new HashMap<>();
    private AsteriaPlan plan = AsteriaPlan.AUTO;
    private long revision, order, done, energy;
    private CompoundTag preserved;
    private ListTag leaders;
    private boolean incomplete;

    static long sum(long amount, long plus) {
        return plus > Long.MAX_VALUE - amount ? Long.MAX_VALUE : amount + plus;
    }

    AsteriaPlan plan() { return plan; }
    long revision() { return revision; }
    long order() { return order; }
    long done() { return done; }
    boolean complete() { return plan.targeted() && done >= plan.target(); }
    boolean valid() { return preserved == null; }
    void incomplete() { incomplete = true; }

    boolean change(AsteriaPlan next) {
        if (!valid() || revision == Long.MAX_VALUE) return false;
        // Raising the lane/CWU caps on a running objective must not lose completed or in-flight output.
        boolean sameGoal = !complete() && next.targeted() && plan.targeted()
                && next.recipe().equals(plan.recipe()) && next.product().equals(plan.product())
                && next.target() == plan.target();
        revision++;
        if (!sameGoal) {
            order = revision;
            done = 0;
        }
        plan = next;
        return true;
    }

    void worked(long eut) {
        if (eut >= 0) energy = sum(energy, eut);
        else incomplete = true;
    }

    void delivered(long paidOrder, Map<String, Long> amounts, long batchEnergy) {
        if (!valid()) return;
        for (var entry : amounts.entrySet()) {
            var id = entry.getKey();
            long quantity = entry.getValue();
            if (!AsteriaPlan.validId(id) || quantity < 1) continue;
            if (paidOrder == order && plan.targeted() && id.equals(plan.product()) && !complete()) {
                done = sum(done, quantity);
                if (complete() && revision < Long.MAX_VALUE) revision++;
            }
            if (products.size() < MAX_PRODUCTS || products.containsKey(id)) {
                // All co-products from the same batch refer to the same charge, never sum these as machine EU.
                products.merge(id, new Product(quantity, batchEnergy), Product::add);
                leaders = null;
            } else incomplete = true;
        }
    }

    private ListTag rows(boolean top) {
        var rows = new ListTag();
        var entries = products.entrySet().stream();
        if (top) entries = entries.sorted(Comparator
                .<Map.Entry<String, Product>>comparingLong(e -> e.getValue().count).reversed()
                .thenComparing(Map.Entry::getKey)).limit(VISIBLE_PRODUCTS);
        entries.forEach(e -> {
            var row = new CompoundTag();
            row.putString("Id", e.getKey());
            row.putLong("Count", e.getValue().count);
            row.putLong("Energy", e.getValue().energy);
            rows.add(row);
        });
        return rows;
    }

    CompoundTag view(long unit) {
        var tag = plan.write();
        tag.putLong("Done", done);
        tag.putLong("Unit", unit);
        tag.putLong("Excess", plan.excess(done, unit));
        tag.putLong("Energy", energy);
        var product = products.getOrDefault(plan.product(), NONE);
        tag.putLong("Produced", product.count);
        tag.putLong("ProducedEnergy", product.energy);
        if (leaders == null) leaders = rows(true);
        tag.put("Products", leaders.copy());
        tag.putBoolean("Incomplete", incomplete || !valid());
        return tag;
    }

    CompoundTag save() {
        if (!valid()) return preserved.copy();
        var tag = plan.write();
        tag.putInt("Schema", VERSION);
        tag.putLong("Revision", revision);
        tag.putLong("Order", order);
        tag.putLong("Done", done);
        tag.putLong("Energy", energy);
        tag.putBoolean("Incomplete", incomplete);
        tag.put("Products", rows(false));
        return tag;
    }

    static AsteriaLedger load(CompoundTag tag) {
        var ledger = new AsteriaLedger();
        if (!ledger.restore(tag)) {
            ledger = new AsteriaLedger();
            ledger.preserved = tag.copy();
        }
        return ledger;
    }

    private boolean restore(CompoundTag tag) {
        if (tag.getInt("Schema") != VERSION || !tag.contains("Revision", Tag.TAG_LONG)
                || !tag.contains("Order", Tag.TAG_LONG) || !tag.contains("Done", Tag.TAG_LONG)
                || !tag.contains("Energy", Tag.TAG_LONG) || !(tag.get("Products") instanceof ListTag rows)
                || rows.size() > MAX_PRODUCTS) return false;
        plan = AsteriaPlan.read(tag);
        revision = tag.getLong("Revision");
        order = tag.getLong("Order");
        done = tag.getLong("Done");
        energy = tag.getLong("Energy");
        incomplete = tag.getBoolean("Incomplete");
        if (plan == null || revision < 0 || order < 0 || order > revision || done < 0 || energy < 0
                || plan.targeted() && order == 0 || !plan.targeted() && done != 0) return false;
        for (Tag value : rows) {
            if (!(value instanceof CompoundTag row) || !row.contains("Count", Tag.TAG_LONG)
                    || !row.contains("Energy", Tag.TAG_LONG)) return false;
            String id = row.getString("Id");
            var product = new Product(row.getLong("Count"), row.getLong("Energy"));
            if (!AsteriaPlan.validId(id) || product.count <= 0 || product.energy < 0
                    || products.putIfAbsent(id, product) != null) return false;
        }
        return true;
    }
}
