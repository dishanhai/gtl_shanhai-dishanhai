package com.dishanhai.gt_shanhai.common.machine.structure;

import com.dishanhai.gt_shanhai.api.DShanhaiMBParser;
import com.dishanhai.gt_shanhai.api.structure.GTStructureBinary;
import org.junit.jupiter.api.Test;
import net.minecraft.resources.ResourceLocation;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class MultiblockDataResourceTest {
    @Test
    void allMbResourcesUseCompiledBinaryWithoutChangingAnyCoordinate() throws Exception {
        var root = Path.of("src/main/resources/assets/gt_shanhai/multiblock");
        try (var walk = Files.walk(root)) {
            var sources = walk.filter(Files::isRegularFile)
                    .filter(file -> file.getFileName().toString().endsWith(".mb")).toList();
            assertFalse(sources.isEmpty());
            for (var file : sources) {
                String path = root.relativize(file).toString().replace('\\', '/');
                String id = path.substring(0, path.length() - 3);
                String asset = "/assets/gt_shanhai/multiblock/" + id;
                assertNull(getClass().getResource(asset + ".mb"), asset);
                assertNotNull(getClass().getResource(asset + GTStructureBinary.EXTENSION), asset);
                String[][] expected = Files.readString(file).lines().filter(line -> !line.isEmpty())
                        .map(line -> line.split(",", -1)).toArray(String[][]::new);
                String[][] actual = DShanhaiMBParser.loadAisles(new ResourceLocation("gt_shanhai", id));
                assertTrue(Arrays.deepEquals(expected, actual), asset);
            }
        }
    }
}
