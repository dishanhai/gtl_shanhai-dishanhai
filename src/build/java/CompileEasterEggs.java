import com.dishanhai.gt_shanhai.api.easteregg.EasterEggBinary;
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggCultureCodec;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.AtomicMoveNotSupportedException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipFile;

import static com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*;

public final class CompileEasterEggs {
    private static final Set<String> LANGUAGES = Set.of("en_us", "zh_cn", "zh_tw");
    private static final Condition ALWAYS = new Condition(Test.ALL, List.of(), 0, 0);
    private static final List<String> SCENE_TIMES = List.of("logo_clicks", "logo_max_gap_ms", "title", "equipment",
            "skeletons", "dance", "button", "signal_cut", "correction");
    private static final List<String> SCENE_LINES = List.of("idle_rewards", "kill_rewards", "slogans", "tooltip", "correction");

    private final java.util.function.ToLongFunction<String> identity;

    private final Map<String, LocatedEntry> entries = new LinkedHashMap<>();
    private final Map<Long, String> ids = new HashMap<>();
    private final Map<Long, List<Reply>> responses = new HashMap<>();
    private final Map<Long, Map<Long, Integer>> translations = new HashMap<>();
    private final Map<String, Integer> strings = new LinkedHashMap<>();
    private final Set<String> leakChecks = new HashSet<>();
    private final Map<Long, Definition> definitions = new HashMap<>();
    private final List<EasterEggCultureCodec.CultureEvent> cultureEvents = new ArrayList<>();
    private final List<JsonObject> cultureSources = new ArrayList<>();
    private final Set<String> cultureIds = new HashSet<>();
    private Scene scene;
    private long sourceBytes;

    CompileEasterEggs() { this(CompileEasterEggs::stable); }
    CompileEasterEggs(java.util.function.ToLongFunction<String> identity) { this.identity = identity; }
    private static long stable(String value) { return stableId(value); }

    byte[] compile(Path directory) throws IOException {
        read(directory);
        var catalog = catalog();
        var strings = List.copyOf(this.strings.keySet());
        byte[] bytes = EasterEggBinary.write(catalog, strings);
        verify(catalog, strings, bytes);
        return bytes;
    }

    public static void main(String[] args) throws Exception {
        long start = System.nanoTime();
        var source = new CompileEasterEggs();
        source.read(Path.of(args[1]));
        Catalog catalog = source.catalog();
        List<String> strings = List.copyOf(source.strings.keySet());
        Path output = Path.of(args[2]);
        switch (args[0]) {
            case "compile" -> {
                byte[] bytes = EasterEggBinary.write(catalog, strings);
                source.verify(catalog, strings, bytes);
                write(output, bytes);
                System.out.printf(Locale.ROOT, "EECC: %d entries, %d input bytes, %d BIN bytes, %.2f ms compile + round trip%n",
                        catalog.entries().size(), source.sourceBytes, bytes.length, (System.nanoTime() - start) / 1e6);
            }
            case "verify" -> source.verify(catalog, strings, Files.readAllBytes(output));
            case "package" -> source.verifyPackage(output, Path.of(args[3]));
            default -> throw new IllegalArgumentException("Unknown compiler mode");
        }
    }

