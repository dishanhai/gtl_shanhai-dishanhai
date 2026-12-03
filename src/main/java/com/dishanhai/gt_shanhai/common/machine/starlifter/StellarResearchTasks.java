package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.google.gson.JsonObject;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;

import java.math.BigInteger;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

final class StellarResearchTasks {
    static final StellarResearchTasks EMPTY = new StellarResearchTasks(Map.of(), false);
    static final String TEXT = StellarEvolutionCommands.TEXT + "task.";
    private static final String PREFIX = "gt_shanhai:";

    enum Relation { PREREQUISITE, UNLOCK, PARALLEL, VALIDATION, BONUS, MILESTONE, RECURRING, RECOMMENDED }
    private enum Metric { RESEARCH, STAGE, OPERATING_STAGE, STRUCTURE_STAGE, EARNED_SRP, SPENT_SRP, TASK }
    private enum Operator { ALL_OF, ANY_OF, NOT, AT_LEAST, CONDITIONAL }

    private record Task(String id, String title, Condition condition, Map<String, Relation> bindings) {}
    private record Binding(Task task, Relation relation) {}
    private final Map<String, Task> tasks;
    private final Map<String, List<Binding>> byResearch;
    private final boolean strict;

    private StellarResearchTasks(Map<String, Task> tasks, boolean strict) {
        this.tasks = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(tasks));
        this.strict = strict;
        var bindings = new HashMap<String, List<Binding>>();
        for (var task : tasks.values()) {
            task.bindings().forEach((research, relation) ->
                    bindings.computeIfAbsent(research, ignored -> new ArrayList<>()).add(new Binding(task, relation)));
        }
        byResearch = Map.copyOf(bindings);
    }

    static StellarResearchTasks parse(JsonObject data, StellarEvolutionRules rules) {
        var tasks = new LinkedHashMap<String, Task>();
        for (String id : rules.technologies().keySet().stream().sorted().toList()) {
            addBuiltIn(tasks, "research/" + id, "research", new Requirement(Metric.RESEARCH, id, 1, null),
                    id, Relation.MILESTONE);
        }
        for (int stage = 1; stage < rules.stages().size(); stage++) {
            String key = rules.stages().get(stage).prerequisite();
            addBuiltIn(tasks, "promotion/" + stage, "promotion", new Requirement(Metric.STAGE, "", stage, null),
                    key, Relation.MILESTONE);
            addBuiltIn(tasks, "certification/" + stage, "certification", new Requirement(Metric.STRUCTURE_STAGE, "", stage, null),
                    key, Relation.PARALLEL);
        }
        if (data.has("research_tasks")) {
            var configured = data.getAsJsonObject("research_tasks");
            if (configured.size() > 128) throw new IllegalArgumentException("research_tasks has more than 128 definitions");
            int bindingCount = 0;
            for (var entry : configured.entrySet()) {
                String id = entry.getKey();
                try {
                    requireId(id);
                    if (tasks.containsKey(id)) throw new IllegalArgumentException("reserved built-in task ID");
                    var definition = entry.getValue().getAsJsonObject();
                    var bindings = new LinkedHashMap<String, Relation>();
                    for (var edge : definition.getAsJsonObject("bindings").entrySet()) {
                        if (++bindingCount > 256) throw new IllegalArgumentException("more than 256 custom task bindings");
                        if (!rules.technologies().containsKey(edge.getKey())) {
                            throw new IllegalArgumentException("bindings references unknown research " + edge.getKey());
                        }
                        bindings.put(edge.getKey(), Relation.valueOf(edge.getValue().getAsString()));
                    }
                    if (bindings.isEmpty()) throw new IllegalArgumentException("missing research binding");
                    var condition = parseCondition(definition.getAsJsonObject("condition"), rules, 0, new int[]{64});
                    String title = definition.has("title") ? definition.get("title").getAsString()
                            : "stellar_task." + id.replace(':', '.').replace('/', '.');
                    if (!title.matches("[a-zA-Z0-9_.-]{1,160}")) throw new IllegalArgumentException("invalid title translation key");
                    tasks.put(id, new Task(id, title, condition, Map.copyOf(bindings)));
                } catch (RuntimeException invalid) {
                    throw new IllegalArgumentException("research_tasks." + id + ": " + invalid.getMessage(), invalid);
                }
            }
        }
        boolean strict = data.has("strict_research_tasks") && data.get("strict_research_tasks").getAsBoolean();
        var result = new StellarResearchTasks(tasks, strict);
        result.validate(rules);
        return result;
    }

    private static void addBuiltIn(Map<String, Task> tasks, String path, String title, Condition condition,
                                   String technology, Relation relation) {
        String id = PREFIX + path;
        tasks.put(id, new Task(id, TEXT + title, condition, Map.of(technology, relation)));
    }

    private static void requireId(String id) {
        if (id.length() > 128 || !id.contains(":") || ResourceLocation.tryParse(id) == null) {
            throw new IllegalArgumentException("expected a namespaced task ID");
        }
    }

    private static Condition parseCondition(JsonObject json, StellarEvolutionRules rules, int depth, int[] remaining) {
        if (depth > 8 || --remaining[0] < 0 || json == null || json.size() != 1) {
            throw new IllegalArgumentException("condition must contain one operator (maximum 64 terms and depth 8)");
        }
        var entry = json.entrySet().iterator().next();
        var key = entry.getKey().toUpperCase(Locale.ROOT);
        var value = entry.getValue();
        return switch (key) {
            case "RESEARCH" -> {
                var id = value.getAsString();
                if (!rules.technologies().containsKey(id)) throw new IllegalArgumentException("unknown research " + id);
                yield new Requirement(Metric.RESEARCH, id, 1, null);
            }
            case "TASK" -> {
                var id = value.getAsString();
                requireId(id);
                yield new Requirement(Metric.TASK, id, 0, null);
            }
            case "EXPERIMENT" -> {
                String id = value.getAsString();
                var protocol = StellarExperimentBook.Protocol.fromId(id);
                if (protocol == null || !rules.technologies().containsKey(protocol.getTechnology())) {
                    throw new IllegalArgumentException("unknown or unavailable experiment " + id);
                }
                yield new ExperimentCondition(protocol);
            }
            case "STAGE", "OPERATING_STAGE", "STRUCTURE_STAGE" -> {
                int stage = value.getAsBigDecimal().intValueExact();
                if (stage < 0 || stage >= rules.stages().size()) throw new IllegalArgumentException("unknown stage " + stage);
                yield new Requirement(Metric.valueOf(key), "", stage, null);
            }
            case "EARNED_SRP", "SPENT_SRP" -> new Requirement(Metric.valueOf(key), "", 0,
                    StellarEvolutionSavedData.parseAmount(value.getAsString()));
            case "ALL_OF", "ANY_OF", "NOT", "AT_LEAST", "CONDITIONAL" -> {
                var operator = Operator.valueOf(key);
                var terms = switch (operator) {
                    case AT_LEAST -> value.getAsJsonObject().getAsJsonArray("of").asList();
                    case NOT -> List.of(value);
                    default -> value.getAsJsonArray().asList();
                };
                int count = switch (operator) {
                    case ALL_OF -> terms.size();
                    case AT_LEAST -> value.getAsJsonObject().get("count").getAsBigDecimal().intValueExact();
                    default -> 1;
                };
                if (count < 1 || count > terms.size() || (operator == Operator.CONDITIONAL && terms.size() != 3)) {
                    throw new IllegalArgumentException("invalid " + entry.getKey() + " arity");
                }
                yield new Group(operator, count,
                        terms.stream().map(term -> parseCondition(term.getAsJsonObject(), rules, depth + 1, remaining)).toList());
            }
            default -> throw new IllegalArgumentException("unknown condition " + entry.getKey());
        };
    }

    private sealed interface Condition permits Requirement, Group, ExperimentCondition {
        boolean test(Evaluation evaluation);
        void dependencies(Set<String> dependencies);
    }

    private record ExperimentCondition(StellarExperimentBook.Protocol protocol) implements Condition {
        @Override
        public boolean test(Evaluation evaluation) {
            return evaluation.experiments != null && evaluation.experiments.completed(protocol);
        }

        @Override
        public void dependencies(Set<String> dependencies) {
            dependencies.add("research:" + protocol.getTechnology());
        }
    }

    private record Requirement(Metric metric, String id, int level, BigInteger amount) implements Condition {
        @Override
        public boolean test(Evaluation evaluation) {
            return switch (metric) {
                case RESEARCH -> evaluation.progress.level(id) >= level;
                case STAGE -> evaluation.progress.stage() >= level;
                case OPERATING_STAGE -> evaluation.operating >= level;
                case STRUCTURE_STAGE -> evaluation.structure.certifies(evaluation.rules.stages().get(level));
                case EARNED_SRP -> evaluation.progress.ledger().earned().compareTo(amount) >= 0;
                case SPENT_SRP -> evaluation.progress.ledger().spent().compareTo(amount) >= 0;
                case TASK -> evaluation.live(id);
            };
        }

        @Override
        public void dependencies(Set<String> dependencies) {
            switch (metric) {
                case RESEARCH -> dependencies.add("research:" + id);
                case TASK -> dependencies.add("task:" + id);
                case STAGE, OPERATING_STAGE -> dependencies.add("stage:" + level);
                default -> { }
            }
        }
    }

    private record Group(Operator operator, int count, List<Condition> terms) implements Condition {
        @Override
        public boolean test(Evaluation evaluation) {
            return switch (operator) {
                case NOT -> !terms.getFirst().test(evaluation);
                case CONDITIONAL -> terms.get(terms.getFirst().test(evaluation) ? 1 : 2).test(evaluation);
                default -> {
                    int matched = 0;
                    for (var term : terms) if (term.test(evaluation) && ++matched == count) yield true;
                    yield false;
                }
            };
        }

        @Override
        public void dependencies(Set<String> dependencies) {
            terms.forEach(term -> term.dependencies(dependencies));
        }
    }

    private void validate(StellarEvolutionRules rules) {
        var dependencies = new LinkedHashMap<String, Set<String>>();
        dependencies.put("stage:0", Set.of());
        for (int stage = 1; stage < rules.stages().size(); stage++) {
            dependencies.put("stage:" + stage, Set.of("stage:" + (stage - 1),
                    "research:" + rules.stages().get(stage).prerequisite()));
        }
        rules.technologies().forEach((id, tech) -> {
            var edges = new LinkedHashSet<String>();
            edges.add("stage:" + tech.stage());
            tech.prerequisites().forEach(parent -> edges.add("research:" + parent));
            if (strict) for (var binding : byResearch.getOrDefault(id, List.of())) {
                if (binding.relation() == Relation.PREREQUISITE) edges.add("task:" + binding.task().id());
            }
            dependencies.put("research:" + id, edges);
        });
        tasks.forEach((id, task) -> {
            var edges = new LinkedHashSet<String>();
            task.condition().dependencies(edges);
            task.bindings().forEach((research, relation) -> {
                if (relation == Relation.UNLOCK) edges.add("research:" + research);
            });
            dependencies.put("task:" + id, edges);
        });
        var reverse = new HashMap<String, List<String>>();
        var pending = new LinkedHashMap<String, Integer>();
        var ready = new ArrayDeque<String>();
        dependencies.forEach((node, edges) -> {
            if (edges.isEmpty()) ready.add(node);
            else pending.put(node, edges.size());
            for (String edge : edges) {
                if (!dependencies.containsKey(edge)) throw new IllegalArgumentException(node + " references missing " + edge);
                reverse.computeIfAbsent(edge, ignored -> new ArrayList<>()).add(node);
            }
        });
        while (!ready.isEmpty()) {
            for (String child : reverse.getOrDefault(ready.removeFirst(), List.of())) {
                if (pending.computeIfPresent(child, (ignored, count) -> count - 1) == 0) {
                    pending.remove(child);
                    ready.addLast(child);
                }
            }
        }
        if (!pending.isEmpty()) throw new IllegalArgumentException("Cyclic stellar research tasks or stage dependencies: " + pending.keySet());
    }

    private final class Evaluation {
        private final StellarEvolutionRules rules;
        private final StellarEvolutionProgress progress;
        private final StellarStructureTiers structure;
        private final StellarExperimentBook experiments;
        private final int operating;
        private final Map<String, Boolean> live = new HashMap<>();

        private Evaluation(StellarEvolutionRules rules, StellarEvolutionProgress progress, StellarStructureTiers structure,
                           StellarExperimentBook experiments) {
            this.rules = rules;
            this.progress = progress;
            this.structure = structure;
            this.experiments = experiments;
            operating = progress.operatingStage(rules, structure);
        }

        private boolean unlocked(Task task) {
            return task.bindings().entrySet().stream().noneMatch(edge ->
                    edge.getValue() == Relation.UNLOCK && progress.level(edge.getKey()) == 0);
        }

        private boolean live(String id) {
            var known = live.get(id);
            if (known != null) return known;
            var task = tasks.get(id);
            boolean met = unlocked(task) && task.condition().test(this);
            live.put(id, met);
            return met;
        }
    }

    boolean permits(StellarEvolutionRules rules, StellarEvolutionProgress progress, StellarStructureTiers structure, String id,
                    StellarExperimentBook experiments) {
        if (!strict) return true;
        Evaluation evaluation = null;
        for (var binding : byResearch.getOrDefault(id, List.of())) {
            if (binding.relation() != Relation.PREREQUISITE) continue;
            if (evaluation == null) evaluation = new Evaluation(rules, progress, structure, experiments);
            if (!evaluation.live(binding.task().id())) return false;
        }
        return true;
    }

    boolean observe(StellarEvolutionRules rules, StellarEvolutionProgress progress, StellarStructureTiers structure,
                    CompoundTag history, long tick) {
        return observe(rules, progress, structure, history, tick, null);
    }

    boolean observe(StellarEvolutionRules rules, StellarEvolutionProgress progress, StellarStructureTiers structure,
                    CompoundTag history, long tick, StellarExperimentBook experiments) {
        boolean changed = false;
        if (tasks.isEmpty()) return false;
        var evaluation = new Evaluation(rules, progress, structure, experiments);
        for (var task : tasks.values()) {
            if (!history.contains(task.id(), Tag.TAG_LONG) && evaluation.live(task.id())) {
                history.putLong(task.id(), tick);
                changed = true;
            }
        }
        return changed;
    }

    CompoundTag snapshot(StellarEvolutionRules rules, StellarEvolutionProgress progress, StellarStructureTiers structure,
                         CompoundTag history) {
        return snapshot(rules, progress, structure, history, null);
    }

    CompoundTag snapshot(StellarEvolutionRules rules, StellarEvolutionProgress progress, StellarStructureTiers structure,
                         CompoundTag history, StellarExperimentBook experiments) {
        var result = new CompoundTag();
        if (tasks.isEmpty()) return result;
        var evaluation = new Evaluation(rules, progress, structure, experiments);
        byResearch.forEach((id, bindings) -> {
            var rows = new ListTag();
            for (var binding : bindings) {
                var task = binding.task();
                boolean live = evaluation.live(task.id());
                var row = new CompoundTag();
                row.putString("id", task.id());
                row.putString("title", task.title());
                row.putString("relation", binding.relation().name().toLowerCase(Locale.ROOT));
                row.putBoolean("live", live);
                row.putBoolean("unlocked", evaluation.unlocked(task) &&
                        (!(task.condition() instanceof ExperimentCondition experiment) ||
                                progress.level(experiment.protocol().getTechnology()) > 0));
                row.putBoolean("completed", history.contains(task.id(), Tag.TAG_LONG));
                row.putBoolean("blocking", strict && binding.relation() == Relation.PREREQUISITE && !live);
                if (task.condition() instanceof Requirement requirement &&
                        (requirement.metric() == Metric.STAGE || requirement.metric() == Metric.STRUCTURE_STAGE)) {
                    row.putInt("stage", requirement.level());
                }
                rows.add(row);
            }
            result.put(id, rows);
        });
        return result;
    }
}
