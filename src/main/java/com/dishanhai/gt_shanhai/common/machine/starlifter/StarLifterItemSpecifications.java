package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.google.gson.JsonParser;

import java.io.IOException;
import java.io.InputStreamReader;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;

/** Published engineering reference from the shipped data pack, independent of machine or player state. */
public final class StarLifterItemSpecifications {
    private final StellarEvolutionRules rules;
    private final List<Technology> technologies;

    private StarLifterItemSpecifications(StellarEvolutionRules rules) {
        this.rules = rules;
        technologies = rules.technologies().entrySet().stream().map(entry -> {
            var tech = entry.getValue();
            return new Technology(entry.getKey(), tech.stage(), tech.tier(), tech.baseCost(),
                    tech.prerequisites(), tech.effect(), tech.bonus());
        }).sorted(Comparator.comparingInt(Technology::stage).thenComparing(Technology::id)).toList();
    }

    public static StarLifterItemSpecifications load() throws IOException {
        var stream = StarLifterItemSpecifications.class.getResourceAsStream("/data/gt_shanhai/star_lifter/evolution.json");
        if (stream == null) throw new IOException("Missing Star Lifter engineering reference");
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var data = new StarLifterItemSpecifications(StellarEvolutionConfig.parse(JsonParser.parseReader(reader).getAsJsonObject()));
            StarLifterStructure.specifications();
            return data;
        }
    }

    public int stageCount() { return rules.stages().size(); }
    public List<Technology> technologies() { return technologies; }
    public List<Integer> reserveDepths() { return rules.depths(); }

    public Stage stage(int index) {
        var stage = rules.stages().get(index);
        return new Stage(index, stage.tier(), stage.coverage(), stage.parallel(), stage.cost(),
                stage.connections(), stage.prerequisite());
    }

    public Tier tier(char symbol, int level) {
        var role = StarLifterStructure.role(symbol);
        int index = level - 1;
        return switch (role) {
            case PARALLEL, COMPUTE, TRANSFER, EXTRACTION, STABILITY, NETWORK ->
                    new Tier(rules.tiers().get(index), 0,
                            role == StellarStructureTiers.Role.EXTRACTION ? rules.researchPermille().get(index) : 0);
            case ENERGY -> new Tier(0, rules.energyPermille().get(index), 0);
            case CONTROLLER -> new Tier(0, 0, 0);
            case null -> new Tier(0, 0, 0);
        };
    }

    public record Stage(int index, int tier, int coverage, long parallel, BigInteger points,
                        int connections, String prerequisite) {}
    public record Tier(long capacity, int energyPermille, int researchPermille) {}
    public record Technology(String id, int stage, int tier, BigInteger points,
                             List<String> prerequisites, String effect, int bonus) {}
}