    private static void write(Path output, byte[] bytes) throws IOException {
        Path directory = output.toAbsolutePath().getParent();
        Files.createDirectories(directory);
        Path pending = Files.createTempFile(directory, "eecc-", ".part");
        try {
            Files.write(pending, bytes);
            try {
                Files.move(pending, output, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException unavailable) {
                Files.move(pending, output, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(pending);
        }
    }

    private void read(Path directory) throws IOException {
        try (var files = Files.walk(directory)) {
            var sources = files.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".json"))
                    .sorted(Comparator.comparing(p -> directory.relativize(p).toString().replace('\\', '/'))).toList();
            if (sources.isEmpty()) throw new IOException("Missing EECC inputs: " + directory);
            for (Path file : sources) {
                long size = Files.size(file);
                sourceBytes += size;
                if (size > 2_097_152 || sourceBytes > MAX_FILE) throw new IOException(file + ": source budget exceeded");
                try (var reader = new JsonReader(Files.newBufferedReader(file, StandardCharsets.UTF_8))) {
                    var root = object(readJson(reader, 0), "$");
                    require(reader.peek() == JsonToken.END_DOCUMENT, "$", "trailing JSON");
                    Path relative = directory.relativize(file);
                    if (relative.getNameCount() > 1 && relative.getName(0).toString().equals("server")) {
                        readCulture(relative.subpath(1, relative.getNameCount()).toString().replace('\\', '/'), root);
                        continue;
                    }
                    fields(root, "$", "schema_version", "entries", "responses", "translations", "definitions", "scene", "notes");
                    integer(root, "schema_version", "$", -1, SCHEMA, SCHEMA);
                    if (root.has("entries")) {
                        var list = array(root.get("entries"), "$.entries", MAX_ENTRIES);
                        for (int i = 0; i < list.size(); i++) {
                            String at = "$.entries[" + i + "]";
                            var row = object(list.get(i), at);
                            String id = key(row, "id", at, null);
                            require(id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), at + ".id",
                                    "a namespaced stable ID is required");
                            require(!entries.containsKey(id), at + ".id", "duplicate ID " + id);
                            leakChecks.add(id);
                            var item = new LocatedEntry(file, at, id, entry(row, at, id));
                            entries.put(id, item);
                        }
                    }
                    if (root.has("responses")) readResponses(object(root.get("responses"), "$.responses"));
                    if (root.has("translations")) readTranslations(object(root.get("translations"), "$.translations"));
                    if (root.has("definitions")) readDefinitions(object(root.get("definitions"), "$.definitions"));
                    if (root.has("scene")) {
                        require(scene == null, "$.scene", "duplicate scene");
                        scene = readScene(object(root.get("scene"), "$.scene"));
                    }
                } catch (IllegalArgumentException | IOException error) {
                    throw new IOException(directory.relativize(file) + ": " + error.getMessage(), error);
                }
            }
        }
    }

    private void readCulture(String path, JsonObject row) {
        fields(row, "$", "schema_version", "id", "category", "department", "rarity", "pool", "cooldown_ticks",
                "scope", "once", "weight", "priority", "trigger", "presentation", "group", "group_cooldown_ticks",
                "conditions", "probability", "actions", "notes");
        row.remove("notes");
        integer(row, "schema_version", "$", -1, SCHEMA, SCHEMA);
        require(path.matches("[a-z0-9_./-]+[.]json"), "$", "invalid culture path");
        String id = key(row, "id", "$", "gt_shanhai:" + path.substring(0, path.length() - 5));
        require(id.contains(":") && cultureIds.add(id), "$.id", "invalid or duplicate culture ID");
        hash(id, "$.id");
        leakChecks.add(id);
        var trigger = object(row.get("trigger"), "$.trigger");
        fields(trigger, "$.trigger", "type", "target");
        registered(trigger, "$.trigger", "stellar_machine", "guixu_operation", "stellar_research", "stellar_capture",
                "stellar_certification", "stellar_legacy", "entity_interaction", "employee_care", "stellar_environment");
        var presentation = object(row.get("presentation"), "$.presentation");
        fields(presentation, "$.presentation", "type", "title", "content", "icon", "animation", "sound",
                "duration_ticks", "dismissible");
        registered(presentation, "$.presentation", "terminal_notification", "fullscreen", "chat", "archive_only");
        key(presentation, "title", "$.presentation", null);
        key(presentation, "content", "$.presentation", null);
        key(row, "department", "$", null);
        integer(row, "cooldown_ticks", "$", 1200, 0, 51_840_000);
        integer(row, "group_cooldown_ticks", "$", 1200, 0, 51_840_000);
        integer(row, "priority", "$", 0, -1000, 1000);
        integer(presentation, "duration_ticks", "$.presentation", 100, 20, 600);
        decimal(row, "probability", "$", 1);
        flag(row, "once", "$", false);
        flag(presentation, "dismissible", "$.presentation", true);
        if (row.has("conditions")) {
            int i = 0;
            for (var child : array(row.get("conditions"), "$.conditions", 16)) {
                String at = "$.conditions[" + i++ + "]";
                var condition = object(child, at);
                fields(condition, at, "type", "key", "value", "operator", "id", "scope");
                registered(condition, at, "attribute", "event_triggered", "event_missing", "interaction_count",
                        "dimension", "date");
            }
        }
        if (row.has("actions")) {
            int i = 0;
            for (var child : array(row.get("actions"), "$.actions", 16)) {
                String at = "$.actions[" + i++ + "]";
                var action = object(child, at);
                fields(action, at, "type", "id");
                registered(action, at, "unlock_archive", "unlock_achievement");
                require(key(action, "id", at, null).contains(":"), at + ".id", "expected namespaced ID");
            }
        }
        cultureSources.add(row);
        cultureEvents.add(new EasterEggCultureCodec.CultureEvent(ref(path, "$"),
                EasterEggCultureCodec.encode(row, value -> ref(value, "$"))));
    }

