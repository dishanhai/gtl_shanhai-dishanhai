package com.dishanhai.gt_shanhai.api.structure;

import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Path;

/** Resource resolution; machine code still owns registry linking and pattern lifetime. */
public final class GTStructureResources {
    private GTStructureResources() {}

    private static final class Cache {
        private static final Path DIRECTORY = FMLPaths.GAMEDIR.get() == null
                ? Path.of("build", "gtbss-test-cache")
                : FMLPaths.GAMEDIR.get().resolve("cache/gt_shanhai/structures");
        private static final GTStructureCache INSTANCE = new GTStructureCache(DIRECTORY.resolve(
                "v" + GTStructureBinary.VERSION + "-abi" + GTStructureBinary.ABI), GTStructureResources::compile);
    }

    public static GTStructure load(ResourceLocation id) {
        try {
            return load(id, null);
        } catch (IOException error) {
            throw new IllegalStateException("Cannot load GT structure " + id, error);
        }
    }

    /** Resolve a server data-pack override from the caller's current reload snapshot. */
    public static GTStructure load(ResourceLocation id, ResourceManager resources) throws IOException {
        String path = "multiblock/" + id.getPath();
        String asset = "/assets/" + id.getNamespace() + "/" + path;
        var override = override(id, resources);
        boolean externalBinary = override != null && override.binary();
        var config = DShanhaiConfig.COMMON;
        try (var source = override == null ? GTStructureResources.class.getResourceAsStream(asset + ".json")
                     : externalBinary ? null : override.resource().open();
             var binary = override == null ? GTStructureResources.class.getResourceAsStream(
                     asset + GTStructureBinary.EXTENSION) : externalBinary ? override.resource().open() : null) {
            byte[] json = source == null ? null : GTStructureCache.read(source, GTStructureBinary.MAX_SOURCE_BYTES);
            var policy = new GTStructureCache.Policy(value(config.gtStructuresBinary),
                    value(config.gtStructuresCompile), value(config.gtStructuresCachePositions),
                    (long) value(config.gtStructuresCacheMemory) << 20,
                    (long) value(config.gtStructuresCacheDisk) << 20);
            return Cache.INSTANCE.load(json, binary, policy);
        } catch (IOException error) {
            String origin = override == null ? "built-in"
                    : override.resource().sourcePackId() + "/" + path + (externalBinary ? GTStructureBinary.EXTENSION : ".json");
            throw new IOException("GT structure " + id + " (" + origin + "): " + error.getMessage(), error);
        }
    }

    /** Read the selected external BIN with an explicit budget, without opening the packaged baseline. */
    public static byte[] readBinaryOverride(ResourceLocation id, ResourceManager resources, int maxBytes) throws IOException {
        var override = override(id, resources);
        if (override == null || !override.binary()) return null;
        try (var stream = override.resource().open()) {
            return GTStructureCache.read(stream, maxBytes);
        }
    }

    private record PackOverride(Resource resource, boolean binary) {}

    private static PackOverride override(ResourceLocation id, ResourceManager resources) {
        if (resources == null) return null;
        String path = "multiblock/" + id.getPath();
        var json = resources.getResource(new ResourceLocation(id.getNamespace(), path + ".json")).orElse(null);
        var binary = resources.getResource(new ResourceLocation(id.getNamespace(), path + GTStructureBinary.EXTENSION)).orElse(null);
        if (binary == null) return json == null ? null : new PackOverride(json, false);
        if (json == null || binary.sourcePackId().equals(json.sourcePackId())) return new PackOverride(binary, true);
        // ResourceManager exposes packs from lowest to highest priority. Compare across both formats.
        var packs = resources.listPacks().map(pack -> pack.packId()).toList();
        return packs.lastIndexOf(binary.sourcePackId()) >= packs.lastIndexOf(json.sourcePackId())
                ? new PackOverride(binary, true) : new PackOverride(json, false);
    }

    public static GTStructureCache.Statistics statistics() {
        return Cache.INSTANCE.statistics();
    }

    private static byte[] compile(byte[] json) throws IOException {
        if (value(DShanhaiConfig.COMMON.gtStructuresNative)) {
            byte[] nativeResult = GTStructureNative.tryCompile(json, Cache.DIRECTORY.resolve("native"));
            if (nativeResult != null) return nativeResult;
        }
        return GTStructureBinary.compile(json);
    }

    private static <T> T value(net.minecraftforge.common.ForgeConfigSpec.ConfigValue<T> value) {
        return DShanhaiConfig.COMMON_SPEC.isLoaded() ? value.get() : value.getDefault();
    }
}
