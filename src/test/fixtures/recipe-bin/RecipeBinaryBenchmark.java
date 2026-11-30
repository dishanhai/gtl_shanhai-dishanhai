import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinaryArchive;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.stream.JsonReader;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.zip.ZipFile;

/** Replays the real packaged corpus with JVM/OS warmed, without Minecraft or GT object binding. */
final class RecipeBinaryBenchmark {
    private static final String ARCHIVE = "data/gt_shanhai/recipe_binary/recipes.bin";
    private static final Gson GSON = new Gson();
    private static volatile int consumed;

    private record Candidate(byte[] json, RecipeBinaryArchive.Record record) {}

    public static void main(String[] args) throws IOException {
        try (ZipFile jar = new ZipFile(args[0])) {
            byte[] bytes;
            try (var input = jar.getInputStream(jar.getEntry(ARCHIVE))) {
                bytes = RecipeBinaryArchive.readBytes(input);
            }
            var archive = RecipeBinaryArchive.decode(bytes, RecipeBinarySchema.ADAPTER);
            var recipes = new ArrayList<Candidate>();
            var entries = jar.entries();
            while (entries.hasMoreElements()) {
                var entry = entries.nextElement();
                String[] path = entry.getName().split("/", 4);
                if (path.length != 4 || !path[0].equals("data") || !path[2].equals("recipes") || !path[3].endsWith(".json")) continue;
                var record = archive.find(path[1] + ':' + path[3].substring(0, path[3].length() - 5));
                if (record == null) continue;
                try (var input = jar.getInputStream(entry)) {
                    recipes.add(new Candidate(input.readAllBytes(), record));
                }
            }
            if (recipes.size() != archive.size()) throw new AssertionError("Archive lost source recipes");

            System.out.println("round,recipes,iterations,json_ns,verified_bin_ns");
            for (int round = -6; round < 9; round++) {
                int iterations = 30;
                long json = 0, binary = 0;
                for (int mode = 0; mode < 2; mode++) {
                    boolean useBinary = (round & 1) == mode;
                    long started = System.nanoTime();
                    int total = 0;
                    for (int iteration = 0; iteration < iterations; iteration++) {
                        for (Candidate candidate : recipes) {
                            if (useBinary) {
                                String source = new String(candidate.json(), StandardCharsets.UTF_8);
                                if (!candidate.record().matches(RecipeBinaryArchive.fingerprint(source))) throw new AssertionError("Unexpected miss");
                                total += archive.read(candidate.record()).size();
                            } else {
                                var input = new InputStreamReader(new ByteArrayInputStream(candidate.json()), StandardCharsets.UTF_8);
                                var reader = new JsonReader(input);
                                JsonElement recipe = GSON.getAdapter(JsonElement.class).read(reader);
                                total += recipe.getAsJsonObject().size();
                            }
                        }
                    }
                    long elapsed = System.nanoTime() - started;
                    consumed = total;
                    if (useBinary) binary = elapsed;
                    else json = elapsed;
                }
                if (round >= 0) System.out.printf("%d,%d,%d,%d,%d%n", round + 1, recipes.size(), iterations, json, binary);
            }
        }
    }
}
