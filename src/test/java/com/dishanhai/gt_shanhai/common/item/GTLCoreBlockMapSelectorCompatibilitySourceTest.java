package com.dishanhai.gt_shanhai.common.item;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class GTLCoreBlockMapSelectorCompatibilitySourceTest {

    private static final Path SOURCE = Path.of("src", "main", "java", "com", "dishanhai",
            "gt_shanhai", "common", "item", "ShanhaiUltimateTerminalBehavior.java");

    @Test
    void terminalUsesGtlBlockFamiliesAndSendsTheSelectedTier() throws Exception {
        String behavior = Files.readString(SOURCE);
        String screen = Files.readString(Path.of("src/main/java/com/dishanhai/gt_shanhai/client/gui/terminal/UltimateTerminalScreen.java"));
        assertTrue(behavior.contains("UltimateTerminalScreenOpener.open(hand)"));
        assertTrue(screen.contains("BlockMap.tierBlockMap.keySet()"));
        assertTrue(screen.contains("BlockMap.tierBlockMap.get(family)"));
        assertTrue(screen.contains("getReplacementFamily(config)"));
        assertTrue(screen.contains("getReplacementTier(config, family)"));
        assertTrue(screen.contains("row.action = () -> selectTier(index)"));
        assertTrue(screen.contains("rememberedTiers.put(browse, tier)"));
        assertTrue(screen.contains("send(Field.REPLACEMENT, tier, browse)"));
    }
}
