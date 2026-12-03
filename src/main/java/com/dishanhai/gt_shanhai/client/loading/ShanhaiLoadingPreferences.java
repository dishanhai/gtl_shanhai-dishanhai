package com.dishanhai.gt_shanhai.client.loading;

import com.dishanhai.gt_shanhai.config.ShanhaiConfigPaths;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.apache.logging.log4j.LogManager;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** 山海：獨立客戶端設定，可在模組初始化尚未完成時安全讀取。 */
public final class ShanhaiLoadingPreferences {
    private static final String CURRENT_GENESIS_MARKER = "universal_genesis_v3_seen";
    private static GenesisSettings genesis = GenesisSettings.DEFAULT;
    private static boolean loaded;
    private static boolean startup = true;
    private static boolean world = true;
    private static boolean reduceMotion;
    private static boolean worldDetails;
    private static boolean announcementAnimation = true;
    private static boolean profiling = true;
    private static boolean sampling = true;
    private static boolean asyncWorldData = true;
    private static BrandMotion.Intro brandIntro = BrandMotion.Intro.FULL;
    private static BrandMotion.Quality brandQuality = BrandMotion.Quality.STANDARD;
    private static boolean brandSeen;
    private static StarHarvesterSettings background = new StarHarvesterSettings();

    private ShanhaiLoadingPreferences() {}

    public static synchronized boolean startup() { load(); return startup; }
    static synchronized GenesisSettings genesis() { load(); return genesis; }
    public static synchronized boolean world() { load(); return world; }
    public static synchronized boolean reduceMotion() { load(); return reduceMotion; }
    public static synchronized boolean worldDetails() { load(); return worldDetails; }
    public static synchronized boolean announcementAnimation() { load(); return announcementAnimation; }
    public static synchronized boolean profiling() { load(); return profiling; }
    public static synchronized boolean sampling() { load(); return sampling; }
    public static synchronized boolean asyncWorldData() { load(); return asyncWorldData; }
    public static synchronized BrandMotion.Intro brandIntro() { load(); return brandIntro; }
    public static synchronized BrandMotion.Quality brandQuality() { load(); return brandQuality; }
    public static synchronized void setBrandIntro(BrandMotion.Intro value) { load(); brandIntro = value; save(); }
    public static synchronized void setBrandQuality(BrandMotion.Quality value) { load(); brandQuality = value; save(); }

    static synchronized BrandMotion.Intro takeBrandIntro() {
        load();
        if (!brandSeen) return brandIntro;
        return brandIntro == BrandMotion.Intro.SKIP || brandIntro == BrandMotion.Intro.MINIMAL ? brandIntro : BrandMotion.Intro.QUICK;
    }

    static synchronized void rememberBrandIntro() {
        if (brandSeen) return;
        brandSeen = true;
        net.minecraft.Util.ioPool().execute(() -> {
            Path marker = path().resolveSibling(CURRENT_GENESIS_MARKER);
            try {
                Files.createDirectories(marker.getParent());
                Files.writeString(marker, "");
            } catch (IOException failure) {
                LogManager.getLogger("gt_shanhai:loading").warn("Unable to save startup presentation preference", failure);
            }
        });
    }
    public static synchronized StarHarvesterSettings background() { load(); return background; }
    public static synchronized void saveBackground(StarHarvesterSettings settings) { load(); background = settings; save(); }
    public static synchronized void setStartup(boolean value) { load(); startup = value; save(); }
    public static synchronized void setWorld(boolean value) { load(); world = value; save(); }
    public static synchronized void setReduceMotion(boolean value) { load(); reduceMotion = value; save(); }
    public static synchronized void setWorldDetails(boolean value) { load(); worldDetails = value; save(); }
    public static synchronized void setAnnouncementAnimation(boolean value) { load(); announcementAnimation = value; save(); }
    public static synchronized void setProfiling(boolean value) { load(); profiling = value; save(); }
    public static synchronized void setSampling(boolean value) { load(); sampling = value; save(); }
    public static synchronized void setAsyncWorldData(boolean value) { load(); asyncWorldData = value; save(); }

    private static Path path() { return ShanhaiConfigPaths.clientDir().resolve("loading_animation.json"); }

    private static void load() {
        if (loaded) return;
        loaded = true;
        Path file = path();
        if (!Files.exists(file)) { save(); return; }
        try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            startup = !json.has("startup") || json.get("startup").getAsBoolean();
            world = !json.has("world") || json.get("world").getAsBoolean();
            reduceMotion = json.has("reduceMotion") && json.get("reduceMotion").getAsBoolean();
            worldDetails = json.has("worldDetails") && json.get("worldDetails").getAsBoolean();
            announcementAnimation = !json.has("announcementAnimation") || json.get("announcementAnimation").getAsBoolean();
            profiling = !json.has("profiling") || json.get("profiling").getAsBoolean();
            sampling = !json.has("sampling") || json.get("sampling").getAsBoolean();
            asyncWorldData = !json.has("asyncWorldData") || json.get("asyncWorldData").getAsBoolean();
            if (json.has("brandIntro")) brandIntro = BrandMotion.Intro.valueOf(json.get("brandIntro").getAsString());
            if (json.has("brandQuality")) brandQuality = BrandMotion.Quality.valueOf(json.get("brandQuality").getAsString());
            var legacyQuality = !json.has("brandQuality") ? GenesisSettings.Quality.AUTO : switch (brandQuality) {
                case FULL -> GenesisSettings.Quality.ULTRA;
                case STANDARD -> GenesisSettings.Quality.HIGH;
                case LOW, REDUCED -> GenesisSettings.Quality.LOW;
            };
            genesis = GenesisSettings.read(StarHarvesterSettings.section(json, "universalGenesis"), legacyQuality);
            brandSeen = Files.exists(file.resolveSibling(CURRENT_GENESIS_MARKER));
            background = StarHarvesterSettings.read(StarHarvesterSettings.section(json, "background"));
        } catch (IOException | RuntimeException error) {
            LogManager.getLogger("gt_shanhai:loading").warn("山海載入動畫設定讀取失敗，使用預設值", error);
            startup = world = true;
            reduceMotion = false;
            worldDetails = false;
            announcementAnimation = true;
            profiling = true;
            sampling = true;
            asyncWorldData = true;
            brandIntro = BrandMotion.Intro.FULL;
            brandQuality = BrandMotion.Quality.STANDARD;
            genesis = GenesisSettings.DEFAULT;
            brandSeen = false;
        }
    }

    private static void save() {
        JsonObject json = new JsonObject();
        json.addProperty("startup", startup);
        json.addProperty("world", world);
        json.addProperty("reduceMotion", reduceMotion);
        json.addProperty("worldDetails", worldDetails);
        json.addProperty("announcementAnimation", announcementAnimation);
        json.addProperty("profiling", profiling);
        json.addProperty("sampling", sampling);
        json.addProperty("asyncWorldData", asyncWorldData);
        json.addProperty("brandIntro", brandIntro.name());
        json.addProperty("brandQuality", brandQuality.name());
        json.add("universalGenesis", genesis.write());
        json.add("background", background.write());
        try {
            Path file = path();
            Files.createDirectories(file.getParent());
            try (var writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
                new GsonBuilder().setPrettyPrinting().create().toJson(json, writer);
            }
        } catch (IOException error) {
            LogManager.getLogger("gt_shanhai:loading").warn("山海載入動畫設定儲存失敗", error);
        }
    }
}
