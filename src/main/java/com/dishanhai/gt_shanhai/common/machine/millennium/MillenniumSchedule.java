package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

/** Per-controller production orders. Only a paid, assigned batch may decrement its order. */
final class MillenniumSchedule {
    static final int LIMIT = 16;
    static final String ROOT = "MillenniumSchedule";
    private static final int SCHEMA = 1;

    record Step(ResourceLocation recipe, String strategy, long count, long stock, boolean skip) {
        static @Nullable Step parse(CompoundTag tag) {
            String name = tag.getString("Recipe");
            if (name.isEmpty() || name.length() > 256 || !tag.contains("Count", Tag.TAG_LONG)
                    || !tag.contains("Stock", Tag.TAG_LONG) || !flag(tag, "Skip")) return null;
            var id = ResourceLocation.tryParse(name);
            long count = tag.getLong("Count"), stock = tag.getLong("Stock");
            String strategy = tag.getString("Strategy");
            if (id == null || !name.equals(id.toString()) || count < 1 || stock < 0
                    || !allows(strategy, 6) || stock > 0 && !MillenniumProduction.synthesis(id)
                    || !MillenniumProduction.generator(id) && (!strategy.equals("standard")
                    || !MillenniumProduction.synthesis(id) && !MillenniumProduction.computation(id))) return null;
            return new Step(id, strategy, count, stock, tag.getBoolean("Skip"));
        }

        boolean unlocked(int grade, MillenniumTech tech) {
            var fuel = MillenniumFuel.find(recipe);
            return allows(strategy, grade) && (fuel == null || grade >= fuel.grade())
                    && (!MillenniumProduction.computation(recipe) || tech.has("c1"));
        }

        CompoundTag write() {
            var tag = new CompoundTag();
            tag.putString("Recipe", recipe.toString());
            tag.putString("Strategy", strategy);
            tag.putLong("Count", count);
            tag.putLong("Stock", stock);
            tag.putBoolean("Skip", skip);
            return tag;
        }
    }

    private final List<Step> queue = new ArrayList<>();
    private String strategy = "standard";
    private boolean running, finished, loop, assigned;
    private int index;
    private long remaining, revision;
    private String reason = "idle";
    private @Nullable Tag preserved;
    // Compute jobs earn no research, so they have a separate snapshot.
    private @Nullable MillenniumTech computation;

    private static boolean flag(CompoundTag tag, String key) {
        return tag.contains(key, Tag.TAG_BYTE) && (tag.getByte(key) & ~1) == 0;
    }

    static boolean allows(String strategy, int grade) {
        return switch (strategy) {
            case "standard" -> true;
            case "eco" -> grade >= 2;
            case "overdrive" -> grade >= 4;
            default -> false;
        };
    }

    boolean running() { return running; }
    boolean damaged() { return preserved != null; }
    boolean automatic() { return !running && !finished && preserved == null; }
    boolean keepSubscribing() {
        // A debit on the team grid does not notify this machine's input hatches.
        return running || automatic() && (reason.equals("wireless_full") || reason.equals("wireless_unavailable"));
    }
    long revision() { return revision; }
    int size() { return queue.size(); }
    @Nullable Step step() { return running ? queue.get(index) : null; }
    @Nullable MillenniumTech computation() { return computation; }
    void waiting(String reason) { this.reason = reason; }
    @Nullable String gridIssue() { return reason.startsWith("wireless_") ? reason : null; }

    boolean matchesPaidDuration(int duration) {
        if (!assigned) return true;
        var fuel = MillenniumFuel.find(step().recipe);
        return fuel == null || !fuel.wireless() || fuel.duration(step().strategy) == duration;
    }

    String strategyFor(ResourceLocation recipe) {
        if (!MillenniumProduction.generator(recipe)) return "standard";
        return running && step().recipe.equals(recipe) ? step().strategy : strategy;
    }

