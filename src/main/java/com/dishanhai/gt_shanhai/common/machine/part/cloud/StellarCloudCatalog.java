package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import org.jetbrains.annotations.Nullable;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.LongSupplier;

/** 山海：原件權威目錄。所有可變 NBT 都在邊界複製；租約不因卸載逾時而釋放。 */
public final class StellarCloudCatalog {
    private static final int SCHEMA = 1;
    private final Map<UUID, Row> entries = new HashMap<>();
    private final NavigableMap<Long, Row> orderedRows = new TreeMap<>();
    private final Map<UUID, UUID> receipts = new LinkedHashMap<>();
    private TypeIndex index = new TypeIndex();
    private Classification pendingClassification;
    private long lastOrdinal, orderEpoch, orderSequence;
    private long classificationTarget = Long.MIN_VALUE, classificationTick = Long.MIN_VALUE;
    private long revision;
    private long leaseRevision;
    final StellarCloudPreviewBudget.Shared previewBudget = new StellarCloudPreviewBudget.Shared();

    public record Upload(UUID entry, boolean inserted) {}

    public static final class Row {
        private final StellarCloudCatalog catalog;
        private final UUID id;
        private final long ordinal;
        private final CompoundTag original, configuration;
        private UUID executor;
        private boolean withdrawRequested;

        private Row(StellarCloudCatalog catalog, UUID id, CompoundTag original, CompoundTag configuration) {
            this.catalog = catalog;
            this.id = id;
            this.ordinal = ++catalog.lastOrdinal;
            this.original = original.copy();
            this.configuration = configuration.copy();
        }
        public UUID id() { return id; }
        public CompoundTag original() { return original.copy(); }
        public CompoundTag configuration() { return configuration.copy(); }
        public Set<String> types() { return catalog.index.rowTypes(id); }
        public boolean leased() { return executor != null; }
        public boolean withdrawRequested() { return withdrawRequested; }
    }

    public Upload upload(UUID operation, CompoundTag original, CompoundTag configuration, Set<String> types) {
        return upload(Objects.requireNonNull(operation), original, configuration, types, () -> true);
    }

    /** A live terminal debits in this call and never recovers by operation ID. Do not log a receipt. */
    @Nullable Upload uploadFromLiveSource(CompoundTag original, CompoundTag configuration, Set<String> types,
            BooleanSupplier debitSource) {
        return upload(null, original, configuration, types, debitSource);
    }

    /** Both paths check duplicates before any debit. Only a recoverable machine operation persists a receipt. */
    private @Nullable Upload upload(@Nullable UUID operation, CompoundTag original, CompoundTag configuration,
            Set<String> types, BooleanSupplier debitSource) {
        Objects.requireNonNull(original);
        if (original.isEmpty()) throw new IllegalArgumentException("Empty cloud original");
        UUID receipt = operation == null ? null : receipts.get(operation);
        if (receipt != null) return new Upload(receipt, false);
        CompoundTag single = original.copy();
        single.putByte("Count", (byte) 1);
        for (Row existing : orderedRows.values()) {
            if (existing.original.equals(single) && existing.configuration.equals(configuration)) {
                return new Upload(existing.id, false);
            }
        }
        UUID id = UUID.randomUUID();
        Row row = new Row(this, id, single, configuration);
        Set<String> indexedTypes = copyTypes(types);
        if (!debitSource.getAsBoolean()) return null;
        insert(row, indexedTypes);
        if (pendingClassification != null) {
            // Newly uploaded rows already use the current recipes. Retain their order ahead of reclassified rows.
            pendingClassification.index.put(row, index.memberships.get(row.id));
        }
        if (operation != null) receipts.put(operation, id);
        revision++;
        return new Upload(id, true);
    }

    public Row entry(UUID id) { return entries.get(id); }
    public UUID receipt(UUID operation) { return receipts.get(operation); }
    public int size() { return entries.size(); }
    public long revision() { return revision; }
    public long leaseRevision() { return leaseRevision; }
    public List<UUID> ids() { return orderedRows.values().stream().map(Row::id).toList(); }
    public Set<String> types() { return Set.copyOf(index.byType.keySet()); }

    public List<UUID> candidates(Set<String> types) {
        List<UUID> result = new ArrayList<>();
        var cursor = candidateRows(types);
        while (cursor.hasNext()) {
            Row row = cursor.next();
            if (row != null && !row.withdrawRequested()) result.add(row.id());
        }
        return List.copyOf(result);
    }

