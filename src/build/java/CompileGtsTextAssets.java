import com.dishanhai.gt_shanhai.api.pack.TextAssetBinary;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.github.weisj.jsvg.parser.LoaderContext;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.parser.resources.ResourcePolicy;
import com.github.weisj.jsvg.view.ViewBox;

import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import javax.imageio.ImageIO;

public final class CompileGtsTextAssets {
    public static void main(String[] args) throws Exception {
        Path output = Path.of(args[0]);
        var lang = new TreeMap<String, JsonObject>();
        var markdown = new TreeMap<String, byte[]>();
        var catalogs = new TreeMap<String, byte[]>();
        var worldviewVectors = new TreeSet<String>();
        for (int i = 1; i < args.length; i++) {
            Path assets = Path.of(args[i]).resolve("assets/gt_shanhai");
            if (!Files.isDirectory(assets)) continue;
            try (var files = Files.walk(assets)) {
                for (Path file : files.filter(Files::isRegularFile).toList()) {
                    String path = assets.relativize(file).toString().replace('\\', '/');
                    if (path.matches("lang/[^/]+\\.json")) {
                        try (var reader = Files.newBufferedReader(file)) {
                            var table = JsonParser.parseReader(reader).getAsJsonObject();
                            table.asMap().forEach((key, value) -> {
                                if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isString())
                                    throw new IllegalArgumentException(file + ": translation is not a string: " + key);
                            });
                            unique(lang, path, table);
                        }
                    } else if ((path.startsWith("guide/") || path.startsWith("guides/")) && path.endsWith(".md")) {
                        unique(markdown, path, Files.readAllBytes(file));
                    } else if (path.equals("culture/catalog.json") || path.equals(ValidateWorldviewCatalog.PATH)) {
                        try (var reader = Files.newBufferedReader(file)) {
                            JsonParser.parseReader(reader).getAsJsonObject();
                        }
                        unique(catalogs, path, Files.readAllBytes(file));
                    } else if (path.startsWith(ValidateWorldviewCatalog.VECTOR_ROOT) && path.endsWith(".svg")) {
                        if (!worldviewVectors.add(path))
                            throw new IllegalArgumentException(file + ": duplicate worldview illustration");
                    } else if (path.matches("textures/gui/culture/skeleton/marketing_[a-z_]+\\.svg")) {
                        unique(catalogs, path.replace(".svg", ".png"), rasterize(file));
                    }
                }
            }
        }
        if (lang.isEmpty() || markdown.isEmpty()) throw new IllegalStateException("Missing GTSH language or Markdown inputs");
        ValidateWorldviewCatalog.check(catalogs.get(ValidateWorldviewCatalog.PATH), markdown, worldviewVectors);
        Files.createDirectories(output);
        var langFile = output.resolve("lang.bin");
        try (var out = output(langFile)) {
            out.writeInt(TextAssetBinary.LANG);
            out.writeInt(lang.size());
            for (var path : lang.keySet()) TextAssetBinary.writeString(out, path);
            var keys = new TreeSet<String>();
            lang.values().forEach(table -> keys.addAll(table.keySet()));
            out.writeInt(keys.size());
            for (String key : keys) {
                TextAssetBinary.writeString(out, key);
                for (var table : lang.values())
                    TextAssetBinary.writeString(out, table.has(key) ? table.get(key).getAsString() : null);
            }
        }
        try (var in = Files.newInputStream(langFile)) {
            var decoded = TextAssetBinary.read(in, TextAssetBinary.LANG);
            for (var entry : lang.entrySet())
                if (!entry.getValue().equals(JsonParser.parseString(new String(decoded.get(entry.getKey()), java.nio.charset.StandardCharsets.UTF_8))))
                    throw new IllegalStateException("Language round-trip differs: " + entry.getKey());
        }
        archive(output.resolve("markdown.bin"), TextAssetBinary.MARKDOWN, markdown);
        archive(output.resolve("catalog.bin"), TextAssetBinary.CATALOG, catalogs);
        System.out.printf("GTSH text archives verified: %d languages, %d Markdown documents, %d catalogs%n",
                lang.size(), markdown.size(), catalogs.size());
    }

    private static byte[] rasterize(Path file) throws Exception {
        try (var stream = Files.newInputStream(file)) {
            var context = LoaderContext.builder().externalResourcePolicy(ResourcePolicy.DENY_ALL).build();
            var svg = new SVGLoader().load(stream, null, context);
            if (svg == null) throw new IllegalArgumentException("Invalid opening artwork: " + file);
            int width = (int) svg.size().width;
            int height = (int) svg.size().height;
            if (width < 1 || height < 1 || width > 2048 || height > 1024)
                throw new IllegalArgumentException("Opening artwork exceeds atlas budget: " + file);
            var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            var graphics = image.createGraphics();
            try {
                graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
                graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
                svg.render(null, graphics, new ViewBox(0, 0, width, height));
            } finally {
                graphics.dispose();
            }
            try (var pixels = new ByteArrayOutputStream()) {
                if (!ImageIO.write(image, "PNG", pixels)) throw new IllegalStateException("PNG encoder unavailable");
                return pixels.toByteArray();
            }
        }
    }

    private static void archive(Path file, int format, Map<String, byte[]> entries) throws Exception {
        try (var out = output(file)) {
            out.writeInt(format);
            out.writeInt(entries.size());
            for (var entry : entries.entrySet()) {
                TextAssetBinary.writeString(out, entry.getKey());
                TextAssetBinary.writeBytes(out, entry.getValue());
            }
        }
        try (var in = Files.newInputStream(file)) {
            var decoded = TextAssetBinary.read(in, format);
            for (var entry : entries.entrySet())
                if (!Arrays.equals(entry.getValue(), decoded.get(entry.getKey())))
                    throw new IllegalStateException("Resource round-trip differs: " + entry.getKey());
        }
    }

    private static <T> void unique(Map<String, T> entries, String path, T content) {
        if (entries.putIfAbsent(path, content) != null) throw new IllegalArgumentException("Duplicate GTSH text source: " + path);
    }

    private static DataOutputStream output(Path file) throws Exception {
        return new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(file)));
    }
}
