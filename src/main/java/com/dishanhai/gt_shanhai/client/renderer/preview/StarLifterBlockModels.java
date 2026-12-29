package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.starfall.StarfallSpearShell;
import com.dishanhai.gt_shanhai.common.block.DShanhaiBlocks;
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaShell;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumWorld;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterWorld;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarTierBlock;
import com.dishanhai.gt_shanhai.network.StarLifterSyncPacket;
import com.dishanhai.gt_shanhai.network.StarLifterSnapshotInbox;
import com.dishanhai.gt_shanhai.network.StarLifterVisualPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ModelEvent;
import net.minecraftforge.client.model.BakedModelWrapper;
import net.minecraftforge.client.ChunkRenderTypeSet;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.client.model.data.ModelProperty;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class StarLifterBlockModels {
    private static final ModelProperty<Boolean> HIDDEN = new ModelProperty<>();
    private static final ModelData HIDDEN_MODEL = ModelData.builder().with(HIDDEN, true).build();

    private static final StarLifterSnapshotInbox SNAPSHOTS = new StarLifterSnapshotInbox();

    private StarLifterBlockModels() {}

    @SubscribeEvent
    public static void registerItemTiers(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            DShanhaiBlocks.STAR_LIFTER_SHELL.values().forEach(block -> registerTier(block.get()));
            registerTier(DShanhaiBlocks.STAR_LIFTER_TERMINAL.get());
            registerTier(DShanhaiBlocks.STAR_LIFTER_INTERFACE.get());
            registerTier(DShanhaiBlocks.STAR_LIFTER_MANIFOLD.get());
            registerTier(DShanhaiBlocks.STAR_LIFTER_INNER_LATCH.get());
        });
    }

    private static void registerTier(StellarTierBlock block) {
        ItemProperties.register(block.asItem(), new ResourceLocation(GTDishanhaiMod.MOD_ID, "stellar_tier"),
                (stack, level, entity, seed) -> (StellarTierBlock.itemTier(stack) - 1) * .25f);
    }

    @SubscribeEvent
    public static void bake(ModelEvent.ModifyBakingResult event) {
        var panels = DShanhaiBlocks.MILLENNIUM_SHELL.values().stream()
                .map(entry -> entry.getId().getPath()).collect(Collectors.toSet());
        var shells = DShanhaiBlocks.STAR_LIFTER_SHELL.values().stream()
                .map(entry -> entry.getId().getPath()).collect(Collectors.toSet());
        var spear = Map.of(
                DShanhaiBlocks.STARFALL_SPEAR_CASING.getId().getPath(), 'C',
                DShanhaiBlocks.STARFALL_SPEAR_RING.getId().getPath(), 'R',
                DShanhaiBlocks.STARFALL_SPEAR_EMITTER.getId().getPath(), 'E',
                DShanhaiBlocks.STARFALL_SPEAR_OBELISK.getId().getPath(), 'O');
        var fixtures = Map.of(
                DShanhaiBlocks.STAR_LIFTER_TERMINAL.getId().getPath(), false,
                DShanhaiBlocks.STAR_LIFTER_INTERFACE.getId().getPath(), false,
                DShanhaiBlocks.STAR_LIFTER_MANIFOLD.getId().getPath(), false,
                DShanhaiBlocks.STAR_LIFTER_INNER_LATCH.getId().getPath(), true);
        event.getModels().replaceAll((id, model) -> {
            if (!(id instanceof ModelResourceLocation variant) || !GTDishanhaiMod.MOD_ID.equals(id.getNamespace())) {
                return model;
            }
            if (id.getPath().startsWith("asteria_") && !variant.getVariant().equals("inventory")) {
                return new ShellModel(model, AsteriaShell::hidden);
            }
            var role = spear.get(id.getPath());
            if (role != null && !variant.getVariant().equals("inventory")) {
                return new ShellModel(model, (level, pos, state) -> StarfallSpearShell.hidden(level, pos, role));
            }
            if (panels.contains(id.getPath())) {
                return new ShellModel(StarLifterConnectedModel.tiled(model), MillenniumWorld::isReplaced);
            }
            if (id.getPath().equals(DShanhaiBlocks.MILLENNIUM_DOCK.getId().getPath())) {
                return StarLifterConnectedModel.tiled(model);
            }
            boolean shell = shells.contains(id.getPath());
            if (!shell && !fixtures.containsKey(id.getPath())) return model;
            String tier = variant.getVariant();
            if (tier.equals("stellar_tier=2") || tier.equals("stellar_tier=3") || tier.equals("stellar_tier=4")) {
                model = new StarLifterConnectedModel(model, fixtures.getOrDefault(id.getPath(), false));
            }
            return shell ? new ShellModel(model, (level, pos, state) -> StarLifterWorld.isReplaced(level, pos)) : model;
        });
    }

    static void clearPendingSnapshots() { SNAPSHOTS.clear(); }

    public static void acceptSnapshot(StarLifterSyncPacket packet) {
        SNAPSHOTS.accept(packet, StarLifterBlockModels::applySnapshot);
    }

    private static void applySnapshot(StarLifterSyncPacket packet) {
        var game = Minecraft.getInstance();
        var level = game.level;
        boolean current = level != null && packet.dimension().equals(level.dimension().location());
        double tick = current ? level.getGameTime() + (double) game.getFrameTime() : Double.NaN;
        var previous = StarLifterWorld.acceptSnapshot(packet, tick);
        if (!current) return;
        var installations = packet.installations();
        var before = new StarLifterTopologyIndex(previous);
        var after = new StarLifterTopologyIndex(installations);
        StarLifterAudio.onSnapshot(game, before, installations);
        StarLifterMaterialRender.synchronize(previous, after);
        refreshRemoved(previous, after, game);
        refreshRemoved(installations, before, game);
    }

    public static void acceptVisuals(ResourceLocation dimension, List<StarLifterVisualPacket.Update> updates) {
        SNAPSHOTS.afterSnapshot(dimension, () -> applyVisuals(dimension, updates));
    }

    private static void applyVisuals(ResourceLocation dimension, List<StarLifterVisualPacket.Update> updates) {
        var game = Minecraft.getInstance();
        var level = game.level;
        boolean current = level != null && dimension.equals(level.dimension().location());
        double tick = current ? level.getGameTime() + (double) game.getFrameTime() : Double.NaN;
        StarLifterWorld.acceptVisuals(dimension, updates, tick, (installation, prior) -> {
            if (current) StarLifterAudio.onVisual(game, installation, prior);
        });
    }

    private static void refreshRemoved(List<StarLifterInstallation> candidates,
                                       StarLifterTopologyIndex other, Minecraft game) {
        for (var installation : candidates) {
            if (!other.shellChanged(installation)) continue;
            installation.forEachShellSection(section -> game.levelRenderer.setSectionDirty(
                    SectionPos.x(section), SectionPos.y(section), SectionPos.z(section)));
        }
    }

    private static final class ShellModel extends BakedModelWrapper<BakedModel> {
        private interface Replacement {
            boolean test(Level level, BlockPos pos, BlockState state);
        }

        private final Replacement replaced;

        private ShellModel(BakedModel model, Replacement replaced) {
            super(model);
            this.replaced = replaced;
        }

        @Override
        public ModelData getModelData(BlockAndTintGetter world, BlockPos pos, BlockState state, ModelData previous) {
            var level = Minecraft.getInstance().level;
            if (level != null && (!(world instanceof Level) || world == level) && replaced.test(level, pos, state)) {
                return HIDDEN_MODEL;
            }
            return super.getModelData(world, pos, state, previous);
        }

        @Override
        public List<BakedQuad> getQuads(BlockState state, Direction side, RandomSource random,
                                        ModelData data, RenderType layer) {
            if (data.has(HIDDEN)) return List.of();
            return super.getQuads(state, side, random, data, layer);
        }

        @Override
        public ChunkRenderTypeSet getRenderTypes(BlockState state, RandomSource random, ModelData data) {
            return data.has(HIDDEN) ? ChunkRenderTypeSet.none() : super.getRenderTypes(state, random, data);
        }
    }
}