    /** Only reads the next indexed row on demand; no list or NBT copy at revision publication. */
    Iterator<Row> candidateRows(Set<String> types) {
        if (types.isEmpty()) return Collections.emptyIterator();
        List<NavigableSet<Rank>> groups = new ArrayList<>(types.size() + 1);
        groups.add(index.unclassified);
        for (String type : types) {
            var rows = index.byType.get(type);
            if (rows != null) groups.add(rows);
        }
        return new Iterator<>() {
            private int group;
            private Rank next = findNext(null);

            private Rank findNext(@Nullable Rank after) {
                while (group < groups.size()) {
                    var rows = groups.get(group);
                    if (after == null && !rows.isEmpty()) return rows.first();
                    Rank following = after == null ? null : rows.higher(after);
                    if (following != null) return following;
                    group++;
                    after = null;
                }
                return null;
            }

            @Override public boolean hasNext() { return next != null; }
            @Override public Row next() {
                if (next == null) throw new NoSuchElementException();
                Rank candidate = next;
                int current = group;
                next = findNext(candidate);
                // Preserve unknown-first and host-type precedence without collecting a whole union.
                // A duplicate or a row removed by a reentrant callback still costs one budget unit.
                for (int i = 0; i < current; i++) if (groups.get(i).contains(candidate)) return null;
                return entries.get(candidate.entry);
            }
        };
    }

    private static Set<String> copyTypes(Set<String> types) {
        return Collections.unmodifiableSet(new LinkedHashSet<>(types));
    }

    private void insert(Row row, Set<String> types) {
        entries.put(row.id, row);
        orderedRows.put(row.ordinal, row);
        index.put(row, membership(row, types, orderEpoch));
    }

    private Membership membership(Row row, Set<String> types, long epoch) {
        return new Membership(types, new Rank(epoch, ++orderSequence, row.id));
    }

    /** 配方重載只更新分類；原件、來源操作與在途租約不改變。 */
    public void reclassify(UUID id, Set<String> types) {
        Row row = entries.get(id);
        if (row == null || row.types().equals(types)) return;
        if (pendingClassification != null) {
            Membership staged = pendingClassification.index.memberships.get(id);
            if (staged != null) {
                if (!staged.types.equals(row.types())) pendingClassification.changed--;
                if (!staged.types.equals(types)) pendingClassification.changed++;
            }
        }
        index.remove(row);
        index.put(row, membership(row, copyTypes(types), orderEpoch));
        revision++;
    }

    /** Amortizes both derivation and index construction. Only a complete, current index is visible. */
    boolean refreshClassification(LongSupplier revisionSource, long tick, int budget,
                                  Function<Row, Iterator<String>> classifier) {
        long recipeRevision = revisionSource.getAsLong();
        if (classificationTarget != recipeRevision) {
            classificationTarget = recipeRevision;
            pendingClassification = new Classification(lastOrdinal, orderEpoch + 1);
        }
        // A second reload in the same tick discards pending state but does not get a second time slice.
        if (pendingClassification == null || classificationTick == tick || budget <= 0) return false;
        classificationTick = tick;
        Classification pass = pendingClassification;
        for (int step = 0; step < budget; step++) {
            if (pass.current == null) {
                var next = orderedRows.higherEntry(pass.after);
                if (next == null || next.getKey() > pass.through) {
                    pendingClassification = null;
                    if (pass.changed == 0 || recipeRevision != revisionSource.getAsLong()) return false;
                    index = pass.index;
                    orderEpoch = pass.epoch;
                    revision++;
                    return true;
                }
                pass.current = next.getValue();
                pass.after = next.getKey();
                try {
                    pass.candidates = classifier.apply(pass.current);
                } catch (RuntimeException unavailable) {
                    pass.candidates = Collections.emptyIterator();
                }
                continue;
            }
            try {
                if (pass.candidates.hasNext()) {
                    String type = pass.candidates.next();
                    if (type != null && !type.isEmpty()) pass.types.add(type);
                    continue;
                }
            } catch (RuntimeException unavailable) {
                pass.types.clear();
            }
            Membership previous = index.memberships.get(pass.current.id);
            if (previous.types.equals(pass.types)) {
                pass.index.put(pass.current, previous);
            } else {
                pass.index.put(pass.current, membership(pass.current, copyTypes(pass.types), pass.epoch));
                pass.changed++;
            }
            pass.clearCurrent();
        }
        return false;
    }

    private record Rank(long epoch, long sequence, UUID entry) implements Comparable<Rank> {
        @Override public int compareTo(Rank other) {
            int generations = Long.compare(epoch, other.epoch);
            return generations != 0 ? generations : Long.compare(sequence, other.sequence);
        }
    }

    private record Membership(Set<String> types, Rank rank) {}

    private static final class TypeIndex {
        final Map<UUID, Membership> memberships = new HashMap<>();
        final Map<String, NavigableSet<Rank>> byType = new HashMap<>();
        final NavigableSet<Rank> unclassified = new TreeSet<>();

        Set<String> rowTypes(UUID id) {
            Membership row = memberships.get(id);
            return row == null ? Set.of() : row.types;
        }

        void put(Row row, Membership membership) {
            memberships.put(row.id, membership);
            if (membership.types.isEmpty()) unclassified.add(membership.rank);
            else for (String type : membership.types)
                byType.computeIfAbsent(type, ignored -> new TreeSet<>()).add(membership.rank);
        }

        void remove(Row row) {
            Membership indexed = memberships.remove(row.id);
            if (indexed == null) return;
            if (indexed.types.isEmpty()) unclassified.remove(indexed.rank);
            else for (String type : indexed.types) {
                var ranks = byType.get(type);
                ranks.remove(indexed.rank);
                if (ranks.isEmpty()) byType.remove(type);
            }
        }
    }

