package com.dishanhai.gt_shanhai;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

class InstallationCheckTest {
    private static final String CHAPTER = "config/ftbquests/quests/chapters/dishanhai_ftb.snbt";
    private static final String SHOP = "config/gt_shanhai/shop/shop.json";
    private static final String SCRIPT = "kubejs/startup_scripts/山海的物品注册.js";

    @TempDir Path game;

    private InstallationCheck inspect(boolean client) {
        return InstallationCheck.inspect(game, game.resolve("config"), game.resolve("config/gt_shanhai"),
                client, id -> true);
    }

    private void touch(String name) throws IOException {
        Path path = game.resolve(name);
        Files.createDirectories(path.getParent());
        Files.createFile(path);
    }

    @Test
    void bundledPackSeparatesCriticalFilesFromOptionalAndClientFiles() {
        var client = inspect(true);
        var server = inspect(false);
        assertEquals(client.required(), server.required());
        assertEquals(36, client.required().size());
        assertTrue(client.required().containsAll(List.of(CHAPTER, SHOP, SCRIPT,
                "kubejs/server_scripts/山海的配方库.js",
                "config/gt_shanhai/shop/currency/currency_stages.json")));
        assertEquals(22, client.required().stream().filter(p -> p.contains("/reward_tables/")).count());
        assertEquals(396, server.optional().stream().filter(p -> p.contains("/sda_uuid_store/")).count());
        assertTrue(server.optional().contains("kubejs/server_scripts/山海_配方验证API.js"));
        assertTrue(server.optional().contains("config/gt_shanhai/recipe/active_presets.json"));
        assertEquals(500, client.optional().stream().filter(p -> p.startsWith("kubejs/assets/")).count());
        assertTrue(client.optional().contains("config/gt_shanhai/changelog/Update-5.0.0.md"));
        assertTrue(server.optional().stream().noneMatch(p -> p.contains("/assets/")
                || p.contains("/changelog/") || p.contains("/client_scripts/")));
        assertFalse(Files.exists(game.resolve("config")));
        assertFalse(Files.exists(game.resolve("kubejs")));
    }

    @Test
    void onlyMissingRequiredFilesStopLoadingAndShowAnActionableMessage() throws IOException {
        var missing = inspect(true);
        for (var name : missing.required()) touch(name);
        Files.writeString(game.resolve(SHOP), "custom, not JSON");
        var warnings = inspect(true);
        assertFalse(warnings.optional().isEmpty());
        assertDoesNotThrow(() -> warnings.requireComplete(Locale.US));
        assertEquals("custom, not JSON", Files.readString(game.resolve(SHOP)));

        for (var path : List.of(CHAPTER, "config/ftbquests/quests/reward_tables/世线板.snbt",
                SCRIPT, "kubejs/server_scripts/山海的big私货.js", SHOP)) {
            Files.move(game.resolve(path), game.resolve(path + ".bak"));
            Files.createDirectory(game.resolve(path));
            var failure = inspect(false);
            assertEquals(List.of(path), failure.required());
            for (var locale : List.of(Locale.US, Locale.SIMPLIFIED_CHINESE, Locale.TRADITIONAL_CHINESE)) {
                var message = assertThrows(IllegalStateException.class, () -> failure.requireComplete(locale)).getMessage();
                assertTrue(message.contains(path) && message.contains("logs/latest.log"), message);
                assertTrue(message.contains(locale.equals(Locale.US) ? "Startup stopped"
                        : locale.equals(Locale.SIMPLIFIED_CHINESE) ? "启动已停止" : "啟動已停止"), message);
            }
            Files.delete(game.resolve(path));
            Files.move(game.resolve(path + ".bak"), game.resolve(path));
        }
    }

    @Test
    void clientAndServerResolveConfiguredRootsAndOnlyWarnAboutPackMods() throws IOException {
        var list = inspect(true);
        for (String path : list.required()) touch(path);
        for (String path : list.optional()) touch(path);
        var config = Files.move(game.resolve("config"), game.resolve("custom-config"));
        var root = Files.move(config.resolve("gt_shanhai"), game.resolve("custom-root"));
        var client = InstallationCheck.inspect(game, config, root, true, id -> false);
        var server = InstallationCheck.inspect(game, config, root, false, id -> false);
        assertTrue(client.required().isEmpty() && client.optional().isEmpty());
        assertTrue(server.required().isEmpty() && server.optional().isEmpty());
        assertDoesNotThrow(() -> client.requireComplete(Locale.US));
        assertEquals(List.of("ftbquests", "kubejs", "gtmthings", "wildcard_pattern", "extendedae_plus_gtladd"),
                server.mods());
        assertTrue(client.mods().contains("jei"));
        assertTrue(InstallationCheck.inspect(game, config, root, true, id -> true).mods().isEmpty());
    }
}
