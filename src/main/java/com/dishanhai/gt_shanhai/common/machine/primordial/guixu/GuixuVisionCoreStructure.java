package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import com.dishanhai.gt_shanhai.api.structure.GTStructure;
import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineStructure;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.FactoryBlockPattern;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import static com.dishanhai.gt_shanhai.GTDishanhaiMod.MOD_ID;

/**
 * 归墟视界枢核从山海 GTBSS 布局生成 GTCEu 成型图案。
 * 匹配、湮灭与闪电采样共用原始 GT 轴序 [aisle][row][col]。
 */
public final class GuixuVisionCoreStructure {

    private GuixuVisionCoreStructure() {}

    private static final class Layout {
        private static final GTStructure INSTANCE = GTStructureResources.load(
                new ResourceLocation(MOD_ID, GuixuVisionCoreMachines.ID));
    }

    public static GTStructure layout() {
        return Layout.INSTANCE;
    }

    /** 山海：結構符號保持原位，材料採用深藍機殼、黑色骨架及能量節點配色。 */
    public static final String[][] SYMBOL_BLOCKS = {
            {"A", "gtlcore:molecular_casing"},
            {"B", "gtlcore:space_elevator_mechanical_casing"},
            {"C", "kubejs:hollow_casing"},
            {"D", "kubejs:high_strength_concrete"},
            {"E", "gtceu:high_power_casing"},
            {"F", "kubejs:containment_field_generator"},
            {"G", "gtlcore:power_module_4"},
            {"H", "gtlcore:hyper_mechanical_casing"},
            {"I", "kubejs:restraint_device"},
            {"J", "gtceu:fusion_glass"},
            {"N", "gtlcore:molecular_casing"},
            {"P", "gtlcore:molecular_casing"},
            {"Q", "gtlcore:molecular_casing"},
            {"T", "gtceu:bronze_machine_casing"},
            {"S", "gtceu:industrial_steam_casing"},
    };

    /**
     * 外环桁架带 / 站体机壳的符号 —— <b>本机唯一的"仓室贴附点"</b>。
     *
     * <p>第二轮的<b>能量双仓</b>就挂在这个符号上（见 {@link #ringBandPredicate()}）：
     * 结构同时接受<b>能源仓</b>（{@code PartAbility.INPUT_ENERGY}）与
     * <b>动力仓</b>（{@code PartAbility.OUTPUT_ENERGY}）。
     */
    public static final char RING_BAND = 'A';

    /** 模块槽符号（24 个）。 */
    public static final char MODULE_SLOT = 'M';
    public static final char MODULE_SLOT_FILLED = 'N';
    public static final char MODULE_CAVITY_FILLED = 'P';
    public static final char CAVITY_MOUTH_FILLED = 'Q';
    public static final char MODULE_SHELL_BRONZE = 'T';
    public static final char MODULE_SHELL_STEAM = 'S';
    /** 控制器符号（恰好 1 个）。 */
    public static final char CONTROLLER = '~';

    /** 外观方块（JEI 预览 / 破坏时用的外壳）：外环桁架带。 */
    public static final String APPEARANCE_BLOCK = "gtlcore:molecular_casing";

