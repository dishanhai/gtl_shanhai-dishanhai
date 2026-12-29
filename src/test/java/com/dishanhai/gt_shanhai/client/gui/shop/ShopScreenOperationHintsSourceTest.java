package com.dishanhai.gt_shanhai.client.gui.shop;

import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class ShopScreenOperationHintsSourceTest {

    @Test
    void shopScreenExplainsBuyingAndBatchOperations() throws Exception {
        String screen = Files.readString(Path.of(
                "src/main/java/com/dishanhai/gt_shanhai/client/gui/shop/ShopScreen.java"));
        for (String key : new String[]{"steps", "step_one", "step_two", "step_three", "cart", "clear", "hover"}) {
            assertTrue(screen.contains("shopHint(\"" + key + "\")"), key);
        }
        assertTrue(screen.contains("topButtonTip"), "顶栏按钮悬停应有操作说明");
        assertTrue(screen.contains("\"empty_category\""));
        for (String locale : new String[]{"zh_cn", "zh_tw", "en_us"}) {
            var path = Path.of("src/main/resources/assets/gt_shanhai/lang", locale + ".json");
            var lang = JsonParser.parseString(Files.readString(path)).getAsJsonObject();
            String prefix = "gt_shanhai.shop.hint.";
            assertTrue(lang.get(prefix + "cart").getAsString().contains("Ctrl"), locale);
            assertTrue(lang.get(prefix + "clear").getAsString().contains("Alt"), locale);
            assertTrue(lang.get(prefix + "hover").getAsString().contains("Ctrl"), locale);
            String separate = locale.equals("en_us") ? "separately" : "逐項";
            if (locale.equals("zh_cn")) separate = "逐项";
            assertTrue(lang.get(prefix + "cart").getAsString().contains(separate), locale);
            assertTrue(lang.get("gt_shanhai.shop.welcome.cart.body").getAsString().contains(separate), locale);
        }
    }
}
