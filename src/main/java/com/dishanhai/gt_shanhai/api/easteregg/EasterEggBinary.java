package com.dishanhai.gt_shanhai.api.easteregg;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.Inflater;

import static com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*;

public final class EasterEggBinary {
    private static final int MAGIC = 0x45454343;
    private static final int VERSION = 1;
    private static final int FEATURES = 7; // section compression, string pages, SHA-256
    private static final int SECTIONS = 9;
    private static final int HEADER_BYTES = 20 + SECTIONS * 16 + 32;
    private static final int PAGE_SIZE = 16;

    private EasterEggBinary() {}

    public static final class Snapshot {
        private final Catalog catalog;
        private final Map<Event, List<Entry>> index;
        private final Map<Long, Entry> byId;
        private final StringPool strings;
        private final Page cultureSection;
        private volatile List<EasterEggCultureCodec.CultureEvent> cultureEvents;

        private Snapshot(Catalog catalog, Map<Event, List<Entry>> index, StringPool strings, Page cultureSection) {
            this.catalog = catalog;
            this.index = Map.copyOf(index);
            var rules = new HashMap<Long, Entry>();
            for (Entry entry : catalog.entries()) rules.put(entry.id(), entry);
            this.byId = Map.copyOf(rules);
            this.strings = strings;
            this.cultureSection = cultureSection;
        }

        public Catalog catalog() { return catalog; }
        public Map<Event, List<Entry>> index() { return index; }
        public Map<Long, Entry> byId() { return byId; }
        public StringPool strings() { return strings; }

        public List<EasterEggCultureCodec.CultureEvent> cultureEvents() throws IOException {
            var loaded = cultureEvents;
            if (loaded != null) return loaded;
            synchronized (this) {
                if (cultureEvents == null) {
                    var reader = new Reader(inflate(cultureSection.stored(), cultureSection.length()));
                    var records = EasterEggCultureCodec.read(reader, strings);
                    reader.end();
                    cultureEvents = records;
                }
                return cultureEvents;
            }
        }
    }

    public static final class StringPool {
        private final int count;
        private final List<Page> pages;
        private final AtomicReferenceArray<byte[][]> decoded;
        private final AtomicReferenceArray<String> text;

        private StringPool(int count, List<Page> pages) {
            this.count = count;
            this.pages = List.copyOf(pages);
            decoded = new AtomicReferenceArray<>(pages.size());
            text = new AtomicReferenceArray<>(count);
        }

        public int size() { return count; }

        public String get(int index) {
            Objects.checkIndex(index, count);
            String found = text.get(index);
            if (found != null) return found;
            int pageIndex = index / PAGE_SIZE;
            byte[][] bytes = decoded.get(pageIndex);
            if (bytes == null) {
                bytes = decodePage(pageIndex);
                if (!decoded.compareAndSet(pageIndex, null, bytes)) bytes = decoded.get(pageIndex);
            }
            try {
                String value = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                        .decode(ByteBuffer.wrap(bytes[index % PAGE_SIZE])).toString();
                if (text.compareAndSet(index, null, value)) return value;
                return text.get(index);
            } catch (IOException error) {
                throw new IllegalStateException("EECC string rejected", error);
            }
        }

        private byte[][] decodePage(int pageIndex) {
            Page page = pages.get(pageIndex);
            try {
                byte[] stored = page.stored().clone();
                obscure(stored, pageIndex);
                Reader input = new Reader(inflate(stored, page.length()));
                byte[][] rows = new byte[Math.min(PAGE_SIZE, count - pageIndex * PAGE_SIZE)][];
                for (int i = 0; i < rows.length; i++) rows[i] = input.bytes(input.count(MAX_TEXT_BYTES));
                input.end();
                return rows;
            } catch (IOException e) {
                throw new IllegalStateException("EECC string page rejected", e);
            }
        }
    }

    private record Page(int length, byte[] stored) {}

