package com.dishanhai.gt_shanhai.integration.jei;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaJeiViewTest {
    private record Row(ResourceLocation id) {
        Row(String id) { this(new ResourceLocation("gtceu", id)); }
    }

    @Test void nativeListRemainsLazyAndRetainsItsOriginalEntries() {
        var source = List.of(new Row("a"), new Row("b"));
        var reads = new AtomicInteger();
        var stream = AsteriaJeiView.combine(Stream.empty(), source.stream().peek(row -> reads.incrementAndGet()), Row::id);
        assertEquals(0, reads.get());
        assertSame(source.getFirst(), stream.findFirst().orElseThrow());
        assertEquals(1, reads.get());
    }

    @Test void customOverridesStayLocalAndReloadDropsOldReferences() {
        var custom = new Row("added");
        var override = new Row("a");
        var inherited = new Row("a");
        var original = new Row("b");
        var source = List.of(inherited, original);
        var rows = AsteriaJeiView.combine(Stream.of(custom, override), source.stream(), Row::id).toList();
        assertEquals(List.of(custom, override, original), rows);
        assertSame(override, rows.get(1));
        assertSame(original, rows.getLast());
        assertSame(inherited, source.getFirst());
        var replacement = new Row("a");
        var next = AsteriaJeiView.combine(Stream.empty(), Stream.of(replacement), Row::id).toList();
        assertEquals(1, next.size());
        assertSame(replacement, next.getFirst());
    }

    @Test void onlyTheDedicatedCollectionPageProjectsNativeChanges() {
        var collection = new ResourceLocation("gtceu", "asteria_collection");
        assertTrue(AsteriaJeiView.affected("gtceu:miner_module", collection));
        assertTrue(AsteriaJeiView.affected("gtceu:asteria_collection", collection));
        assertFalse(AsteriaJeiView.affected("gtceu:asteria_mining", collection));
        assertFalse(AsteriaJeiView.affected("gtceu:asteria_collection", new ResourceLocation("gtceu", "miner_module")));
    }
}
