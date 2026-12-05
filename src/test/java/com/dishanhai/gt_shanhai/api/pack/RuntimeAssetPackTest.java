package com.dishanhai.gt_shanhai.api.pack;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RuntimeAssetPackTest {
    @Test
    void packedClientResourcesMatchOriginalFiles() throws Exception {
        var original = Path.of("build/resources/main/assets/gt_shanhai");
        var archivePath = Path.of("build/runtime-assets/resources/assets/gt_shanhai/runtime/client.pack");
        try (var stream = Files.newInputStream(archivePath)) {
            var archive = RuntimeAssetPack.Archive.read(stream);
            assertTrue(archive.paths().stream().anyMatch(path -> path.startsWith("branding/")));
            assertTrue(archive.paths().stream().anyMatch(path -> path.startsWith("models/block/")));
            assertTrue(archive.paths().stream().anyMatch(path -> path.endsWith(".png.mcmeta")));
            assertTrue(archive.paths().contains("kinetic/meshes.json"));
            for (String path : archive.paths()) {
                try (var restored = archive.open(path)) {
                    assertArrayEquals(Files.readAllBytes(original.resolve(path)), restored.readAllBytes(), path);
                }
            }
        }
    }
}
