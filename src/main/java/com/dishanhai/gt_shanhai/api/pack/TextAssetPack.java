package com.dishanhai.gt_shanhai.api.pack;

import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat;
import net.minecraft.SharedConstants;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.AbstractPackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraft.server.packs.resources.IoSupplier;
import net.minecraft.world.flag.FeatureFlagSet;
import net.minecraftforge.event.AddPackFindersEvent;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

/** Presents in-memory native resources at their original IDs so resource-pack overrides still work. */
public final class TextAssetPack extends AbstractPackResources {
    private static final String ID = "gt_shanhai_text";
    private static final String NAMESPACE = "gt_shanhai";
    private static final String ROOT = "/assets/gt_shanhai/text_binary/";
    private static final boolean HAS_BIN = TextAssetPack.class.getResource(ROOT + "lang.bin") != null;
    private final PackType packType;
    private final Map<String, byte[]> assets;

    TextAssetPack(String id, Map<String, byte[]> assets) {
        this(id, PackType.CLIENT_RESOURCES, assets);
    }

    private TextAssetPack(String id, PackType packType, Map<String, byte[]> assets) {
        super(id, true);
        this.packType = packType;
        this.assets = assets;
    }

    public static void addPack(AddPackFindersEvent event) {
        var type = event.getPackType();
        if (type == PackType.CLIENT_RESOURCES && HAS_BIN) {
            addPack(event, ID, "GTSH built-in texts", () -> BuiltIn.ASSETS);
        } else if (type == PackType.SERVER_DATA &&
                TextAssetPack.class.getResource("/" + EasterEggFormat.RESOURCE) != null) {
            // Existing level.dat files still list this required pack. EECC owns its built-in data.
            addPack(event, "gt_shanhai_culture_events", "GTSH built-in culture events", Map::of);
        }
    }

    private static void addPack(AddPackFindersEvent event, String id, String name,
                                java.util.function.Supplier<Map<String, byte[]>> assets) {
        var type = event.getPackType();
        var title = Component.literal(name);
        var metadata = new Pack.Info(title, SharedConstants.getCurrentVersion().getPackVersion(type), FeatureFlagSet.of());
        event.addRepositorySource(accept -> accept.accept(Pack.create(id, title, true,
                nameId -> new TextAssetPack(nameId, type, assets.get()), metadata, type,
                Pack.Position.BOTTOM, true, PackSource.BUILT_IN)));
    }

    /** Reads the mod's bundled files before the client resource manager exists, or on a server. */
    public static InputStream openBuiltin(String path) {
        if (!HAS_BIN) return TextAssetPack.class.getResourceAsStream("/assets/gt_shanhai/" + path);
        byte[] bytes = (path.startsWith("lang/") ? Languages.ASSETS : BuiltIn.ASSETS).get(path);
        return bytes == null ? null : new ByteArrayInputStream(bytes);
    }

    private static class Languages {
        private static final Map<String, byte[]> ASSETS = read(ROOT + "lang.bin", TextAssetBinary.LANG);
    }

    private static class BuiltIn {
        private static final Map<String, byte[]> ASSETS = load();

        private static Map<String, byte[]> load() {
            var assets = new HashMap<String, byte[]>();
            assets.putAll(Languages.ASSETS);
            assets.putAll(read(ROOT + "markdown.bin", TextAssetBinary.MARKDOWN));
            assets.putAll(read(ROOT + "catalog.bin", TextAssetBinary.CATALOG));
            return Map.copyOf(assets);
        }

    }

    private static Map<String, byte[]> read(String file, int format) {
        try (var stream = TextAssetPack.class.getResourceAsStream(file)) {
            if (stream == null) throw new IOException("Missing built-in text archive " + file);
            return TextAssetBinary.read(new BufferedInputStream(stream), format);
        } catch (IOException error) {
            throw new UncheckedIOException(error);
        }
    }

    @Override
    public IoSupplier<InputStream> getRootResource(String... path) {
        return null;
    }

    @Override
    public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        if (type != packType || !id.getNamespace().equals(NAMESPACE)) return null;
        byte[] bytes = assets.get(id.getPath());
        return bytes == null ? null : () -> new ByteArrayInputStream(bytes);
    }

    @Override
    public void listResources(PackType type, String namespace, String path, ResourceOutput output) {
        if (type != packType || !namespace.equals(NAMESPACE)) return;
        String prefix = path.isEmpty() || path.endsWith("/") ? path : path + "/";
        assets.forEach((name, data) -> {
            if (name.startsWith(prefix)) output.accept(new ResourceLocation(namespace, name), () -> new ByteArrayInputStream(data));
        });
    }

    @Override
    public Set<String> getNamespaces(PackType type) {
        return type == packType ? Set.of(NAMESPACE) : Set.of();
    }

    @Override
    public void close() {}
}
