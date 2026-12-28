package com.dishanhai.gt_shanhai.common;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.google.gson.JsonParser;
import mezz.jei.api.constants.Tags;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftControllerVisibilityTest {
    @Test
    void creativeTabOnlySkipsTheThreeRegisteredLegacyControllers() {
        for (Tier tier : Tier.values()) {
            assertTrue(hidden("gt_shanhai", tier.controllerId()));
            assertFalse(hidden("other", tier.controllerId()));
            assertFalse(hidden("gt_shanhai", tier.controllerId() + "_part"));
        }
        assertFalse(hidden("gt_shanhai", "heliolift_controller"));
        assertFalse(hidden("gt_shanhai", "heliolift_controller_future"));
        assertFalse(hidden("gt_shanhai", "heliolift_port"));
    }

    @Test
    void jeiTagAddsExactlyTheSameThreeItemsWithoutReplacingOtherMods() throws IOException {
        var tag = Tags.HIDDEN_FROM_RECIPE_VIEWERS;
        var path = "/data/" + tag.getNamespace() + "/tags/items/" + tag.getPath() + ".json";
        try (var stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream, path);
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            assertFalse(data.get("replace").getAsBoolean());
            Set<String> ids = new HashSet<>();
            for (var value : data.getAsJsonArray("values")) {
                var id = ResourceLocation.parse(value.getAsString());
                assertTrue(DShanhaiCreativeModeTabs.isLegacyHelioliftController(id));
                assertTrue(ids.add(id.toString()), "Duplicate JEI exclusion " + id);
            }
            assertEquals(Set.of("gt_shanhai:heliolift_controller_standard",
                    "gt_shanhai:heliolift_controller_ab", "gt_shanhai:heliolift_controller_o"), ids);
        }
    }

    private static boolean hidden(String namespace, String path) {
        return DShanhaiCreativeModeTabs.isLegacyHelioliftController(ResourceLocation.fromNamespaceAndPath(namespace, path));
    }
}
