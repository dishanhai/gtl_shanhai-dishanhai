package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import org.junit.jupiter.api.Test;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.BooleanSupplier;
import static org.junit.jupiter.api.Assertions.*;

/** 山海：原件與租約以真實 NBT 目錄驗證，不需啟動遊戲。 */
class StellarCloudCatalogTest {
    private CompoundTag pattern(String name) {
        CompoundTag tag = new CompoundTag(); tag.putString("id", name); tag.putInt("Count", 1); return tag;
    }
    @Test void uploadIsIdempotentAndCopiesOriginal() {
        var catalog = new StellarCloudCatalog(); var op = UUID.randomUUID(); var original = pattern("ae2:processing_pattern");
        var first = catalog.upload(op, original, new CompoundTag(), Set.of("gtceu:lathe"));
        original.putInt("Count", 99);
        assertTrue(first.inserted()); assertEquals(1, catalog.entry(first.entry()).original().getInt("Count"));
        assertFalse(catalog.upload(op, original, new CompoundTag(), Set.of()).inserted());
        assertEquals(1, catalog.size());
    }
    @Test void duplicateDoesNotConsumeAnotherOriginal() {
        var catalog = new StellarCloudCatalog(); var tag = pattern("ae2:processing_pattern");
        var a = catalog.upload(UUID.randomUUID(), tag, new CompoundTag(), Set.of("gtceu:lathe"));
        var b = catalog.upload(UUID.randomUUID(), tag, new CompoundTag(), Set.of("gtceu:lathe"));
        assertFalse(b.inserted()); assertEquals(a.entry(), b.entry()); assertEquals(1, catalog.size());
    }
    @Test void remoteUploadDebitsOnlyOnceAndSkipsAnIdenticalOriginal() {
        var catalog = new StellarCloudCatalog();
        var debits = new AtomicInteger();
        BooleanSupplier debit = () -> debits.incrementAndGet() == 1;
        var original = pattern("ae2:processing_pattern");

        var first = catalog.uploadFromLiveSource(original, new CompoundTag(), Set.of(), debit);
        assertTrue(first.inserted());
        var reopened = StellarCloudCatalog.load(catalog.save());
        var duplicate = reopened.uploadFromLiveSource(original, new CompoundTag(), Set.of(), debit);
        assertFalse(duplicate.inserted());
        assertEquals(first.entry(), duplicate.entry());
        assertEquals(1, debits.get());
        assertEquals(1, reopened.size());
        assertTrue(reopened.save().getList("receipts", Tag.TAG_COMPOUND).isEmpty());
    }
    @Test void remoteUploadWithAnUnavailableSourceLeavesCatalogUntouchedUntilRetry() {
        var catalog = new StellarCloudCatalog();
        var original = pattern("ae2:processing_pattern");
        var before = catalog.save();
        var attempts = new AtomicInteger();
        assertNull(catalog.uploadFromLiveSource(original, new CompoundTag(), Set.of("x"),
                () -> attempts.incrementAndGet() == 2));
        assertEquals(before, catalog.save());
        assertTrue(catalog.uploadFromLiveSource(original, new CompoundTag(), Set.of("x"),
                () -> attempts.incrementAndGet() == 2).inserted());
        assertEquals(2, attempts.get());
        assertEquals(1, catalog.size());
        assertEquals(1L, catalog.revision());
        assertTrue(catalog.save().getList("receipts", Tag.TAG_COMPOUND).isEmpty());
    }
    @Test void liveUploadAndWithdrawalDoNotGrowHistoricalReceiptsAcrossReopen() {
        var catalog = new StellarCloudCatalog();
        UUID recovery = new UUID(7, 19);
        var original = pattern("ae2:processing_pattern");
        UUID historical = catalog.upload(recovery, original, new CompoundTag(), Set.of("x")).entry();
        assertNotNull(catalog.withdraw(historical));
        var oldReceipts = catalog.save().getList("receipts", Tag.TAG_COMPOUND);

        var debits = new AtomicInteger();
        for (int i = 0; i < 64; i++) {
            var live = catalog.uploadFromLiveSource(original, new CompoundTag(), Set.of("x"), () -> {
                debits.incrementAndGet();
                return true;
            });
            assertTrue(live.inserted());
            assertEquals(original.getString("id"), catalog.withdraw(live.entry()).getString("id"));
        }
        assertEquals(64, debits.get());
        var reopened = StellarCloudCatalog.load(catalog.save());
        assertEquals(0, reopened.size());
        assertEquals(oldReceipts, reopened.save().getList("receipts", Tag.TAG_COMPOUND));
        assertEquals(historical, reopened.receipt(recovery));
        assertEquals(new StellarCloudCatalog.Upload(historical, false),
                reopened.upload(recovery, original, new CompoundTag(), Set.of("x")));
        assertEquals(0, reopened.size());
    }
    @Test void machineRetriesAndLiveReceiptsStayIsolatedAcrossWorldSaves(
            @org.junit.jupiter.api.io.TempDir java.nio.file.Path dir) throws java.io.IOException {
        var first = new StellarCloudSavedData();
        UUID owner = UUID.randomUUID(), operation = UUID.randomUUID();
        var library = first.defaultLibrary(owner);
        var catalog = library.catalog();
        var initial = pattern("ae2:processing_pattern");
        var receipt = catalog.upload(operation, initial, new CompoundTag(), Set.of("x"));
        var live = pattern("ae2:crafting_pattern");
        var debits = new AtomicInteger();
        BooleanSupplier debit = () -> debits.incrementAndGet() == 1;
        assertTrue(catalog.uploadFromLiveSource(live, new CompoundTag(), Set.of("y"), debit).inserted());

        var file = dir.resolve("cloud.dat").toFile();
        net.minecraft.nbt.NbtIo.writeCompressed(first.save(new CompoundTag()), file);
        var loaded = StellarCloudSavedData.load(net.minecraft.nbt.NbtIo.readCompressed(file));
        assertTrue(loaded.healthy());
        var reopened = loaded.library(library.id()).catalog();
        // Replaying the interrupted inbox operation must not create or charge a second copy.
        assertEquals(new StellarCloudCatalog.Upload(receipt.entry(), false),
                reopened.upload(operation, initial, new CompoundTag(), Set.of("x")));
        assertFalse(reopened.uploadFromLiveSource(live, new CompoundTag(), Set.of("y"), debit).inserted());
        assertEquals(1, debits.get());
        assertEquals(2, reopened.size());
        assertEquals(1, reopened.save().getList("receipts", Tag.TAG_COMPOUND).size());

        var other = new StellarCloudSavedData().defaultLibrary(owner).catalog();
        assertNull(other.receipt(operation));
        assertTrue(other.upload(operation, initial, new CompoundTag(), Set.of("x")).inserted());
        assertNotEquals(receipt.entry(), other.receipt(operation));
        assertEquals(receipt.entry(), reopened.receipt(operation));
        assertThrows(NullPointerException.class, () -> reopened.upload(null, initial, new CompoundTag(), Set.of()));
    }
    @Test void exclusiveLeaseBlocksWithdrawalAndForeignRelease() {
        var catalog = new StellarCloudCatalog(); UUID entry = catalog.upload(UUID.randomUUID(), pattern("a"), new CompoundTag(), Set.of("x")).entry();
        UUID owner = UUID.randomUUID(), other = UUID.randomUUID();
        assertTrue(catalog.claim(owner, entry)); assertTrue(catalog.claim(owner, entry)); assertFalse(catalog.claim(other, entry));
        assertNull(catalog.withdraw(entry)); catalog.release(other, entry); assertTrue(catalog.owns(owner, entry));
        catalog.release(owner, entry); assertNotNull(catalog.withdraw(entry)); assertEquals(0, catalog.size());
    }
    @Test void roundTripKeepsLeasesTypesAndUploadReceipts() {
        var catalog = new StellarCloudCatalog(); UUID operation = UUID.randomUUID(), owner = UUID.randomUUID();
        UUID entry = catalog.upload(operation, pattern("a"), new CompoundTag(), Set.of("x", "y")).entry();
        catalog.claim(owner, entry); var loaded = StellarCloudCatalog.load(catalog.save());
        assertTrue(loaded.owns(owner, entry)); assertEquals(Set.of("x", "y"), loaded.entry(entry).types());
        assertFalse(loaded.upload(operation, pattern("b"), new CompoundTag(), Set.of()).inserted());
        assertEquals(1, loaded.size());
    }
    @Test void rejectsUnknownSchemaAndMalformedLease() {
        CompoundTag bad = new CompoundTag(); bad.putInt("schema", 100);
        assertThrows(IllegalArgumentException.class, () -> StellarCloudCatalog.load(bad));
        var catalog = new StellarCloudCatalog(); catalog.upload(UUID.randomUUID(), pattern("a"), new CompoundTag(), Set.of("x"));
        CompoundTag malformed = catalog.save(); malformed.getList("entries", 10).getCompound(0).putString("executor", "invalid");
        assertThrows(IllegalArgumentException.class, () -> StellarCloudCatalog.load(malformed));
    }
    @Test void typeIndexIncludesUnclassifiedButNotUnrelatedPatterns() {
        var catalog = new StellarCloudCatalog();
        UUID a = catalog.upload(UUID.randomUUID(), pattern("a"), new CompoundTag(), Set.of("x")).entry();
        UUID b = catalog.upload(UUID.randomUUID(), pattern("b"), new CompoundTag(), Set.of()).entry();
        catalog.upload(UUID.randomUUID(), pattern("c"), new CompoundTag(), Set.of("y"));
        assertEquals(Set.of(a,b), Set.copyOf(catalog.candidates(Set.of("x"))));
        assertTrue(catalog.candidates(Set.of()).isEmpty());
    }
    @Test void exposedNbtCannotMutateAuthorityAndWithdrawalDoesNotReplayUpload() {
        var catalog = new StellarCloudCatalog(); UUID op = UUID.randomUUID();
        var upload = catalog.upload(op, pattern("a"), new CompoundTag(), Set.of("x"));
        catalog.entry(upload.entry()).original().putString("id", "tampered");
        assertEquals("a", catalog.entry(upload.entry()).original().getString("id"));
        assertNotNull(catalog.withdraw(upload.entry()));
        assertFalse(catalog.upload(op, pattern("a"), new CompoundTag(), Set.of("x")).inserted());
        assertEquals(0, catalog.size());
    }
    @Test void reclassificationMovesTypeIndexWithoutChangingOriginalOrLease() {
        var catalog = new StellarCloudCatalog(); UUID owner = UUID.randomUUID();
        UUID id = catalog.upload(UUID.randomUUID(), pattern("a"), new CompoundTag(), Set.of("old")).entry();
        catalog.claim(owner, id); long revision = catalog.revision();
        catalog.reclassify(id, Set.of("new"));
        assertTrue(catalog.revision() > revision); assertTrue(catalog.candidates(Set.of("old")).isEmpty());
        assertEquals(java.util.List.of(id), catalog.candidates(Set.of("new")));
        assertTrue(catalog.owns(owner, id)); assertEquals("a", catalog.entry(id).original().getString("id"));
    }
    @Test void leaseChangesKeepCandidateContentRevisionStable() {
        var catalog = new StellarCloudCatalog(); UUID owner = UUID.randomUUID();
        UUID id = catalog.upload(UUID.randomUUID(), pattern("a"), new CompoundTag(), Set.of("x")).entry();
        long revision = catalog.revision(), leases = catalog.leaseRevision();
        assertTrue(catalog.claim(owner, id)); assertEquals(revision, catalog.revision());
        assertTrue(catalog.leaseRevision() > leases);
        catalog.release(owner, id); assertEquals(revision, catalog.revision());
    }

