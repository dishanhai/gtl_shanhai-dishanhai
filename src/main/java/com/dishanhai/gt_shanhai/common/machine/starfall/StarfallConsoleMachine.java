package com.dishanhai.gt_shanhai.common.machine.starfall;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.DShanhaiMachines;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumComputation;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.block.IMachineBlock;
import com.gregtechceu.gtceu.api.block.MetaMachineBlock;
import com.gregtechceu.gtceu.api.blockentity.MetaMachineBlockEntity;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.item.MetaMachineItem;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MachineDefinition;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.TickableSubscription;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiPart;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.FactoryBlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockShapeInfo;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.api.pattern.Predicates;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import com.gregtechceu.gtceu.common.data.GTMachines;
import com.lowdragmc.lowdraglib.utils.BlockInfo;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.common.util.FakePlayer;
import org.gtlcore.gtlcore.api.pattern.PatternRetryController;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** Separate fire control keeps the existing spear's projection, clearance and placement unchanged. */
public final class StarfallConsoleMachine extends MultiblockControllerMachine implements IMachineLife {
    public static final String ID = "starfall_console";
    private static final String TIP = "gt_shanhai.starfall.console.tip.";
    private static final String OPERATOR = "StarfallOperator";
    @Nullable private UUID operator;
    private MultiblockState structure;
    private TickableSubscription ticking;
    private boolean paying;

    private StarfallConsoleMachine(IMachineBlockEntity holder) {
        super(holder);
    }

