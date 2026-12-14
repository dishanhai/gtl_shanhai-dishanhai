package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.IMachineBlock;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.capability.recipe.IO;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.multiblock.PartAbility;
import com.gregtechceu.gtceu.api.registry.registrate.MachineBuilder;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.gregtechceu.gtceu.common.machine.multiblock.part.EnergyHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.ItemBusPartMachine;
import com.gregtechceu.gtceu.common.machine.multiblock.part.OpticalComputationHatchMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.Block;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.function.Function;

/** The blueprint supplies a suggested layout. All eight sockets accept the same parts. */
public final class MillenniumControlPanel {
    private MillenniumControlPanel() {}

    public static Map<Character, MachineDefinition> register() {
        return Map.of(
                'K', bus("input_bus", IO.IN),
                'L', port("dynamo", GTValues.UEV, holder -> new EnergyHatchPartMachine(holder, GTValues.UEV, IO.OUT, 2) {
                    @Override public boolean replacePartModelWhenFormed() { return false; }
                }),
                'M', bus("output_bus", IO.OUT),
                'N', fluid("fuel_hatch", GTValues.UV, IO.IN),
                'O', fluid("product_hatch", GTValues.IV, IO.OUT),
                'P', port("transmitter", GTValues.IV, holder -> new OpticalComputationHatchMachine(holder, true) {
                    @Override public boolean replacePartModelWhenFormed() { return false; }
                }),
                'Q', fluid("reagent_hatch", GTValues.IV, IO.IN));
    }

    // Resolve capabilities after block registration. A dual hatch keeps all its GT handlers;
    // the first matching role only selects its panel artwork.
    private static final class Sockets {
        static final Map<Block, Character> ROLES = new LinkedHashMap<>();

        static {
            DShanhaiMachines.MILLENNIUM_PORTS.forEach((role, machine) -> ROLES.put(machine.getBlock(), role));
            include('L', PartAbility.OUTPUT_ENERGY, PartAbility.SUBSTATION_OUTPUT_ENERGY, PartAbility.OUTPUT_LASER);
            include('K', PartAbility.IMPORT_ITEMS);
            include('M', PartAbility.EXPORT_ITEMS);
            include('N', PartAbility.IMPORT_FLUIDS);
            include('O', PartAbility.EXPORT_FLUIDS);
        }

        private static void include(char role, PartAbility... abilities) {
            for (var ability : abilities) {
                for (var block : ability.getAllBlocks()) {
                    if (!(block instanceof IMachineBlock machine)) continue;
                    var part = machine.getDefinition();
                    if (borrowedAbility(part)) continue;
                    // Both input illustrations accept the same fluids. Keep the UV fuel/IV feed
                    // distinction of the blueprint when a player moves either hatch.
                    ROLES.putIfAbsent(block, role == 'N' && part.getTier() < GTValues.UV ? 'Q' : role);
                }
            }
        }

        // These registrations allow placement on other controllers. The hub, disk slots
        // and EnhancedCore link endpoints cannot handle this machine's recipe IO.
        private static boolean borrowedAbility(MachineDefinition part) {
            if (part == DShanhaiMachines.MAINTENANCE_HATCH || part == DShanhaiMachines.RECIPE_THREAD_HATCH
                    || part == DShanhaiMachines.COSMIC_CLEAN_GRAVITY_MAINTENANCE_HATCH
                    || part == DShanhaiMachines.ME_DISK_HATCH
                    || Arrays.asList(DShanhaiMachines.OVERCLOCK_HATCH).contains(part)) return true;
            var id = part.getId();
            return id.getNamespace().equals("gtl_enhancedcore")
                    && (id.getPath().equals("galaxy_connection_source_hatch")
                    || id.getPath().equals("galaxy_connection_target_hatch"));
        }
    }

    static Block suggested(char socket) {
        var machine = switch (socket) {
            case 'K' -> GTMachines.ITEM_IMPORT_BUS[GTValues.IV];
            case 'L' -> GTMachines.ENERGY_OUTPUT_HATCH[GTValues.UEV];
            case 'M' -> GTMachines.ITEM_EXPORT_BUS[GTValues.IV];
            case 'N' -> GTMachines.FLUID_IMPORT_HATCH[GTValues.UV];
            case 'O' -> GTMachines.FLUID_EXPORT_HATCH[GTValues.IV];
            case 'P' -> DShanhaiMachines.MILLENNIUM_PORTS.get('P');
            case 'Q' -> GTMachines.FLUID_IMPORT_HATCH[GTValues.IV];
            default -> throw new IllegalArgumentException("Unknown socket " + socket);
        };
        // GT may be running without its optional high-tier dynamo.
        return machine != null && Sockets.ROLES.containsKey(machine.getBlock())
                ? machine.getBlock() : DShanhaiMachines.MILLENNIUM_PORTS.get(socket).getBlock();
    }

    static Block[] candidates(char socket) {
        // GT's creative terminal uses the first non-empty candidate. This never restricts admission.
        var blocks = new LinkedHashSet<Block>();
        blocks.add(suggested(socket));
        blocks.add(DShanhaiBlocks.MILLENNIUM_DOCK.get());
        blocks.addAll(Sockets.ROLES.keySet());
        return blocks.toArray(Block[]::new);
    }

    static boolean accepts(Block block) {
        return block == DShanhaiBlocks.MILLENNIUM_DOCK.get() || Sockets.ROLES.containsKey(block);
    }

    /** Call only for a part linked to this formed controller. No block or machine is replaced. */
    public static @Nullable MachineDefinition skinFor(Block block, MillenniumControllerMachine controller, BlockPos partPos) {
        char socket = MillenniumStructure.symbolAt(controller.getPos(), controller.getFrontFacing(), partPos);
        Character role = Sockets.ROLES.get(block);
        if (role == null) return null;
        return DShanhaiMachines.MILLENNIUM_PORTS.get(skinRole(socket, role));
    }

    static char skinRole(char socket, char role) {
        return MillenniumStructure.port(socket) ? role : ' ';
    }

    // The symbol on each front is part of its base model. GT's default part replacement
    // would draw the controller's central lens in all nine positions after formation.
    private static MachineDefinition bus(String name, IO io) {
        return port(name, GTValues.IV, holder -> new ItemBusPartMachine(holder, GTValues.IV, io) {
            @Override public boolean replacePartModelWhenFormed() { return false; }
        });
    }

    private static MachineDefinition fluid(String name, int tier, IO io) {
        return port(name, tier, holder -> new FluidHatchPartMachine(holder, tier, io,
                FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X, 1) {
            @Override public boolean replacePartModelWhenFormed() { return false; }
        });
    }

    private static MachineDefinition port(String name, int tier, Function<IMachineBlockEntity, MetaMachine> factory) {
        String id = "millennium_" + name;
        // These parts use native GT handlers, without advertising them as substitutes in unrelated structures.
        return MachineBuilder.create(GTDishanhaiRegistration.REGISTRATE, id, MachineDefinition::createDefinition,
                        factory, MetaMachineBlock::new, MetaMachineItem::new, MetaMachineBlockEntity::createBlockEntity)
                .tier(tier)
                .rotationState(RotationState.ALL)
                .blockProp(properties -> properties.lightLevel(state -> 8))
                .modelRenderer(() -> new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/" + id))
                .register();
    }
}