    /**
     * 建图案。**首次结构检查 / JEI 预览时才会被调用**（那时注册表早已冻结，方块句柄取得到）。
     *
     * @throws IllegalStateException 任一方块 id 在注册表里查不到（宁可加载期炸，也不要"图案恒不成立且无日志"）
     */
    public static BlockPattern createPattern(MultiblockMachineDefinition definition) {
        var directions = patternDirections();
        final FactoryBlockPattern pattern = FactoryBlockPattern.start(directions[0], directions[1], directions[2]);
        var layout = layout();
        for (int aisle = 0; aisle < layout.depth(); aisle++) {
            pattern.aisle(layout.aisle(aisle));
        }
        for (String[] entry : SYMBOL_BLOCKS) {
            final char symbol = entry[0].charAt(0);
            if (symbol == MODULE_SLOT_FILLED || symbol == MODULE_CAVITY_FILLED
                    || symbol == CAVITY_MOUTH_FILLED || symbol == MODULE_SHELL_BRONZE
                    || symbol == MODULE_SHELL_STEAM) continue;
            // 'A' 是唯一的倉室貼附點：分子機械方塊允許被能源倉／動力倉替換。
            pattern.where(symbol, symbol == RING_BAND
                    ? ringBandPredicate()
                    : Predicates.blocks(requireBlock(entry[1])));
        }
        pattern.where(MODULE_SLOT, moduleSlotPredicate());
        pattern.where(MODULE_SLOT_FILLED, filledModuleSlotPredicate());
        // 來源新增的模組腔體與外殼只提供預覽；實際模組獨立檢查自己的結構。
        pattern.where(MODULE_CAVITY_FILLED, Predicates.air().or(Predicates.any()));
        pattern.where(CAVITY_MOUTH_FILLED, Predicates.blocks(appearanceBlock()).or(Predicates.any()));
        pattern.where(MODULE_SHELL_BRONZE,
                Predicates.blocks(requireBlock("gtceu:bronze_machine_casing")).or(Predicates.any()));
        pattern.where(MODULE_SHELL_STEAM,
                Predicates.blocks(requireBlock("gtceu:industrial_steam_casing")).or(Predicates.any()));
        pattern.where(CONTROLLER, Predicates.controller(Predicates.blocks(definition.getBlock())));
        return pattern.build();
    }

    /** 山海：水平雙軸一起轉向，主機後殼朝環心，保持原結構手性及高度。 */
    static RelativeDirection[] patternDirections() {
        return new RelativeDirection[]{RelativeDirection.RIGHT, RelativeDirection.DOWN, RelativeDirection.FRONT};
    }

    /**
     * 'A' 的謂詞 = {@code gtlcore:molecular_casing} ∪ <b>能源倉</b> ∪ <b>動力倉</b>。
     *
     * <p>为什么要两种电仓（用户交办原话「结构同时收能源仓与动力仓」）：
     * <ul>
     *   <li><b>能源仓</b>（{@code INPUT_ENERGY}）—— 机器吃电的那一侧（本机做配方用）；</li>
     *   <li><b>动力仓</b>（{@code OUTPUT_ENERGY}）—— 机器往外送电的那一侧
     *       （阶段 3 的「视界能流抽取」要用；本阶段先让结构收得下、装得上）。</li>
     * </ul>
     * 两侧的存量在抬头里<b>分两行</b>画（{@link GuixuVisionCoreMachine#addDisplayText}），
     * 机器等级不卡（沿用 {@code PrimordialOmegaEngineMachine#getMaxVoltage()} = {@code Long.MAX_VALUE}）。
     *
     * <p>山海：專屬模式另接受物品／流體進出料倉，沿用原生 capability 聚合及 ME 倉能力。
     */
    public static TraceabilityPredicate ringBandPredicate() {
        TraceabilityPredicate predicate = Predicates.blocks(appearanceBlock())
                .or(Predicates.abilities(PartAbility.INPUT_ENERGY).setPreviewCount(1))
                .or(Predicates.abilities(PartAbility.OUTPUT_ENERGY).setPreviewCount(1))
                .or(Predicates.abilities(PartAbility.IMPORT_ITEMS).setPreviewCount(1))
                .or(Predicates.abilities(PartAbility.EXPORT_ITEMS).setPreviewCount(1))
                .or(Predicates.abilities(PartAbility.IMPORT_FLUIDS).setPreviewCount(1))
                .or(Predicates.abilities(PartAbility.EXPORT_FLUIDS).setPreviewCount(1));
        // 山海：部分樣板總成沒有宣告 IO 能力，依來源清單額外接受已註冊方塊。
        for (String id : EXTRA_PART_BLOCK_IDS) {
            ResourceLocation key = ResourceLocation.tryParse(id);
            if (key != null && ForgeRegistries.BLOCKS.containsKey(key)) {
                predicate = predicate.or(Predicates.blocks(ForgeRegistries.BLOCKS.getValue(key)));
            }
        }
        return predicate;
    }