    public static byte[] write(Catalog catalog, List<String> strings) throws IOException {
        var entries = catalog.entries();
        var index = index(entries);
        var conditions = new Table<Condition>();
        var actions = new Table<List<Action>>();
        var dependencies = new Table<List<List<Long>>>();
        for (Entry entry : entries) {
            conditions.add(entry.condition());
            actions.add(entry.actions());
            dependencies.add(List.of(entry.requires(), entry.aliases()));
        }

        List<byte[]> raw = List.of(
            section(out -> {
                out.number(index.size());
                for (Event event : Event.values()) {
                    if (!index.containsKey(event)) continue;
                    out.op(event);
                    out.number(index.get(event).size());
                    for (int entry : index.get(event)) out.number(entry);
                }
            }),
            section(out -> {
                out.number(entries.size());
                for (Entry entry : entries) {
                    out.data.writeLong(entry.id());
                    out.number((entry.enabled() ? 1 : 0) | (entry.record() ? 2 : 0) | (entry.distinct() ? 4 : 0)
                            | (entry.resetOnTarget() ? 8 : 0) | (entry.slidingGap() ? 16 : 0) | (entry.server() ? 32 : 0));
                    out.op(entry.category());
                    out.op(entry.scope());
                    out.op(entry.gate());
                    events(out, entry.events());
                    events(out, entry.interrupts());
                    out.number(entry.count());
                    out.number(entry.window());
                    out.data.writeDouble(entry.probability());
                    out.number(entry.priority() + 1000);
                    out.number(entry.weight());
                    out.number(entry.cooldown());
                    out.number(entry.limit());
                    out.data.writeLong(entry.group());
                    out.number(entry.groupCooldown());
                    out.number(conditions.id(entry.condition()));
                    out.number(actions.id(entry.actions()));
                    out.number(dependencies.id(List.of(entry.requires(), entry.aliases())));
                }
            }),
            section(out -> {
                out.number(conditions.rows.size());
                for (Condition row : conditions.rows.keySet()) condition(out, row);
            }),
            section(out -> {
                out.number(actions.rows.size());
                for (List<Action> row : actions.rows.keySet()) {
                    out.number(row.size());
                    for (Action action : row) {
                        out.op(action.effect());
                        out.number(action.delay());
                        out.data.writeLong(action.value());
                    }
                }
            }),
            section(out -> writeStrings(out, strings)),
            section(out -> {
                out.number(dependencies.rows.size());
                for (var row : dependencies.rows.keySet()) {
                    ids(out, row.getFirst());
                    ids(out, row.getLast());
                }
            }),
            section(out -> {
                out.number(catalog.responses().size());
                for (long key : catalog.responses().keySet().stream().sorted().toList()) {
                    out.data.writeLong(key);
                    var replies = catalog.responses().get(key);
                    out.number(replies.size());
                    for (Reply reply : replies) {
                        out.number(reply.archive() + 1);
                        out.number(reply.achievement() + 1);
                        out.data.writeLong(reply.title());
                        out.data.writeLong(reply.content());
                        out.number(reply.department() + 1);
                        out.number(reply.weight());
                    }
                }
                out.number(catalog.translations().size());
                for (long key : catalog.translations().keySet().stream().sorted().toList()) {
                    out.data.writeLong(key);
                    var translations = catalog.translations().get(key);
                    out.number(translations.size());
                    for (long locale : translations.keySet().stream().sorted().toList()) {
                        out.data.writeLong(locale);
                        out.number(translations.get(locale));
                    }
                }
            }),
            section(out -> {
                out.number(catalog.definitions().size());
                for (long key : catalog.definitions().keySet().stream().sorted().toList()) {
                    var definition = catalog.definitions().get(key);
                    out.data.writeLong(key);
                    out.number(definition.category() + 1);
                    out.number(definition.department() + 1);
                    out.number(definition.icon() + 1);
                    out.number(definition.signature() + 1);
                    out.data.writeLong(definition.title());
                    out.data.writeLong(definition.content());
                }
                Scene scene = catalog.scene();
                out.number(scene == null ? 0 : 1);
                if (scene == null) return;
                for (long value : scene.timings()) out.number(value);
                for (List<Integer> line : scene.lines()) {
                    out.number(line.size());
                    for (int value : line) out.number(value);
                }
                for (SceneNotice notice : SceneNotice.values()) {
                    Timing timing = scene.notices().get(notice);
                    out.number(timing.priority());
                    out.number(timing.cooldown());
                    out.number(timing.limit());
                    out.number(timing.duration());
                }
                out.number(scene.pulses().size());
                for (Pulse pulse : scene.pulses()) {
                    out.op(pulse.notice());
                    out.op(pulse.trigger());
                    out.number(pulse.threshold());
                    out.data.writeDouble(pulse.probability());
                }
            }),
            section(out -> EasterEggCultureCodec.write(out, catalog.cultureEvents()))
        );

        var body = new ByteArrayOutputStream();
        var header = new ByteArrayOutputStream(HEADER_BYTES);
        try (var out = new DataOutputStream(header)) {
            out.writeInt(MAGIC);
            out.writeInt(VERSION);
            out.writeInt(SCHEMA);
            out.writeInt(FEATURES);
            out.writeInt(SECTIONS);
            for (int i = 0; i < raw.size(); i++) {
                byte[] section = raw.get(i);
                require(section.length <= MAX_SECTION, "section exceeds budget");
                byte[] stored = i == 4 ? section : deflate(section);
                out.writeInt(i + 1);
                out.writeInt(HEADER_BYTES + body.size());
                out.writeInt(stored.length);
                out.writeInt(section.length);
                body.write(stored);
            }
            out.write(new byte[32]);
            body.writeTo(header);
        }
        byte[] file = header.toByteArray();
        require(file.length <= MAX_FILE, "file exceeds budget");
        byte[] digest = digest(file);
        System.arraycopy(digest, 0, file, HEADER_BYTES - 32, digest.length);
        return file;
    }