    private static final class Classification {
        final long through, epoch;
        final TypeIndex index = new TypeIndex();
        final Set<String> types = new LinkedHashSet<>();
        long after;
        Row current;
        Iterator<String> candidates;
        int changed;

        Classification(long through, long epoch) { this.through = through; this.epoch = epoch; }
        void clearCurrent() { current = null; candidates = null; types.clear(); }
    }

    public boolean claim(UUID executor, UUID entry) {
        Objects.requireNonNull(executor);
        Row row = entries.get(entry);
        if (row == null || row.withdrawRequested || row.executor != null && !executor.equals(row.executor)) return false;
        if (row.executor == null) { row.executor = executor; leaseRevision++; }
        return true;
    }

    public boolean owns(UUID executor, UUID entry) {
        Row row = entries.get(entry);
        return row != null && executor != null && executor.equals(row.executor);
    }

    public void release(UUID executor, UUID entry) {
        Row row = entries.get(entry);
        if (row != null && executor != null && executor.equals(row.executor)) {
            row.executor = null; leaseRevision++;
        }
    }

    /** 先停止發布與接新單；原件與舊租約留到執行端安全排空。 */
    public boolean requestWithdrawal(UUID entry) {
        Row row = entries.get(entry);
        if (row == null) return false;
        if (!row.withdrawRequested) { row.withdrawRequested = true; revision++; }
        return true;
    }

    public CompoundTag withdraw(UUID entry) {
        Row row = entries.get(entry);
        if (row == null || row.executor != null) return null;
        entries.remove(entry);
        orderedRows.remove(row.ordinal);
        if (pendingClassification != null) {
            Membership staged = pendingClassification.index.memberships.get(row.id);
            if (staged != null && !staged.types.equals(row.types())) pendingClassification.changed--;
            pendingClassification.index.remove(row);
            if (pendingClassification.current == row) pendingClassification.clearCurrent();
        }
        index.remove(row);
        revision++;
        return row.original();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag(); tag.putInt("schema", SCHEMA); tag.putLong("revision", revision); tag.putLong("leaseRevision", leaseRevision);
        ListTag rows = new ListTag();
        for (Row row : orderedRows.values()) {
            CompoundTag data = new CompoundTag(); data.putUUID("id", row.id);
            data.put("original", row.original()); data.put("configuration", row.configuration());
            data.putBoolean("withdrawRequested", row.withdrawRequested);
            ListTag types = new ListTag(); row.types().forEach(type -> types.add(StringTag.valueOf(type))); data.put("types", types);
            if (row.executor != null) data.putUUID("executor", row.executor);
            rows.add(data);
        }
        ListTag operations = new ListTag();
        receipts.forEach((op, id) -> { CompoundTag data = new CompoundTag(); data.putUUID("operation", op); data.putUUID("entry", id); operations.add(data); });
        tag.put("entries", rows); tag.put("receipts", operations);
        return tag;
    }

    public static StellarCloudCatalog load(CompoundTag tag) {
        if (tag.getInt("schema") != SCHEMA) throw new IllegalArgumentException("Unsupported stellar cloud schema");
        StellarCloudCatalog catalog = new StellarCloudCatalog();
        ListTag rows = tag.getList("entries", Tag.TAG_COMPOUND);
        for (int i = 0; i < rows.size(); i++) {
            CompoundTag data = rows.getCompound(i);
            if (!data.hasUUID("id") || data.getCompound("original").isEmpty()
                    || data.contains("executor") && !data.hasUUID("executor")) throw new IllegalArgumentException("Invalid cloud row");
            UUID id = data.getUUID("id");
            Set<String> types = new LinkedHashSet<>();
            ListTag savedTypes = data.getList("types", Tag.TAG_STRING);
            for (int type = 0; type < savedTypes.size(); type++) {
                String name = savedTypes.getString(type); if (!name.isBlank()) types.add(name);
            }
            Row row = new Row(catalog, id, data.getCompound("original"), data.getCompound("configuration"));
            row.withdrawRequested = data.getBoolean("withdrawRequested");
            if (data.hasUUID("executor")) row.executor = data.getUUID("executor");
            if (catalog.entries.containsKey(id)) throw new IllegalArgumentException("Duplicate cloud identity");
            catalog.insert(row, copyTypes(types));
        }
        ListTag receipts = tag.getList("receipts", Tag.TAG_COMPOUND);
        for (int i = 0; i < receipts.size(); i++) {
            CompoundTag data = receipts.getCompound(i);
            if (!data.hasUUID("operation") || !data.hasUUID("entry")) throw new IllegalArgumentException("Invalid cloud operation receipt");
            if (catalog.receipts.putIfAbsent(data.getUUID("operation"), data.getUUID("entry")) != null)
                throw new IllegalArgumentException("Duplicate cloud operation");
        }
        catalog.revision = tag.getLong("revision");
        catalog.leaseRevision = tag.getLong("leaseRevision");
        return catalog;
    }
}
