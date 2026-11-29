package com.dishanhai.gt_shanhai.api.structure;

import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import net.minecraft.resources.ResourceLocation;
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
        var override = resources == null ? null : resources.getResource(
                new ResourceLocation(id.getNamespace(), path + ".json")).orElse(null);
        var config = DShanhaiConfig.COMMON;
        try (var source = override == null ? GTStructureResources.class.getResourceAsStream(asset + ".json") : override.open();
             var binary = override == null ? GTStructureResources.class.getResourceAsStream(
                     asset + GTStructureBinary.EXTENSION) : null) {
            byte[] json = source == null ? null : GTStructureCache.read(source, GTStructureBinary.MAX_SOURCE_BYTES);
            var policy = new GTStructureCache.Policy(value(config.gtStructuresBinary),
                    value(config.gtStructuresCompile), value(config.gtStructuresCachePositions),
                    (long) value(config.gtStructuresCacheMemory) << 20,
                    (long) value(config.gtStructuresCacheDisk) << 20);
            return Cache.INSTANCE.load(json, binary, policy);
        } catch (IOException error) {
            throw new IOException("GT structure " + id + " (" + path + ".json): " + error.getMessage(), error);
        }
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