    private static void registered(JsonObject row, String at, String... opcodes) {
        String type = key(row, "type", at, null);
        require(Set.of(opcodes).contains(type), at + ".type", "unregistered opcode " + type);
    }

    private Entry entry(JsonObject row, String at, String id) {
        fields(row, at, "id", "enabled", "side", "category", "scope", "gate", "events", "interrupts", "count",
                "distinct", "reset_on_target", "sliding_gap", "window_ms", "probability", "priority", "weight",
                "cooldown_ms", "limit", "record", "group", "group_cooldown_ms", "requires", "aliases", "condition",
                "actions", "notes");
        long value = hash(id, at + ".id");
        Category category = opcode(Category.class, text(row, "category", at, null), at + ".category");
        Scope scope = opcode(Scope.class, text(row, "scope", at, "screen"), at + ".scope");
        Gate gate = opcode(Gate.class, text(row, "gate", at, "none"), at + ".gate");
        String side = text(row, "side", at, "client");
        require(Set.of("client", "server").contains(side), at + ".side", "expected client or server");
        boolean server = side.equals("server");
        require(server ? Set.of(Scope.SESSION, Scope.PLAYER, Scope.WORLD, Scope.SERVER).contains(scope)
                : scope != Scope.WORLD && scope != Scope.SERVER, at + ".scope", "scope unavailable on this side");
        var events = eventList(row, "events", at, server);
        var interrupts = eventList(row, "interrupts", at, server);
        int count = (int) integer(row, "count", at, 1, 1, 1000);
        boolean distinct = flag(row, "distinct", at, false);
        require(!events.isEmpty(), at + ".events", "at least one event is required");
        require(events.size() == 1 || count == 1 && !distinct, at + ".count", "repeat or sequence, choose one");
        require(interrupts.stream().noneMatch(events::contains), at + ".interrupts", "also listed as trigger");
        var children = row.has("condition") ? condition(row.get("condition"), at + ".condition", 0, new int[]{0}) : ALWAYS;
        List<Action> actions = new ArrayList<>();
        JsonArray list = array(row.get("actions"), at + ".actions", 16);
        require(!list.isEmpty(), at + ".actions", "at least one action is required");
        long previousDelay = 0;
        for (int i = 0; i < list.size(); i++) {
            String where = at + ".actions[" + i + "]";
            var action = object(list.get(i), where);
            fields(action, where, "type", "value", "delay_ms");
            var type = opcode(Effect.class, text(action, "type", where, null), where + ".type");
            long delay = integer(action, "delay_ms", where, 0, previousDelay, 86_400_000);
            require(server == type.server(), where, "action unavailable on this side");
            if (type == Effect.CUE || type == Effect.HINT || type == Effect.OPENING) {
                require(delay == 0, where + ".delay_ms", "requires an immediate action");
            }
            previousDelay = delay;
            long operand = switch (type) {
                case CUE -> switch (text(action, "value", where, null)) {
                    case "stellar" -> 1;
                    case "rings" -> 2;
                    case "emblem" -> 3;
                    default -> throw error(where + ".value", "unknown cue");
                };
                case NOTE, HINT, RESPONSE, LOCAL_RESPONSE, SERVER_MESSAGE ->
                        hash(key(action, "value", where, null), where + ".value");
                case PERSONNEL_SOUND, OPENING -> {
                    require(!action.has("value"), where + ".value", "no operand for this action");
                    yield 0;
                }
            };
            actions.add(new Action(type, delay, operand));
        }
        long cooldown = integer(row, "cooldown_ms", at, 0, 0, 86_400_000);
        long group = row.has("group") ? hash(key(row, "group", at, null), at + ".group") : 0;
        return new Entry(value, flag(row, "enabled", at, true), server, category, scope, gate, events, interrupts, count,
                distinct, flag(row, "reset_on_target", at, false), flag(row, "sliding_gap", at, false),
                integer(row, "window_ms", at, 5000, 1, 86_400_000), decimal(row, "probability", at, 1),
                (int) integer(row, "priority", at, 0, -1000, 1000), (int) integer(row, "weight", at, 1, 1, 10_000),
                cooldown, (int) integer(row, "limit", at, 0, 0, 1_000_000),
                flag(row, "record", at, false), group,
                integer(row, "group_cooldown_ms", at, cooldown, 0, 86_400_000),
                references(row, "requires", at), references(row, "aliases", at), children, actions);
    }