    @Test void sixteenFullBundlesConsumeOnlyOneSharedSliceAndPublishOnce() {
        var catalog = new StellarCloudCatalog();
        for (int i = 0; i < 16; i++)
            catalog.upload(UUID.randomUUID(), pattern("bundle" + i), new CompoundTag(), Set.of("old"));
        long initial = catalog.revision();
        var first = catalog.entry(catalog.ids().getFirst());
        var evaluated = new AtomicInteger();
        int tick = 0;
        int highWater = 0;
        boolean published;
        do {
            int before = evaluated.get();
            published = catalog.refreshClassification(() -> 12, tick, 64, row -> new Iterator<>() {
                int candidate;
                @Override public boolean hasNext() { return candidate < 4096; }
                @Override public String next() {
                    evaluated.incrementAndGet();
                    return ++candidate == 4096 ? "new" : null;
                }
            });
            highWater = Math.max(highWater, evaluated.get() - before);
            assertFalse(catalog.refreshClassification(() -> 12, tick, 64, row -> fail("no second slice in one tick")));
            if (!published) {
                assertEquals(initial, catalog.revision());
                assertEquals(Set.of("old"), first.types());
            }
            assertTrue(tick++ < 2048, "bounded progress");
        } while (!published);
        assertEquals(65_536, evaluated.get());
        assertEquals(64, highWater);
        assertEquals(initial + 1, catalog.revision());
        assertEquals(16, catalog.candidates(Set.of("new")).size());
        assertTrue(catalog.candidates(Set.of("old")).isEmpty());
        assertSame(first, catalog.entry(first.id()), "publication must not reconstruct the original row");
    }

