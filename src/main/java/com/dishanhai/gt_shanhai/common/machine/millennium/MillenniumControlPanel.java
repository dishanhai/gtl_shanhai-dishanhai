package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.client.renderer.preview.MillenniumPortSkins;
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
import com.gregtechceu.gtceu.common.machine.multiblock.part.FluidHatchPartMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.event.level.ChunkDataEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.MissingMappingsEvent;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/** The blueprint supplies a suggested layout. All eight sockets accept the same parts. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class MillenniumControlPanel {
    private MillenniumControlPanel() {}

    static final List<Character> SOCKETS = List.of('K', 'L', 'M', 'N', 'O', 'P', 'Q');

    public static Map<Character, MachineDefinition> register() {
        return Map.of(
                'N', port('N', "fuel_hatch", GTValues.UV, holder -> new FluidHatchPartMachine(holder,
                        GTValues.UV, IO.IN, FluidHatchPartMachine.INITIAL_TANK_CAPACITY_1X, 1) {
                    @Override public boolean replacePartModelWhenFormed() { return false; }
                }),
                'P', port('P', "transmitter", GTValues.IV, MillenniumTransmitter::new),
                'R', port('R', "miner_hatch", GTValues.OpV, MillenniumMinerHatch::new,
                        Component.translatable("gt_shanhai.millennium_miner_hatch.power"),
                        Component.translatable("gt_shanhai.millennium_miner_hatch.use"),
                        Component.translatable("gt_shanhai.millennium_miner_hatch.control")));
    }

    // These five parts used native GT inventories, tiers and tank sizes.
    private static final Map<String, Character> RETIRED = Map.of(
            GTDishanhaiMod.MOD_ID + ":millennium_input_bus", 'K',
            GTDishanhaiMod.MOD_ID + ":millennium_dynamo", 'L',
            GTDishanhaiMod.MOD_ID + ":millennium_output_bus", 'M',
            GTDishanhaiMod.MOD_ID + ":millennium_product_hatch", 'O',
            GTDishanhaiMod.MOD_ID + ":millennium_reagent_hatch", 'Q');

    @SubscribeEvent
    public static void remapPorts(MissingMappingsEvent event) {
        remap(event.getMappings(Registries.BLOCK, GTDishanhaiMod.MOD_ID), MachineDefinition::getBlock);
        remap(event.getMappings(Registries.ITEM, GTDishanhaiMod.MOD_ID), MachineDefinition::getItem);
    }

    private static <T> void remap(List<MissingMappingsEvent.Mapping<T>> missing, Function<MachineDefinition, T> target) {
        for (var mapping : missing) {
            var role = RETIRED.get(mapping.getKey().toString());
            if (role == null) continue;
            var replacement = standard(role);
            if (replacement != null) mapping.remap(target.apply(replacement));
        }
    }

    // Forge 47 does not save the block entity type registry. ChunkSerializer still holds these
    // exact tags for deferred loading. Only consult the current chunk on this async callback.
    @SubscribeEvent
    public static void remapPortEntities(ChunkDataEvent.Load event) {
        var chunk = event.getChunk();
        if (!event.getData().contains("block_entities", Tag.TAG_LIST)) return;
        boolean changed = migratePortEntities(event.getData(), chunk.getPos(), (pos, role) -> {
            var replacement = standard(role);
            if (replacement == null || !chunk.getBlockState(pos).is(replacement.getBlock())) return null;
            return BuiltInRegistries.BLOCK_ENTITY_TYPE.getKey(replacement.getBlockEntityType());
        });
        if (changed) chunk.setUnsaved(true);
    }

    static boolean migratePortEntities(CompoundTag data, ChunkPos chunk,
                                       BiFunction<BlockPos, Character, ResourceLocation> replacement) {
        var entities = data.getList("block_entities", Tag.TAG_COMPOUND);
        boolean changed = false;
        for (int index = 0; index < entities.size(); index++) {
            var tag = entities.getCompound(index);
            var role = RETIRED.get(tag.getString("id"));
            if (role == null || !tag.contains("x", Tag.TAG_INT) || !tag.contains("y", Tag.TAG_INT)
                    || !tag.contains("z", Tag.TAG_INT)) continue;
            var pos = BlockEntity.getPosFromTag(tag);
            if (ChunkPos.asLong(pos) != chunk.toLong()) continue;
            var id = replacement.apply(pos, role);
            if (id == null) continue;
            tag.putString("id", id.toString());
            changed = true;
        }
        return changed;
    }

    // Resolve capabilities after block registration. A dual hatch keeps all its GT handlers;
    // the first matching role only selects its panel artwork.
    private static final class Sockets {
        static final Map<Block, Character> ROLES = new LinkedHashMap<>();

        static {
            DShanhaiMachines.MILLENNIUM_PORTS.forEach((role, machine) -> ROLES.put(machine.getBlock(), role));
            MillenniumComputation.TRANSMITTERS.forEach(block -> ROLES.put(block, 'P'));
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

    private static @Nullable MachineDefinition standard(char socket) {
        return switch (socket) {
            case 'K' -> GTMachines.ITEM_IMPORT_BUS[GTValues.IV];
            case 'L' -> GTMachines.ENERGY_OUTPUT_HATCH.length > GTValues.UEV
                    ? GTMachines.ENERGY_OUTPUT_HATCH[GTValues.UEV] : null;
            case 'M' -> GTMachines.ITEM_EXPORT_BUS[GTValues.IV];
            case 'N' -> GTMachines.FLUID_IMPORT_HATCH[GTValues.UV];
            case 'O' -> GTMachines.FLUID_EXPORT_HATCH[GTValues.IV];
            case 'P' -> DShanhaiMachines.MILLENNIUM_PORTS.get('P');
            case 'Q' -> GTMachines.FLUID_IMPORT_HATCH[GTValues.IV];
            default -> throw new IllegalArgumentException("Unknown socket " + socket);
        };
    }

    static Block suggested(char socket) {
        var machine = standard(socket);
        if (machine != null && Sockets.ROLES.containsKey(machine.getBlock())) return machine.getBlock();
        // A pack may disable the optional high-tier dynamo. Only the preview may use a lower tier.
        if (socket == 'L') return GTMachines.ENERGY_OUTPUT_HATCH[GTValues.UV].getBlock();
        return Sockets.ROLES.entrySet().stream().filter(entry -> entry.getValue() == socket)
                .map(Map.Entry::getKey).findFirst().orElse(DShanhaiBlocks.MILLENNIUM_DOCK.get());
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
    public static char skinFor(Block block, MillenniumControllerMachine controller, BlockPos partPos) {
        char socket = MillenniumStructure.symbolAt(controller.getPos(), controller.getFrontFacing(), partPos);
        return skinRole(socket, Sockets.ROLES.getOrDefault(block, ' '));
    }

    static char skinRole(char socket, char role) {
        return MillenniumStructure.port(socket) ? role : ' ';
    }

    // The symbol on each front is part of its base model. GT's default part replacement
    // would draw the controller's central lens in all nine positions after formation.
    private static MachineDefinition port(char role, String name, int tier, Function<IMachineBlockEntity, MetaMachine> factory,
                                          Component... tooltips) {
        String id = "millennium_" + name;
        // These parts use native GT handlers, without advertising them as substitutes in unrelated structures.
        return MachineBuilder.create(GTDishanhaiRegistration.REGISTRATE, id, MachineDefinition::createDefinition,
                        factory, MetaMachineBlock::new, role == 'R' ? MillenniumMinerHatch.HatchItem::new : MetaMachineItem::new,
                        MetaMachineBlockEntity::createBlockEntity)
                .tier(tier)
                .rotationState(RotationState.ALL)
                .blockProp(properties -> properties.lightLevel(state -> 8))
                .tooltips(tooltips)
                .renderer(() -> MillenniumPortSkins.renderer(role))
                .register();
    }
}
