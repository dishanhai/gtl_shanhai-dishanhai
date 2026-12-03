import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinaryArchive;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/** Builds from the same ordered resource roots as processResources. */
public final class CompileGTRecipeArchive {
    public static void main(String[] args) throws IOException {
        Path target = Path.of(args[0]);
        Path omittedPaths = Path.of(args[1]);
        Path kubeJsOriginals = Path.of(args[2]);
        Path migratedIds = Path.of(args[3]);
        var files = new TreeMap<String, Path>();
        for (int i = 4; i < args.length; i++) {
            Path root = Path.of(args[i]);
            if (!Files.isDirectory(root)) continue;
            try (var paths = Files.walk(root)) {
                paths.filter(Files::isRegularFile).forEach(path -> {
                    String relative = root.relativize(path).toString().replace('\\', '/');
                    String[] parts = relative.split("/", 4);
                    if (parts.length == 4 && parts[0].equals("data") && parts[2].equals("recipes") && relative.endsWith(".json")) {
                        files.putIfAbsent(parts[1] + ':' + parts[3].substring(0, parts[3].length() - 5), path);
                    }
                });
            }
        }

        var adapter = new Gson().getAdapter(JsonElement.class);
        var recipes = new TreeMap<String, RecipeBinaryArchive.Source>();
        var rejected = new EnumMap<RecipeBinarySchema.Rejection, Integer>(RecipeBinarySchema.Rejection.class);
        int invalid = 0;
        for (var file : files.entrySet()) {
            String id = file.getKey();
            Path path = file.getValue();
            try {
                if (Files.size(path) > RecipeBinaryArchive.MAX_SOURCE_CHARS * 4L) {
                    invalid++;
                    continue;
                }
                String source = Files.readString(path, StandardCharsets.UTF_8);
                if (source.length() > RecipeBinaryArchive.MAX_SOURCE_CHARS) {
                    invalid++;
                    continue;
                }
                try (var reader = new JsonReader(new StringReader(source))) {
                    JsonElement tree = adapter.read(reader);
                    if (reader.peek() != JsonToken.END_DOCUMENT) {
                        invalid++;
                        continue;
                    }
                    var reason = RecipeBinarySchema.rejection(tree);
                    if (reason != null) {
                        rejected.merge(reason, 1, Integer::sum);
                        continue;
                    }
                    recipes.put(id, source(id, source, tree.getAsJsonObject()));
                }
            } catch (IOException | RuntimeException error) {
                invalid++;
                System.err.println("GTRB JSON fallback " + id + " from " + path + ": " + error.getMessage());
            }
        }

        var migrated = new TreeMap<String, RecipeBinaryArchive.Source>();
        MigratedKubeJsRecipes.emit((id, recipe) -> {
            if (!id.matches("[a-z0-9_.-]+:[a-z0-9_.-]+(?:/[a-z0-9_.-]+)*")
                    || id.matches("[^:]+:(?:.*/)?\\.{1,2}(?:/.*)?")) {
                throw new IllegalArgumentException("Invalid migrated KubeJS recipe ID: " + id);
            }
            if (files.containsKey(id) || migrated.containsKey(id)) {
                throw new IllegalArgumentException("Duplicate migrated KubeJS recipe ID: " + id);
            }
            var type = recipe.get("type");
            if (type == null || !type.isJsonPrimitive() || !type.getAsJsonPrimitive().isString()
                    || !type.getAsString().matches("[a-z0-9_.-]+:[a-z0-9_./-]+")) {
                throw new IllegalArgumentException("Missing or invalid serializer for migrated recipe " + id);
            }
            migrated.put(id, source(id, recipe.toString(), recipe.deepCopy()));
        });
        recipes.putAll(migrated);

        if (recipes.isEmpty()) {
            Files.deleteIfExists(target);
        } else {
            byte[] bytes = RecipeBinaryArchive.encode(recipes, RecipeBinarySchema.ADAPTER);
            var archive = RecipeBinaryArchive.decode(bytes, RecipeBinarySchema.ADAPTER);
            for (var source : recipes.values()) {
                if (!source.json().toString().equals(archive.read(archive.find(source.id())).toString())) {
                    throw new IOException("GTRB round trip differed for " + source.id() + " from " + source.origin());
                }
            }
            Files.createDirectories(target.getParent());
            Files.write(target, bytes);
        }
        Files.createDirectories(omittedPaths.getParent());
        Files.write(omittedPaths, recipes.values().stream().map(CompileGTRecipeArchive::resourcePath).toList(),
                StandardCharsets.UTF_8);
        Files.createDirectories(migratedIds.getParent());
        Files.write(migratedIds, migrated.keySet(), StandardCharsets.UTF_8);
        try (var originals = new ZipOutputStream(Files.newOutputStream(kubeJsOriginals))) {
            for (var recipe : migrated.values()) {
                var entry = new ZipEntry(resourcePath(recipe));
                entry.setTime(0);
                originals.putNextEntry(entry);
                originals.write(recipe.json().toString().getBytes(StandardCharsets.UTF_8));
                originals.closeEntry();
            }
        }
        System.out.printf("GTRB build: source=%d eligible=%d migrated=%d invalid=%d fallback=%s%n",
                files.size(), recipes.size(), migrated.size(), invalid, rejected);
    }

    private static RecipeBinaryArchive.Source source(String id, String raw, JsonObject recipe) {
        int colon = id.indexOf(':');
        String origin = id.substring(0, colon + 1) + "recipes/" + id.substring(colon + 1) + ".json";
        String type = RecipeBinarySchema.type(recipe);
        return new RecipeBinaryArchive.Source(id, origin, type, type, RecipeBinaryArchive.fingerprint(raw), recipe);
    }

    private static String resourcePath(RecipeBinaryArchive.Source source) {
        return "data/" + source.origin().replace(':', '/');
    }
}
