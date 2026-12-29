package com.dishanhai.gt_shanhai.common.machine.starfall;

import net.minecraft.core.BlockPos;

import java.util.List;
import java.util.Locale;

import static com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.*;

/** Immutable projection for the fire-control screen. Indices are zero-based and times are game ticks. */
public record StarfallView(
        BlockPos console, long session, long revision, long serial, boolean opening, boolean editable,
        boolean formed, boolean linked, int sector, int spectrum, int points, int planetLimit, int systemLimit,
        Phase phase, int charged, int pulseTick, int cooldown, Notice notice, Notice blocked,
        List<Node> nodes, List<Research> research, List<Loot> loot, Plan plan, Plan receipt, Notice archiveBlocked,
        List<Integer> remoteLocks) {

    public static final long EU = 503_316_480L;
    public static final int CWU = 16_384;
    public static final String SPECTRA = "OBAFGKM";

    public StarfallView {
        nodes = List.copyOf(nodes);
        research = List.copyOf(research);
        loot = List.copyOf(loot);
        remoteLocks = List.copyOf(remoteLocks);
    }

    public enum Phase {
        IDLE, CHARGING, PAUSED, PULSE, TRANSIT, COOLING;
        public String key() { return keyOf("phase", name()); }
    }

    public enum Fate {
        NORMAL, BLACK_HOLE, NEUTRON, PULSAR, SHROUD;
        public String key() { return keyOf("fate", name()); }
    }

    public enum Notice {
        NONE, CONSOLE, MATTER, SPACETIME, PLASMA, POWER, COMPUTE, SUPPLY, SPEAR, DEMO,
        DENIED, STALE, INVALID, BUSY, CAPACITY, UNKNOWN, LOCKED, UNAVAILABLE, RESEARCH, POINTS,
        PREDICTION, INVENTORY, FINISH, PREVIEW, STARTED, PAUSED, RESUMED, CANCELLED,
        SURVEYED, LEARNED, CLAIMED, SELECTED, ARCHIVED, IMPACT, CORRUPT, CHANGED, CRISIS, STORAGE, PENDING;
        public String key() { return keyOf("notice", name()); }
    }

    /** Hidden nodes have planets == 0. Bits 0..4 in broken/protectedMask correspond to individual orbits. */
    public record Node(int id, int spectrum, int rings, int planets, int broken, int protectedMask,
                       boolean fleet, boolean crisis, boolean sealed, int storm, boolean locked, Fate fate) {
        public boolean known() { return planets > 0; }
        public int intact() { return planets - Integer.bitCount(broken | protectedMask); }
    }

    public enum Tech {
        MAINTENANCE(5), TARGETING(5), RANGE(5), TUNING(5), SUPERNOVA(3), SHROUD(3);
        private final int max;
        Tech(int max) { this.max = max; }
        public int max() { return max; }
        public String key() { return keyOf("tech", name()); }
    }

    public record Research(Tech tech, int level, int cost, boolean prediction) {}

    public enum Reward {
        DEBRIS, SINGULARITY, NEUTRON, SHROUD, RELIC;
        public String item() { return "starfall_" + name().toLowerCase(Locale.ROOT); }
        public String key() { return "item.gt_shanhai." + item(); }
    }

    public record Loot(Reward reward, int amount) {}

    /** A shot is charged even when it is absorbed. reward == null means no recoverable material. */
    public record Hit(Target target, boolean intercepted, int ringsAfter, Fate fate, Reward reward, int amount) {}

    /** Nullable plan is the quoted or active order. Receipt is the most recent immutable result. */
    public record Plan(Program program, int range, List<Target> targets, List<Hit> hits,
                       int matter, int spacetime, int plasma, int ticks, int cooldown) {
        public Plan {
            targets = List.copyOf(targets);
            hits = List.copyOf(hits);
        }
        public long energy() { return EU * ticks; }
        public long computation() { return (long) CWU * ticks; }
    }

    private static String keyOf(String family, String suffix) {
        return "gt_shanhai.starfall." + family + "." + suffix.toLowerCase(Locale.ROOT);
    }
}
