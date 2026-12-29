package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.GTDishanhaiRegistration;
import com.dishanhai.gt_shanhai.common.item.DShanhaiItems;
import com.dishanhai.gt_shanhai.common.item.ShanhaiUltimateTerminalBehavior;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.network.HelioliftFormation;
import com.gregtechceu.gtceu.api.GTValues;
import com.gregtechceu.gtceu.api.data.RotationState;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.machine.feature.IMachineLife;
import com.gregtechceu.gtceu.api.machine.multiblock.MultiblockControllerMachine;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.gregtechceu.gtceu.common.data.GTItems;
import com.gregtechceu.gtceu.utils.SupplierMemoizer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.ChunkEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.gtlcore.gtlcore.common.data.GTLItems;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.List;
import java.util.UUID;

/** The GT host owns formation and projection. The original polar anchor still owns the site and optics. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class HelioliftControllerMachine extends MultiblockControllerMachine implements IMachineLife {
    private static final EnumMap<Tier, MultiblockMachineDefinition> DEFINITIONS = new EnumMap<>(Tier.class);
    private static final String TEXT = "gt_shanhai.heliolift.controller.";
    private static final ResourceLocation ADVANCED = new ResourceLocation("gtmthings", "advanced_terminal");
    public static final String ID = "heliolift_controller";
    private static MultiblockMachineDefinition universal;
    private final Tier tier;
    private final boolean unified;
    @Nullable private UUID builder;
    private UUID formation = UUID.randomUUID();

    @Override
    public void onMachinePlaced(@Nullable LivingEntity placer, ItemStack stack) {
        if (unified && placer instanceof ServerPlayer player && !(player instanceof net.minecraftforge.common.util.FakePlayer)) {
            builder = player.getUUID();
            markDirty();
        }
    }

    @Override
    public void saveCustomPersistedData(CompoundTag tag, boolean forDrop) {
        super.saveCustomPersistedData(tag, forDrop);
        if (!forDrop && unified && builder != null) tag.putUUID("LiftBuilder", builder);
    }

    @Override
    public void loadCustomPersistedData(CompoundTag tag) {
        super.loadCustomPersistedData(tag);
        builder = tag.hasUUID("LiftBuilder") ? tag.getUUID("LiftBuilder") : null;
    }

    boolean canCommission(ServerPlayer player) {
        // Command-built structures lack a placer and use the same edit rights as manual binding.
        return !(player instanceof net.minecraftforge.common.util.FakePlayer)
                && (builder == null || builder.equals(player.getUUID()));
    }

    UUID formation() { return formation; }

    private HelioliftControllerMachine(IMachineBlockEntity holder, Tier tier, boolean unified) {
        super(holder);
        this.tier = tier;
        this.unified = unified;
    }

    public static void register() {
        // Legacy IDs retain their block entities, site identity and blueprint. Only ID has a new build recipe.
        for (var tier : Tier.values()) {
            String id = tier.controllerId();
            var definition = GTDishanhaiRegistration.REGISTRATE.multiblock(id,
                            holder -> new HelioliftControllerMachine(holder, tier, false))
                    .rotationState(RotationState.NONE)
                    .allowExtendedFacing(false)
                    .allowFlip(false)
                    .blockProp(properties -> properties.lightLevel(state -> 10))
                    .modelRenderer(() -> new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/" + id))
                    .appearanceBlock(() -> HelioliftBlocks.get("armor"))
                    .pattern(d -> HelioliftStructure.pattern(d, HelioliftLayout.of(tier)))
                    .multiblockPreviewRenderer(true, false)
                    .tooltips(Component.translatable(TEXT + "mount", tier.controllerX()), Component.translatable(TEXT + "use"),
                            Component.translatable(TEXT + "preview"))
                    .register();
            // GT memoizes the pattern, but normally rebuilds the preview on every query.
            definition.setShapes(SupplierMemoizer.memoize(() ->
                    List.of(HelioliftStructure.preview(definition, HelioliftLayout.of(tier)))));
            DEFINITIONS.put(tier, definition);
        }
        universal = GTDishanhaiRegistration.REGISTRATE.multiblock(ID,
                        holder -> new HelioliftControllerMachine(holder, Tier.O, true))
                .tier(GTValues.OpV)
                .rotationState(RotationState.NONE)
                .allowExtendedFacing(false)
                .allowFlip(false)
                .blockProp(properties -> properties.lightLevel(state -> 10))
                .modelRenderer(() -> new ResourceLocation(GTDishanhaiMod.MOD_ID, "block/" + ID))
                .appearanceBlock(() -> HelioliftBlocks.get("armor"))
                .pattern(d -> HelioliftStructure.pattern(d, HelioliftLayout.expanded()))
                .multiblockPreviewRenderer(true, true)
                .tooltips(Component.translatable(TEXT + "unified"), Component.translatable(TEXT + "mount", Tier.O.controllerX()),
                        Component.translatable(TEXT + "use"), Component.translatable(TEXT + "preview"),
                        Component.translatable(TEXT + "bays"), Component.translatable(TEXT + "hatches"),
                        Component.translatable(TEXT + "links", HelioliftProgram.Pace.BASE.ticksPerBatch()),
                        Component.translatable(TEXT + "range"))
                .register();
        universal.setShapes(SupplierMemoizer.memoize(() -> List.of(
                HelioliftStructure.preview(universal, HelioliftLayout.unified()),
                HelioliftStructure.preview(universal, HelioliftLayout.expanded()))));
    }

    public static MultiblockMachineDefinition universal() { return universal; }
    public boolean unified() { return unified; }

    /** Keep the anchor's optical identity stable. Only construction uses the larger grid. */
    public HelioliftLayout constructionLayout() {
        if (!unified) return layout();
        var layout = HelioliftLayout.unified();
        var pos = getPos().subtract(layout.controller()).offset(layout.dockKey());
        return getLevel() != null && getLevel().hasChunkAt(pos)
                && getLevel().getBlockState(pos).is(HelioliftBlocks.get("port")) ? HelioliftLayout.expanded() : layout;
    }

    public boolean hatchPosition(BlockPos worldPosition) {
        var grid = unified ? HelioliftLayout.expanded() : layout();
        return grid.hatch(grid.findBuild(worldPosition.subtract(getPos()).offset(grid.controller())));
    }

    public static MultiblockMachineDefinition definition(Tier tier) {
        return DEFINITIONS.get(tier);
    }

    public HelioliftLayout layout() {
        return HelioliftLayout.of(tier);
    }

    /** Never create a replacement block entity while checking a controller or a live session. */
    @Nullable
    public static HelioliftControllerMachine loaded(@Nullable LevelChunk chunk, BlockPos pos, HelioliftLayout plan) {
        if (chunk == null) return null;
        var state = chunk.getBlockState(pos);
        var definition = plan.tier() == Tier.O && state.is(universal.getBlock()) ? universal : definition(plan.tier());
        if (!state.is(definition.getBlock()) || plan.universal() && definition != universal) return null;
        var entity = chunk.getBlockEntities().get(pos);
        // SERVER_TICK may change on the same machine. Verify the actual holder, type and tier instead.
        if (!(entity instanceof IMachineBlockEntity holder) || entity.getType() != definition.getBlockEntityType()
                || entity.isRemoved() || !entity.getBlockPos().equals(pos) || entity.getLevel() != chunk.getLevel()
                || !entity.getBlockState().is(definition.getBlock()) || chunk.getBlockEntityNbt(pos) != null
                || !(holder.getMetaMachine() instanceof HelioliftControllerMachine machine)
                || machine.getHolder() != holder || machine.tier != plan.tier()
                || machine.unified != (definition == universal)) return null;
        return machine;
    }

    @Override
    public void onLoad() {
        // Treat a persisted flag as stale until GT has checked this server's loaded chunks.
        if (getLevel() instanceof ServerLevel) isFormed = false;
        super.onLoad();
    }

    @SubscribeEvent
    public static void onChunkUnload(ChunkEvent.Unload event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !level.getServer().isSameThread()) return;
        // Panels and beam paths have no GT part entity to signal an unload.
        var index = MultiblockWorldSavedData.getOrCreate(level);
        var affected = index.chunkPosMapping.get(event.getChunk().getPos());
        if (affected == null) return;
        for (var state : List.copyOf(affected)) {
            if (state.lastController instanceof HelioliftControllerMachine machine && machine.isFormed()
                    && machine.getMultiblockState() == state && !machine.isInValid()) machine.onPartUnload();
        }
    }

    @Override
    public void onStructureFormed() {
        super.onStructureFormed();
        formation = UUID.randomUUID();
        HelioliftFormation.formed(this);
    }

    @Override
    public void onStructureInvalid() {
        HelioliftFormation.invalidated(this);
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
        HelioliftFormation.invalidated(this);
        detach();
        super.onUnload();
    }

    private void detach() {
        if (getLevel() instanceof ServerLevel level) {
            var index = MultiblockWorldSavedData.getOrCreate(level);
            if (index.mapping.get(getPos()) == getMultiblockState()) index.removeMapping(getMultiblockState());
        }
    }

    @Override
    public InteractionResult onUse(BlockState state, Level level, BlockPos pos, Player player,
                                   InteractionHand hand, BlockHitResult hit) {
        if (player.isShiftKeyDown()) return super.onUse(state, level, pos, player, hand, hit);
        if (hand != InteractionHand.MAIN_HAND || !player.getMainHandItem().isEmpty()
                || !player.getOffhandItem().isEmpty()) return InteractionResult.PASS;
        if (level.isClientSide) {
            var plan = layout();
            var anchor = pos.subtract(plan.controller()).offset(plan.anchor());
            if (!com.dishanhai.gt_shanhai.client.gui.heliolift.HelioliftTerminal.openController(pos, this)) {
                player.displayClientMessage(Component.translatable(TEXT + "anchor", anchor.toShortString()), true);
            }
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    private static boolean wrapsPattern(ItemStack stack) {
        return stack.is(GTLItems.ULTIMATE_TERMINAL.get())
                || ADVANCED.equals(BuiltInRegistries.ITEM.getKey(stack.getItem()));
    }

    public static boolean isBuilder(ItemStack stack) {
        return stack.is(DShanhaiItems.ULTIMATE_TERMINAL.get()) || stack.is(GTItems.TERMINAL.get()) || wrapsPattern(stack);
    }

    // GTL and GTMThings rebuild AdvancedBlockPattern from the raw grid, bypassing BlockPattern.autoBuild.
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onAdvancedTerminal(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getEntity().isShiftKeyDown() || event.getUseItem() == Event.Result.DENY
                || !wrapsPattern(event.getItemStack()) || !event.getLevel().hasChunkAt(event.getPos())
                || !(MetaMachine.getMachine(event.getLevel(), event.getPos()) instanceof HelioliftControllerMachine machine))
            return;
        if (event.getEntity() instanceof ServerPlayer operator) {
            ShanhaiUltimateTerminalBehavior.INSTANCE.buildHeliolift(operator, machine, event.getItemStack());
        }
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
        event.setCanceled(true);
    }
}
