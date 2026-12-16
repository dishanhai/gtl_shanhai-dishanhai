package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import snownee.jade.api.ITooltip;

import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ChaosOrbitalProviderTest {
    private static final String JADE = "gt_shanhai.chaos.orbital.jade.";

    @ParameterizedTest
    @ValueSource(strings = {"orbital", "orbital_rift", "orbital_rift_sealed"})
    void detailsRespectCertificationAndCompactMode(String layout) {
        assertTrue(rows(layout, false, false, false, -1).isEmpty());
        assertTrue(rows(layout, false, false, true, -1).isEmpty());
        assertTrue(rows(layout, false, true, false, -1).isEmpty());
        assertTrue(rows(layout, false, true, true, -1).isEmpty());
        assertTrue(rows(layout, true, true, false, -1).isEmpty());
        var expanded = rows(layout, true, false, false, -1);
        assertFalse(expanded.isEmpty());
        assertEquals(expanded, rows(layout, true, false, true, -1));
        assertEquals(expanded, rows(layout, true, true, true, -1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"orbital_rift", "orbital_rift_sealed"})
    void showsOnlyActualClustersExtractionAndFieldCostEvenWithStaleDysonData(String layout) {
        for (int mask : new int[]{0, 0x8000000a, -1}) {
            assertEquals(List.of(Component.translatable(JADE + "clusters", Integer.bitCount(mask)),
                            Component.translatable(JADE + "extraction", 43, 1),
                            Component.translatable(JADE + "field_cost", 2)),
                    rows(layout, true, true, true, mask));
        }
    }

    @Test
    void legacyKeepsRealNodeShellCaptureAndExchangeCounts() {
        assertEquals(List.of(Component.translatable(JADE + "capacity", 3, 5),
                        Component.translatable(JADE + "network", 6, 2),
                        Component.translatable(JADE + "extraction", 43, 1),
                        Component.translatable("gt_shanhai.tooltip.series.jade.exchange", 17, 9)),
                rows("orbital", true, false, false, 0x8000000a));
    }

    @ParameterizedTest
    @ValueSource(strings = {"en_us", "zh_cn", "zh_tw"})
    void eachLocaleHasAClusterOnlyLineSeparateFromLegacyCapacity(String language) throws IOException {
        var file = Path.of("src/main/resources/assets/gt_shanhai/lang", language + ".json");
        var strings = JsonParser.parseString(Files.readString(file)).getAsJsonObject();
        var capacity = strings.get(JADE + "capacity").getAsString();
        var clusters = strings.get(JADE + "clusters").getAsString();
        assertEquals(capacity.split(" · ", 2)[0], clusters);
        assertTrue(clusters.endsWith("%s / 32"));
        assertTrue(capacity.endsWith("%s / 8"));
        assertTrue(strings.get(JADE + "field_cost").getAsString().contains("%s"));
    }

    private static List<Component> rows(String layout, boolean formed, boolean compact, boolean details, int clusters) {
        var tag = new CompoundTag();
        tag.putString("layout", layout);
        tag.putInt("fieldSpent", 2);
        tag.putInt("dysonDelivered", 17);
        tag.putInt("dysonSpent", 9);
        var snapshot = new VisualState(BlockPos.ZERO, 1L, "stable", formed, 0, 0, 43, 0, 0, 0, 0,
                0, 0x8f, 0x3f, clusters, 0x09, 0, 0, 1, true, true, false, formed, null, null,
                0, 0, 0, 0, OrbitalTerminalTopology.isRift(tag), OrbitalTerminalTopology.isSealed(tag));
        List<Component> result = new ArrayList<>();
        ITooltip tooltip = (ITooltip) Proxy.newProxyInstance(ITooltip.class.getClassLoader(),
                new Class<?>[]{ITooltip.class}, (proxy, method, args) -> {
                    assertEquals("add", method.getName());
                    assertEquals(ChaosOrbitalProvider.INSTANCE.getUid(), args[1]);
                    result.add((Component) args[0]);
                    return null;
                });
        ChaosOrbitalProvider.appendControllerDetails(tooltip, snapshot, tag, compact, () -> {
            assertTrue(formed && compact, "Do not query the details key unnecessarily");
            return details;
        });
        return result;
    }
}
