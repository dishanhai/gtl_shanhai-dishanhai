package com.dishanhai.gt_shanhai.common.machine.foundry;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.DShanhaiMBParser;
import com.dishanhai.gt_shanhai.api.structure.GTStructure;
import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.google.gson.JsonObject;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** The GT matcher and the formed model use the same north-facing Builder grid. */
public final class StellarFoundryStructure {
    public static final GTStructure GRID = GTStructureResources.load(
            new ResourceLocation(GTDishanhaiMod.MOD_ID, StellarFoundryMachine.ID));
    private static final JsonObject LAYOUT = GRID.metadata();
    static final int SECTORS = LAYOUT.getAsJsonArray("azimuth").size();
    public static final BlockPos CONTROLLER = point("controller");
    public static final BlockPos CENTER = point("center").subtract(CONTROLLER);
    public static final float RADIUS = LAYOUT.get("radius").getAsFloat();
    public static final List<Chamber> CHAMBERS = chambers();

    private StellarFoundryStructure() {}

    public record Chamber(float azimuth, float latitude, float distance, float width, float length) {}

    private static BlockPos point(String key) {
        var point = LAYOUT.getAsJsonArray(key);
        return new BlockPos(point.get(0).getAsInt(), point.get(1).getAsInt(), point.get(2).getAsInt());
    }

    private static List<Chamber> chambers() {
        var chambers = new ArrayList<Chamber>();
        for (var row : LAYOUT.getAsJsonArray("banks")) {
            var bank = row.getAsJsonArray();
            for (var angle : LAYOUT.getAsJsonArray("azimuth")) {
                chambers.add(new Chamber(angle.getAsFloat(), bank.get(0).getAsFloat(), bank.get(1).getAsFloat(),
                        bank.get(2).getAsFloat(), bank.get(3).getAsFloat()));
            }
        }
        return List.copyOf(chambers);
    }

    static BlockPattern pattern(MultiblockMachineDefinition definition) {
        return DShanhaiMBParser.parseArray(GRID.aisles(), symbol -> switch (symbol) {
            case 'X' -> Predicates.controller(Predicates.blocks(definition.getBlock()));
            case '.' -> Predicates.air();
            case 'H' -> casing(symbol)
                    .or(Predicates.abilities(PartAbility.IMPORT_ITEMS).setMinGlobalLimited(1))
                    .or(Predicates.abilities(PartAbility.EXPORT_ITEMS).setMinGlobalLimited(1))
                    .or(Predicates.abilities(PartAbility.IMPORT_FLUIDS).setMinGlobalLimited(1).setPreviewCount(2))
                    .or(Predicates.abilities(PartAbility.INPUT_ENERGY).setMinGlobalLimited(1))
                    .or(Predicates.autoAbilities(true, false, false));
            default -> casing(symbol);
        }, RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK);
    }

    /** Resolve identities on the client thread. No world reads or GT registry calls in terrain workers. */
    public static Set<Block> modelBlocks(char symbol, Block controller) {
        if (symbol == 'X') return Set.of(controller);
        var casing = block(symbol);
        if (symbol != 'H') return Set.of(casing);
        var ports = new HashSet<Block>();
        ports.add(casing);
        for (var ability : List.of(PartAbility.IMPORT_ITEMS, PartAbility.EXPORT_ITEMS, PartAbility.IMPORT_FLUIDS,
                PartAbility.INPUT_ENERGY, PartAbility.MAINTENANCE)) ports.addAll(ability.getAllBlocks());
        return ports;
    }

    private static TraceabilityPredicate casing(char symbol) {
        return Predicates.blocks(block(symbol));
    }

    private static Block block(char symbol) {
        var entry = LAYOUT.getAsJsonObject("palette").getAsJsonObject(String.valueOf(symbol));
        var id = new ResourceLocation(entry.get("Name").getAsString());
        if (!ForgeRegistries.BLOCKS.containsKey(id)) {
            throw new IllegalStateException("Missing Stellar Foundry block " + id);
        }
        return ForgeRegistries.BLOCKS.getValue(id);
    }
}