    public static MultiblockMachineDefinition register() {
        return GTDishanhaiRegistration.REGISTRATE.multiblock(ID, StarfallConsoleMachine::new,
                        MetaMachineBlock::new, ConsoleItem::new, MetaMachineBlockEntity::createBlockEntity)
                .tier(GTValues.OpV)
                .rotationState(RotationState.NON_Y_AXIS)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .modelRenderer(() -> ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "block/" + ID))
                .appearanceBlock(() -> DShanhaiBlocks.STARFALL_SPEAR_CASING.get())
                .pattern(StarfallConsoleMachine::pattern)
                .shapeInfos(d -> List.of(preview(d, false), preview(d, true)))
                .multiblockPreviewRenderer(true, true)
                .tooltips(Component.translatable(TIP + "0"), Component.translatable(TIP + "1"),
                        Component.translatable(TIP + "2"))
                .register();
    }

    private static BlockPattern pattern(MultiblockMachineDefinition definition) {
        var builder = FactoryBlockPattern.start(RelativeDirection.RIGHT, RelativeDirection.UP, RelativeDirection.BACK);
        for (var aisle : StarfallSupplyLayout.AISLES) builder.aisle(aisle.toArray(String[]::new));
        var armor = DShanhaiBlocks.STARFALL_SPEAR_CASING.get();
        return builder.where('~', Predicates.controller(Predicates.blocks(definition.getBlock())))
                .where('C', Predicates.blocks(armor))
                .where('I', Predicates.blocks(StarfallSupplyHatches.ITEMS.keySet().toArray(Block[]::new)))
                .where('E', Predicates.blocks(StarfallSupplyHatches.ENERGY_INPUTS.keySet().toArray(Block[]::new)))
                .where('F', Predicates.blocks(StarfallSupplyHatches.FLUIDS.keySet().toArray(Block[]::new)))
                .where('f', Predicates.blocks(armor)
                        .or(Predicates.blocks(StarfallSupplyHatches.FLUIDS.keySet().toArray(Block[]::new))))
                .where('M', Predicates.blocks(MillenniumComputation.RECEIVERS.toArray(Block[]::new)))
                .build();
    }

    private static MultiblockShapeInfo preview(MultiblockMachineDefinition definition, boolean twoTanks) {
        var cells = new BlockInfo[3][3][3];
        var armor = new BlockInfo(DShanhaiBlocks.STARFALL_SPEAR_CASING.get());
        StarfallSupplyLayout.visit((x, y, z, role) -> cells[x + 1][y + 1][z] = switch (role) {
            case '~' -> new BlockInfo(definition.getBlock().defaultBlockState()
                    .setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH), true);
            case 'I' -> port(GTMachines.ITEM_IMPORT_BUS[twoTanks ? GTValues.LuV : GTValues.HV], Direction.NORTH);
            case 'E' -> port(GTMachines.ENERGY_INPUT_HATCH[GTValues.OpV], Direction.NORTH);
            case 'F' -> port(GTMachines.FLUID_IMPORT_HATCH[GTValues.HV], Direction.WEST);
            case 'f' -> twoTanks ? port(GTMachines.FLUID_IMPORT_HATCH[GTValues.LuV], Direction.EAST) : armor;
            case 'M' -> port(DShanhaiMachines.MILLENNIUM_RESEARCH_HATCH, Direction.UP);
            default -> armor;
        });
        return new MultiblockShapeInfo(cells);
    }

    private static BlockInfo port(MachineDefinition definition, Direction side) {
        return new BlockInfo(definition.getBlock().defaultBlockState().setValue(BlockStateProperties.FACING, side), true);
    }

    @Override
    public MultiblockState getMultiblockState() {
        if (structure == null) structure = new ConsoleState(getLevel(), getPos());
        return structure;
    }

    /** GTL fix5 skips bus and tank block updates. A newly installed second tank must still join the controller. */
    private static final class ConsoleState extends MultiblockState {
        ConsoleState(Level level, BlockPos controller) { super(level, controller); }

        @Override
        public void onBlockStateChanged(BlockPos pos, BlockState state) {
            if (!pos.equals(controllerPos) && world instanceof ServerLevel level && level.getServer().isSameThread()
                    && lastController instanceof StarfallConsoleMachine machine && machine.isFormed() && !machine.isInValid()
                    && machine.structure == this && isPosInCache(pos)
                    && MultiblockWorldSavedData.getOrCreate(level).mapping.get(controllerPos) == this
                    && lastController instanceof PatternRetryController retry) {
                var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
                if (chunk == null) return;
                var block = chunk.getBlockState(pos);
                if (!(block.getBlock() instanceof IMachineBlock)
                        || chunk.getBlockEntities().get(pos) instanceof IMachineBlockEntity holder
                        && holder.getMetaMachine() instanceof IMultiPart part && part.hasController(controllerPos)
                        && !part.self().isInValid() && block.is(part.self().getDefinition().getBlock())
                        && getMatchContext().getOrDefault("parts", Set.of()).contains(part)) {
                    super.onBlockStateChanged(pos, state);
                    return;
                }
                retry.gtlcore$onStructureBlockChanged(false);
                return;
            }
            super.onBlockStateChanged(pos, state);
        }
    }

    public BlockPos spearPos() {
        return getPos().relative(getFrontFacing().getOpposite(), StarfallSupplyLayout.DISTANCE);
    }

    @Nullable public UUID operatorId() { return operator; }

    void claimUnassigned(ServerPlayer player) {
        if (operator == null && player.hasPermissions(2) && !(player instanceof FakePlayer)) {
            operator = player.getUUID();
            markDirty();
        }
    }

    /** The placer is authoritative. A picked or dropped item cannot restore ownership or a formed state. */
    private static final class ConsoleItem extends MetaMachineItem {
        private ConsoleItem(IMachineBlock block, Item.Properties properties) { super(block, properties); }

        @Override
        protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, @Nullable Player player,
                                                     ItemStack stack, BlockState state) {
            return false;
        }
    }

    @Override
    public void onMachinePlaced(@Nullable LivingEntity placer, ItemStack stack) {
        if (!(getLevel() instanceof ServerLevel)) return;
        operator = placer instanceof ServerPlayer player && !(player instanceof FakePlayer) && !player.isSpectator()
                ? player.getUUID() : null;
        markDirty();
    }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (!forDrop && operator != null) tag.putUUID(OPERATOR, operator);
        else tag.remove(OPERATOR);
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        operator = tag.hasUUID(OPERATOR) ? tag.getUUID(OPERATOR) : null;
    }

    @Override
    public InteractionResult onUse(BlockState state, Level level, BlockPos pos, Player player,
                                   InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return super.onUse(state, level, pos, player, hand, hit);
        if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) return InteractionResult.SUCCESS;
        if (!(player instanceof ServerPlayer actor) || player instanceof FakePlayer || player.isSpectator()
                || isInValid() || !level.mayInteract(player, pos)) return InteractionResult.FAIL;
        StarfallRuntime.open(this, actor);
        return InteractionResult.CONSUME;
    }

    @Override
    public void onLoad() {
        if (getLevel() instanceof ServerLevel) isFormed = false;
        super.onLoad();
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        if (getLevel() instanceof ServerLevel) ticking = subscribeServerTick(ticking, () -> {
            if (isFormed() && !isInValid()) StarfallRuntime.tick(this);
        });
    }

    @Override
    public void onStructureInvalid() {
        stopTicking();
        super.onStructureInvalid();
    }

    @Override
    public void onPartUnload() {
        super.onPartUnload();
        onStructureInvalid();
        detach();
    }

    @Override
    public void onUnload() {
        stopTicking();
        detach();
        super.onUnload();
    }

    private void stopTicking() {
        unsubscribe(ticking);
        ticking = null;
    }

    private void detach() {
        if (getLevel() instanceof ServerLevel level) {
            var index = MultiblockWorldSavedData.getOrCreate(level);
            if (index.mapping.get(getPos()) == getMultiblockState()) index.removeMapping(getMultiblockState());
        }
    }

    /** Validate and pay one server tick. A simulation has no side effects on any of the five resources. */
    public int supply(int darkMatter, int spacetime, int plasma, long eu, long cwu, boolean simulate) {
        if (!(getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()
                || operator == null || !isFormed() || isInValid()) return StarfallSupply.STRUCTURE;
        if (paying) return StarfallSupply.ERROR;
        paying = true;
        try {
            var ports = StarfallSupplyHatches.open(this, level);
            if (ports == null) return StarfallSupply.STRUCTURE;
            return new StarfallSupply(darkMatter, spacetime, plasma, eu, cwu).pay(ports, simulate);
        } catch (RuntimeException failure) {
            GTDishanhaiMod.LOGGER.error("Could not settle Starfall console at {}", getPos(), failure);
            return StarfallSupply.ERROR;
        } finally {
            paying = false;
        }
    }
}