    boolean command(CompoundTag cmd, int grade, MillenniumTech tech) {
        if (preserved != null || revision >= Long.MAX_VALUE - 1) return false;
        switch (cmd.getString("Action")) {
            case "strategy" -> {
                String next = cmd.getString("Strategy");
                if (!allows(next, grade) || next.equals(strategy)) return false;
                strategy = next;
            }
            case "loop" -> {
                if (!flag(cmd, "Loop") || loop == cmd.getBoolean("Loop") || !loop && grade < 3) return false;
                loop = !loop;
            }
            case "add" -> {
                if (queue.size() >= LIMIT || !queue.isEmpty() && grade < 3) return false;
                Step next = Step.parse(cmd);
                if (next == null || !next.unlocked(grade, tech)) return false;
                queue.add(next);
            }
            case "remove" -> {
                int which = cmd.getInt("Index");
                if (running || !cmd.contains("Index", Tag.TAG_INT) || which < 0 || which >= queue.size()) return false;
                queue.remove(which);
                index = 0;
            }
            case "clear" -> {
                if (running || queue.isEmpty()) return false;
                queue.clear();
                index = 0;
                loop = false;
            }
            case "start" -> {
                if (running || queue.isEmpty() || (loop || queue.size() > 1) && grade < 3
                        || queue.stream().anyMatch(step -> !step.unlocked(grade, tech))) return false;
                running = true;
                finished = false;
                assigned = false;
                index = 0;
                remaining = step().count;
                reason = "waiting";
            }
            case "stop" -> {
                if (automatic()) return false;
                running = finished = assigned = false;
                index = 0;
                remaining = 0;
                reason = "idle";
            }
            default -> { return false; }
        }
        revision++;
        return true;
    }

    void admitted(ResourceLocation id, MillenniumTech tech) {
        assigned = running && step().recipe.equals(id);
        computation = MillenniumProduction.computation(id) ? tech : null;
        reason = "running";
    }

    void detached() {
        assigned = false;
        computation = null;
    }

    /** A partial export retains its assignment. Stopping and restarting never adopts the old payment. */
    void delivered(ResourceLocation id) {
        boolean consume = assigned && running && step().recipe.equals(id);
        detached();
        if (!consume) return;
        if (--remaining == 0) next();
        else reason = "waiting";
    }

    /** Explicit skip (input shortage) or local inventory threshold, with no fabricated completion. */
    void next() {
        if (!running || assigned) return;
        if (index + 1 < queue.size()) index++;
        else if (loop) index = 0;
        else {
            running = false;
            finished = true;
            remaining = 0;
            reason = "complete";
            return;
        }
        remaining = step().count;
        reason = "waiting";
    }

    private CompoundTag state() {
        var tag = new CompoundTag();
        var entries = new ListTag();
        for (var step : queue) entries.add(step.write());
        tag.put("Queue", entries);
        tag.putBoolean("Running", running);
        tag.putBoolean("Finished", finished);
        tag.putBoolean("Loop", loop);
        tag.putInt("Index", index);
        tag.putLong("Remaining", remaining);
        tag.putLong("Revision", revision);
        tag.putString("Strategy", strategy);
        return tag;
    }

    /** Planner and terminal use this one server verdict. An empty queue is advice, not an inventory scan. */
    String statusReason(boolean enabled) {
        if (preserved != null) return "damaged";
        if (finished) return "complete";
        if (!enabled) return "paused";
        if (running || gridIssue() != null) return reason;
        return queue.isEmpty() ? "queue_empty" : "queue_ready";
    }

    CompoundTag view(int grade, boolean enabled, MillenniumTech manual, MillenniumTech plasma,
                     MillenniumTech calculation, Predicate<ResourceLocation> registered) {
        var tag = state();
        tag.putInt("Grade", grade);
        tag.putInt("FuelMask", plasma.mask());
        tag.putString("FuelProfile", plasma.profile());
        tag.putLong("GenerationCWU", manual.cwu(false));
        tag.putLong("PlasmaCWU", plasma.cwu(false));
        tag.putLong("CalculationCWU", calculation.cwu(false));
        tag.putBoolean("Compute", manual.has("c1"));
        var fuels = new CompoundTag();
        for (var fuel : MillenniumFuel.ALL) {
            if (registered.test(fuel.id())) fuels.putBoolean(fuel.job(), true);
        }
        tag.put("RegisteredFuels", fuels);
        tag.putString("Reason", statusReason(enabled));
        return tag;
    }

