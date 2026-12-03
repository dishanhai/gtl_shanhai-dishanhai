package com.dishanhai.gt_shanhai.common.machine.structure;

import com.dishanhai.gt_shanhai.api.DShanhaiMBParser;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraft.resources.ResourceLocation;

public class BHCStructure {
    private static Block b(String id) { return ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id)); }
    private static final Block A=b("gtceu:high_power_casing"),B=b("gtlcore:dimensionally_transcendent_casing"),C=b("kubejs:dimensional_bridge_casing"),D=b("kubejs:dimensional_stability_casing"),E=b("gtlcore:dimension_injection_casing"),F=b("kubejs:spacetime_compression_field_generator"),G=b("gtlcore:molecular_casing"),J=b("kubejs:dimension_creation_casing"),K=b("kubejs:create_aggregatione_core"),L=b("gt_shanhai:active_neutron_casing"),M=b("gtlcore:create_casing");

    // A/H/I 都可挂载仓室 (INPUT_ENERGY + IMPORT/EXPORT ITEMS/FLUIDS)
    private static final TraceabilityPredicate CASING_A = Predicates.blocks(A)
        .or(Predicates.abilities(PartAbility.INPUT_ENERGY).setPreviewCount(1))
        .or(Predicates.abilities(PartAbility.IMPORT_ITEMS).setPreviewCount(1))
        .or(Predicates.abilities(PartAbility.EXPORT_ITEMS).setPreviewCount(1))
        .or(Predicates.abilities(PartAbility.IMPORT_FLUIDS).setPreviewCount(1))
        .or(Predicates.abilities(PartAbility.EXPORT_FLUIDS).setPreviewCount(1));

    public static BlockPattern createPattern(MultiblockMachineDefinition d) {
        return DShanhaiMBParser.parse(new ResourceLocation("gt_shanhai", "black_hole_containment_controller"), ch -> switch (ch) {
            case 'A' -> CASING_A;
            case 'B' -> Predicates.blocks(B); case 'C' -> Predicates.blocks(C);
            case 'D' -> Predicates.blocks(D); case 'E' -> Predicates.blocks(E);
            case 'F' -> Predicates.blocks(F); case 'G' -> Predicates.blocks(G);
            case 'H' -> CASING_A;  // 原硬编码 ME export buffer → 通用仓室位
            case 'I' -> CASING_A;  // 原硬编码 ME dual hatch → 通用仓室位
            case 'J' -> Predicates.blocks(J); case 'K' -> Predicates.blocks(K);
            case 'L' -> Predicates.blocks(L); case 'M' -> Predicates.blocks(M);
            case '~' -> Predicates.controller(Predicates.blocks(d.getBlock()));
            default -> Predicates.any();
        }, RelativeDirection.FRONT, RelativeDirection.RIGHT, RelativeDirection.UP);
    }
}