    private List<Event> eventList(JsonObject row, String name, String at, boolean server) {
        var events = new ArrayList<Event>();
        if (!row.has(name)) return events;
        int i = 0;
        for (var value : array(row.get(name), at + "." + name, 16)) {
            var where = at + "." + name + "[" + i++ + "]";
            var event = opcode(Event.class, string(value, where), where);
            require(event == Event.DISCOVERY || event.server() == server, where, "event unavailable on this side");
            events.add(event);
        }
        return events;
    }

    private List<Long> references(JsonObject row, String name, String at) {
        if (!row.has(name)) return List.of();
        var refs = new ArrayList<Long>();
        for (var value : array(row.get(name), at + "." + name, 16)) {
            var where = at + "." + name + "[" + refs.size() + "]";
            String ref = string(value, where);
            require(ref.matches("[a-z0-9_.:/-]{1,192}"), where, "invalid stable ID");
            long id = hash(ref, where);
            require(!refs.contains(id), where, "duplicate reference");
            refs.add(id);
            if (name.equals("aliases")) leakChecks.add(ref);
        }
        return refs;
    }

    private Condition condition(JsonElement value, String at, int depth, int[] nodes) {
        require(depth <= 8 && ++nodes[0] <= 128, at, "condition budget exceeded");
        var row = object(value, at);
        require(row.size() == 1, at, "expected one condition opcode");
        String name = row.keySet().iterator().next();
        var type = opcode(Test.class, name, at);
        String where = at + "." + name;
        JsonElement arg = row.get(name);
        List<Condition> children = new ArrayList<>();
        long a = 0, b = 0;
        switch (type) {
            case ALL, ANY -> {
                for (var item : array(arg, where, 16))
                    children.add(condition(item, where + "[" + children.size() + "]", depth + 1, nodes));
            }
            case NOT -> children.add(condition(arg, where, depth + 1, nodes));
            case TARGET, DISCOVERED -> a = hash(string(arg, where), where);
            case NUMBER_AT_LEAST, NUMBER_IS -> a = number(arg, where, 0, Long.MAX_VALUE);
            case ATTRIBUTE -> {
                var attr = object(arg, where);
                fields(attr, where, "key", "value");
                a = hash(key(attr, "key", where, null), where + ".key");
                b = hash(text(attr, "value", where, null), where + ".value");
            }
        }
        return new Condition(type, children, a, b);
    }

    private void readResponses(JsonObject root) {
        for (String name : root.keySet().stream().sorted().toList()) {
            String at = "$.responses." + name;
            var replies = new ArrayList<Reply>();
            require(name.matches("[a-z0-9_.:/-]{1,192}"), at, "invalid pool name");
            for (var value : array(root.get(name), at, 128)) {
                String where = at + "[" + replies.size() + "]";
                var row = object(value, where);
                fields(row, where, "archive", "achievement", "title", "content", "department", "weight");
                replies.add(new Reply(optionalRef(row, "archive", where), optionalRef(row, "achievement", where),
                        optionalHash(row, "title", where), optionalHash(row, "content", where),
                        optionalRef(row, "department", where), (int) integer(row, "weight", where, 1, 1, 1000)));
            }
            require(!replies.isEmpty() && responses.putIfAbsent(hash(name, at), List.copyOf(replies)) == null,
                    at, "empty or duplicate response pool");
        }
    }

    private void readTranslations(JsonObject root) {
        for (String key : root.keySet().stream().sorted().toList()) {
            String at = "$.translations." + key;
            var row = object(root.get(key), at);
            require(row.keySet().containsAll(LANGUAGES), at, "en_us, zh_cn and zh_tw required");
            require(row.size() <= 32, at, "too many languages");
            var localized = new HashMap<Long, Integer>();
            for (String lang : row.keySet().stream().sorted().toList()) {
                require(lang.matches("[a-z]{2,3}_[a-z0-9]{2,8}"), at, "invalid language");
                String line = text(row, lang, at, null);
                // This title is the already-public department signature. Its key remains protected.
                if (!key.equals("gt_shanhai.culture.local_event.stellar_welcome.title")) addLeak(line);
                localized.put(hash(lang, at), ref(line, at + "." + lang));
            }
            addLeak(key);
            require(translations.putIfAbsent(hash(key, at), Map.copyOf(localized)) == null, at, "duplicate translation");
        }
    }

