package com.dishanhai.gt_shanhai.common.machine.part.cloud;

import com.dishanhai.sh_better_ui.client.gui.search.SearchIndex;
import com.google.gson.JsonParseException;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.UUID;

/** A dedicated server has neither the player's translations nor necessarily ICU. Only names go to the client. */
final class StellarCloudSearch {
    static final int MAX_NAMES = Long.SIZE, MAX_NAME = 1024, MAX_CHARS = 8192;
    private static final int MAX_WAITING = 512, MAX_FLIGHTS = 8, TIMEOUT = 100;

    record Batch(long id, String query, List<Component> names) {
        Batch {
            if (id <= 0 || query.length() > 80 || names.isEmpty() || names.size() > MAX_NAMES)
                throw new IllegalArgumentException("Invalid cloud search batch");
            names = List.copyOf(names);
        }
    }

    record Answer(long id, long matches) {
        Answer {
            if (id <= 0) throw new IllegalArgumentException("Invalid cloud search ID");
        }
    }

    private static final class Row {
        final UUID id;
        final List<Component> names;
        int next, outstanding;
        boolean matched;
        Row(UUID id, List<Component> names, boolean matched) {
            this.id = id;
            this.names = names;
            this.matched = matched;
        }
        boolean done() { return matched || next == names.size() && outstanding == 0; }
    }

    private record Flight(long tick, List<Row> owners) {}
    private final ArrayDeque<Row> waiting = new ArrayDeque<>();
    private final LinkedHashMap<Long, Flight> flights = new LinkedHashMap<>();
    private final List<UUID> results = new ArrayList<>();
    private long serial, sentTick = Long.MIN_VALUE;
    private String query = "";
    private boolean enabled;

    void reset(String value, boolean supported) {
        query = value;
        enabled = supported && !value.isBlank();
        waiting.clear();
        flights.clear();
        results.clear();
        // Neither reuse a batch ID nor replenish this tick's network allowance on query changes.
    }

    boolean pending() { return !waiting.isEmpty(); }
    boolean full() { return waiting.size() >= MAX_WAITING; }
    List<UUID> results() { return results; }

    /** The preview budget owns the cursor. We own the result order, including direct hits behind pending rows. */
    void found(UUID id) {
        if (waiting.isEmpty()) results.add(id);
        else waiting.add(new Row(id, List.of(), true));
    }

    void check(UUID id, List<Component> names) {
        if (enabled && !names.isEmpty()) waiting.add(new Row(id, names, false));
    }

    void advance(long tick) {
        if (!flights.isEmpty() && tick - flights.firstEntry().getValue().tick() >= TIMEOUT) {
            // An unresponsive client cannot stall the literal/ID search or keep a window alive forever.
            enabled = false;
            flights.clear();
        }
        while (!waiting.isEmpty() && (!enabled || waiting.getFirst().done())) {
            var row = waiting.removeFirst();
            if (row.matched) results.add(row.id);
        }
    }

    @Nullable Batch poll(long tick) {
        if (!enabled || waiting.isEmpty() || flights.size() >= MAX_FLIGHTS || sentTick == tick) return null;
        var names = new ArrayList<Component>();
        var owners = new ArrayList<Row>();
        int chars = 0;
        outer: for (var row : waiting) {
            while (!row.matched && row.next < row.names.size()) {
                if (names.size() == MAX_NAMES) break outer;
                var name = displayName(row.names.get(row.next), 0);
                int length = Component.Serializer.toJson(name).length();
                if (length > MAX_NAME) {
                    // Keep oversized custom names searchable as literal text on the server.
                    name = Component.literal(name.getString(150));
                    length = Component.Serializer.toJson(name).length();
                }
                if (chars + length > MAX_CHARS) break outer;
                chars += length;
                names.add(name);
                owners.add(row);
                row.next++;
                row.outstanding++;
            }
        }
        if (names.isEmpty()) return null;
        sentTick = tick;
        flights.put(++serial, new Flight(tick, owners));
        return new Batch(serial, query, names);
    }