    void save(CompoundTag root) {
        if (preserved != null) {
            root.put(ROOT, preserved.copy());
            return;
        }
        var tag = state();
        tag.putInt("Schema", SCHEMA);
        tag.putBoolean("Assigned", assigned);
        if (computation != null) tag.put("Calculation", computation.save());
        root.put(ROOT, tag);
    }

    static MillenniumSchedule load(CompoundTag root, @Nullable ResourceLocation paid, int grade, MillenniumTech tech) {
        var plan = new MillenniumSchedule();
        // Saves predating plans cannot contain a paid calculation or a high-tier generator.
        var fuel = MillenniumFuel.find(paid);
        if (!root.contains(ROOT) && !MillenniumProduction.computation(paid)
                && (fuel == null || !fuel.wireless())) return plan;
        try {
            plan.read(root.getCompound(ROOT), paid, grade, tech);
        } catch (IllegalArgumentException invalid) {
            return damaged(root);
        }
        return plan;
    }

    static MillenniumSchedule damaged(CompoundTag root) {
        var plan = new MillenniumSchedule();
        plan.preserved = root.contains(ROOT) ? root.get(ROOT).copy() : new CompoundTag();
        return plan;
    }

    private void read(CompoundTag tag, @Nullable ResourceLocation paid, int grade, MillenniumTech tech) {
        if (!tag.contains("Schema", Tag.TAG_INT) || tag.getInt("Schema") != SCHEMA
                || !flag(tag, "Running") || !flag(tag, "Finished") || !flag(tag, "Loop") || !flag(tag, "Assigned")
                || !tag.contains("Index", Tag.TAG_INT) || !tag.contains("Remaining", Tag.TAG_LONG)
                || !tag.contains("Revision", Tag.TAG_LONG) || !allows(tag.getString("Strategy"), grade)
                || !(tag.get("Queue") instanceof ListTag entries) || entries.size() > LIMIT
                || tag.size() != (tag.contains("Calculation") ? 11 : 10)) {
            throw new IllegalArgumentException("Invalid Millennium schedule");
        }
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.getCompound(i);
            Step step = Step.parse(entry);
            if (step == null || entry.size() != 5 || !step.unlocked(grade, tech)) {
                throw new IllegalArgumentException("Invalid Millennium step");
            }
            queue.add(step);
        }
        strategy = tag.getString("Strategy");
        running = tag.getBoolean("Running");
        finished = tag.getBoolean("Finished");
        loop = tag.getBoolean("Loop");
        assigned = tag.getBoolean("Assigned");
        index = tag.getInt("Index");
        remaining = tag.getLong("Remaining");
        revision = tag.getLong("Revision");
        if (index < 0 || index >= Math.max(1, queue.size()) || revision < 0 || revision == Long.MAX_VALUE
                || (loop || queue.size() > 1) && grade < 3 || running && (queue.isEmpty() || finished
                || remaining < 1 || remaining > step().count) || !running && remaining != 0
                || assigned && (!running || !step().recipe.equals(paid))) {
            throw new IllegalArgumentException("Invalid Millennium cursor");
        }
        if (tag.contains("Calculation")) {
            computation = MillenniumTech.load(tag.getCompound("Calculation"));
            if (paid == null || !MillenniumProduction.computation(paid) || !computation.has("c1")
                    || (computation.mask() & ~tech.mask()) != 0 || computation.revision() > tech.revision()
                    || computation.revision() == tech.revision() && !computation.profile().equals(tech.profile())) {
                throw new IllegalArgumentException("Invalid Millennium calculation");
            }
        } else if (paid != null && MillenniumProduction.computation(paid)) {
            throw new IllegalArgumentException("Missing calculation price");
        }
        reason = assigned ? "running" : "waiting";
    }
}
