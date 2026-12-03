package com.dishanhai.gt_shanhai.api.easteregg;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;
import java.util.Map;

/** The compiler and game share this contract. Wire codes are explicit and append-only. */
public final class EasterEggFormat {
    private EasterEggFormat() {}

    public static final String RESOURCE = "data/gt_shanhai/easter_eggs.bin";
    public static final int SCHEMA = 1;
    public static final int MAX_ENTRIES = 4096;
    public static final int MAX_STRINGS = 32768;
    public static final int MAX_TEXT_BYTES = 8192;
    public static final int MAX_SECTION = 8 * 1024 * 1024;
    public static final int MAX_FILE = 16 * 1024 * 1024;

    public interface Opcode { int code(); }

    public enum Event implements Opcode {
        STAR(1), RING(2), EMBLEM(3), REMARK(4), DISABLED(5), PAGE(6), ORBIT(7), LOCKED(8),
        RESERVE(9), SCAN(10), ADJUST(11), REJECTED(12), OBSERVATION(13), TERMINAL_JOIN(14),
        IDLE(15), ARCHIVE(16), TERMINAL_CLOSE(17), HOVER(18), HOLD(19), KEY(20), PERSONNEL_TAP(21),
        KNOWLEDGE(22), LOCAL_INTERACTION(23), OPENING_READY(24), OPENING_EMBLEM(25), EMBLEM_HINT(26), DISABLED_REPEAT(27),
        PLAYER_JOIN(32), ONBOARDING(33), RESEARCH(34), MACHINE(35), CERTIFICATION(36),
        ITEM(37), ENVIRONMENT(38), ENTITY(39), GAME_TIME(40), DISCOVERY(41);
        private final int code;
        Event(int code) { this.code = code; }
        public int code() { return code; }
        public boolean server() { return code >= 32 && this != DISCOVERY; }
    }

    public enum Category implements Opcode {
        INTERACTION(1), TERMINAL(2), EXPLORATION(3), RESEARCH(4), NARRATIVE(5), SEASONAL(6), HIDDEN(7), META(8);
        private final int code;
        Category(int code) { this.code = code; }
        public int code() { return code; }
    }

    public enum Scope implements Opcode {
        SCREEN(1), SESSION(2), PLAYER(3), WORLD(4), SERVER(5), LOCAL(6);
        private final int code;
        Scope(int code) { this.code = code; }
        public int code() { return code; }
    }

    public enum Gate implements Opcode {
        NONE(1), INTERACTION(2), RARE(3), CARE(4), OPENING(5), INTERACTIONS_ONLY(6);
        private final int code;
        Gate(int code) { this.code = code; }
        public int code() { return code; }
    }

    public enum Test implements Opcode {
        ALL(1), ANY(2), NOT(3), TARGET(4), NUMBER_AT_LEAST(5), NUMBER_IS(6), ATTRIBUTE(7), DISCOVERED(8);
        private final int code;
        Test(int code) { this.code = code; }
        public int code() { return code; }
    }

    public enum Effect implements Opcode {
        RESPONSE(1), LOCAL_RESPONSE(2), NOTE(3), CUE(4), HINT(5), PERSONNEL_SOUND(6), OPENING(7), SERVER_MESSAGE(8);
        private final int code;
        Effect(int code) { this.code = code; }
        public int code() { return code; }
        public boolean server() { return this == SERVER_MESSAGE; }
    }

    public record Condition(Test test, List<Condition> children, long first, long second) {
        public Condition { children = List.copyOf(children); }
    }
    public record Action(Effect effect, long delay, long value) {}
    public record Entry(long id, boolean enabled, boolean server, Category category, Scope scope, Gate gate,
                        List<Event> events, List<Event> interrupts, int count, boolean distinct, boolean resetOnTarget,
                        boolean slidingGap, long window, double probability, int priority, int weight,
                        long cooldown, int limit, boolean record, long group, long groupCooldown,
                        List<Long> requires, List<Long> aliases, Condition condition, List<Action> actions) {
        public Entry {
            events = List.copyOf(events);
            interrupts = List.copyOf(interrupts);
            requires = List.copyOf(requires);
            aliases = List.copyOf(aliases);
            actions = List.copyOf(actions);
        }
    }
    public record Reply(int archive, int achievement, long title, long content, int department, int weight) {}
    public record Definition(int category, int department, int icon, int signature, long title, long content) {}
    public enum SceneNotice implements Opcode {
        COMPLAINT(1), WAGES(2), DISMISSAL(3), FALSE_GEAR(4), FALSE_RATE(5), WITHDRAWAL(6),
        STARE(7), STAMP(8), REWARD(9), RECLAIM(10), CHAIR(11), JACKPOT(12);
        private final int code;
        SceneNotice(int code) { this.code = code; }
        public int code() { return code; }
    }

    public enum SceneTrigger implements Opcode {
        CLICK(1), HOVER(2), IDLE(3), SEQUENCE(4), RANDOM(5);
        private final int code;
        SceneTrigger(int code) { this.code = code; }
        public int code() { return code; }
    }

    public record Timing(int priority, long cooldown, int limit, long duration) {}
    public record Pulse(SceneNotice notice, SceneTrigger trigger, long threshold, double probability) {}
    public record Scene(List<Long> timings, List<List<Integer>> lines, Map<SceneNotice, Timing> notices,
                        List<Pulse> pulses) {
        public Scene {
            timings = List.copyOf(timings);
            lines = lines.stream().map(List::copyOf).toList();
            notices = Map.copyOf(notices);
            pulses = List.copyOf(pulses);
        }
    }
    public record Catalog(List<Entry> entries, Map<Long, List<Reply>> responses,
                          Map<Long, Map<Long, Integer>> translations, Map<Long, Definition> definitions, Scene scene,
                          List<EasterEggCultureCodec.CultureEvent> cultureEvents) {
        public Catalog {
            entries = List.copyOf(entries);
            responses = Map.copyOf(responses);
            translations = Map.copyOf(translations);
            definitions = Map.copyOf(definitions);
            cultureEvents = List.copyOf(cultureEvents);
        }
    }

    public static long stableId(String value) {
        return ByteBuffer.wrap(digest(value.getBytes(StandardCharsets.UTF_8))).getLong();
    }

    public static byte[] digest(byte[] bytes) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(bytes);
        } catch (NoSuchAlgorithmException error) {
            throw new AssertionError(error);
        }
    }
}