    public static Snapshot read(InputStream source) throws IOException {
        byte[] file = source.readNBytes(MAX_FILE + 1);
        require(file.length >= HEADER_BYTES && file.length <= MAX_FILE, "file length");
        ByteBuffer header = ByteBuffer.wrap(file);
        require(header.getInt() == MAGIC, "magic");
        require(header.getInt() == VERSION && header.getInt() == SCHEMA, "version");
        require(header.getInt() == FEATURES && header.getInt() == SECTIONS, "features");
        int[] offsets = new int[SECTIONS], stored = new int[SECTIONS], sizes = new int[SECTIONS];
        int next = HEADER_BYTES;
        long expanded = 0;
        for (int i = 0; i < SECTIONS; i++) {
            require(header.getInt() == i + 1 && header.getInt() == next, "section directory");
            offsets[i] = next;
            stored[i] = header.getInt();
            sizes[i] = header.getInt();
            expanded += sizes[i];
            require(stored[i] > 0 && stored[i] <= file.length - next && sizes[i] > 0 && sizes[i] <= MAX_SECTION
                    && expanded <= MAX_FILE, "section bounds");
            next += stored[i];
        }
        require(next == file.length && stored[4] == sizes[4], "section coverage");
        byte[] expected = Arrays.copyOfRange(file, HEADER_BYTES - 32, HEADER_BYTES);
        Arrays.fill(file, HEADER_BYTES - 32, HEADER_BYTES, (byte) 0);
        require(Arrays.equals(expected, digest(file)), "integrity");

        Reader[] parts = new Reader[SECTIONS - 1];
        for (int i = 0; i < parts.length; i++) {
            var bytes = Arrays.copyOfRange(file, offsets[i], offsets[i] + stored[i]);
            parts[i] = new Reader(i == 4 ? bytes : inflate(bytes, sizes[i]));
        }
        Reader conditions = parts[2], actions = parts[3], dependencies = parts[5];
        var conditionTable = rows(conditions, MAX_ENTRIES, row -> condition(row, 0, new int[]{0}));
        var actionTable = rows(actions, MAX_ENTRIES, row -> rows(row, 16, item -> new Action(
                item.op(Effect.values()), item.number(86_400_000), item.data.readLong())));
        var dependencyTable = rows(dependencies, MAX_ENTRIES, row -> List.of(ids(row), ids(row)));
        StringPool strings = readStrings(parts[4]);
        var entries = rows(parts[1], MAX_ENTRIES, row -> {
            long id = row.data.readLong();
            int flags = row.count(63);
            Category category = row.op(Category.values());
            Scope scope = row.op(Scope.values());
            Gate gate = row.op(Gate.values());
            var sequence = events(row);
            var interrupts = events(row);
            int count = row.count(1000);
            long window = row.number(86_400_000);
            double probability = row.data.readDouble();
            int priority = row.count(2000) - 1000;
            int weight = row.count(10_000);
            long cooldown = row.number(86_400_000);
            int limit = row.count(1_000_000);
            long group = row.data.readLong();
            long groupCooldown = row.number(86_400_000);
            var condition = conditionTable.get(row.count(conditionTable.size() - 1));
            var effects = actionTable.get(row.count(actionTable.size() - 1));
            var refs = dependencyTable.get(row.count(dependencyTable.size() - 1));
            boolean server = (flags & 32) != 0;
            require(id != 0 && count > 0 && window > 0 && probability >= 0 && probability <= 1 && weight > 0
                    && !sequence.isEmpty() && !effects.isEmpty() && (sequence.size() == 1 || count == 1)
                    && interrupts.stream().noneMatch(sequence::contains)
                    && sequence.stream().allMatch(e -> e == Event.DISCOVERY || e.server() == server)
                    && interrupts.stream().allMatch(e -> e == Event.DISCOVERY || e.server() == server)
                    && effects.stream().allMatch(e -> e.effect().server() == server)
                    && (server ? scope == Scope.SESSION || scope == Scope.PLAYER || scope == Scope.WORLD || scope == Scope.SERVER
                      : scope != Scope.SERVER && scope != Scope.WORLD), "entry");
            return new Entry(id, (flags & 1) != 0, server, category, scope, gate, sequence, interrupts,
                    count, (flags & 4) != 0, (flags & 8) != 0, (flags & 16) != 0, window, probability,
                    priority, weight, cooldown, limit, (flags & 2) != 0, group, groupCooldown, refs.getFirst(),
                    refs.getLast(), condition, effects);
        });

        Reader responses = parts[6];
        var replies = new HashMap<Long, List<Reply>>();
        int pools = responses.count(MAX_ENTRIES);
        for (int i = 0; i < pools; i++) {
            long id = responses.data.readLong();
            var rows = rows(responses, 128, row -> new Reply(row.count(strings.size()) - 1, row.count(strings.size()) - 1,
                    row.data.readLong(), row.data.readLong(), row.count(strings.size()) - 1, row.count(1000)));
            require(!rows.isEmpty() && rows.stream().allMatch(r -> r.weight() > 0)
                    && replies.putIfAbsent(id, rows) == null, "response pool");
        }
        var translations = new HashMap<Long, Map<Long, Integer>>();
        int texts = responses.count(MAX_STRINGS);
        for (int i = 0; i < texts; i++) {
            long id = responses.data.readLong();
            var locales = new HashMap<Long, Integer>();
            int n = responses.count(32);
            for (int j = 0; j < n; j++)
                require(locales.putIfAbsent(responses.data.readLong(), responses.count(strings.size() - 1)) == null, "locale");
            require(n > 0 && translations.putIfAbsent(id, Map.copyOf(locales)) == null, "translation");
        }
        Reader extra = parts[7];
        var definitions = new HashMap<Long, Definition>();
        int definitionCount = extra.count(MAX_ENTRIES);
        for (int i = 0; i < definitionCount; i++) {
            long key = extra.data.readLong();
            var definition = new Definition(extra.count(strings.size()) - 1, extra.count(strings.size()) - 1,
                    extra.count(strings.size()) - 1, extra.count(strings.size()) - 1,
                    extra.data.readLong(), extra.data.readLong());
            require(definitions.putIfAbsent(key, definition) == null, "archive definition");
        }
        Scene scene = null;
        if (extra.count(1) == 1) {
            var timings = new ArrayList<Long>();
            for (int i = 0; i < 13; i++) timings.add(extra.number(120_000));
            var lines = new ArrayList<List<Integer>>();
            for (int i : new int[]{11, 10, 8, 5, 7}) {
                var values = rows(extra, i, r -> r.count(strings.size() - 1));
                require(values.size() == i, "scene lines");
                lines.add(values);
            }
            var notices = new EnumMap<SceneNotice, Timing>(SceneNotice.class);
            for (SceneNotice notice : SceneNotice.values()) {
                var timing = new Timing(extra.count(1000), extra.number(86_400_000), extra.count(1000), extra.number(60_000));
                require(timing.limit() > 0 && timing.duration() > 0, "scene notice");
                notices.put(notice, timing);
            }
            var pulses = rows(extra, 64, pulse -> {
                var notice = pulse.op(SceneNotice.values());
                var trigger = pulse.op(SceneTrigger.values());
                long threshold = pulse.number(120_000);
                double probability = pulse.data.readDouble();
                require(threshold > 0 && probability >= 0 && probability <= 1, "scene pulse");
                return new Pulse(notice, trigger, threshold, probability);
            });
            scene = new Scene(timings, lines, notices, pulses);
        }

        var indexed = new EnumMap<Event, List<Entry>>(Event.class);
        var expectedIndex = index(entries);
        Reader lookup = parts[0];
        require(lookup.count(Event.values().length) == expectedIndex.size(), "event count");
        for (int i = 0; i < expectedIndex.size(); i++) {
            Event event = lookup.op(Event.values());
            var indexes = rows(lookup, entries.size(), row -> row.count(entries.size() - 1));
            require(indexes.equals(expectedIndex.get(event)) && !indexed.containsKey(event), "event index");
            indexed.put(event, indexes.stream().map(entries::get).toList());
        }
        for (Reader part : parts) part.end();

        var ids = new HashSet<Long>();
        for (Entry entry : entries) require(ids.add(entry.id()), "duplicate entry");
        var aliases = new HashSet<>(ids);
        for (Entry entry : entries) {
            for (long alias : entry.aliases()) require(aliases.add(alias), "duplicate aliases");
            require(entry.aliases().stream().distinct().count() == entry.aliases().size()
                    && ids.containsAll(entry.requires()), "dependency");
            for (Action action : entry.actions()) {
                if (action.effect() == Effect.LOCAL_RESPONSE || action.effect() == Effect.RESPONSE)
                    require(replies.containsKey(action.value()), "response reference");
                if (action.effect() == Effect.NOTE || action.effect() == Effect.HINT || action.effect() == Effect.SERVER_MESSAGE)
                    require(translations.containsKey(action.value()), "text reference");
                if (action.effect() == Effect.CUE) require(action.value() >= 1 && action.value() <= 3, "cue reference");
            }
        }
        int culture = parts.length;
        var cultureSection = new Page(sizes[culture], Arrays.copyOfRange(file, offsets[culture], file.length));
        return new Snapshot(new Catalog(entries, replies, translations, definitions, scene, List.of()), indexed, strings, cultureSection);
    }