    private void readDefinitions(JsonObject rows) {
        for (String id : rows.keySet().stream().sorted().toList()) {
            String at = "$.definitions." + id;
            var row = object(rows.get(id), at);
            fields(row, at, "category", "department", "icon", "signature", "title", "content");
            long key = hash(id, at);
            var definition = new Definition(optionalRef(row, "category", at), optionalRef(row, "department", at),
                    optionalRef(row, "icon", at), optionalRef(row, "signature", at),
                    optionalHash(row, "title", at), optionalHash(row, "content", at));
            require(definitions.putIfAbsent(key, definition) == null, at, "duplicate archive");
        }
    }

    private Scene readScene(JsonObject row) {
        String at = "$.scene";
        fields(row, at, "logo_clicks", "logo_max_gap_ms", "timeline_ms", "idle_rewards", "kill_rewards", "slogans",
                "tooltip", "correction", "notices", "pulses");
        var intro = object(row.get("timeline_ms"), at + ".timeline_ms");
        fields(intro, at + ".timeline_ms", "title", "equipment", "skeletons", "dance", "button", "signal_cut",
                "correction", "voice");
        var times = new ArrayList<Long>();
        for (int i = 0; i < SCENE_TIMES.size(); i++) {
            String key = SCENE_TIMES.get(i);
            times.add(switch (i) {
                case 0 -> integer(row, key, at, -1, 1, 1000);
                case 1 -> integer(row, key, at, -1, 100, 30_000);
                case 7 -> integer(intro, key, at + ".timeline_ms", -1, 0, 1000);
                case 8 -> integer(intro, key, at + ".timeline_ms", -1, 3000, 60_000);
                default -> integer(intro, key, at + ".timeline_ms", -1, i == 2 ? 0 : times.getLast() + 1, 10_000);
            });
        }
        var voices = array(intro.get("voice"), at + ".timeline_ms.voice", 4);
        require(voices.size() == 4, at + ".timeline_ms.voice", "expected four timings");
        for (int i = 0; i < voices.size(); i++)
            times.add(number(voices.get(i), at + ".timeline_ms.voice[" + i + "]",
                    i == 0 ? times.get(5) : times.getLast() + 3000, 60_000));
        var lines = new ArrayList<List<Integer>>();
        int[] counts = {11, 10, 8, 5, 7};
        for (int i = 0; i < counts.length; i++) {
            String where = at + "." + SCENE_LINES.get(i);
            var values = array(row.get(SCENE_LINES.get(i)), where, counts[i]);
            var result = new ArrayList<Integer>();
            for (var value : values) {
                String key = string(value, where + "[" + result.size() + "]");
                require(key.matches("[a-z0-9_.]+"), where, "invalid scene key");
                result.add(ref(key, where));
            }
            require(result.size() == counts[i] && new HashSet<>(result).size() == result.size(), where, "wrong or duplicate lines");
            lines.add(result);
        }
        var configuredNotices = object(row.get("notices"), at + ".notices");
        var notices = new java.util.EnumMap<SceneNotice, Timing>(SceneNotice.class);
        for (String name : configuredNotices.keySet()) {
            String where = at + ".notices." + name;
            SceneNotice notice = opcode(SceneNotice.class, name, where);
            var noticeData = object(configuredNotices.get(name), where);
            fields(noticeData, where, "priority", "cooldown_ms", "limit", "duration_ms");
            var timing = new Timing((int) integer(noticeData, "priority", where, -1, 0, 1000),
                    integer(noticeData, "cooldown_ms", where, -1, 0, 86_400_000),
                    (int) integer(noticeData, "limit", where, -1, 1, 1000),
                    integer(noticeData, "duration_ms", where, -1, 1, 60_000));
            require(notices.putIfAbsent(notice, timing) == null, where, "duplicate scene notice");
        }
        require(notices.size() == SceneNotice.values().length, at + ".notices", "missing notices");
        var pulses = new ArrayList<Pulse>();
        for (var item : array(row.get("pulses"), at + ".pulses", 64)) {
            String where = at + ".pulses[" + pulses.size() + "]";
            var pulse = object(item, where);
            fields(pulse, where, "notice", "trigger", "threshold", "probability");
            pulses.add(new Pulse(opcode(SceneNotice.class, key(pulse, "notice", where, null), where + ".notice"),
                    opcode(SceneTrigger.class, key(pulse, "trigger", where, null), where + ".trigger"),
                    integer(pulse, "threshold", where, -1, 1, 120_000), decimal(pulse, "probability", where, 1)));
        }
        return new Scene(times, lines, notices, pulses);
    }

