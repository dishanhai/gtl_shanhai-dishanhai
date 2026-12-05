package com.dishanhai.gt_shanhai.config;

import net.minecraftforge.common.ForgeConfigSpec;
import java.util.ArrayList;
import java.util.List;

/** Display preferences share the existing client UI config and its persistence. */
public final class CultureDisplayConfig {
    public static CultureDisplayConfig get() { return ShanhaiUiClientConfig.CULTURE; }

    public enum Motion { OFF, REDUCED, FULL }

    private final ForgeConfigSpec.BooleanValue humor, announcements, care, interactions, rareInteractions, sounds, fullscreen, replay;
    private final ForgeConfigSpec.IntValue intervalSeconds, minimumRarity, volume;
    private final ForgeConfigSpec.EnumValue<Motion> motion;
    private final ForgeConfigSpec.ConfigValue<List<? extends String>> clientRecords;
    private final ForgeConfigSpec.BooleanValue skeletonOpening, skeletonLowEffects;
    private final ForgeConfigSpec.DoubleValue skeletonProbability;
    private final ForgeConfigSpec.IntValue skeletonVolume;
    private final ForgeConfigSpec.ConfigValue<List<? extends String>> skeletonSeenServers;
    private final ForgeConfigSpec.IntValue personnelVolume, personnelBackground, personnelBlur, personnelHighlight;
    private final ForgeConfigSpec.IntValue observatoryMusic, personnelCeremony;
    private final ForgeConfigSpec.BooleanValue observatoryParallax, observatoryProjector;
    private final ForgeConfigSpec.IntValue observatoryAmbience, observatoryFeedback, observatoryPixelPercent, observatoryRateLimit;
    private final ForgeConfigSpec.IntValue reposeMusic, reposeRoom;
    private final ForgeConfigSpec.BooleanValue reposeParallax, reposeReducedMotion;
    private final ForgeConfigSpec.ConfigValue<List<? extends String>> favoriteServices, recentServices;

    public static final double DEFAULT_SKELETON_PROBABILITY = 0.10d;

    CultureDisplayConfig(ForgeConfigSpec.Builder builder) {
        builder.push("corporateCulture");
        humor = builder.define("humor", true);
        announcements = builder.define("announcements", true);
        care = builder.define("care", true);
        interactions = builder.define("hiddenInteractions", true);
        rareInteractions = builder.define("rareTerminalInteractions", true);
        sounds = builder.define("specialSounds", true);
        fullscreen = builder.define("fullscreenReplay", true);
        replay = builder.define("replay", true);
        intervalSeconds = builder.defineInRange("notificationIntervalSeconds", 10, 2, 300);
        minimumRarity = builder.defineInRange("minimumRarity", 0, 0, 6);
        volume = builder.defineInRange("volumePercent", 35, 0, 100);
        motion = builder.defineEnum("motion", Motion.FULL);
        clientRecords = builder.defineListAllowEmpty(List.of("clientRecords"), List.of(), value -> value instanceof String);
        builder.push("personnelTerminal");
        personnelVolume = builder.defineInRange("volumePercent", -1, -1, 100);
        personnelBackground = builder.defineInRange("backgroundMotionPercent", 100, 0, 100);
        personnelBlur = builder.defineInRange("backgroundBlurPercent", 75, 0, 100);
        personnelHighlight = builder.defineInRange("trainingHighlightPercent", 100, 0, 100);
        observatoryMusic = builder.defineInRange("musicVolumePercent", 65, 0, 100);
        observatoryParallax = builder.define("observatoryParallax", true);
        personnelCeremony = builder.defineInRange("ceremonyVolumePercent", -1, -1, 100);
        favoriteServices = builder.defineListAllowEmpty(List.of("favoriteServices"), List.of(), value -> value instanceof String);
        recentServices = builder.defineListAllowEmpty(List.of("recentServices"), List.of(), value -> value instanceof String);
        builder.pop();
        builder.push("observatory");
        observatoryProjector = builder.define("projectorEnabled", true);
        observatoryAmbience = builder.defineInRange("ambienceVolumePercent", 55, 0, 100);
        observatoryFeedback = builder.defineInRange("feedbackVolumePercent", 55, 0, 100);
        observatoryPixelPercent = builder.defineInRange("layerPixelBudgetPercent", 100, 50, 150);
        observatoryRateLimit = builder.defineInRange("animatedLayerRateLimit", 90, 15, 120);
        builder.pop();
        builder.push("interstellarRepose");
        reposeMusic = builder.defineInRange("musicVolumePercent", 65, 0, 100);
        reposeRoom = builder.defineInRange("ambienceVolumePercent", 55, 0, 100);
        reposeParallax = builder.define("cameraParallax", true);
        reposeReducedMotion = builder.define("reducedMotion", false);
        builder.pop();
        builder.push("starHarvesterSkeletonOpening");
        skeletonOpening = builder.define("enabled", true);
        skeletonProbability = builder.comment("Probability per eligible save entry, from 0 to 1.")
                .defineInRange("probability", DEFAULT_SKELETON_PROBABILITY, 0d, 1d);
        skeletonVolume = builder.defineInRange("volumePercent", 42, 0, 100);
        skeletonLowEffects = builder.define("lowEffects", false);
        skeletonSeenServers = builder.defineListAllowEmpty(List.of("seenServerWorlds"), List.of(), value -> value instanceof String);
        builder.pop();
        builder.pop();
    }

