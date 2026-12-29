package com.dishanhai.gt_shanhai.api.recipe;

import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaSurvey;
import com.dishanhai.gt_shanhai.common.recipe.AsteriaCollectionRecipes;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.dishanhai.gt_shanhai.integration.jei.ModuleCatalystSlotUI;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.gui.GuiTextures;
import com.gregtechceu.gtceu.api.recipe.GTRecipeType;
import com.gregtechceu.gtceu.common.data.GTRecipeTypes;
import com.gregtechceu.gtceu.common.data.GTSoundEntries;

import com.gtladd.gtladditions.common.modify.GTLAddSoundEntries;

import com.lowdragmc.lowdraglib.gui.texture.ProgressTexture;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

public class DShanhaiRecipeTypes {

    public static GTRecipeType STEAM_GENERATION;
    public static GTRecipeType AETHEROPHASIC_TRANSITION;
    public static GTRecipeType STELLAR_DECONSTRUCTION;
    public static GTRecipeType STELLAR_PLASMA_SPECTROSCOPY;
    public static GTRecipeType MILLENNIUM_GENERATION;
    public static GTRecipeType MILLENNIUM_SYNTHESIS;
    public static GTRecipeType ASTERIA_MINING;
    public static GTRecipeType ASTERIA_COLLECTION;
    public static GTRecipeType STELLAR_FOUNDRY;
    public static GTRecipeType STAR_LIFTING;
    public static GTRecipeType MILLENNIUM_ENGINEERING;

    public static GTRecipeType SPACETIME_DISTORTION;
    public static GTRecipeType GUIXU_MATTER_DECOMPRESSION;
    public static GTRecipeType GUIXU_ENERGY_EXTRACTION;
    public static GTRecipeType GUIXU_PARADIGM_SIMPLIFICATION;
    public static GTRecipeType KU_MING_YUAN_YANG;
    public static GTRecipeType PRIMORDIAL_POWER_GENERATOR;
    public static GTRecipeType PRIMORDIAL_MYRIAD_ASCENSION_TIER_2;
    public static GTRecipeType PRIMORDIAL_MYRIAD_ASCENSION_TIER_1;
    public static GTRecipeType PRIMORDIAL_BIOLOGICAL_CORE;
    public static GTRecipeType PRIMORDIAL_MATTER_RECOMBINATION;
    public static GTRecipeType PRIMORDIAL_CAUSAL_WEAVING;
    public static GTRecipeType PRIMORDIAL_SINGULARITY_INVERSION;
    public static GTRecipeType GRAVITATIONAL_WAVE_PRODUCTION;
    public static GTRecipeType GRAVITATIONAL_WAVE_CONSUMPTION;
    public static GTRecipeType VOICE_OF_THE_FACELESS;
    public static GTRecipeType SEVENTY_TWO_CHANGES;
    public static GTRecipeType CHAOS_CRAFTING;
    public static GTRecipeType NEBULA_SIPHONING;
    public static GTRecipeType TIANJIE_NAVIGATION;
    public static GTRecipeType TAIXU_SMELTING;
    public static GTRecipeType MATTER_AGGREGATION;
    public static GTRecipeType ZERO_POINT_CONVERSION;
    public static GTRecipeType PHOTON_SIPHON;
    public static GTRecipeType WORLDLINE_OSCILLATION_COLLECTION;
    public static GTRecipeType INTERSTELLAR_MATTER_ABSORPTION;
    public static GTRecipeType MATTER_FLOW_CONDENSATION;
    public static GTRecipeType PHOTON_SEPARATION;
    public static GTRecipeType MATTER_MODULE_CASTING;
    public static GTRecipeType MATTER_FORGING;
    public static GTRecipeType PRIMORDIAL_MATTER_DECONSTRUCTION;
    public static GTRecipeType PRIMORDIAL_DEEP_SPACE_EXTRACTION;
    public static GTRecipeType WL_BOARD_CIRCUIT_ASSEMBLY;
    public static GTRecipeType WL_BOARD_WAFER_ETCHING;
    public static GTRecipeType PRIMORDIAL_ENERGY_ABSORPTION;
    public static GTRecipeType PRIMORDIAL_STELLAR_REACTION;
    public static GTRecipeType WORLDLINE_PROBABILITY_CRACKING;
    public static GTRecipeType WORLDLINE_MATTER_RECURRENCE;
    public static GTRecipeType WORLDLINE_SAMPLING;
    public static GTRecipeType WORLDLINE_CUTTING;
    public static GTRecipeType HIGH_DIMENSIONAL_FRAGMENT_CUTTING;
    public static GTRecipeType NINE_INDUSTRIAL;  // 大明科技聚合类型
    public static GTRecipeType BLACK_HOLE_COMPRESSOR;           // 黑洞引力压缩
    public static GTRecipeType BLACK_HOLE_NEUTRONIUM_COMPRESSOR; // 黑洞中子态素压缩
    public static GTRecipeType BLACK_HOLE_EVENT_HORIZON_BLAST;   // 事件视界爆破
    public static GTRecipeType COIN_FORGE;                       // 原初铸币工厂
    public static GTRecipeType PROXY_EXECUTION;                   // 代理执行占位类型
    public static GTRecipeType PRIMORDIAL_REVERSE_ENTROPY_CONSTITUTION; // 原初逆熵构成
    public static final GTRecipeType[] NINE_INDUSTRIAL_MODES = new GTRecipeType[36]; // 36 水浒传模式显示类型
    private static final List<GTRecipeType> REGISTERED_TYPES = new ArrayList<>();