    private Catalog catalog() {
        var byId = new HashMap<Long, LocatedEntry>();
        for (var location : entries.values()) {
            require(!cultureIds.contains(location.entryName), location.file + ":" + location.path + ".id",
                    "ID also used by a compiled culture event");
            byId.put(location.entry.id(), location);
        }
        var aliases = new HashSet<>(byId.keySet());
        require(entries.size() <= MAX_ENTRIES, "$.entries", "entry budget exceeded");
        for (var location : entries.values()) {
            var entry = location.entry;
            String at = location.file + ":" + location.path;
            for (long alias : entry.aliases()) require(aliases.add(alias), at + ".aliases", "duplicate alias or overlaps a current ID");
            for (long pre : entry.requires()) {
                var target = byId.get(pre);
                require(target != null && (target.entry.record() || target.entry.limit() > 0)
                                && target.entry.server() == entry.server(),
                        at + ".requires", "prerequisite must record discovery and be on the same side");
            }
            verifyConditionReferences(entry.condition(), byId, entry.server(), at + ".condition");
            for (Action action : entry.actions()) {
                if (action.effect() == Effect.RESPONSE || action.effect() == Effect.LOCAL_RESPONSE)
                    require(responses.containsKey(action.value()), at + ".actions", "unknown response pool");
                if (action.effect() == Effect.NOTE || action.effect() == Effect.HINT || action.effect() == Effect.SERVER_MESSAGE)
                    require(translations.containsKey(action.value()), at + ".actions", "missing translation");
            }
        }
        var complete = new HashSet<Long>();
        var visiting = new HashSet<Long>();
        for (long id : byId.keySet()) dependencies(id, byId, visiting, complete);
        verifyWorldviewTransmissions();
        require(strings.size() <= MAX_STRINGS, "$.translations", "string pool budget exceeded");
        return new Catalog(entries.values().stream().map(LocatedEntry::entry).toList(), responses, translations, definitions, scene, cultureEvents);
    }

    private void verifyWorldviewTransmissions() {
        var registered = new HashSet<String>();
        for (var event : cultureSources) {
            if (!event.has("actions")) continue;
            for (var value : event.getAsJsonArray("actions")) {
                var action = value.getAsJsonObject();
                String id = action.get("id").getAsString();
                if (!id.startsWith("gt_shanhai:archives/worldview/")) continue;
                String at = "server/worldview: " + id;
                require(action.get("type").getAsString().equals("unlock_archive") && registered.add(id),
                        at, "duplicate or invalid transmission unlock");
                require(event.getAsJsonArray("actions").size() == 1 && event.get("once").getAsBoolean()
                                && event.get("scope").getAsString().equals("player")
                                && event.get("probability").getAsDouble() == 1,
                        at, "transmission must be a deterministic one-time player archive");
                var definition = definitions.get(stableId(id));
                require(definition != null, at, "missing compiled archive definition");
                require(translations.containsKey(definition.title()) && translations.containsKey(definition.content()),
                        at, "missing archive title or body translations");
                var presentation = event.getAsJsonObject("presentation");
                require(presentation.get("type").getAsString().equals("archive_only")
                                && translations.containsKey(stableId(presentation.get("title").getAsString()))
                                && translations.containsKey(stableId(presentation.get("content").getAsString())),
                        at, "expected a localized archive-only notice");
            }
        }
    }

    private static void verifyConditionReferences(Condition condition, Map<Long, LocatedEntry> entries,
                                                  boolean server, String at) {
        if (condition.test() == Test.DISCOVERED) {
            var ref = entries.get(condition.first());
            require(ref != null && ref.entry.server() == server && (ref.entry.record() || ref.entry.limit() > 0),
                    at + ".discovered", "unknown or unrecorded discovery");
        }
        for (int i = 0; i < condition.children().size(); i++) {
            verifyConditionReferences(condition.children().get(i), entries, server, at + "[" + i + "]");
        }
    }

    private static void dependencies(long id, Map<Long, LocatedEntry> entries, Set<Long> visiting, Set<Long> complete) {
        if (complete.contains(id)) return;
        var node = entries.get(id);
        require(visiting.size() < 128 && visiting.add(id), node.file + ":" + node.path + ".requires",
                "prerequisite cycle or depth exceeds 128");
        for (long dependency : node.entry.requires()) dependencies(dependency, entries, visiting, complete);
        visiting.remove(id);
        complete.add(id);
    }

