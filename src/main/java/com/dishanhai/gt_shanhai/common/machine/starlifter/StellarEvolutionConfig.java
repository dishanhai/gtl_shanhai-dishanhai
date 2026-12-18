package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
final class StellarEvolutionConfig extends SimplePreparableReloadListener<StellarEvolutionConfig.Configuration> {
    private static final ResourceLocation FILE = new ResourceLocation(GTDishanhaiMod.MOD_ID, "star_lifter/evolution.json");
    private static volatile Configuration current;
    record Configuration(StellarEvolutionRules rules, java.util.Map<ResourceLocation, Integer> harvestRecipes,
                         List<String> legacyStarTypes, byte[] source) {}

    static StellarEvolutionRules current() { return current == null ? null : current.rules(); }
    static byte[] trainingSource(StellarEvolutionRules rules) {
        var configuration = current;
        return configuration == null || configuration.rules() != rules ? new byte[0] : configuration.source();
    }
    static java.util.Map<ResourceLocation, Integer> harvestRecipes() { return current.harvestRecipes(); }

    static List<String> legacyStarTypes() {
        var loaded = current;
        return loaded == null ? List.of() : loaded.legacyStarTypes();
    }

    @SubscribeEvent
    public static void addReloadListener(AddReloadListenerEvent event) {
        event.addListener(new StellarEvolutionConfig());
    }

    @Override
    protected Configuration prepare(ResourceManager manager, ProfilerFiller profiler) {
        try (var reader = manager.openAsReader(FILE)) {
            var json = JsonParser.parseReader(reader).getAsJsonObject();
            var rules = parse(json);
            var source = json.toString().getBytes(StandardCharsets.UTF_8);
            return new Configuration(rules, parseHarvests(json, rules.stages().size()), legacyStarTypes(json), source);
        } catch (IOException | RuntimeException failure) {
            throw new IllegalStateException("Invalid stellar evolution settings in " + FILE, failure);
        }
    }

    static List<String> legacyStarTypes(JsonObject data) {
        if (!data.has("legacy_star_type_order")) return List.of();
        var order = data.getAsJsonArray("legacy_star_type_order").asList().stream().map(JsonElement::getAsString).toList();
        if (order.isEmpty() || order.size() > 8 || new java.util.HashSet<>(order).size() != order.size()
                || order.stream().anyMatch(id -> !id.matches("[a-z][a-z0-9_]{0,63}") || id.equals("artificial"))) {
            throw new IllegalArgumentException("Invalid legacy stellar type order");
        }
        return order;
    }

    static java.util.Map<ResourceLocation, Integer> parseHarvests(JsonObject data, int stages) {
        var recipes = new LinkedHashMap<ResourceLocation, Integer>();
        recipes.put(StellarHarvestRecipe.ID, 0);
        int firstStage = StellarPlasmaSpectrum.Group.BASIC.stage;
        if (firstStage < stages) recipes.put(StellarPlasmaSpectrum.ID, firstStage);
        if (data.has("harvest_recipes")) {
            var configured = data.getAsJsonObject("harvest_recipes");
            if (configured.size() > 32) throw new IllegalArgumentException("Too many stellar harvest recipes");
            for (var entry : configured.entrySet()) {
                var id = new ResourceLocation(entry.getKey());
                int stage = entry.getValue().getAsBigDecimal().intValueExact();
                if (entry.getKey().length() > 256 || stage < 0 || stage >= stages || id.equals(StellarHarvestRecipe.ID) && stage != 0) {
                    throw new IllegalArgumentException("Invalid harvest recipe stage for " + id);
                }
                // Retired per-fluid overrides must not raise the gate for the entire spectrum.
                if (!id.equals(StellarPlasmaSpectrum.canonical(id))) continue;
                recipes.put(id, id.equals(StellarPlasmaSpectrum.ID) ? Math.max(stage, firstStage) : stage);
            }
        }
        return java.util.Collections.unmodifiableMap(recipes);
    }