    public static final String[] EXTRA_PART_BLOCK_IDS = {
            "gtceu:me_pattern_buffer",
            "gtladditions:me_super_pattern_buffer",
            "gtceu:me_wildcard_pattern_buffer",
            // master 中星律樣板總成的實際 ID，並非來源的 stellar_sample_assembler。
            "gt_shanhai:recipe_type_pattern_buffer"
    };

    /** 外观方块句柄（注册期惰性取）。 */
    public static Block appearanceBlock() {
        return requireBlock(APPEARANCE_BLOCK);
    }

    /** 山海：閃電採樣沿用結構候選，包含外環合法 IO 倉，避免把附近任意實心方塊當作錨點。 */
    public static java.util.Set<Block> previewBlocks(char symbol) {
        TraceabilityPredicate predicate = null;
        if (symbol == RING_BAND) predicate = ringBandPredicate();
        else if (symbol == CONTROLLER) {
            var definition = GuixuVisionCoreMachines.guixuVisionCore();
            if (definition != null) return java.util.Set.of(definition.getBlock());
        } else for (String[] entry : SYMBOL_BLOCKS) {
            if (entry[0].charAt(0) == symbol) {
                predicate = Predicates.blocks(requireBlock(entry[1]));
                break;
            }
        }
        if (predicate == null) return java.util.Set.of();
        var result = new java.util.HashSet<Block>();
        for (var candidate : predicate.common) {
            if (candidate.candidates == null) continue;
            for (var info : candidate.candidates.get()) result.add(info.getBlockState().getBlock());
        }
        return result;
    }

    /**
     * 模块槽谓词 = <b>空气 ∪ 全部模块控制器方块</b>。
     *
     * <p>为什么含空气：本阶段要让"空槽的主机"也能成型（进游戏的 30 秒判据就是"放下去能不能成型"）。
     * 插上模块之后那一格变成模块控制器方块 ⇒ 同样合法；模块本体（7×7×13）在图案里是空格（任意），
     * 不参与匹配。
     *
     * <p>模块方块表为空 ⇒ 直接抛（与 {@code ShanhaiMachines#moduleSlotPredicate()} 同一条纪律：
     * 绝不放行成"谓词只认空气"那种静默失败）。
     */
    public static TraceabilityPredicate moduleSlotPredicate() {
        return moduleSlotPredicate(false);
    }

    public static TraceabilityPredicate filledModuleSlotPredicate() {
        return moduleSlotPredicate(true);
    }

    private static TraceabilityPredicate moduleSlotPredicate(boolean filled) {
        final java.util.List<Block> moduleBlocks = PrimordialOmegaEngineStructure.allModuleBlocks();
        if (moduleBlocks.isEmpty()) {
            throw new IllegalStateException("[SHANHAI-HOST] 模块方块表为空，拒绝生成 M 谓词："
                    + "那会让装了模块的主机结构恒不成型，且不抛异常、不打日志。"
                    + "请确认 DShanhaiMachines 的模组注册已完成。");
        }
        TraceabilityPredicate casing = Predicates.blocks(appearanceBlock());
        TraceabilityPredicate predicate = filled ? casing.or(Predicates.air()) : Predicates.air().or(casing);
        for (Block block : moduleBlocks) {
            predicate = predicate.or(Predicates.blocks(block));
        }
        return predicate.or(Predicates.blocks(
                requireBlock("gt_shanhai:" + GuixuVisionCoreMachines.KERR_ID),
                requireBlock("gt_shanhai:" + GuixuVisionCoreMachines.STAR_LIFTING_ID),
                requireBlock("gt_shanhai:" + GuixuVisionCoreMachines.MILLENNIUM_ID)));
    }

    /** 按 id 取方块；取不到就抛（带 id），绝不返回 null。 */
    private static Block requireBlock(String id) {
        final ResourceLocation rl = ResourceLocation.tryParse(id);
        if (rl == null) {
            throw new IllegalStateException("[SHANHAI-HOST] 方块 id 不合法：" + id);
        }
        final Block block = ForgeRegistries.BLOCKS.getValue(rl);
        if (block == null) {
            throw new IllegalStateException("[SHANHAI-HOST] 注册表里没有方块 " + id
                    + " —— 结构图案的符号表与造型调色板不一致，或该 mod 缺失。");
        }
        return block;
    }
}