    @Test void secondReloadDiscardsOldIndexAndLiveUploadWithdrawalLeaseArePreserved() {
        var catalog = new StellarCloudCatalog();
        var owner = UUID.randomUUID();
        var first = catalog.upload(UUID.randomUUID(), pattern("a"), new CompoundTag(), Set.of("old")).entry();
        var removed = catalog.upload(UUID.randomUUID(), pattern("b"), new CompoundTag(), Set.of("old")).entry();
        var last = catalog.upload(UUID.randomUUID(), pattern("c"), new CompoundTag(), Set.of("old")).entry();
        assertTrue(catalog.claim(owner, first));
        assertFalse(catalog.refreshClassification(() -> 1, 120, 4, row -> List.of("discarded").iterator()));
        assertTrue(catalog.requestWithdrawal(first));
        assertNotNull(catalog.withdraw(removed));
        assertFalse(catalog.refreshClassification(() -> 2, 120, 64, row -> fail("new revision does not double slice")));
        UUID live = catalog.uploadFromLiveSource(pattern("live"), new CompoundTag(), Set.of("new"), () -> true).entry();
        assertEquals(Set.of("old"), catalog.entry(last).types());
        assertTrue(catalog.refreshClassification(() -> 2, 121, 64, row -> {
            assertNotEquals(live, row.id());
            return List.of("new").iterator();
        }));
        assertEquals(List.of(live, last), catalog.candidates(Set.of("discarded", "new")));
        assertTrue(catalog.owns(owner, first));
        assertTrue(catalog.entry(first).withdrawRequested());
        assertNull(catalog.entry(removed));
        var loaded = StellarCloudCatalog.load(catalog.save());
        assertTrue(loaded.owns(owner, first));
        assertTrue(loaded.entry(first).withdrawRequested());
        assertEquals(List.of(last, live), loaded.candidates(Set.of("new")));
        assertEquals(catalog.revision(), loaded.revision());
    }

