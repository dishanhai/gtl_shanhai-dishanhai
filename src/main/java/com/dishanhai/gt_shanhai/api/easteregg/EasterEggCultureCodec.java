package com.dishanhai.gt_shanhai.api.easteregg;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.ToIntFunction;

import static com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.*;
import static com.dishanhai.gt_shanhai.api.easteregg.EasterEggBinary.*;

/** Compiled operands for the established server culture registry and its world-save ID contract. */
public final class EasterEggCultureCodec {
    private EasterEggCultureCodec() {}

    public enum Field implements Opcode {
        SCHEMA_VERSION(1), ID(2), CATEGORY(3), DEPARTMENT(4), RARITY(5), POOL(6), COOLDOWN_TICKS(7), SCOPE(8),
        ONCE(9), WEIGHT(10), PRIORITY(11), TRIGGER(12), PRESENTATION(13), GROUP(14), GROUP_COOLDOWN_TICKS(15),
        CONDITIONS(16), PROBABILITY(17), ACTIONS(18), TYPE(19), TARGET(20), TITLE(21), CONTENT(22), DISMISSIBLE(23),
        ICON(24), ANIMATION(25), DURATION_TICKS(26), SOUND(27), OPERATOR(28), VALUE(29), KEY(30);
        private final int code;
        Field(int code) { this.code = code; }
        public int code() { return code; }
        public String field() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public enum Symbol implements Opcode {
        STELLAR_MACHINE(1), GUIXU_OPERATION(2), STELLAR_RESEARCH(3), STELLAR_CAPTURE(4), STELLAR_CERTIFICATION(5),
        STELLAR_LEGACY(6), ENTITY_INTERACTION(7), EMPLOYEE_CARE(8), STELLAR_ENVIRONMENT(9), TERMINAL_NOTIFICATION(10),
        FULLSCREEN(11), CHAT(12), ARCHIVE_ONLY(13), ATTRIBUTE(14), EVENT_TRIGGERED(15), EVENT_MISSING(16),
        INTERACTION_COUNT(17), DIMENSION(18), DATE(19), UNLOCK_ARCHIVE(20), UNLOCK_ACHIEVEMENT(21);
        private final int code;
        Symbol(int code) { this.code = code; }
        public int code() { return code; }
        public String value() { return name().toLowerCase(java.util.Locale.ROOT); }
    }

    public sealed interface Value permits ObjectValue, Sequence, Text, NumberValue, Flag, Token {}
    public record Cell(Field field, Value value) {}
    public record ObjectValue(List<Cell> cells) implements Value {
        public ObjectValue { cells = List.copyOf(cells); }
    }
    public record Sequence(List<Value> values) implements Value {
        public Sequence { values = List.copyOf(values); }
    }
    public record Text(int index) implements Value {}
    public record NumberValue(int index) implements Value {}
    public record Flag(boolean value) implements Value {}
    public record Token(Symbol symbol) implements Value {}
    public record CultureEvent(int path, ObjectValue value) {}

    public static ObjectValue encode(JsonObject input, ToIntFunction<String> string) {
        var cells = new ArrayList<Cell>();
        for (var row : input.entrySet()) {
            Field field = Field.valueOf(row.getKey().toUpperCase(java.util.Locale.ROOT));
            cells.add(new Cell(field, encode(row.getValue(), field, string)));
        }
        cells.sort(Comparator.comparingInt(cell -> cell.field().code()));
        return new ObjectValue(cells);
    }

    private static Value encode(JsonElement input, Field field, ToIntFunction<String> string) {
        if (input.isJsonObject()) return encode(input.getAsJsonObject(), string);
        if (input.isJsonArray()) {
            var values = new ArrayList<Value>();
            for (JsonElement item : input.getAsJsonArray()) values.add(encode(item, field, string));
            return new Sequence(values);
        }
        var value = input.getAsJsonPrimitive();
        if (value.isBoolean()) return new Flag(value.getAsBoolean());
        if (value.isNumber()) return new NumberValue(string.applyAsInt(value.getAsBigDecimal().stripTrailingZeros().toPlainString()));
        if (field == Field.TYPE) return new Token(Symbol.valueOf(value.getAsString().toUpperCase(java.util.Locale.ROOT)));
        return new Text(string.applyAsInt(value.getAsString()));
    }

    public static JsonObject decode(CultureEvent event, StringPool strings) {
        return decode(event.value(), strings).getAsJsonObject();
    }

    private static JsonElement decode(Value value, StringPool strings) {
        return switch (value) {
            case ObjectValue object -> {
                var json = new JsonObject();
                for (Cell cell : object.cells()) json.add(cell.field().field(), decode(cell.value(), strings));
                yield json;
            }
            case Sequence sequence -> {
                var json = new JsonArray();
                for (Value item : sequence.values()) json.add(decode(item, strings));
                yield json;
            }
            case Text text -> new JsonPrimitive(strings.get(text.index()));
            case NumberValue number -> new JsonPrimitive(new BigDecimal(strings.get(number.index())));
            case Flag flag -> new JsonPrimitive(flag.value());
            case Token token -> new JsonPrimitive(token.symbol().value());
        };
    }

    static void write(Writer out, List<CultureEvent> events) throws IOException {
        out.number(events.size());
        for (CultureEvent event : events) {
            out.number(event.path());
            writeValue(out, event.value());
        }
    }

    private static void writeValue(Writer out, Value value) throws IOException {
        switch (value) {
            case ObjectValue object -> {
                out.number(1);
                out.number(object.cells().size());
                for (Cell cell : object.cells()) {
                    out.op(cell.field());
                    writeValue(out, cell.value());
                }
            }
            case Sequence sequence -> {
                out.number(2);
                out.number(sequence.values().size());
                for (Value item : sequence.values()) writeValue(out, item);
            }
            case Text text -> { out.number(3); out.number(text.index()); }
            case NumberValue number -> { out.number(4); out.number(number.index()); }
            case Flag flag -> out.number(flag.value() ? 5 : 6);
            case Token token -> { out.number(7); out.op(token.symbol()); }
        }
    }

    static List<CultureEvent> read(Reader in, StringPool strings) throws IOException {
        return rows(in, MAX_ENTRIES, row -> {
            int path = row.count(strings.size() - 1);
            Value value = readValue(row, strings.size() - 1, 0, new int[]{0});
            require(value instanceof ObjectValue, "culture event record");
            return new CultureEvent(path, (ObjectValue) value);
        });
    }

    private static Value readValue(Reader in, int texts, int depth, int[] total) throws IOException {
        require(depth <= 8 && ++total[0] <= 256, "culture instruction budget");
        return switch (in.count(7)) {
            case 1 -> {
                var cells = rows(in, Field.values().length, row ->
                        new Cell(row.op(Field.values()), readValue(row, texts, depth + 1, total)));
                int previous = 0;
                for (Cell cell : cells) {
                    require(cell.field().code() > previous, "culture field ordering");
                    previous = cell.field().code();
                }
                yield new ObjectValue(cells);
            }
            case 2 -> new Sequence(rows(in, 16, row -> readValue(row, texts, depth + 1, total)));
            case 3 -> new Text(in.count(texts));
            case 4 -> new NumberValue(in.count(texts));
            case 5 -> new Flag(true);
            case 6 -> new Flag(false);
            case 7 -> new Token(in.op(Symbol.values()));
            default -> throw new IOException("EECC culture opcode rejected");
        };
    }
}
