package com.dishanhai.gt_shanhai;

import com.dishanhai.gt_shanhai.api.pack.TextAssetPack;
import com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths;
import com.google.gson.Gson;
import com.google.gson.JsonParser;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.fml.loading.FMLEnvironment;
import net.minecraftforge.fml.loading.FMLPaths;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;

/** One local check after legacy migration, before default configs can mask missing files. */
record InstallationCheck(List<String> required, List<String> optional, List<String> mods) {
    private static final String RESOURCE = "/gt_shanhai.installation.json";
    // Forge has already enforced mandatory mods.toml dependencies before constructing GTSH.
    private static final List<String> PACK_MODS = List.of(
            "ftbquests", "kubejs", "gtmthings", "wildcard_pattern", "extendedae_plus_gtladd");

    private record Manifest(List<String> required, List<String> optional, List<String> client) {}

    static InstallationCheck verify() {
        var result = inspect(FMLPaths.GAMEDIR.get(), FMLPaths.CONFIGDIR.get(), ShanhaiConfigPaths.root(),
                FMLEnvironment.dist.isClient(), ModList.get()::isLoaded);
        var log = GTDishanhaiMod.LOGGER;
        if (!result.mods.isEmpty()) log.warn("[GTSH] Missing pack mods: {}", result.mods);
        if (!result.optional.isEmpty()) {
            log.warn("[GTSH] Missing optional files ({}):\n  {}", result.optional.size(),
                    String.join("\n  ", result.optional));
        }
        if (!result.required.isEmpty()) {
            log.error("[GTSH] Missing required files ({}):\n  {}", result.required.size(),
                    String.join("\n  ", result.required));
        }
        result.requireComplete(Locale.getDefault());
        log.info("[GTSH] All required installation files are present.");
        return result;
    }

    static InstallationCheck inspect(Path game, Path config, Path shanhai, boolean client, Predicate<String> loaded) {
        Manifest list;
        try (var stream = InstallationCheck.class.getResourceAsStream(RESOURCE)) {
            if (stream == null) throw new IOException("Missing " + RESOURCE);
            list = new Gson().fromJson(new InputStreamReader(stream, StandardCharsets.UTF_8), Manifest.class);
            if (list == null || list.required == null || list.required.isEmpty()
                    || list.optional == null || list.client == null) throw new IOException("Invalid " + RESOURCE);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }

        Predicate<String> missing = name -> {
            Path path;
            if (name.startsWith("config/gt_shanhai/")) {
                path = shanhai.resolve(name.substring("config/gt_shanhai/".length()));
            } else if (name.startsWith("config/")) {
                path = config.resolve(name.substring("config/".length()));
            } else {
                path = game.resolve(name);
            }
            return !Files.isRegularFile(path);
        };
        var required = list.required.stream().filter(missing).toList();
        var optional = new ArrayList<String>();
        list.optional.stream().filter(missing).forEach(optional::add);
        if (client) list.client.stream().filter(missing).forEach(optional::add);
        var mods = new ArrayList<String>();
        PACK_MODS.stream().filter(loaded.negate()).forEach(mods::add);
        if (client && !loaded.test("jei")) mods.add("jei");
        return new InstallationCheck(required, List.copyOf(optional), List.copyOf(mods));
    }

    // Forge wraps constructor failures and shows the cause before resource packs are ready.
    void requireComplete(Locale locale) {
        if (!required.isEmpty()) throw new IllegalStateException(failureMessage(locale));
    }

    private String failureMessage(Locale locale) {
        String language = "en_us";
        if (locale.getLanguage().equals("zh")) {
            language = switch (locale.getCountry()) {
                case "TW", "HK", "MO" -> "zh_tw";
                default -> "zh_cn";
            };
        }
        try (var stream = TextAssetPack.openBuiltin("lang/" + language + ".json")) {
            if (stream == null) throw new IOException(language);
            var translations = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            return translations.get("gt_shanhai.installation.missing").getAsString()
                    .formatted(required.size(), required.getFirst());
        } catch (IOException | RuntimeException e) {
            return "GTSH: " + required.getFirst() + " (" + required.size() + ") — logs/latest.log";
        }
    }
}
