package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** Only display data crosses the client boundary. Reject a bad snapshot as a whole. */
final class SponsorCredits {
    private static final Set<String> KEYS = Set.of("max", "super", "advanced", "tea", "custom", "unknown");

    record Tier(String key, String label) {}
    record Credit(String name, String dates, String amount, List<Tier> tiers, String effect, List<String> records) {}
    record Snapshot(long revision, Instant generatedAt, Instant expiresAt, List<Credit> sponsors) {}

    private SponsorCredits() {}

    static Snapshot read(InputStream input) throws IOException {
        try (var json = new JsonReader(new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder()))) {
            List<Credit> rows = null;
            var fields = new HashSet<String>();
            long revision = 0;
            Instant generated = null, expires = null;
            json.beginObject();
            while (json.hasNext()) {
                String field = json.nextName();
                require(fields.add(field));
                switch (field) {
                    case "schemaVersion" -> require(positive(json) == 2);
                    case "revision" -> revision = positive(json);
                    case "generatedAt" -> generated = Instant.parse(text(json));
                    case "expiresAt" -> expires = Instant.parse(text(json));
                    case "sponsors" -> rows = rows(json);
                    default -> throw new IOException("Unexpected snapshot field");
                }
            }
            json.endObject();
            require(fields.size() == 5 && json.peek() == JsonToken.END_DOCUMENT);
            require(expires.isAfter(generated) && !expires.isAfter(generated.plus(24, ChronoUnit.HOURS)));
            return new Snapshot(revision, generated, expires, rows);
        } catch (IllegalStateException | NumberFormatException | java.time.DateTimeException invalid) {
            throw new IOException("Malformed sponsor snapshot", invalid);
        }
    }

    static List<Credit> meteorHistory() throws IOException {
        try (var input = SponsorCredits.class.getResourceAsStream("/assets/gt_shanhai/loading/meteor_history.json")) {
            if (input == null) return List.of();
            try (var json = new JsonReader(new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder()))) {
                var history = rows(json);
                require(json.peek() == JsonToken.END_DOCUMENT);
                return history;
            }
        } catch (IllegalStateException | NumberFormatException | java.time.DateTimeException invalid) {
            throw new IOException("Malformed meteor history", invalid);
        }
    }

    private static List<Credit> rows(JsonReader json) throws IOException {
        var rows = new ArrayList<Credit>();
        json.beginArray();
        while (json.hasNext()) rows.add(row(json));
        json.endArray();
        return List.copyOf(rows);
    }

    private static long positive(JsonReader json) throws IOException {
        require(json.peek() == JsonToken.NUMBER);
        long n = Long.parseLong(json.nextString());
        require(n > 0);
        return n;
    }

    private static Credit row(JsonReader json) throws IOException {
        String name = null, effect = "";
        var records = new ArrayList<String>();
        var dates = new TreeSet<String>();
        var tiers = new ArrayList<Tier>();
        long fen = 0;
        var fields = new HashSet<String>();
        json.beginObject();
        while (json.hasNext()) {
            String field = json.nextName();
            require(fields.add(field));
            switch (field) {
                case "name" -> name = text(json);
                case "totalFen" -> fen = positive(json);
                case "effect" -> effect = key(json).key();
                case "records" -> {
                    json.beginArray();
                    while (json.hasNext()) {
                        require(json.peek() == JsonToken.STRING);
                        String date = json.nextString();
                        if (!date.isEmpty()) {
                            require(date.length() == 10);
                            dates.add(LocalDate.parse(date).toString());
                        }
                        records.add(date);
                    }
                    json.endArray();
                }
                case "tiers" -> {
                    json.beginArray();
                    require(json.hasNext());
                    while (json.hasNext()) {
                        if (json.peek() == JsonToken.BEGIN_OBJECT) {
                            json.beginObject();
                            require(json.nextName().equals("label"));
                            tiers.add(new Tier(null, text(json)));
                            json.endObject();
                        } else {
                            tiers.add(key(json));
                        }
                    }
                    json.endArray();
                }
                default -> throw new IOException("Unexpected sponsor field");
            }
        }
        json.endObject();
        require(name != null && !records.isEmpty());
        String shown = dates.size() <= 2 ? String.join(" / ", dates)
                : dates.first() + " … " + dates.last();
        String amount = fen == 0 ? "" : BigDecimal.valueOf(fen, 2).stripTrailingZeros().toPlainString();
        return new Credit(name, shown, amount, List.copyOf(tiers), effect, List.copyOf(records));
    }

    private static Tier key(JsonReader json) throws IOException {
        String key = text(json);
        require(KEYS.contains(key));
        return new Tier(key, null);
    }

    private static String text(JsonReader json) throws IOException {
        require(json.peek() == JsonToken.STRING);
        String value = json.nextString();
        require(value.length() <= 128 && !value.isBlank() && !value.matches("(?s).*[§\\p{C}\\p{Zl}\\p{Zp}].*"));
        return value;
    }

    private static void require(boolean valid) throws IOException {
        if (!valid) throw new IOException("Invalid sponsor data");
    }
}
