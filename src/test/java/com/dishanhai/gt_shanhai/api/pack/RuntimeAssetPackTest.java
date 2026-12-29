package com.dishanhai.gt_shanhai.api.pack;

import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.tukaani.xz.XZInputStream;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuntimeAssetPackTest {
    private static final Path PACKED = Path.of(System.getProperty("shanhai.compactResources", "build/runtime-assets/resources"));
    private static final Path ORIGINAL = Path.of(System.getProperty("shanhai.processedResources", "build/resources/main"));

    @Test
    void packedClientResourcesMatchOriginalFiles() throws Exception {
        var original = ORIGINAL.resolve("assets/gt_shanhai");
        var archivePath = PACKED.resolve("assets/gt_shanhai/runtime/client.pack");
        try (var stream = Files.newInputStream(archivePath)) {
            var archive = RuntimeAssetPack.Archive.read(stream);
            assertTrue(archive.paths().stream().anyMatch(path -> path.startsWith("branding/")));
            assertTrue(archive.paths().stream().anyMatch(path -> path.startsWith("models/block/")));
            assertTrue(archive.paths().stream().anyMatch(path -> path.startsWith("models/item/")));
            assertTrue(archive.paths().stream().anyMatch(path -> path.startsWith("textures/block/machine/")));
            assertTrue(archive.paths().stream().anyMatch(path -> path.endsWith(".png.mcmeta")));
            assertTrue(archive.paths().contains("kinetic/meshes.json"));
            assertTrue(archive.paths().contains("models/block/stellar_foundry/starforge.json"));
            assertTrue(archive.paths().contains("models/block/stellar_foundry/starforge_dock.json"));
            assertTrue(archive.paths().contains("textures/block/multiblock/stellar_foundry/cast_steel.png"));
            for (String map : new String[]{"diffuse", "normal", "specular"}) {
                String path = "textures/model/stellar_foundry/starforge_" + map + ".png";
                assertTrue(archive.paths().contains(path), path);
            }
            for (String path : archive.paths()) {
                assertEquals(path, ResourceLocation.fromNamespaceAndPath("gt_shanhai", path).getPath());
                if (path.endsWith(".png.mcmeta")) {
                    assertTrue(archive.paths().contains(path.substring(0, path.length() - ".mcmeta".length())), path);
                }
                try (var restored = archive.open(path)) {
                    assertArrayEquals(Files.readAllBytes(original.resolve(path)), restored.readAllBytes(), path);
                }
            }
        }
    }

    @Test
    void genesisFieldRetainsAllThreeLayers() throws Exception {
        String name = "assets/gt_shanhai/shaders/loading/genesis/fire-field.bin";
        assertTrue(Files.readAllLines(PACKED.resolveSibling("replaced.txt")).contains(name));
        try (var input = new XZInputStream(Files.newInputStream(PACKED.resolve(name + ".xz")), 8192)) {
            assertArrayEquals(Files.readAllBytes(ORIGINAL.resolve(name)), input.readAllBytes());
        }
    }
}
