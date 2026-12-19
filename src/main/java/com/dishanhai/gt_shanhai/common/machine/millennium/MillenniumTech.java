package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Research for one controller. Keep the snapshot taken at admission for the entire paid batch. */
public record MillenniumTech(int mask, long points, int carry, String profile, long revision, Jobs jobs) {
    // Both ends derive costs, timings and CWU/t from the same mask and profile.
    public static final int RULES_VERSION = 5;
    public static final int UNITS_PER_POINT = 200;
    public static final int BASE_CWU = 256;
    private static final int LEGACY_SCHEMA = 1;
    private static final int SCHEMA = 2;
    private static final List<String> WIRE_PROFILES = List.of("off", "g", "c", "s");

    public record Node(String id, int bit, int cost, List<String> prerequisites, String gate, int required) {
        public Node {
            prerequisites = List.copyOf(prerequisites);
        }
    }

    // Bits are persistent identities. Display order may change without renumbering them.
    private static final List<Node> NODES = List.of(
            new Node("g1", 1 << 0, 12, List.of(), "g", 1),
            new Node("g2", 1 << 1, 36, List.of("g1"), "he", 4),
            new Node("g3", 1 << 2, 36, List.of("g1"), "o", 4),
            new Node("g4", 1 << 3, 72, List.of("g2", "g3"), "", 0),
            new Node("c1", 1 << 4, 12, List.of(), "tx", 1),
            new Node("c2", 1 << 5, 36, List.of("c1"), "g", 4),
            new Node("c3", 1 << 6, 36, List.of("c1"), "a", 4),
            new Node("c4", 1 << 7, 72, List.of("c2", "c3"), "", 0),
            new Node("s1", 1 << 8, 12, List.of(), "s", 1),
            new Node("s2", 1 << 9, 36, List.of("s1"), "d", 4),
            new Node("s3", 1 << 10, 36, List.of("s1"), "t", 4),
            new Node("s4", 1 << 11, 72, List.of("s2", "s3"), "", 0),
            new Node("x", 1 << 12, 144, List.of("g4", "c4", "s4"), "", 0),
            // Post-tuning studies never participate in unlocking the six original shell grades.
            new Node("g5", 1 << 13, 240, List.of("x"), "g", 16),
            new Node("g6", 1 << 14, 720, List.of("g5"), "g", 48),
            new Node("c5", 1 << 15, 240, List.of("x"), "tx", 8),
            new Node("c6", 1 << 16, 720, List.of("c5"), "tx", 24),
            new Node("s5", 1 << 17, 240, List.of("x"), "a", 12),
            new Node("s6", 1 << 18, 720, List.of("s5"), "a", 32));
    private static final Map<String, Node> BY_ID;
    private static final int ALL_BITS;
    private static final Map<String, MillenniumTech> PREVIEWS;

    static {
        Map<String, Node> index = new HashMap<>();
        int bits = 0;
        // Only references to earlier nodes are legal, ruling out both cycles and dangling edges.
        for (Node n : NODES) {
            if (n.id.isBlank() || index.containsKey(n.id) || !index.keySet().containsAll(n.prerequisites)
                    || n.bit <= 0 || Integer.bitCount(n.bit) != 1 || (n.bit & bits) != 0 || n.cost <= 0
                    || n.required < 0 || n.gate.isEmpty() != (n.required == 0)) {
                throw new IllegalStateException("Invalid Millennium technology " + n.id);
            }
            index.put(n.id, n);
            bits |= n.bit;
        }
        BY_ID = Map.copyOf(index);
        ALL_BITS = bits;
        Map<String, MillenniumTech> previews = new HashMap<>();
        Jobs basic = new Jobs(4, 4, 4, 4, 0, 1);
        Jobs advanced = new Jobs(24, 24, 16, 16, 0, 24);
        for (Node n : NODES) {
            int mask = 0;
            for (String id : n.prerequisites) mask |= BY_ID.get(id).bit | previews.get(id).mask;
            Jobs evidence = (mask & BY_ID.get("x").bit) == 0 ? basic : advanced;
            MillenniumTech before = new MillenniumTech(mask, n.cost, 0, "off", Integer.bitCount(mask), evidence);
            if (!eligible(n, mask, evidence)) throw new IllegalStateException("Unreachable Millennium technology " + n.id);
            previews.put(n.id, before);
        }
        PREVIEWS = Map.copyOf(previews);
    }