    private void verify(Catalog catalog, List<String> strings, byte[] bytes) throws IOException {
        var snapshot = EasterEggBinary.read(new ByteArrayInputStream(bytes));
        var decoded = snapshot.catalog();
        require(catalog.equals(new Catalog(decoded.entries(), decoded.responses(), decoded.translations(),
                        decoded.definitions(), decoded.scene(), snapshot.cultureEvents()))
                && strings.size() == snapshot.strings().size(), "$", "binary model differs");
        for (int i = 0; i < strings.size(); i++) require(strings.get(i).equals(snapshot.strings().get(i)), "$", "binary text differs");
        for (int i = 0; i < cultureSources.size(); i++)
            require(cultureSources.get(i).equals(EasterEggCultureCodec.decode(snapshot.cultureEvents().get(i), snapshot.strings())),
                    "$", "built-in culture record differs");
    }

    private void verifyPackage(Path archive, Path expected) throws IOException {
        byte[] bytes = Files.readAllBytes(expected);
        var needles = leakChecks.stream().sorted().map(value -> new String(value.getBytes(StandardCharsets.UTF_8), StandardCharsets.ISO_8859_1)).toList();
        int scanned = 0;
        int zipped = 0;
        try (var zip = new ZipFile(archive.toFile())) {
            var bin = zip.getEntry(RESOURCE);
            require(bin != null && bin.getSize() == bytes.length, archive.toString(), "missing or invalid EECC BIN");
            try (var input = zip.getInputStream(bin)) {
                require(Arrays.equals(input.readAllBytes(), bytes), archive.toString(), "packaged EECC BIN differs");
            }
            for (var entry : zip.stream().toList()) {
                if (entry.isDirectory()) continue;
                String name = entry.getName();
                require(!name.startsWith("eastereggs/") && !name.contains("/eastereggs/")
                        && !name.endsWith("easter_eggs.schema.json") && !name.endsWith("CompileEasterEggs.class")
                        && !name.endsWith("TestEasterEggCompiler.class")
                        && !name.startsWith("data/gt_shanhai/culture/events/")
                        && !name.equals("data/gt_shanhai/culture_binary/events.bin"),
                        name, "EECC source or tooling leaked");
                if (name.endsWith(".jar")) {
                    zipped++;
                    continue;
                }
                if (!name.matches(".*\\.(class|json|bin|txt|md|svg|toml|mcmeta|properties)$")) continue;
                try (var input = zip.getInputStream(entry)) {
                    byte[] contents = input.readNBytes(MAX_FILE + 1);
                    require(contents.length <= MAX_FILE, name, "entry exceeds packaging scan budget");
                    String searchable = new String(contents, StandardCharsets.ISO_8859_1);
                    for (String needle : needles) {
                        if (searchable.contains(needle)) throw error(name, "hidden content leaked (fingerprint "
                                + HexFormat.of().formatHex(digest(needle.getBytes(StandardCharsets.ISO_8859_1)), 0, 6) + ")");
                    }
                }
                scanned++;
            }
        }
        System.out.printf(Locale.ROOT, "EECC packaging: %d JAR bytes; %d entries scanned; %d bundled dependency JARs; %d signatures; BIN SHA-256 %s%n",
                Files.size(archive), scanned, zipped, needles.size(), HexFormat.of().formatHex(digest(bytes)));
    }

    private void addLeak(String value) {
        // Short labels are commonly shared with the public UI.
        if (value.getBytes(StandardCharsets.UTF_8).length >= 28) leakChecks.add(value);
    }

    private int optionalRef(JsonObject row, String key, String at) {
        return row.has(key) ? ref(text(row, key, at, null), at + "." + key) : -1;
    }

    private long optionalHash(JsonObject row, String key, String at) {
        return row.has(key) ? hash(text(row, key, at, null), at + "." + key) : 0;
    }

    private int ref(String value, String at) {
        require(value.getBytes(StandardCharsets.UTF_8).length <= MAX_TEXT_BYTES, at, "text budget exceeded");
        return strings.computeIfAbsent(value, key -> strings.size());
    }

    private long hash(String value, String at) {
        long id = identity.applyAsLong(value);
        String older = ids.putIfAbsent(id, value);
        require(id != 0 && (older == null || older.equals(value)), at, "stable ID collision");
        return id;
    }

    private record LocatedEntry(Path file, String path, String entryName, Entry entry) {}

