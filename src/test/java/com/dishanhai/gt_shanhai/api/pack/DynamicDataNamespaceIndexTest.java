package com.dishanhai.gt_shanhai.api.pack;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DynamicDataNamespaceIndexTest {
    @Test
    void separatesNamespacesWithoutLosingPathTypesOrOrder() {
        var index = new DynamicDataNamespaceIndex();
        var data = new LinkedHashMap<ResourceLocation, byte[]>();
        var recipe = new ResourceLocation("gtceu", "recipes/steel.json");
        var tag = new ResourceLocation("gtceu", "tags/items/plates.json");
        var other = new ResourceLocation("gt_shanhai", "recipes/steel.json");
        for (var id : List.of(recipe, other, tag)) data.put(id, new byte[0]);
        assertEquals(Set.of("gtceu", "gt_shanhai"), index.namespaces(data.keySet()));
        assertEquals(List.of(recipe, tag), index.resources(data.keySet(), "gtceu"));
        assertEquals(List.of(other), index.resources(data.keySet(), "gt_shanhai"));
        assertEquals(List.of(), index.resources(data.keySet(), "missing"));
    }

    @Test
    void refreshesAfterNewIdsAndSameSizeDatapackReload() {
        var index = new DynamicDataNamespaceIndex();
        var data = new LinkedHashMap<ResourceLocation, byte[]>();
        var old = new ResourceLocation("gtceu", "recipes/old.json");
        var next = new ResourceLocation("gt_shanhai", "recipes/new.json");
        assertEquals(Set.of(), index.namespaces(data.keySet()));
        data.put(old, new byte[0]);
        assertEquals(List.of(old), index.resources(data.keySet(), "gtceu"));
        data.clear();
        index.clear();
        data.put(next, new byte[0]);
        assertEquals(Set.of("gt_shanhai"), index.namespaces(data.keySet()));
        assertEquals(List.of(next), index.resources(data.keySet(), "gt_shanhai"));
    }
}
