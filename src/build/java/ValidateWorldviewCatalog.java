import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

final class ValidateWorldviewCatalog {
    static final String PATH = "worldview/catalog.json";
    static final String VECTOR_ROOT = "guide/shared/blueprints/worldview/";
    private static final String NAMESPACE = "gt_shanhai:";
    private static final List<String> LOCALES = List.of("en_us", "zh_cn", "zh_tw");
    private static final Set<String> SOURCES = Set.of("ORIGINAL_SOURCE", "USER_CANON", "FACTION_STATEMENT",
            "DERIVED_INFERENCE", "GTSH_EXTENSION", "UNKNOWN");
    private static final Set<String> WORLDLINES = Set.of("common", "great_rip", "genesis", "great_recoil",
            "bridge_and_gate", "gate_and_bridge", "starfire", "universal_union");
    private static final Set<String> CATEGORIES = Set.of("COSMOLOGY", "CIVILIZATION", "WORLDLINE", "COUNCIL",
            "CORRECTOR", "STARFIRE", "HOPE", "ORIGIN", "CHARTER", "TRANSMISSION", "RESEARCH");
    private static final Pattern OVERVIEW = Pattern.compile("(?m)^#+ .+\\{#overview}\\s*$");

    private ValidateWorldviewCatalog() {}

    static void check(byte[] content, Map<String, byte[]> markdown, Set<String> vectors) {
        require(content != null, PATH, "missing worldview catalog");
        var catalog = JsonParser.parseString(new String(content, StandardCharsets.UTF_8)).getAsJsonObject();
        require(catalog.get("schema_version").getAsString().equals("1"), PATH, "unsupported schema version");
        var ids = new TreeSet<String>();
        var referencedVectors = new TreeSet<String>();
        for (var entry : catalog.getAsJsonArray("archives")) {
            var row = entry.getAsJsonObject();
            String id = row.get("id").getAsString();
            String at = PATH + ": " + id;
            require(id.matches("gt_shanhai:worldview_[a-z0-9_]+") && ids.add(id), at, "invalid or duplicate archive ID");
            require(SOURCES.contains(row.get("source").getAsString()), at, "unrecognized source classification");
            require(WORLDLINES.contains(row.get("worldline").getAsString()), at, "unrecognized worldline");
            require(CATEGORIES.contains(row.get("category").getAsString()), at, "unrecognized category");
            require("public".equals(row.get("access").getAsString()), at, "public index cannot reference restricted archives");
            for (String locale : LOCALES) {
                String path = localizedPath(locale, id);
                var document = frontMatter(markdown, path, id);
                require(OVERVIEW.matcher(new String(markdown.get(path), StandardCharsets.UTF_8)).find(), path, "missing #overview");
                require(document.contains("\nclassification: public\n"), path, "archive must match public access");
            }
            for (var reference : row.getAsJsonArray("related")) {
                String target = reference.getAsString();
                require(target.matches("gt_shanhai:[a-z0-9_]+") && !target.equals(id), at, "invalid related document " + target);
                for (String locale : LOCALES) {
                    frontMatter(markdown, localizedPath(locale, target), target);
                }
            }
            for (var reference : row.getAsJsonArray("illustrations")) {
                String vector = reference.getAsString();
                require(vectors.contains(vector), at, "missing illustration " + vector);
                referencedVectors.add(vector);
            }
        }
        for (String path : markdown.keySet()) {
            String file = path.substring(path.lastIndexOf('/') + 1);
            if (path.startsWith("guide/documents/") && file.startsWith("worldview_")) {
                require(ids.contains(NAMESPACE + file.substring(0, file.length() - 3)), path, "archive missing from catalog");
            }
        }
        require(vectors.equals(referencedVectors), PATH, "worldview illustrations missing from catalog");
        System.out.printf("Verified %d worldview records across %d locales and %d illustrations%n",
                ids.size(), LOCALES.size(), referencedVectors.size());
    }

    private static String localizedPath(String locale, String id) {
        return "guide/documents/" + locale + "/" + id.substring(NAMESPACE.length()) + ".md";
    }

    private static String frontMatter(Map<String, byte[]> markdown, String path, String id) {
        byte[] content = markdown.get(path);
        require(content != null, path, "missing localized document " + id);
        String text = new String(content, StandardCharsets.UTF_8).replace("\r\n", "\n");
        int end = text.indexOf("\n---\n", 4);
        require(text.startsWith("---\n") && end > 0, path, "missing front matter");
        String metadata = text.substring(3, end + 1);
        require(metadata.contains("\nid: " + id + "\n"), path, "document ID does not match " + id);
        require(Pattern.compile("(?m)^title: [^\\n]+$").matcher(metadata).find(), path, "missing title");
        return metadata;
    }

    private static void require(boolean condition, String at, String reason) {
        if (!condition) throw new IllegalArgumentException(at + ": " + reason);
    }
}
