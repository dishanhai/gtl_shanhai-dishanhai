package com.dishanhai.gt_shanhai.api.pack;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** GT's dynamic pack adds or overwrites IDs until it clears the entire map. The index never stores bytes. */
public final class DynamicDataNamespaceIndex {
    private Map<String, List<ResourceLocation>> byNamespace = Map.of();
    private int indexedCount = -1;

    public Set<String> namespaces(Set<ResourceLocation> keys) {
        return index(keys).keySet();
    }

    public List<ResourceLocation> resources(Set<ResourceLocation> keys, String namespace) {
        return index(keys).getOrDefault(namespace, List.of());
    }

    public synchronized void clear() {
        byNamespace = Map.of();
        indexedCount = -1;
    }

    private synchronized Map<String, List<ResourceLocation>> index(Set<ResourceLocation> keys) {
        int count = keys.size();
        if (indexedCount != count) {
            Map<String, List<ResourceLocation>> rebuilt = new HashMap<>();
            for (ResourceLocation id : keys) {
                if (id != null) rebuilt.computeIfAbsent(id.getNamespace(), ignored -> new ArrayList<>()).add(id);
            }
            rebuilt.replaceAll((namespace, ids) -> List.copyOf(ids));
            byNamespace = Map.copyOf(rebuilt);
            indexedCount = count;
        }
        return byNamespace;
    }
}