    static StellarEvolutionRules parse(JsonObject data) {
        var tiers = data.getAsJsonArray("tiers").asList().stream().map(value -> value.getAsBigDecimal().longValueExact()).toList();
        var depths = data.getAsJsonArray("depths").asList().stream().map(value -> value.getAsBigDecimal().intValueExact()).toList();
        var stages = new ArrayList<StellarEvolutionRules.Stage>();
        for (var entry : data.getAsJsonArray("stages")) {
            var stage = entry.getAsJsonObject();
            stages.add(new StellarEvolutionRules.Stage(integer(stage, "tier"), integer(stage, "coverage"),
                    stage.get("parallel").getAsBigDecimal().longValueExact(),
                    StellarEvolutionSavedData.parseAmount(stage.get("cost").getAsString()), integer(stage, "connections"),
                    stage.get("prerequisite").getAsString()));
        }
        var technologies = new LinkedHashMap<String, StellarEvolutionRules.Technology>();
        var entries = data.getAsJsonObject("technologies");
        if (entries.size() > 256) throw new IllegalArgumentException("Too many stellar technologies");
        entries.entrySet().forEach(entry -> {
            var tech = entry.getValue().getAsJsonObject();
            var dependencies = tech.getAsJsonArray("prerequisites").asList().stream().map(JsonElement::getAsString).toList();
            technologies.put(entry.getKey(), new StellarEvolutionRules.Technology(integer(tech, "stage"), integer(tech, "tier"),
                    StellarEvolutionSavedData.parseAmount(tech.get("cost").getAsString()), dependencies,
                    tech.has("growth") ? integer(tech, "growth") : 0, tech.get("effect").getAsString(), integer(tech, "bonus")));
        });
        var energy = data.getAsJsonArray("energy_permille").asList().stream().map(value -> value.getAsBigDecimal().intValueExact()).toList();
        var research = data.getAsJsonArray("research_permille").asList().stream().map(value -> value.getAsBigDecimal().intValueExact()).toList();
        var starTypes = new ArrayList<StellarEvolutionRules.StarType>();
        for (var entry : data.getAsJsonArray("star_types")) {
            var type = entry.getAsJsonObject();
            starTypes.add(new StellarEvolutionRules.StarType(type.get("id").getAsString(), integer(type, "stage"),
                    StellarEvolutionSavedData.parseAmount(type.get("minimum").getAsString()),
                    StellarEvolutionSavedData.parseAmount(type.get("maximum").getAsString()),
                    StellarEvolutionSavedData.parseAmount(type.get("research_factor").getAsString())));
        }
        var rules = new StellarEvolutionRules(tiers, depths, stages, technologies, energy, research, starTypes,
                integer(data, "node_synergy_percent"), parseReserveCost(data));
        if (data.has("engineering_certifications")) rules = rules.withEngineering(StellarEngineeringCertification.parse(data, rules));
        return rules.withTasks(StellarResearchTasks.parse(data, rules));
    }

    private static StellarReserveCost parseReserveCost(JsonObject data) {
        if (!data.has("reserve_cost_bands")) return StellarReserveCost.DEFAULT;
        var entries = data.getAsJsonArray("reserve_cost_bands");
        if (entries.size() > StellarReserveCost.MAX_SURCHARGES) {
            throw new IllegalArgumentException("Too many stellar reserve cost bands");
        }
        var bands = new ArrayList<StellarReserveCost.Band>(entries.size() + 1);
        bands.add(StellarReserveCost.BASE);
        for (var entry : entries) {
            var band = entry.getAsJsonObject();
            bands.add(new StellarReserveCost.Band(band.get("min_parallel").getAsBigDecimal().longValueExact(),
                    integer(band, "multiplier_percent")));
        }
        return new StellarReserveCost(bands);
    }

    private static int integer(JsonObject object, String key) {
        return object.get(key).getAsBigDecimal().intValueExact();
    }

    @Override
    protected void apply(Configuration configuration, ResourceManager manager, ProfilerFiller profiler) {
        current = configuration;
    }
}