    /** Preserve localized arguments and siblings, without forwarding styles, hover data or click actions. */
    private static Component displayName(Component source, int depth) {
        if (depth >= 8 || source.getSiblings().size() > 16) return Component.literal(source.getString(150));
        var text = source.plainCopy();
        if (source.getContents() instanceof TranslatableContents translation) {
            if (translation.getArgs().length > 16) return Component.literal(source.getString(150));
            var args = translation.getArgs().clone();
            for (int i = 0; i < args.length; i++) {
                if (args[i] instanceof Component child) args[i] = displayName(child, depth + 1);
            }
            text = Component.translatableWithFallback(translation.getKey(), translation.getFallback(), args);
        } else if (!(source.getContents() instanceof LiteralContents)) {
            return Component.literal(source.getString(150));
        }
        for (var sibling : source.getSiblings()) text.append(displayName(sibling, depth + 1));
        return text;
    }

    void accept(Answer answer) {
        var flight = flights.get(answer.id());
        if (flight == null) return;
        int size = flight.owners().size();
        if (size < Long.SIZE && answer.matches() >>> size != 0) return;
        flights.remove(answer.id());
        for (int index = 0; index < size; index++) {
            Row row = flight.owners().get(index);
            row.outstanding--;
            if ((answer.matches() & (1L << index)) != 0) row.matched = true;
        }
    }

    static void writeBatch(FriendlyByteBuf buffer, Batch batch) {
        buffer.writeLong(batch.id());
        buffer.writeUtf(batch.query(), 80);
        buffer.writeVarInt(batch.names().size());
        int chars = 0;
        for (Component name : batch.names()) {
            String json = Component.Serializer.toJson(name);
            chars += json.length();
            if (chars > MAX_CHARS) throw new IllegalArgumentException("Oversized cloud search batch");
            buffer.writeUtf(json, MAX_NAME);
        }
    }

    static Batch readBatch(FriendlyByteBuf buffer) {
        long id = buffer.readLong();
        String query = buffer.readUtf(80);
        int count = buffer.readVarInt();
        if (count <= 0 || count > MAX_NAMES) throw new IllegalArgumentException("Invalid cloud search count");
        var names = new ArrayList<Component>(count);
        int chars = 0;
        for (int index = 0; index < count; index++) {
            String json = buffer.readUtf(MAX_NAME);
            chars += json.length();
            if (chars > MAX_CHARS) throw new IllegalArgumentException("Oversized cloud search batch");
            try {
                var name = Component.Serializer.fromJson(json);
                if (name == null) throw new IllegalArgumentException("Missing cloud search name");
                names.add(name);
            } catch (JsonParseException malformed) {
                throw new IllegalArgumentException("Invalid cloud search name", malformed);
            }
        }
        return new Batch(id, query, names);
    }

    static void writeAnswer(FriendlyByteBuf buffer, Answer answer) {
        buffer.writeLong(answer.id());
        buffer.writeLong(answer.matches());
    }

    static Answer readAnswer(FriendlyByteBuf buffer) {
        return new Answer(buffer.readLong(), buffer.readLong());
    }

    /** Called only by the receiving client, after Minecraft has localized the names. */
    static Answer match(Batch batch) {
        // Multiple originals often share a title or product. Transliterate each displayed name just once.
        var positions = new LinkedHashMap<String, Long>();
        for (int index = 0; index < batch.names().size(); index++) {
            String text = batch.names().get(index).getString(MAX_NAME);
            if (!text.isBlank()) positions.merge(text, 1L << index, (left, right) -> left | right);
        }
        var entries = new ArrayList<SearchIndex.Entry<Long>>();
        positions.forEach((text, bits) -> entries.add(new SearchIndex.Entry<>(bits, text, List.of(), List.of())));
        long mask = 0;
        for (var hit : new SearchIndex<>(entries).searchPlainText(batch.query())) mask |= hit.value();
        return new Answer(batch.id(), mask);
    }
}
