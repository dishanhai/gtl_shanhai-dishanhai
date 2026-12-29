package com.dishanhai.gt_shanhai.common.machine.starfall;

import java.util.List;
import java.util.Locale;
import java.util.Objects;

/** A player's intentions only. Prices, blast radius, rewards and clocks come from the server. */
public record StarfallOrder(Action action, int value, Program program, int range, List<Target> targets) {
    public static final int MAX_SELECTION = 5;
    public static final int SYSTEMS = 9;

    public StarfallOrder {
        Objects.requireNonNull(action);
        Objects.requireNonNull(program);
        targets = List.copyOf(targets);
    }

    public StarfallOrder(Action action, int value) {
        this(action, value, Program.CRACK, 0, List.of());
    }

    public enum Action {
        SURVEY, PREVIEW, FIRE, PAUSE, RESUME, CANCEL, RESEARCH, CLAIM, SPECTRUM, ARCHIVE, CLOSE, RECALL
    }

    public record Target(int system, int planet) {
        public boolean valid() {
            return system >= 0 && system < SYSTEMS && planet >= -1 && planet < 5;
        }
    }

    public enum Program {
        CRACK(1, 18), SHIELD(1, 18), ISOLATE(4, 180), SHOCK(4, 180),
        FALL(10, 360), STRANGE(10, 360), SACRIFICE(10, 360), STORM(4, 180);

        final int weight;
        final int seconds;

        Program(int weight, int seconds) {
            this.weight = weight;
            this.seconds = seconds;
        }

        public boolean planetary() { return weight == 1; }
        public boolean terminal() { return weight == 10; }
        public String key() { return "gt_shanhai.starfall.program." + name().toLowerCase(Locale.ROOT); }
    }
}