    /** Only raw counters are persisted. Combined gates are derived to avoid double counting. */
    public record Jobs(int helium, int oxygen, int deuterium, int tritium, int researchHatch, int transmitter,
                       int otherGeneration) {
        public Jobs(int helium, int oxygen, int deuterium, int tritium, int researchHatch, int transmitter) {
            this(helium, oxygen, deuterium, tritium, researchHatch, transmitter, 0);
        }

        public Jobs {
            if (helium < 0 || oxygen < 0 || deuterium < 0 || tritium < 0 || researchHatch < 0 || transmitter < 0
                    || otherGeneration < 0
                    || transmitter > (long) helium + oxygen + deuterium + tritium + researchHatch + otherGeneration) {
                throw new IllegalArgumentException("Invalid Millennium job counts");
            }
        }

        private static int plus(int a, int b) {
            return (int) Math.min(Integer.MAX_VALUE, (long) a + b);
        }

        private int count(String gate) {
            return switch (gate) {
                case "he" -> helium;
                case "o" -> oxygen;
                case "d" -> deuterium;
                case "t" -> tritium;
                case "tx" -> transmitter;
                case "g" -> plus(plus(helium, oxygen), otherGeneration);
                case "s" -> plus(deuterium, tritium);
                case "a" -> plus(plus(deuterium, tritium), researchHatch);
                default -> 0;
            };
        }

        private Jobs finish(String job, boolean equipped) {
            int tx = equipped ? plus(transmitter, 1) : transmitter;
            return switch (job) {
                case "helium" -> new Jobs(plus(helium, 1), oxygen, deuterium, tritium, researchHatch, tx, otherGeneration);
                case "oxygen" -> new Jobs(helium, plus(oxygen, 1), deuterium, tritium, researchHatch, tx, otherGeneration);
                case "deuterium" -> new Jobs(helium, oxygen, plus(deuterium, 1), tritium, researchHatch, tx, otherGeneration);
                case "tritium" -> new Jobs(helium, oxygen, deuterium, plus(tritium, 1), researchHatch, tx, otherGeneration);
                case "research_hatch" -> new Jobs(helium, oxygen, deuterium, tritium, plus(researchHatch, 1), tx, otherGeneration);
                default -> MillenniumFuel.find(job) == null ? this :
                        new Jobs(helium, oxygen, deuterium, tritium, researchHatch, tx, plus(otherGeneration, 1));
            };
        }
    }

    public MillenniumTech {
        if ((mask & ~ALL_BITS) != 0 || points < 0 || carry < 0 || carry >= UNITS_PER_POINT
                || revision < Integer.bitCount(mask) || jobs == null || !validProfile(profile)
                || (!"off".equals(profile) && (mask & BY_ID.get("x").bit) == 0)) {
            throw new IllegalArgumentException("Invalid Millennium technology state");
        }
        for (int i = 0; mask != 0 && i < NODES.size(); i++) {
            Node node = NODES.get(i);
            if ((mask & node.bit) != 0 && !eligible(node, mask, jobs)) {
                throw new IllegalArgumentException("Missing prerequisites for " + node.id);
            }
        }
    }

    public static MillenniumTech empty() {
        return new MillenniumTech(0, 0, 0, "off", 0, new Jobs(0, 0, 0, 0, 0, 0));
    }

    public static List<Node> nodes() { return NODES; }
    public static @Nullable Node node(String id) { return id == null ? null : BY_ID.get(id); }

    /** Display-only example with the transitive prerequisites of one node and no unrelated effects. */
    public static MillenniumTech before(String id) {
        MillenniumTech preview = id == null ? null : PREVIEWS.get(id);
        return preview == null ? empty() : preview;
    }

    public static boolean validProfile(String profile) {
        return profile != null && WIRE_PROFILES.contains(profile);
    }

    public boolean has(String id) {
        return has(mask, id);
    }

    private static boolean has(int mask, String id) {
        Node n = node(id);
        return n != null && (mask & n.bit) != 0;
    }

    public int count(String gate) { return gate == null ? 0 : jobs.count(gate); }

    private static boolean eligible(Node n, int mask, Jobs jobs) {
        if (jobs.count(n.gate) < n.required) return false;
        for (int i = 0; i < n.prerequisites.size(); i++) {
            if ((mask & BY_ID.get(n.prerequisites.get(i)).bit) == 0) return false;
        }
        return true;
    }

