package com.dishanhai.gt_shanhai.common.recipe;

import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.crafting.Recipe;
import net.minecraft.world.item.crafting.RecipeManager;
import org.slf4j.LoggerFactory;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.LongAdder;

/** Opt-in timings at the original downstream entry points; worker time can overlap. */
public final class RecipeBinaryProfile {
    public static final Counter DESERIALIZE = new Counter();
    public static final Counter SCRIPT_EVENT = new Counter();
    public static final Counter INDEX = new Counter();

    private final long start = System.nanoTime();
    private final Measurement beforeDeserialize = DESERIALIZE.read();
    private final Measurement beforeScript = SCRIPT_EVENT.read();
    private final Measurement beforeIndex = INDEX.read();
    private final Set<ResourceLocation> inputs;

    public RecipeBinaryProfile(Map<ResourceLocation, JsonElement> inputs) {
        this.inputs = Set.copyOf(inputs.keySet());
    }

    public void finish(RecipeManager manager) {
        long elapsed = System.nanoTime() - start;
        var recipes = manager.getRecipes();
        long fromResources = recipes.stream().map(Recipe::getId).filter(inputs::contains).count();
        var deserialize = DESERIALIZE.since(beforeDeserialize);
        var script = SCRIPT_EVENT.since(beforeScript);
        var index = INDEX.since(beforeIndex);
        LoggerFactory.getLogger("GTSH Recipe BIN").info(
                "GTRB apply wallNs={} final={} resourceIdsRetained={} addedIds={} missingResourceIds={} gtDeserializeCount={} gtDeserializeWorkerNs={} "
                        + "scriptEvents={} scriptEventNs={} gtIndexOperations={} gtIndexNs={}",
                elapsed, recipes.size(), fromResources, recipes.size() - fromResources, inputs.size() - fromResources,
                deserialize.count(), deserialize.nanos(), script.count(), script.nanos(), index.count(), index.nanos());
    }

    public static final class Counter {
        private final LongAdder calls = new LongAdder();
        private final LongAdder nanos = new LongAdder();

        public void finish(long start) {
            calls.increment();
            nanos.add(System.nanoTime() - start);
        }

        private Measurement read() { return new Measurement(calls.sum(), nanos.sum()); }

        private Measurement since(Measurement before) {
            return new Measurement(calls.sum() - before.count(), nanos.sum() - before.nanos());
        }
    }

    private record Measurement(long count, long nanos) {}
}