    private static <T> T value(ForgeConfigSpec.ConfigValue<T> option) {
        return ShanhaiUiClientConfig.SPEC.isLoaded() ? option.get() : option.getDefault();
    }

    public boolean humor() { return value(humor); }
    public boolean announcements() { return value(announcements); }
    public boolean care() { return ShanhaiUiClientConfig.humanisticPrompts() && value(care); }
    public boolean carePreference() { return value(care); }
    public boolean interactions() { return value(interactions); }
    public boolean rareInteractions() { return value(rareInteractions); }
    public boolean sounds() { return value(sounds); }
    public boolean fullscreen() { return value(fullscreen); }
    public boolean replay() { return value(replay); }
    public int intervalTicks() { return value(intervalSeconds) * 20; }
    public int minimumRarity() { return value(minimumRarity); }
    public float volume() { return value(volume) / 100f; }
    public float personnelVolume() { return personnelVolumePercent() / 100f; }
    public int personnelVolumePercent() {
        int percent = value(personnelVolume);
        return percent < 0 ? volumePercent() : percent;
    }
    public int personnelBackgroundPercent() { return value(personnelBackground); }
    public int personnelBlurPercent() { return value(personnelBlur); }
    public int personnelHighlightPercent() { return value(personnelHighlight); }
    public int observatoryMusicPercent() { return value(observatoryMusic); }
    public boolean observatoryParallax() { return value(observatoryParallax); }
    public boolean observatoryProjector() { return value(observatoryProjector); }
    public int observatoryAmbiencePercent() { return value(observatoryAmbience); }
    public int observatoryFeedbackPercent() { return value(observatoryFeedback); }
    public int observatoryPixelPercent() { return value(observatoryPixelPercent); }
    public int observatoryRateLimit() { return value(observatoryRateLimit); }
    public int reposeMusicPercent() { return value(reposeMusic); }
    public int reposeRoomPercent() { return value(reposeRoom); }
    public boolean reposeParallax() { return value(reposeParallax); }
    public boolean reposeReducedMotion() { return value(reposeReducedMotion); }
    public void setReposeMusicPercent(int percent) { reposeMusic.set(percent); ShanhaiUiClientConfig.SPEC.save(); }
    public void setReposeRoomPercent(int percent) { reposeRoom.set(percent); ShanhaiUiClientConfig.SPEC.save(); }
    public void setReposeParallax(boolean enabled) { reposeParallax.set(enabled); ShanhaiUiClientConfig.SPEC.save(); }
    public void setReposeReducedMotion(boolean enabled) { reposeReducedMotion.set(enabled); ShanhaiUiClientConfig.SPEC.save(); }
    public int personnelCeremonyPercent() {
        int percent = value(personnelCeremony);
        return percent < 0 ? personnelVolumePercent() : percent;
    }
    public void setPersonnelVolumePercent(int percent) { personnelVolume.set(percent); }
    public void setPersonnelBackgroundPercent(int percent) { personnelBackground.set(percent); }
    public void setPersonnelBlurPercent(int percent) { personnelBlur.set(percent); }
    public void setPersonnelHighlightPercent(int percent) { personnelHighlight.set(percent); }
    public void setObservatoryMusicPercent(int percent) { observatoryMusic.set(percent); }
    public void setObservatoryAmbiencePercent(int percent) { observatoryAmbience.set(percent); }
    public void setObservatoryFeedbackPercent(int percent) { observatoryFeedback.set(percent); }
    public void toggleObservatoryParallax() {
        observatoryParallax.set(!observatoryParallax());
        ShanhaiUiClientConfig.SPEC.save();
    }
    public void setPersonnelCeremonyPercent(int percent) { personnelCeremony.set(percent); }
    public boolean favoriteService(String id) { return value(favoriteServices).contains(id); }
    public List<? extends String> recentServices() { return value(recentServices); }