    public String status(String id) {
        Node n = node(id);
        if (n == null) return "unknown";
        if ((mask & n.bit) != 0) return "done";
        if (!eligible(n, mask, jobs)) return "locked";
        return points < n.cost ? "short" : "ready";
    }

    /** Legacy one-unit work and synthesis keep their exact remainder. */
    public MillenniumTech work() {
        return observe(1);
    }

    /** Only the paid job earns observation, never the selected or queued recipe. */
    MillenniumTech work(String job) {
        var fuel = MillenniumFuel.find(job);
        if (fuel != null) return observe(fuel.researchWeight());
        return duration(job) > 0 ? work() : this;
    }

    private MillenniumTech observe(int units) {
        int total = carry + units;
        if (points == Long.MAX_VALUE && total >= UNITS_PER_POINT) return this;
        return new MillenniumTech(mask, points + total / UNITS_PER_POINT, total % UNITS_PER_POINT,
                profile, revision, jobs);
    }

    public MillenniumTech finish(String job, boolean transmitter) {
        Jobs next = job == null ? jobs : jobs.finish(job, transmitter);
        return next == jobs ? this : new MillenniumTech(mask, points, carry, profile, revision, next);
    }

    public MillenniumTech research(String id) {
        if (revision == Long.MAX_VALUE || !"ready".equals(status(id))) return this;
        Node n = BY_ID.get(id);
        return new MillenniumTech(mask | n.bit, points - n.cost, carry, profile, revision + 1, jobs);
    }

    /** Menu decisions invalidate old quotes. Ordinary income and elapsed ticks do not. */
    MillenniumTech revised() {
        return new MillenniumTech(mask, points, carry, profile, Math.incrementExact(revision), jobs);
    }

    public MillenniumTech tune(String next) {
        if (revision == Long.MAX_VALUE || !has("x") || !validProfile(next) || profile.equals(next)) return this;
        return new MillenniumTech(mask, points, carry, next, revision + 1, jobs);
    }

    /** All discounts use thirty-seconds of the base charge. The fork only specializes helium and oxygen. */
    public static int generationFuel(MillenniumFuel fuel, int mask, String profile) {
        if (fuel.rod()) return 1;
        boolean specialized = switch (fuel.job()) {
            case "helium" -> has(mask, "g2");
            case "oxygen" -> has(mask, "g3");
            default -> false;
        };
        int parts = 32 - (has(mask, "g1") ? 2 : 0) - (specialized ? 3 : 0)
                - (has(mask, "g4") ? 3 : 0) - ("g".equals(profile) ? 4 : 0);
        if (fuel.wireless()) parts -= (has(mask, "g5") ? 2 : 0) + (has(mask, "g6") ? 2 : 0);
        return (int) ((long) fuel.amount() * parts / 32);
    }

    public int fuel(String job) {
        if (job == null) return 0;
        var fuel = MillenniumFuel.find(job);
        if (fuel != null) return generationFuel(fuel, mask, profile);
        return switch (job) {
            case "deuterium", "tritium" -> has("s6") ? 2_560 : has("s5") ? 3_072 : has("s4") ? 3_328 : 4_096;
            case "research_hatch" -> 8_192;
            default -> 0;
        };
    }

    public int duration(String job) {
        if (job == null) return 0;
        var fuel = MillenniumFuel.find(job);
        if (fuel != null) return fuel.ticks();
        return switch (job) {
            case "deuterium", "tritium" -> 100 - (has("s1") ? 8 : 0)
                    - (has(job.equals("deuterium") ? "s2" : "s3") ? 12 : 0) - (profile.equals("s") ? 16 : 0);
            case "research_hatch" -> 200;
            default -> 0;
        };
    }

    /** Each tier replaces the previous rating. Only the middle tier is mode-specific. */
    public long cwu(boolean synthesis) {
        if (profile.equals("c")) return Long.MAX_VALUE;
        if (has("c6")) return 2_097_152L;
        if (has("c5")) return 524_288L;
        if (has("c4")) return 131_072L;
        if (has(synthesis ? "c3" : "c2")) return 8_192L;
        return has("c1") ? 1_024L : BASE_CWU;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        // Keep legacy snapshots byte-compatible until the first additional generator finishes.
        tag.putInt("Schema", jobs.otherGeneration == 0 ? LEGACY_SCHEMA : SCHEMA);
        if (jobs.otherGeneration != 0) tag.putInt("OtherGeneration", jobs.otherGeneration);
        tag.putInt("Mask", mask);
        tag.putLong("Points", points);
        tag.putInt("Carry", carry);
        tag.putString("Profile", profile);
        tag.putLong("Revision", revision);
        tag.putInt("Helium", jobs.helium);
        tag.putInt("Oxygen", jobs.oxygen);
        tag.putInt("Deuterium", jobs.deuterium);
        tag.putInt("Tritium", jobs.tritium);
        tag.putInt("ResearchHatch", jobs.researchHatch);
        tag.putInt("Transmitter", jobs.transmitter);
        return tag;
    }

