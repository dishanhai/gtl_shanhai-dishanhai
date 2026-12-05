package com.dishanhai.gt_shanhai.common.recipe;

import com.dishanhai.gt_shanhai.api.pack.RuntimeAssetPack;
import com.dishanhai.gt_shanhai.api.structure.GTStructureNative;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinaryArchive;
import com.dishanhai.gt_shanhai.common.recipe.binary.RecipeBinarySchema;
import com.google.gson.Gson;
import com.google.gson.JsonElement;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.resources.Resource;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.resource.ResourcePackLoader;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FilterReader;
import java.io.IOException;
import java.io.Reader;
import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;

/** Per-scan state. Only the platform's winning Resource can request a cached JSON view. */
public final class ForgeRecipeBinaryLoader {
    private static final Logger LOG = LoggerFactory.getLogger("GTSH Recipe BIN");
    private static final ResourceLocation ARCHIVE = new ResourceLocation(RecipeBinarySchema.ARCHIVE);
    private static final int SHARDS = 16;
    public static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("gtsh.recipeBin", "true"));
    public static final boolean PROFILE = Boolean.getBoolean("gtsh.recipeBin.profile");
    private static final boolean NATIVE = Boolean.getBoolean("gtsh.recipeBin.native");

    private final Map<String, Integer> winnersByPack = new TreeMap<>();
    private final Map<RecipeBinarySchema.Rejection, Integer> rejections = new EnumMap<>(RecipeBinarySchema.Rejection.class);
    private final Map<Integer, Shard> shards = new HashMap<>();
    private final long start = System.nanoTime();
    private final Path cacheDirectory = FMLPaths.GAMEDIR.get().resolve(".gtsh/recipe-bin");
    private final String cacheVersion;
    private final net.minecraft.server.packs.PackResources ownPack;
    private final RecipeBinaryArchive embedded;
    private final char[] buffer = new char[4096];
    public long enumerationNanos, openNanos;
    private long readNanos, hashNanos, parseNanos, decodeNanos, archiveNanos, writeNanos, sourceChars;
    private int embeddedHits, externalHits, externalCompiled, stale, invalid, oversized;
    private long jniCalls, jniBytes;

    public ForgeRecipeBinaryLoader() {
        cacheVersion = ENABLED ? RecipeBinarySchema.ADAPTER + '|' + dependency("minecraft") + '|' + dependency("forge")
                + '|' + dependency("gtceu") + '|' + dependency("kubejs") + '|' + dependency("gt_shanhai") + "|gson-" + gsonVersion() : "";
        ownPack = ENABLED ? ResourcePackLoader.getPackFor("gt_shanhai").orElse(null) : null;
        embedded = loadEmbedded();
    }

    private static String dependency(String id) {
        return ModList.get().getModContainerById(id).map(mod -> mod.getModInfo().getVersion().toString()).orElse("absent");
    }

    private static String gsonVersion() {
        var descriptor = Gson.class.getModule().getDescriptor();
        String implementation = Objects.toString(Gson.class.getPackage().getImplementationVersion(), "unversioned");
        return descriptor == null ? implementation : descriptor.rawVersion().orElse(implementation);
    }

    private RecipeBinaryArchive loadEmbedded() {
        if (ownPack == null) return null;
        long started = System.nanoTime();
        try {
            var resource = ownPack.getResource(PackType.SERVER_DATA, ARCHIVE);
            var path = "/data/" + ARCHIVE.getNamespace() + "/" + ARCHIVE.getPath();
            try (var input = resource == null ? RuntimeAssetPack.openBinary(path) : resource.get()) {
                if (input == null) return null;
                return RecipeBinaryArchive.decode(RecipeBinaryArchive.readBytes(input), RecipeBinarySchema.ADAPTER, this::checksum);
            }
        } catch (IOException error) {
            LOG.warn("Cannot read embedded GT recipe archive {}: {}", ARCHIVE, error.getMessage());
            return null;
        } finally {
            archiveNanos += System.nanoTime() - started;
        }
    }

    public JsonElement read(Resource resource, ResourceLocation path, ResourceLocation id, Reader reader,
                            Function<Reader, JsonElement> original) throws IOException {
        String pack = resource.sourcePackId();
        if (PROFILE) winnersByPack.merge(pack, 1, Integer::sum);
        boolean external = ENABLED && (pack.startsWith("file/") || pack.equals(DShanhaiRecipePackFinder.PACK_ID));
        if (ENABLED && resource.source() instanceof EmbeddedRecipeResources binaryPack) {
            long decoding = System.nanoTime();
            var json = binaryPack.read(id);
            embeddedHits++;
            decodeNanos += System.nanoTime() - decoding;
            return json;
        }
        boolean own = embedded != null && resource.source() == ownPack;
        var shipped = own ? embedded.find(id.toString()) : null;
        if (shipped == null && !external) return parse(reader, original);
        String key = id.toString();

        long started = System.nanoTime();
        var text = new StringBuilder();
        int count;
        while ((count = reader.read(buffer)) != -1) {
            text.append(buffer, 0, count);
            if (text.length() > RecipeBinaryArchive.MAX_SOURCE_CHARS) break;
        }
        readNanos += System.nanoTime() - started;
        sourceChars += text.length();
        if (text.length() > RecipeBinaryArchive.MAX_SOURCE_CHARS) {
            oversized++;
            try (Reader originalReader = resource.openAsReader()) {
                return parse(originalReader, original);
            }
        }

        String sourceText = text.toString();
        String origin = external ? pack + '!' + path : path.toString();
        Shard shard = external ? shard(key) : null;
        var record = shard == null ? shipped : shard.archive == null ? null : shard.archive.find(key);
        byte[] digest = null;
        if (record != null && origin.equals(record.origin())) {
            digest = hash(sourceText);
            if (record.matches(digest)) {
                long decoding = System.nanoTime();
                try {
                    var json = (shard == null ? embedded : shard.archive).read(record);
                    if (shard == null) embeddedHits++;
                    else {
                        externalHits++;
                        shard.current.put(key, new RecipeBinaryArchive.Source(key, origin, record.serializer(),
                                record.machineType(), digest, json));
                    }
                    return json;
                } catch (IOException error) {
                    invalid++;
                    LOG.warn("Cannot read GT recipe {} from {}: {}", key, origin, error.getMessage());
                } finally {
                    decodeNanos += System.nanoTime() - decoding;
                }
            } else stale++;
        }

        JsonElement json = parse(new StringReader(sourceText), original);
        if (shard != null) {
            var rejection = RecipeBinarySchema.rejection(json);
            if (rejection == null) {
                String type = RecipeBinarySchema.type(json.getAsJsonObject());
                shard.current.put(key, new RecipeBinaryArchive.Source(key, origin, type, type,
                        digest == null ? hash(sourceText) : digest, json.getAsJsonObject()));
                shard.dirty = true;
                externalCompiled++;
            } else {
                rejections.merge(rejection, 1, Integer::sum);
                if (record != null) shard.dirty = true;
            }
        }
        return json;
    }

    private byte[] hash(String source) {
        long started = System.nanoTime();
        byte[] fingerprint = RecipeBinaryArchive.fingerprint(source);
        hashNanos += System.nanoTime() - started;
        return fingerprint;
    }

    private JsonElement parse(Reader reader, Function<Reader, JsonElement> original) {
        if (!PROFILE) return original.apply(reader);
        long started = System.nanoTime();
        long priorReads = readNanos;
        try {
            return original.apply(new FilterReader(reader) {
                @Override
                public int read(char[] target, int offset, int length) throws IOException {
                    long started = System.nanoTime();
                    try {
                        return super.read(target, offset, length);
                    } finally {
                        readNanos += System.nanoTime() - started;
                    }
                }
            });
        } finally {
            parseNanos += System.nanoTime() - started - (readNanos - priorReads);
        }
    }

    private Shard shard(String recipeId) {
        int index = recipeId.hashCode() & (SHARDS - 1);
        return shards.computeIfAbsent(index, key -> {
            Path path = cacheDirectory.resolve("recipes-" + Integer.toHexString(key) + ".bin");
            long started = System.nanoTime();
            if (Files.isRegularFile(path)) {
                try (var input = Files.newInputStream(path)) {
                    return new Shard(path, RecipeBinaryArchive.decode(RecipeBinaryArchive.readBytes(input), cacheVersion, this::checksum));
                } catch (IOException error) {
                    invalid++;
                    LOG.warn("Cannot read local GT recipe cache {}: {}", path, error.getMessage());
                } finally {
                    archiveNanos += System.nanoTime() - started;
                }
            }
            return new Shard(path, null);
        });
    }

    public void finish(int prepared) {
        for (Shard shard : shards.values()) {
            if (!shard.dirty) continue;
            long started = System.nanoTime();
            try {
                publish(shard);
            } catch (IOException error) {
                LOG.warn("Cannot write GT recipe cache {}: {}", shard.path, error.getMessage());
            } finally {
                writeNanos += System.nanoTime() - started;
            }
        }
        LOG.info("GTRB scan enabled={} prepared={} packaged={} embeddedHits={} externalHits={} compiled={} stale={} invalid={} oversized={} fallback={} other={} "
                        + "wallNs={} enumerateNs={} openNs={} readNs={} hashNs={} parseNs={} jsonViewNs={} archiveNs={} writeNs={} validatedChars={} jniCalls={} jniBytes={}",
                ENABLED, prepared, embedded == null ? 0 : embedded.size(), embeddedHits, externalHits, externalCompiled, stale, invalid,
                oversized, rejections, prepared - embeddedHits - externalHits - externalCompiled, System.nanoTime() - start,
                enumerationNanos, openNanos, readNanos, hashNanos, parseNanos, decodeNanos, archiveNanos, writeNanos, sourceChars, jniCalls, jniBytes);
        if (PROFILE) LOG.info("GTRB winning recipe resources by pack {}", winnersByPack);
    }

    private void publish(Shard shard) throws IOException {
        Files.createDirectories(cacheDirectory);
        byte[] bytes = RecipeBinaryArchive.encode(shard.current, cacheVersion, this::checksum);
        Path temporary = Files.createTempFile(cacheDirectory, "recipes-", ".tmp");
        try {
            Files.write(temporary, bytes);
            try (var input = Files.newInputStream(temporary)) {
                RecipeBinaryArchive.decode(RecipeBinaryArchive.readBytes(input), cacheVersion, this::checksum).verify();
            }
            Files.move(temporary, shard.path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private int checksum(byte[] bytes, int end) {
        if (NATIVE) {
            long crc = GTStructureNative.recipeArchiveChecksum(cacheDirectory.resolve("native"), bytes, end, () -> {
                jniCalls++;
                jniBytes += bytes.length;
            });
            if (crc >= 0) return (int) crc;
        }
        return RecipeBinaryArchive.checksum(bytes, end);
    }

    private static final class Shard {
        private final Path path;
        private final RecipeBinaryArchive archive;
        private final Map<String, RecipeBinaryArchive.Source> current = new HashMap<>();
        private boolean dirty;

        private Shard(Path path, RecipeBinaryArchive archive) {
            this.path = path;
            this.archive = archive;
        }
    }
}
