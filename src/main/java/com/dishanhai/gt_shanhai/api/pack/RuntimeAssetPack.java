package com.dishanhai.gt_shanhai.api.pack;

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
import org.tukaani.xz.XZInputStream;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class RuntimeAssetPack extends AbstractPackResources {
    private static final String NAMESPACE = "gt_shanhai";
    private static final String ARCHIVE = "/assets/gt_shanhai/runtime/client.pack";
    private static final PackType TYPE = PackType.CLIENT_RESOURCES;
    private static final int XZ_MEMORY_KIB = 8192;

    private RuntimeAssetPack(String id) {
        super(id, true);
    }

    public static void addPack(AddPackFindersEvent event) {
        if (event.getPackType() != TYPE || RuntimeAssetPack.class.getResource(ARCHIVE) == null) return;
        var title = Component.literal("GTSH built-in assets");
        var metadata = new Pack.Info(title, SharedConstants.getCurrentVersion().getPackVersion(TYPE), FeatureFlagSet.of());
        event.addRepositorySource(accept -> accept.accept(Pack.create("gt_shanhai_runtime_assets", title, true,
                RuntimeAssetPack::new, metadata, TYPE, Pack.Position.BOTTOM, true, PackSource.BUILT_IN)));
    }

    public static boolean hasBinary(String path) {
        return RuntimeAssetPack.class.getResource(path) != null || RuntimeAssetPack.class.getResource(path + ".xz") != null;
    }

    public static InputStream openBinary(String path) throws IOException {
        var plain = RuntimeAssetPack.class.getResourceAsStream(path);
        if (plain != null) return plain;
        var packed = RuntimeAssetPack.class.getResourceAsStream(path + ".xz");
        if (packed == null) return null;
        try {
            return new XZInputStream(packed, XZ_MEMORY_KIB);
        } catch (IOException error) {
            try {
                packed.close();
            } catch (IOException closeError) {
                error.addSuppressed(closeError);
            }
            throw error;
        }
    }

    public static InputStream openBuiltin(ResourceLocation id) throws IOException {
        if (id.getNamespace().equals(NAMESPACE)) {
            var archive = Builtin.ARCHIVE;
            if (archive != null) {
                var entry = archive.entries.get(id.getPath());
                if (entry != null) return archive.open(entry);
            }
        }
        return RuntimeAssetPack.class.getResourceAsStream("/assets/" + id.getNamespace() + "/" + id.getPath());
    }

    @Override public IoSupplier<InputStream> getRootResource(String... path) { return null; }

    @Override public IoSupplier<InputStream> getResource(PackType type, ResourceLocation id) {
        if (type != TYPE || !NAMESPACE.equals(id.getNamespace())) return null;
        var archive = Builtin.ARCHIVE;
        var entry = archive.entries.get(id.getPath());
        return entry == null ? null : () -> archive.open(entry);
    }

    @Override public void listResources(PackType type, String namespace, String path, ResourceOutput out) {
        if (type != TYPE || !NAMESPACE.equals(namespace)) return;
        String prefix = path.isEmpty() || path.endsWith("/") ? path : path + "/";
        var archive = Builtin.ARCHIVE;
        archive.entries.forEach((name, entry) -> {
            if (name.startsWith(prefix)) out.accept(new ResourceLocation(namespace, name), () -> archive.open(entry));
        });
    }

    @Override public Set<String> getNamespaces(PackType type) {
        return type == TYPE ? Set.of(NAMESPACE) : Set.of();
    }

    @Override public void close() {}

    private static class Builtin {
        static final Archive ARCHIVE = readArchive();

        private static Archive readArchive() {
            try (var input = RuntimeAssetPack.class.getResourceAsStream(RuntimeAssetPack.ARCHIVE)) {
                return input == null ? null : Archive.read(input);
            } catch (IOException error) {
                throw new UncheckedIOException("Could not read bundled GTSH client resources", error);
            }
        }
    }

    private record Entry(int block, int offset, int length) {}

    static final class Archive {
        private final Map<String, Entry> entries;
        private final List<byte[]> blocks;
        private final Map<Integer, byte[]> cache = new ConcurrentHashMap<>();

        private Archive(Map<String, Entry> entries, List<byte[]> blocks) {
            this.entries = Map.copyOf(entries);
            this.blocks = blocks;
        }

        static Archive read(InputStream stream) throws IOException {
            var input = new DataInputStream(stream);
            if (input.readInt() != 0x47535241 || input.readInt() != 1) {
                throw new IOException("Unsupported GTSH client resource archive");
            }
            int indexSize = input.readInt();
            int count = input.readInt();
            byte[] index = readBytes(input, indexSize);
            var blocks = new java.util.ArrayList<byte[]>(count);
            for (int i = 0; i < count; i++) blocks.add(readBytes(input, input.readInt()));
            var entries = new HashMap<String, Entry>();
            try (var directory = new DataInputStream(new ByteArrayInputStream(decompress(index)))) {
                while (directory.available() > 0) {
                    int nameLength = directory.readUnsignedShort();
                    var entry = new Entry(directory.readInt(), directory.readInt(), directory.readInt());
                    var name = new String(readBytes(directory, nameLength), StandardCharsets.UTF_8);
                    entries.put(name, entry);
                }
            }
            return new Archive(entries, blocks);
        }

        Set<String> paths() { return entries.keySet(); }

        InputStream open(String path) throws IOException { return open(entries.get(path)); }

        private InputStream open(Entry entry) throws IOException {
            byte[] bytes;
            try {
                bytes = cache.computeIfAbsent(entry.block, block -> {
                    try {
                        return decompress(blocks.get(block));
                    } catch (IOException error) {
                        throw new UncheckedIOException(error);
                    }
                });
            } catch (UncheckedIOException error) {
                throw error.getCause();
            }
            java.util.Objects.checkFromIndexSize(entry.offset, entry.length, bytes.length);
            return new ByteArrayInputStream(bytes, entry.offset, entry.length);
        }

        private static byte[] decompress(byte[] bytes) throws IOException {
            try (var input = new XZInputStream(new ByteArrayInputStream(bytes), XZ_MEMORY_KIB)) {
                return input.readAllBytes();
            }
        }

        private static byte[] readBytes(DataInputStream input, int size) throws IOException {
            byte[] data = input.readNBytes(size);
            if (data.length != size) throw new EOFException("Truncated GTSH client resource archive");
            return data;
        }
    }
}