    private static final Set<String> INT_FIELDS = Set.of("Schema", "Mask", "Carry", "Helium", "Oxygen",
            "Deuterium", "Tritium", "ResearchHatch", "Transmitter");

    public static MillenniumTech load(CompoundTag tag) {
        if (tag == null) throw new IllegalArgumentException("Missing Millennium technology data");
        if (tag.isEmpty()) return empty();
        // CompoundTag's numeric getters silently narrow values and return zero for missing fields.
        int schema = tag.getInt("Schema");
        boolean legacy = schema == LEGACY_SCHEMA;
        if (!legacy && (schema != SCHEMA || !tag.contains("OtherGeneration", Tag.TAG_INT))
                || tag.getAllKeys().size() != INT_FIELDS.size() + (legacy ? 3 : 4) || !tag.contains("Points", Tag.TAG_LONG)
                || !tag.contains("Revision", Tag.TAG_LONG) || !tag.contains("Profile", Tag.TAG_STRING)
                || INT_FIELDS.stream().anyMatch(key -> !tag.contains(key, Tag.TAG_INT))) {
            throw new IllegalArgumentException("Unsupported Millennium technology data");
        }
        Jobs jobs = new Jobs(tag.getInt("Helium"), tag.getInt("Oxygen"), tag.getInt("Deuterium"),
                tag.getInt("Tritium"), tag.getInt("ResearchHatch"), tag.getInt("Transmitter"),
                legacy ? 0 : tag.getInt("OtherGeneration"));
        return new MillenniumTech(tag.getInt("Mask"), tag.getLong("Points"), tag.getInt("Carry"),
                tag.getString("Profile"), tag.getLong("Revision"), jobs);
    }

    public void write(FriendlyByteBuf out) {
        out.writeByte(RULES_VERSION);
        out.writeVarInt(mask);
        out.writeVarLong(points);
        out.writeByte(carry);
        out.writeByte(WIRE_PROFILES.indexOf(profile));
        out.writeVarLong(revision);
        out.writeVarInt(jobs.helium);
        out.writeVarInt(jobs.oxygen);
        out.writeVarInt(jobs.deuterium);
        out.writeVarInt(jobs.tritium);
        out.writeVarInt(jobs.researchHatch);
        out.writeVarInt(jobs.transmitter);
        out.writeVarInt(jobs.otherGeneration);
    }

    public static MillenniumTech read(FriendlyByteBuf in) {
        if (in.readUnsignedByte() != RULES_VERSION) throw new IllegalArgumentException("Unknown research rules");
        int mask = readCount(in);
        long points = readAmount(in);
        int carry = in.readUnsignedByte();
        int profile = in.readUnsignedByte();
        if (profile >= WIRE_PROFILES.size()) throw new IllegalArgumentException("Unknown tuning profile");
        long revision = readAmount(in);
        Jobs jobs = new Jobs(readCount(in), readCount(in), readCount(in), readCount(in), readCount(in), readCount(in),
                readCount(in));
        return new MillenniumTech(mask, points, carry, WIRE_PROFILES.get(profile), revision, jobs);
    }

    // Decode positive VarInts as VarLongs first so oversized fifth bytes cannot alias a valid counter.
    private static int readCount(FriendlyByteBuf in) {
        long count = readAmount(in);
        if (count > Integer.MAX_VALUE) throw new IllegalArgumentException("Millennium count overflow");
        return (int) count;
    }

    private static long readAmount(FriendlyByteBuf in) {
        int start = in.readerIndex();
        long value = in.readVarLong();
        int bytes = Math.max(1, (Long.SIZE - Long.numberOfLeadingZeros(value) + 6) / 7);
        if (value < 0 || in.readerIndex() - start != bytes) throw new IllegalArgumentException("Invalid research amount");
        return value;
    }
}
