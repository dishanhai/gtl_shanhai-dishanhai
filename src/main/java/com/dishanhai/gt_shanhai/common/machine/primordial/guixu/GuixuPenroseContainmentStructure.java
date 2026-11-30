package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

// Author: dishanhai
import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialStructureTemplates;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.FactoryBlockPattern;
import com.gregtechceu.gtceu.api.pattern.Predicates;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * 山海：歸墟彭羅斯黑洞遏制場的結構，沿用原初模組的 7×7×13 版型。
 *
 * <p>共享 GTBSS 布局，每台子机使用独立的图案构建器绑定自己的谓词。
 *
 * <pre>
 *   B 外圈殼（36）   中空機械方塊，可換倉室
 *   D 內環（21）     遏制場發生器
 *   E 束流軸臂（25） 粒子束導向管道機械方塊
 *   F 核心列（5）    遏制場發生器
 *   G 軸端（1）      粒子束導向管道機械方塊
 * </pre>
 */
public final class GuixuPenroseContainmentStructure {

    public static final String HOLLOW_CASING = "kubejs:hollow_casing";
    public static final String FIELD_GENERATOR = "kubejs:containment_field_generator";
    public static final String BEAM_PIPE = "dishanhai:particle_beam_guidance_pipe_casing";

    private GuixuPenroseContainmentStructure() {}

    public static BlockPattern createPattern(MultiblockMachineDefinition definition) {
        return createPattern(definition, false);
    }

    public static BlockPattern createKerrPattern(MultiblockMachineDefinition definition) {
        return createPattern(definition, true);
    }

    public static BlockPattern createStarLiftingPattern(MultiblockMachineDefinition definition) {
        return createPattern(definition, false);
    }

    private static BlockPattern createPattern(MultiblockMachineDefinition definition, boolean kerr) {
        FactoryBlockPattern pattern = PrimordialStructureTemplates.modulePattern();
        var generator = Predicates.blocks(requireBlock(FIELD_GENERATOR));
        var beamPipe = Predicates.blocks(requireBlock(BEAM_PIPE));
        var shell = Predicates.blocks(appearanceBlock())
                .or(Predicates.abilities(PartAbility.IMPORT_ITEMS).setPreviewCount(1))
                .or(Predicates.abilities(PartAbility.EXPORT_ITEMS).setPreviewCount(1));
        if (!kerr) {
            shell = shell.or(Predicates.abilities(PartAbility.IMPORT_FLUIDS).setPreviewCount(1))
                    .or(Predicates.abilities(PartAbility.EXPORT_FLUIDS).setPreviewCount(1));
        }
        return pattern
                .where('B', shell)
                .where('D', generator)
                .where('E', beamPipe)
                .where('F', generator)
                .where('G', beamPipe)
                .where('~', Predicates.controller(Predicates.blocks(definition.getBlock())))
                .build();
    }

    public static Block appearanceBlock() {
        return requireBlock(HOLLOW_CASING);
    }

    /** 按 id 取方塊；取不到就拋（帶 id），絕不返回 null。 */
    private static Block requireBlock(String id) {
        ResourceLocation rl = ResourceLocation.tryParse(id);
        Block block = rl == null ? null : ForgeRegistries.BLOCKS.getValue(rl);
        if (block == null || block == net.minecraft.world.level.block.Blocks.AIR) {
            throw new IllegalStateException("[SHANHAI-CONTAINMENT] 注册表里没有方块 " + id);
        }
        return block;
    }
}