    private static JsonElement readJson(JsonReader reader, int depth) throws IOException {
        require(depth <= 32, reader.getPath(), "JSON nesting too deep");
        return switch (reader.peek()) {
            case BEGIN_OBJECT -> {
                var result = new JsonObject();
                reader.beginObject();
                while (reader.hasNext()) {
                    String key = reader.nextName();
                    require(!result.has(key), reader.getPath(), "duplicate JSON key");
                    result.add(key, readJson(reader, depth + 1));
                }
                reader.endObject();
                yield result;
            }
            case BEGIN_ARRAY -> {
                var result = new JsonArray();
                reader.beginArray();
                while (reader.hasNext()) result.add(readJson(reader, depth + 1));
                reader.endArray();
                yield result;
            }
            case STRING -> new JsonPrimitive(reader.nextString());
            case NUMBER -> {
                String token = reader.nextString();
                require(token.length() <= 128, reader.getPath(), "number token exceeds budget");
                var number = new BigDecimal(token);
                require(number.scale() >= -128 && number.scale() <= 128, reader.getPath(), "number scale exceeds budget");
                yield new JsonPrimitive(number);
            }
            case BOOLEAN -> new JsonPrimitive(reader.nextBoolean());
            default -> throw error(reader.getPath(), "expected a JSON object, array or scalar");
        };
    }

    private static void fields(JsonObject row, String at, String... allowed) {
        Set<String> keys = Set.of(allowed);
        for (String key : row.keySet()) require(keys.contains(key), at + "." + key, "unknown field");
    }

    private static JsonObject object(JsonElement value, String at) {
        require(value != null && value.isJsonObject(), at, "expected object");
        return value.getAsJsonObject();
    }

    private static JsonArray array(JsonElement value, String at, int max) {
        require(value != null && value.isJsonArray(), at, "expected array");
        var result = value.getAsJsonArray();
        require(result.size() <= max, at, "array exceeds " + max + " elements");
        return result;
    }

    private static JsonPrimitive primitive(JsonElement value, String at) {
        require(value != null && value.isJsonPrimitive(), at, "expected scalar");
        return value.getAsJsonPrimitive();
    }

    private static String string(JsonElement value, String at) {
        var scalar = primitive(value, at);
        require(scalar.isString(), at, "expected string");
        return scalar.getAsString();
    }

    private static String text(JsonObject row, String key, String at, String fallback) {
        return !row.has(key) && fallback != null ? fallback : string(row.get(key), at + "." + key);
    }

    private static String key(JsonObject row, String key, String at, String fallback) {
        String result = text(row, key, at, fallback);
        require(result.matches("[a-z0-9_.:/-]{1,192}"), at + "." + key, "invalid identifier");
        return result;
    }

    private static boolean flag(JsonObject row, String key, String at, boolean fallback) {
        if (!row.has(key)) return fallback;
        var scalar = primitive(row.get(key), at + "." + key);
        require(scalar.isBoolean(), at + "." + key, "expected boolean");
        return scalar.getAsBoolean();
    }

    private static long number(JsonElement element, String at, long min, long max) {
        var value = primitive(element, at);
        require(value.isNumber(), at, "expected integer");
        try {
            long number = value.getAsBigDecimal().longValueExact();
            require(number >= min && number <= max, at, "expected " + min + ".." + max);
            return number;
        } catch (ArithmeticException invalid) {
            throw error(at, "expected integer in " + min + ".." + max);
        }
    }

    private static long integer(JsonObject row, String key, String at, long fallback, long min, long max) {
        return !row.has(key) && fallback >= min ? fallback : number(row.get(key), at + "." + key, min, max);
    }

    private static double decimal(JsonObject row, String key, String at, double fallback) {
        if (!row.has(key)) return fallback;
        var scalar = primitive(row.get(key), at + "." + key);
        require(scalar.isNumber(), at + "." + key, "expected number");
        double number = scalar.getAsDouble();
        require(number >= 0 && number <= 1, at + "." + key, "expected 0..1");
        return number;
    }

    private static <T extends Enum<T>> T opcode(Class<T> type, String value, String at) {
        try {
            return Enum.valueOf(type, value.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException invalid) {
            throw error(at, "unregistered opcode " + value);
        }
    }

    private static void require(boolean valid, String path, String message) {
        if (!valid) throw error(path, message);
    }

    private static IllegalArgumentException error(String path, String message) {
        return new IllegalArgumentException(path + ": " + message);
    }
}
