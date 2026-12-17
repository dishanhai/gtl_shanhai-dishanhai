package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.api.recipe.DShanhaiRecipeTypes;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand;
import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialIdentity;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.api.registry.GTRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** Registration uses the actual GTCEu recipe category ID shared by JEI and GTRecipeWidget. */
public record EngineeringRecipeTheme(int scene, String archive, @Nullable Brand brand, Component classification,
                                     boolean offersWhiteModel) {
    public static final String TEXT = "gt_shanhai.engineering.recipe.";
    public static final int MILLENNIUM_GENERATION = 8, MILLENNIUM_SYNTHESIS = 9;
    private static final Map<ResourceLocation, EngineeringRecipeTheme> THEMES = new HashMap<>();

    private static final EngineeringRecipeTheme HARVEST = theme(0, "UUHI-STC-001", BrandRegistry.STELLAR, "harvest", false);
    private static final EngineeringRecipeTheme DECONSTRUCTION = theme(1, "UUHI-STC-014", BrandRegistry.STELLAR, "deconstruction", false);
    private static final EngineeringRecipeTheme CONTAINMENT = theme(2, "UUHI-SGE-002", BrandRegistry.HORIZON, "kerr", false);
    private static final EngineeringRecipeTheme WHITE = theme(3, "UUHI-WHE-001", BrandRegistry.HORIZON, "white", true);
    public static final EngineeringRecipeTheme PRIMORDIAL = new EngineeringRecipeTheme(4,
            PrimordialIdentity.ARCHIVE, BrandRegistry.IMAGINATION, PrimordialIdentity.text("protocol.5"), false);

    public static void install() {
        register(HARVEST, DShanhaiRecipeTypes.STAR_LIFTING);
        register(DECONSTRUCTION, DShanhaiRecipeTypes.STELLAR_DECONSTRUCTION);
        registerMillennium(MILLENNIUM_GENERATION, DShanhaiRecipeTypes.MILLENNIUM_GENERATION);
        registerMillennium(MILLENNIUM_SYNTHESIS, DShanhaiRecipeTypes.MILLENNIUM_SYNTHESIS);
        registerGuixu(5, DShanhaiRecipeTypes.GUIXU_MATTER_DECOMPRESSION, "matter");
        registerGuixu(6, DShanhaiRecipeTypes.GUIXU_ENERGY_EXTRACTION, "energy");
        registerGuixu(7, DShanhaiRecipeTypes.GUIXU_PARADIGM_SIMPLIFICATION, "paradigm");
        registerGuixu(7, DShanhaiRecipeTypes.MILLENNIUM_ENGINEERING, "millennium");
        register(CONTAINMENT, DShanhaiRecipeTypes.BLACK_HOLE_COMPRESSOR,
                DShanhaiRecipeTypes.BLACK_HOLE_NEUTRONIUM_COMPRESSOR, DShanhaiRecipeTypes.BLACK_HOLE_EVENT_HORIZON_BLAST);
        Map<ResourceLocation, Set<Brand>> owners = new HashMap<>();
        for (var definition : GTRegistries.MACHINES.values()) {
            var brand = BrandRegistry.forMachine(definition.getId());
            if (brand == null || definition.getRecipeTypes() == null) continue;
            for (var type : definition.getRecipeTypes()) {
                if (DShanhaiRecipeTypes.isRegisteredByShanhai(type)) {
                    owners.computeIfAbsent(type.registryName, ignored -> new HashSet<>()).add(brand);
                    if (brand == BrandRegistry.IMAGINATION) THEMES.putIfAbsent(type.registryName, PRIMORDIAL);
                }
            }
        }
        BrandRegistry.bindRecipeOwners(owners);
    }

    public static void register(EngineeringRecipeTheme theme, GTRecipeType... types) {
        for (var type : types) THEMES.put(type.registryName, theme);
    }

    public static EngineeringRecipeTheme forType(ResourceLocation id) { return THEMES.get(id); }

    public static EngineeringRecipeTheme forType(GTRecipeType type) { return forType(type.registryName); }

    private static void registerMillennium(int scene, GTRecipeType type) {
        register(millennium(scene, type.registryName), type);
    }

    static EngineeringRecipeTheme millennium(int scene, ResourceLocation type) {
        // No department or archive number has been assigned to this device.
        return new EngineeringRecipeTheme(scene, type.toString(), null,
                Component.translatable("block.gt_shanhai.millennium_stars"), false);
    }

    public boolean millennium() { return isMillennium(scene); }

    public int accent() {
        return scene == MILLENNIUM_GENERATION ? 0xffce84 : 0x89deff;
    }

    static boolean isMillennium(int scene) {
        return scene == MILLENNIUM_GENERATION || scene == MILLENNIUM_SYNTHESIS;
    }

    private static void registerGuixu(int scene, GTRecipeType type, String process) {
        var archive = java.util.Objects.requireNonNull(EngineeringCatalog.recipeArchive(type.registryName));
        register(new EngineeringRecipeTheme(scene, archive.getId(), BrandRegistry.HORIZON,
                Component.translatable("gt_shanhai.guixu.archive.recipe." + process), true), type);
    }

    public EngineeringRecipeTheme model(boolean white) { return white && offersWhiteModel ? WHITE : this; }

    public Component division() { return brand == null ? classification : brand.label(); }

    private static EngineeringRecipeTheme theme(int scene, String archive, Brand brand, String classification,
                                                boolean offersWhiteModel) {
        return new EngineeringRecipeTheme(scene, archive, brand,
                Component.translatable(TEXT + "class." + classification), offersWhiteModel);
    }
}