    @Test void emptyNoOpAndMalformedRowsRemainAtomicThroughPublication() {
        var catalog = new StellarCloudCatalog();
        assertFalse(catalog.refreshClassification(() -> 10, 50, 64, row -> fail("empty world")));
        UUID id = catalog.upload(UUID.randomUUID(), pattern("bad"), new CompoundTag(), Set.of("old")).entry();
        long initial = catalog.revision();
        assertFalse(catalog.refreshClassification(() -> 11, 51, 8, row -> List.of("old").iterator()));
        assertEquals(initial, catalog.revision());
        assertFalse(catalog.refreshClassification(() -> 12, 52, 2, row -> new Iterator<>() {
            boolean failed;
            @Override public boolean hasNext() { return true; }
            @Override public String next() {
                if (failed) throw new IllegalArgumentException("damaged data");
                failed = true;
                return "not-published";
            }
        }));
        assertEquals(Set.of("old"), catalog.entry(id).types());
        assertTrue(catalog.refreshClassification(() -> 12, 53, 64, row -> fail("resume existing cursor")));
        assertTrue(catalog.entry(id).types().isEmpty());
        assertEquals(List.of(id), catalog.candidates(Set.of("any_host_type")));
    }

    @Test void lazyCursorMergesTypesWithoutDuplicatingRowsOrReadingAnotherType() {
        var catalog = new StellarCloudCatalog();
        UUID both = catalog.upload(UUID.randomUUID(), pattern("both"), new CompoundTag(), Set.of("a", "b")).entry();
        catalog.upload(UUID.randomUUID(), pattern("other"), new CompoundTag(), Set.of("c"));
        UUID unknown = catalog.upload(UUID.randomUUID(), pattern("unknown"), new CompoundTag(), Set.of()).entry();
        var cursor = catalog.candidateRows(Set.of("a", "b"));
        assertEquals(unknown, cursor.next().id());
        assertEquals(both, cursor.next().id());
        assertNull(cursor.next(), "the already seen type entry spends a bounded candidate unit");
        assertFalse(cursor.hasNext());
        assertEquals(List.of(unknown, both), catalog.candidates(Set.of("a", "b")));
    }

    @Test void neverPublishesIfRecipeRevisionChangesInsideTheLastSlice() {
        var catalog = new StellarCloudCatalog();
        UUID id = catalog.upload(UUID.randomUUID(), pattern("original"), new CompoundTag(), Set.of("old")).entry();
        var recipeRevision = new AtomicLong(42L);
        assertFalse(catalog.refreshClassification(recipeRevision::get, 100, 64, row -> new Iterator<>() {
            boolean ready = true;
            @Override public boolean hasNext() { return ready; }
            @Override public String next() {
                ready = false;
                recipeRevision.incrementAndGet();
                return "stale";
            }
        }));
        assertEquals(Set.of("old"), catalog.entry(id).types());
        assertTrue(catalog.refreshClassification(recipeRevision::get, 101, 64, row -> List.of("new").iterator()));
        assertEquals(Set.of("new"), catalog.entry(id).types());
    }
}