    public void toggleFavoriteService(String id) {
        var favorites = new ArrayList<String>(value(favoriteServices));
        if (!favorites.remove(id)) favorites.add(id);
        favoriteServices.set(List.copyOf(favorites));
        ShanhaiUiClientConfig.SPEC.save();
    }

    public void openRecentService(String id) {
        var recent = new ArrayList<String>(value(recentServices));
        if (!recent.isEmpty() && recent.getFirst().equals(id)) return;
        recent.remove(id);
        recent.addFirst(id);
        recentServices.set(recent.stream().limit(8).toList());
        ShanhaiUiClientConfig.SPEC.save();
    }
    public Motion motion() { return value(motion); }
    public boolean skeletonOpening() { return value(skeletonOpening); }
    public double skeletonProbability() { return value(skeletonProbability); }
    public float skeletonVolume() { return value(skeletonVolume) / 100f; }
    public boolean skeletonLowEffects() { return value(skeletonLowEffects); }
    public boolean skeletonSeenServer(String world) { return value(skeletonSeenServers).contains(world); }

    public void recordSkeletonServer(String world) {
        if (!ShanhaiUiClientConfig.SPEC.isLoaded() || skeletonSeenServer(world)) return;
        var seen = new ArrayList<String>(value(skeletonSeenServers));
        seen.add(world);
        skeletonSeenServers.set(List.copyOf(seen));
        ShanhaiUiClientConfig.SPEC.save();
    }
    public List<? extends String> clientRecords() { return value(clientRecords); }
    public int volumePercent() { return value(volume); }
    public int intervalSeconds() { return value(intervalSeconds); }
    public void setHumor(boolean value) { humor.set(value); }
    public void setAnnouncements(boolean value) { announcements.set(value); }
    public void setCare(boolean value) { care.set(value); }
    public void setInteractions(boolean value) { interactions.set(value); }
    public void setSounds(boolean value) { sounds.set(value); }
    public void setFullscreen(boolean value) { fullscreen.set(value); }
    public void setReplay(boolean value) { replay.set(value); }
    public void setIntervalSeconds(int value) { intervalSeconds.set(value); }
    public void setVolumePercent(int value) { volume.set(value); }
    public void setMinimumRarity(int value) { minimumRarity.set(value); }
    public void setMotion(Motion value) { motion.set(value); }

    public void setClientRecords(List<String> values) {
        if (!ShanhaiUiClientConfig.SPEC.isLoaded()) return;
        clientRecords.set(values);
        ShanhaiUiClientConfig.SPEC.save();
    }

    public void toggleCare() {
        care.set(!carePreference());
        ShanhaiUiClientConfig.SPEC.save();
    }

    public void toggleSounds() {
        sounds.set(!sounds());
        ShanhaiUiClientConfig.SPEC.save();
    }

    public void toggleInteractions() {
        interactions.set(!interactions());
        ShanhaiUiClientConfig.SPEC.save();
    }

    public void toggleRareInteractions() {
        rareInteractions.set(!rareInteractions());
        ShanhaiUiClientConfig.SPEC.save();
    }
}