    private static Map<Event, List<Integer>> index(List<Entry> entries) {
        var result = new EnumMap<Event, List<Integer>>(Event.class);
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            if (!entry.enabled()) continue;
            var events = new HashSet<>(entry.events());
            events.addAll(entry.interrupts());
            for (Event event : events) result.computeIfAbsent(event, k -> new ArrayList<>()).add(i);
        }
        result.values().forEach(list -> list.sort((a, b) -> {
            int priority = Integer.compare(entries.get(b).priority(), entries.get(a).priority());
            return priority != 0 ? priority : Long.compare(entries.get(a).id(), entries.get(b).id());
        }));
        return result;
    }

    private static void events(Writer out, List<Event> events) throws IOException {
        out.number(events.size());
        for (Event event : events) out.op(event);
    }

    private static List<Event> events(Reader in) throws IOException {
        return rows(in, 16, row -> row.op(Event.values()));
    }

    private static void ids(Writer out, List<Long> ids) throws IOException {
        out.number(ids.size());
        for (long id : ids) out.data.writeLong(id);
    }

    private static List<Long> ids(Reader in) throws IOException {
        return rows(in, 16, row -> row.data.readLong());
    }

    private static void condition(Writer out, Condition node) throws IOException {
        out.op(node.test());
        switch (node.test()) {
            case ALL, ANY, NOT -> {
                out.number(node.children().size());
                for (Condition child : node.children()) condition(out, child);
            }
            case TARGET, DISCOVERED -> out.data.writeLong(node.first());
            case NUMBER_AT_LEAST, NUMBER_IS -> out.number(node.first());
            case ATTRIBUTE -> {
                out.data.writeLong(node.first());
                out.data.writeLong(node.second());
            }
        }
    }

    private static Condition condition(Reader in, int depth, int[] count) throws IOException {
        require(depth <= 8 && ++count[0] <= 128, "condition budget");
        Test op = in.op(Test.values());
        return switch (op) {
            case ALL, ANY, NOT -> {
                var children = rows(in, 16, row -> condition(row, depth + 1, count));
                require(op != Test.NOT || children.size() == 1, "not arity");
                yield new Condition(op, children, 0, 0);
            }
            case TARGET, DISCOVERED -> new Condition(op, List.of(), in.data.readLong(), 0);
            case NUMBER_AT_LEAST, NUMBER_IS -> new Condition(op, List.of(), in.number(Long.MAX_VALUE), 0);
            case ATTRIBUTE -> new Condition(op, List.of(), in.data.readLong(), in.data.readLong());
        };
    }

    private static void writeStrings(Writer out, List<String> strings) throws IOException {
        out.number(strings.size());
        for (int start = 0; start < strings.size(); start += PAGE_SIZE) {
            int offset = start;
            byte[] plain = section(page -> {
                for (int i = offset; i < Math.min(strings.size(), offset + PAGE_SIZE); i++) {
                    byte[] bytes = strings.get(i).getBytes(StandardCharsets.UTF_8);
                    require(bytes.length <= MAX_TEXT_BYTES, "text too long");
                    page.number(bytes.length);
                    page.data.write(bytes);
                }
            });
            byte[] encoded = deflate(plain);
            obscure(encoded, start / PAGE_SIZE);
            out.number(plain.length);
            out.number(encoded.length);
            out.data.write(encoded);
        }
    }

    private static StringPool readStrings(Reader in) throws IOException {
        int count = in.count(MAX_STRINGS);
        var pages = new ArrayList<Page>();
        int total = 0;
        int limit = PAGE_SIZE * (MAX_TEXT_BYTES + 3);
        for (int i = 0; i < count; i += PAGE_SIZE) {
            int size = in.count(limit);
            total += size;
            require(total <= MAX_SECTION, "expanded string pool");
            pages.add(new Page(size, in.bytes(in.count(limit + 128))));
        }
        return new StringPool(count, pages);
    }

    private static void obscure(byte[] bytes, int page) {
        long state = 0x519ebff365a6c841L ^ ((long) page * 0x9e3779b97f4a7c15L);
        for (int i = 0; i < bytes.length; i++) {
            state ^= state << 13;
            state ^= state >>> 7;
            state ^= state << 17;
            bytes[i] ^= (byte) state;
        }
    }

    private static byte[] deflate(byte[] plain) throws IOException {
        var buffer = new ByteArrayOutputStream();
        try (var out = new DeflaterOutputStream(buffer)) {
            out.write(plain);
        }
        return buffer.toByteArray();
    }

    private static byte[] inflate(byte[] stored, int size) throws IOException {
        Inflater inflater = new Inflater();
        try {
            inflater.setInput(stored);
            byte[] plain = new byte[size];
            int written = inflater.inflate(plain);
            require(written == size && inflater.finished() && inflater.getRemaining() == 0, "compressed section");
            return plain;
        } catch (java.util.zip.DataFormatException e) {
            throw new IOException("EECC compressed section rejected");
        } finally {
            inflater.end();
        }
    }

    static void require(boolean valid, String field) throws IOException {
        if (!valid) throw new IOException("EECC rejected: " + field);
    }

    @FunctionalInterface private interface Write { void apply(Writer out) throws IOException; }
    @FunctionalInterface interface Read<T> { T apply(Reader in) throws IOException; }

    private static byte[] section(Write write) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var data = new DataOutputStream(bytes)) { write.apply(new Writer(data)); }
        return bytes.toByteArray();
    }

    static <T> List<T> rows(Reader in, int max, Read<T> read) throws IOException {
        int size = in.count(max);
        var result = new ArrayList<T>(size);
        for (int i = 0; i < size; i++) result.add(read.apply(in));
        return List.copyOf(result);
    }

    private static final class Table<T> {
        private final Map<T, Integer> rows = new LinkedHashMap<>();
        void add(T value) { rows.computeIfAbsent(value, key -> rows.size()); }
        int id(T value) { return rows.get(value); }
    }

    record Writer(DataOutputStream data) {
        void op(Opcode op) throws IOException { number(op.code()); }
        void number(long value) throws IOException {
            while (value > 127) {
                data.writeByte((int) value & 127 | 128);
                value >>>= 7;
            }
            data.writeByte((int) value);
        }
    }

    static final class Reader {
        private final DataInputStream data;
        Reader(byte[] bytes) { data = new DataInputStream(new ByteArrayInputStream(bytes)); }
        int count(int max) throws IOException { return (int) number(max); }
        long number(long max) throws IOException {
            long value = 0;
            for (int shift = 0; shift <= 56; shift += 7) {
                int next = data.readUnsignedByte();
                value |= (long) (next & 127) << shift;
                if ((next & 128) == 0) {
                    require(value <= max && (shift == 0 || next != 0), "integer bounds");
                    return value;
                }
            }
            throw new IOException("EECC integer exceeds nine bytes");
        }
        <T extends Opcode> T op(T[] values) throws IOException {
            int number = count(255);
            for (T value : values) if (value.code() == number) return value;
            throw new IOException("EECC unknown opcode");
        }
        byte[] bytes(int size) throws IOException {
            require(size <= data.available(), "truncated section");
            return data.readNBytes(size);
        }
        void end() throws IOException { require(data.read() == -1, "section trailing bytes"); }
    }
}