    private DShanhaiRecipeTypes() {}

    public static boolean isRegisteredByShanhai(GTRecipeType type) {
        return REGISTERED_TYPES.contains(type);
    }

    private static GTRecipeType register(String name, String category) {
        GTRecipeType type = GTRecipeTypes.register(name, category);
        REGISTERED_TYPES.add(type);
        return type;
    }

    private static String stellarChannel(CompoundTag data) {
        String channel = data.getString("channel");
        return channel.isEmpty() ? "" : Component.translatable(channel).getString();
    }

    public static void init() {
        // 山海：只有流體投入／產出，完全不要求 EU 能力或燃料。
        STEAM_GENERATION = register("steam_generation", "multiblock")
                .setMaxIOSize(0, 0, 1, 1).setEUIO(IO.NONE)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT);
        AETHEROPHASIC_TRANSITION = register("aetherophasic_transition", "multiblock")
                .setMaxIOSize(0, 0, 2, 1).setEUIO(IO.IN)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .addDataInfo(data -> data.contains("stage")
                        ? Component.translatable("gt_shanhai.aetherophasic_transition." + data.getString("stage")).getString()
                        : "");
        STELLAR_DECONSTRUCTION = register("stellar_deconstruction", "multiblock")
                .setMaxIOSize(2, 120, 2, 24).setEUIO(IO.IN)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .addDataInfo(DShanhaiRecipeTypes::stellarChannel);
        STELLAR_PLASMA_SPECTROSCOPY = register("stellar_plasma_spectroscopy", "multiblock")
                .setMaxIOSize(1, 0, 2, 35).setEUIO(IO.IN)
                .setIconSupplier(() -> DShanhaiMachines.STAR_LIFTER.asStack())
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .addDataInfo(DShanhaiRecipeTypes::stellarChannel);
        MILLENNIUM_GENERATION = register("millennium_generation", "multiblock")
                .setMaxIOSize(1, 0, 1, 0).setEUIO(IO.OUT)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT);
        MILLENNIUM_SYNTHESIS = register("millennium_synthesis", "multiblock")
                .setMaxIOSize(4, 4, 4, 4).setEUIO(IO.NONE)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT);
        ASTERIA_MINING = register("asteria_mining", "multiblock")
                .setMaxIOSize(1, 4, 2, 0).setEUIO(IO.IN)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setMaxTooltips(4) // Leave the last line to GT's voltage control.
                .addDataInfo(AsteriaSurvey::recipeInfo)
                .setSound(GTSoundEntries.MINER);
        ASTERIA_COLLECTION = register("asteria_collection", "multiblock")
                .setMaxIOSize(2, 6, 1, 0).setEUIO(IO.IN)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .addCustomRecipeLogic(AsteriaCollectionRecipes.FALLBACK)
                .setSound(GTSoundEntries.MINER);
        STELLAR_FOUNDRY = register("stellar_foundry", "multiblock")
                .setMaxIOSize(5, 1, 2, 0).setEUIO(IO.IN)
                .setIconSupplier(() -> DShanhaiMachines.STELLAR_FOUNDRY.asStack())
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSound(GTSoundEntries.ARC);
        STAR_LIFTING = register("star_lifting", "multiblock")
                .setMaxIOSize(16, 1, 4, 0).setEUIO(IO.IN)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setMaxTooltips(4);
        MILLENNIUM_ENGINEERING = register("millennium_engineering", "multiblock")
                .setMaxIOSize(16, 1, 4, 0).setEUIO(IO.IN)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setMaxTooltips(4);
        // 山海：歸墟三種專屬模式；具體配方與倍率消耗另行定義。
        GUIXU_MATTER_DECOMPRESSION = register("guixu_matter_decompression", "multiblock")
                .setMaxIOSize(9, 144, 4, 32).setEUIO(IO.IN)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT);
        GUIXU_ENERGY_EXTRACTION = register("guixu_energy_extraction", "multiblock")
                .setMaxIOSize(9, 144, 4, 32).setEUIO(IO.OUT)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT);
        GUIXU_PARADIGM_SIMPLIFICATION = register("guixu_paradigm_simplification", "multiblock")
                .setMaxIOSize(9, 144, 9, 32).setEUIO(IO.IN)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT);

        SPACETIME_DISTORTION = register("spacetime_distortion", "multiblock")
                .setMaxIOSize(9, 6, 6, 5)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        KU_MING_YUAN_YANG = register("kmyy", "multiblock")
                .setMaxIOSize(2, 1, 0, 0)
                .setEUIO(IO.OUT)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PRIMORDIAL_POWER_GENERATOR = register("primordial_power_generator", "multiblock")
                .setMaxIOSize(2, 2, 2, 2)
                .setEUIO(IO.OUT)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PRIMORDIAL_MYRIAD_ASCENSION_TIER_2 = register("primordial_myriad_ascension_tier_2", "multiblock")
                .setMaxIOSize(4, 0, 4, 0)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTSoundEntries.ARC);

        PRIMORDIAL_MYRIAD_ASCENSION_TIER_1 = register("primordial_myriad_ascension_tier_1", "multiblock")
                .setMaxIOSize(4, 0, 4, 0)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTSoundEntries.ARC);

        PRIMORDIAL_STELLAR_REACTION = register("primordial_stellar_reaction", "multiblock")
                .setMaxIOSize(5, 3, 5, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_FUSION, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSound(GTSoundEntries.ARC)
                .setOffsetVoltageText(true);

        // 原初生物演化协议两条配方：物品出 39 / 57，催化剂各占 1 个物品入。
        // 槽位与 assets/gtceu/ui/recipe_type/primordial_biological_core.rtui 一致。
        PRIMORDIAL_BIOLOGICAL_CORE = register("primordial_biological_core", "multiblock")
                .setMaxIOSize(1, 72, 3, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PRIMORDIAL_MATTER_RECOMBINATION = register("primordial_matter_recombination", "multiblock")
                .setMaxIOSize(12, 3, 6, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PRIMORDIAL_CAUSAL_WEAVING = register("primordial_causal_weaving", "multiblock")
                .setMaxIOSize(12, 3, 6, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PRIMORDIAL_SINGULARITY_INVERSION = register("primordial_singularity_inversion", "multiblock")
                .setMaxIOSize(12, 3, 6, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        GRAVITATIONAL_WAVE_PRODUCTION = register("gravitational_wave_production", "multiblock")
                .setMaxIOSize(2, 2, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        SEVENTY_TWO_CHANGES = register("seventy_two_changes", "single")
                .setMaxIOSize(1, 1, 0, 0)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        CHAOS_CRAFTING = register("chaos_crafting", "multiblock")
                .setMaxIOSize(24, 24, 12, 12)
                .setEUIO(IO.BOTH)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        NEBULA_SIPHONING = register("nebula_siphoning", "multiblock")
                .setMaxIOSize(6, 3, 6, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        TIANJIE_NAVIGATION = register("tianjie_navigation", "multiblock")
                .setMaxIOSize(6, 3, 6, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        GRAVITATIONAL_WAVE_CONSUMPTION = register("gravitational_wave_consumption", "multiblock")
                .setMaxIOSize(1, 0, 1, 0)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        VOICE_OF_THE_FACELESS = register("voice_of_the_faceless", "multiblock")
                .setMaxIOSize(1, 0, 1, 0).setEUIO(IO.IN).setMaxTooltips(6)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        TAIXU_SMELTING = register("taixu_smelting", "multiblock")
                .setMaxIOSize(2, 2, 1, 1)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        MATTER_AGGREGATION = register("matter_aggregation", "single")
                .setMaxIOSize(2, 2, 0, 0)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        ZERO_POINT_CONVERSION = register("zero_point_conversion", "single")
                .setMaxIOSize(2, 2, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PHOTON_SIPHON = register("photon_siphon", "single")
                .setMaxIOSize(4, 2, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        WORLDLINE_OSCILLATION_COLLECTION = register("worldline_oscillation_collection", "multiblock")
                .setMaxIOSize(2, 2, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        INTERSTELLAR_MATTER_ABSORPTION = register("interstellar_matter_absorption", "multiblock")
                .setMaxIOSize(2, 2, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        MATTER_FLOW_CONDENSATION = register("matter_flow_condensation", "multiblock")
                .setMaxIOSize(4, 2, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PRIMORDIAL_ENERGY_ABSORPTION = register("primordial_energy_absorption", "multiblock")
                .setMaxIOSize(1, 2, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PHOTON_SEPARATION = register("photon_separation", "multiblock")
                .setMaxIOSize(2, 4, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        MATTER_MODULE_CASTING = register("matter_module_casting", "multiblock")
                .setMaxIOSize(15, 6, 6, 6)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setHasResearchSlot(true)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        MATTER_FORGING = register("matter_forging", "multiblock")
                .setMaxIOSize(4, 2, 2, 2)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        PRIMORDIAL_MATTER_DECONSTRUCTION = register("primordial_matter_deconstruction", "multiblock")
                .setMaxIOSize(1, 103, 1, 16)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_HAMMER, ProgressTexture.FillDirection.UP_TO_DOWN)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        // 物品出 144、流体出 32。rtui 16 列 × 9 行物品、16 列 × 2 行流体，整页 298×240。
        // 流体槽下标必须小于这里的流体输出，否则 JEI 在第 8 格越界，这一类配方全部不注册。
        PRIMORDIAL_DEEP_SPACE_EXTRACTION = register("primordial_deep_space_extraction", "multiblock")
                .setMaxIOSize(2, 144, 0, 32)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        WL_BOARD_CIRCUIT_ASSEMBLY = register("wl_board_circuit_assembly", "multiblock")
                .setMaxIOSize(9, 3, 6, 4)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_CIRCUIT, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.CIRCUIT_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.CIRCUIT_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        WL_BOARD_WAFER_ETCHING = register("wl_board_wafer_etching", "multiblock")
                .setMaxIOSize(6, 3, 4, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_CIRCUIT, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, false, GuiTextures.CIRCUIT_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        // ========== 世线裂解枢纽 ==========
        WORLDLINE_PROBABILITY_CRACKING = register("worldline_probability_cracking", "multiblock")
                .setMaxIOSize(6, 9, 4, 4)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        WORLDLINE_MATTER_RECURRENCE = register("worldline_matter_recurrence", "multiblock")
                .setMaxIOSize(9, 6, 6, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        WORLDLINE_SAMPLING = register("worldline_sampling", "multiblock")
                .setMaxIOSize(3, 12, 3, 6)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        // ========== 原初世线切割核心 ==========
        WORLDLINE_CUTTING = register("worldline_cutting", "multiblock")
                .setMaxIOSize(6, 6, 4, 4)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        HIGH_DIMENSIONAL_FRAGMENT_CUTTING = register("high_dimensional_fragment_cutting", "multiblock")
                .setMaxIOSize(4, 9, 2, 4)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        BLACK_HOLE_COMPRESSOR = register("black_hole_compressor", "multiblock")
                .setMaxIOSize(9, 6, 6, 5)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_COMPRESS, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        BLACK_HOLE_NEUTRONIUM_COMPRESSOR = register("black_hole_neutronium_compressor", "multiblock")
                .setMaxIOSize(9, 6, 6, 5)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_COMPRESS, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        BLACK_HOLE_EVENT_HORIZON_BLAST = register("black_hole_event_horizon_blast", "multiblock")
                .setMaxIOSize(3, 9, 3, 6)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_FUSION, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        NINE_INDUSTRIAL = register("nine_industrial", "multiblock")
                .setMaxIOSize(24, 24, 12, 12)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        // 36 水浒传模式显示类型 — 仅用于 Jade 机器模式展示，翻译名在 zh_cn.json
        for (int i = 0; i < 36; i++) {
            NINE_INDUSTRIAL_MODES[i] = GTRecipeTypes.register("nine_industrial_mode_" + i, "multiblock")
                    .setMaxIOSize(1, 1, 0, 0)
                    .setEUIO(IO.IN)
                    .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                    .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());
        }

        // ========== 原初铸币工厂 ==========
        COIN_FORGE = register("coin_forge", "multiblock")
                .setMaxIOSize(9, 6, 6, 3)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(false, false, false, GuiTextures.DUST_OVERLAY)
                .setSlotOverlay(true, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        if (DShanhaiConfig.isCoinForgeDisabled()) {
            COIN_FORGE.setXEIVisible(false);
        }

        PROXY_EXECUTION = register("proxy_execution", "multiblock")
                .setMaxIOSize(0, 0, 0, 0)
                .setEUIO(IO.IN)
                .setMaxTooltips(1)
                .setProgressBar(GuiTextures.PROGRESS_BAR_ARROW, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSound(GTLAddSoundEntries.INSTANCE.getFORGE_OF_THE_ANTICHRIST());

        // 1 流体入 / 1 物品出。分子解构是 1 粉 → 144mb，这里是反过来的槽位。
        PRIMORDIAL_REVERSE_ENTROPY_CONSTITUTION = register("primordial_reverse_entropy_constitution", "multiblock")
                .setMaxIOSize(0, 1, 1, 0)
                .setEUIO(IO.IN)
                .setMaxTooltips(4)
                .setProgressBar(GuiTextures.PROGRESS_BAR_COMPRESS, ProgressTexture.FillDirection.LEFT_TO_RIGHT)
                .setSlotOverlay(false, false, true, GuiTextures.FLUID_SLOT)
                .setSlotOverlay(true, false, false, GuiTextures.DUST_OVERLAY)
                .setSound(GTSoundEntries.ARC);

        for (GTRecipeType type : REGISTERED_TYPES) {
            ModuleCatalystSlotUI.install(type);
        }
    }
}
