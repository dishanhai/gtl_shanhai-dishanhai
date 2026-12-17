package com.dishanhai.gt_shanhai.client.loading;

import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Only display data crosses the client boundary. Reject a bad snapshot as a whole. */
final class SponsorCredits {
    private static final Set<String> KEYS = Set.of("max", "super", "advanced", "tea", "custom", "unknown");

    record Tier(String key, String label) {}
    record Credit(String name, String dates, String amount, List<Tier> tiers) {}

    private SponsorCredits() {}

    static List<Credit> bundled() {
        try (var stream = SponsorCredits.class.getResourceAsStream("/assets/gt_shanhai/loading/sponsors.json")) {
            if (stream != null) return read(stream);
        } catch (IOException | RuntimeException invalid) {
            LogManager.getLogger("gt_shanhai:loading").warn("Cannot read bundled sponsor credits");
        }
        return List.of();
    }

    static List<Credit> read(InputStream input) throws IOException {
        var rows = new ArrayList<Credit>();
        try (var json = new JsonReader(new InputStreamReader(input, StandardCharsets.UTF_8.newDecoder()))) {
            json.beginArray();
            while (json.hasNext()) rows.add(row(json));
            json.endArray();
            require(!rows.isEmpty() && json.peek() == JsonToken.END_DOCUMENT);
        }
        return List.copyOf(rows);
    }

    private static Credit row(JsonReader json) throws IOException {
        String name = null;
        var dates = new ArrayList<String>();
        var tiers = new ArrayList<Tier>();
        long fen = 0;
        var fields = new HashSet<String>();
        json.beginObject();
        while (json.hasNext()) {
            String field = json.nextName();
            require(fields.add(field));
            switch (field) {
                case "name" -> name = text(json);
                case "totalFen" -> {
                    require(json.peek() == JsonToken.NUMBER);
                    fen = Long.parseLong(json.nextString());
                }
                case "dates" -> {
                    json.beginArray();
                    while (json.hasNext()) {
                        String date = text(json);
                        require(date.length() == 10);
                        dates.add(LocalDate.parse(date).toString());
                    }
                    json.endArray();
                }
                case "tier" -> tiers.add(key(json)); // Original offline format.
                case "tiers" -> {
                    json.beginArray();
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
        require(fields.size() == 4 && name != null && fen > 0 && !dates.isEmpty() && !tiers.isEmpty());
        String shown = dates.size() <= 2 ? String.join(" / ", dates)
                : dates.get(0) + " … " + dates.get(dates.size() - 1);
        return new Credit(name, shown, BigDecimal.valueOf(fen, 2).stripTrailingZeros().toPlainString(), List.copyOf(tiers));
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
