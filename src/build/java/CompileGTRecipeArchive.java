import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinaryArchive;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumMap;
import java.util.TreeMap;

/** Builds from the same ordered resource roots as processResources. */
public final class CompileGTRecipeArchive {
    public static void main(String[] args) throws IOException {
        Path target = Path.of(args[0]);
        var files = new TreeMap<String, Path>();
        for (int i = 1; i < args.length; i++) {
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
                    String type = RecipeBinarySchema.type(tree.getAsJsonObject());
                    int colon = id.indexOf(':');
                    String origin = id.substring(0, colon + 1) + "recipes/" + id.substring(colon + 1) + ".json";
                    recipes.put(id, new RecipeBinaryArchive.Source(id, origin, type, type,
                            RecipeBinaryArchive.fingerprint(source), tree.getAsJsonObject()));
                }
            } catch (IOException | RuntimeException error) {
                invalid++;
                System.err.println("GTRB JSON fallback " + id + " from " + path + ": " + error.getMessage());
            }
        }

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
        System.out.printf("GTRB build: source=%d eligible=%d invalid=%d fallback=%s%n", files.size(), recipes.size(), invalid, rejected);
    }
}
