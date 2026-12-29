// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock.Device;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity.VisualState;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalMaterialLayout;
import com.dishanhai.gt_shanhai.network.OrbitalMaterialPacket;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalOrientation;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.Level;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class OrbitalMaterialPlayback {
    private static final Map<ResourceLocation, List<VisualState>> VISUALS = new HashMap<>();
    private static final Map<ResourceLocation, Set<BlockPos>> ORIGINS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Map<BlockPos, Site>> RIFTS = new ConcurrentHashMap<>();
    private static final OrbitalRenderer.WorldResources<Level> WORLD = new OrbitalRenderer.WorldResources<>(level -> {
        var key = level.dimension().location();
        VISUALS.remove(key);
        ORIGINS.remove(key);
        RIFTS.remove(key);
    });

    private record Site(OrbitalOrientation facing, boolean rift, boolean sealed) {
        static final Site LEGACY = new Site(OrbitalOrientation.NORTH, false, false);

        OrbitalMaterialLayout materials() {
            return OrbitalMaterialLayout.forSite(rift, sealed);
        }
    }

    private OrbitalMaterialPlayback() {}

    public static void accept(OrbitalMaterialPacket packet) {
        Set<BlockPos> next = Set.copyOf(packet.origins());
        Set<BlockPos> previous = next.isEmpty() ? ORIGINS.remove(packet.dimension()) : ORIGINS.put(packet.dimension(), next);
        if (previous == null) previous = Set.of();
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null || !packet.dimension().equals(level.dimension().location()) || previous.equals(next)) return;
        var changed = new HashSet<>(previous);
        changed.removeAll(next);
        for (var origin : next) if (!previous.contains(origin)) changed.add(origin);
        var rift = RIFTS.getOrDefault(packet.dimension(), Map.of());
        for (var origin : changed) refresh(game, level, origin, rift.getOrDefault(origin, Site.LEGACY));
    }

    public static void acceptLayouts(ResourceLocation dimension, Map<BlockPos, OrbitalOrientation> rift) {
        var sites = new HashMap<BlockPos, Site>();
        rift.forEach((origin, facing) -> sites.put(origin, new Site(facing, true, false)));
        updateLayouts(dimension, sites);
    }

    public static void acceptVisuals(ResourceLocation dimension, List<VisualState> visuals) {
        if (visuals.isEmpty()) VISUALS.remove(dimension);
        else VISUALS.put(dimension, List.copyOf(visuals));
        var sites = new HashMap<BlockPos, Site>();
        for (var view : visuals) {
            if (view.rift()) sites.put(view.origin(), new Site(view.orientation(), true, view.sealedHall()));
        }
        updateLayouts(dimension, sites);
    }

    public static List<VisualState> visibleIn(Level level) {
        return WORLD.owns(level) ? VISUALS.getOrDefault(level.dimension().location(), List.of()) : List.of();
    }

    private static void updateLayouts(ResourceLocation dimension, Map<BlockPos, Site> rift) {
        var previous = rift.isEmpty() ? RIFTS.remove(dimension) : RIFTS.put(dimension, Map.copyOf(rift));
        if (previous == null) previous = Map.of();
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null || !dimension.equals(level.dimension().location()) || previous.equals(rift)) return;
        for (var origin : ORIGINS.getOrDefault(dimension, Set.of())) {
            var old = previous.getOrDefault(origin, Site.LEGACY);
            var next = rift.getOrDefault(origin, Site.LEGACY);
            if (!old.equals(next)) {
                refresh(game, level, origin, old);
                refresh(game, level, origin, next);
            }
        }
    }

    // Also refresh an already announced site when a dimension is loaded after its packet.
    @SubscribeEvent
    public static void load(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel level)) return;
        WORLD.enter(level);
        var dimension = level.dimension().location();
        var rift = RIFTS.getOrDefault(dimension, Map.of());
        for (var origin : ORIGINS.getOrDefault(dimension, Set.of())) {
            refresh(Minecraft.getInstance(), level, origin, rift.getOrDefault(origin, Site.LEGACY));
        }
    }

    @SubscribeEvent
    public static void unload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel level) WORLD.unload(level);
    }

    private static void refresh(Minecraft game, Level level, BlockPos origin, Site site) {
        site.materials().sectionsAsync(origin, site.facing()).thenAcceptAsync(sections -> {
            // A stale result must not affect a new level. Within one level both added and removed
            // sites must be dirtied; the chunk rebuild reads the latest packet, never a saved flag.
            if (game.level != level) return;
            for (long section : sections) {
                int x = SectionPos.x(section), z = SectionPos.z(section);
                if (level.getChunkSource().hasChunk(x, z)) game.levelRenderer.setSectionDirty(x, SectionPos.y(section), z);
            }
        }, game).exceptionally(failure -> {
            GTDishanhaiMod.LOGGER.warn("Unable to refresh orbital materials at {}", origin, failure);
            return null;
        });
    }

    static boolean running(BlockAndTintGetter world, BlockPos pos, Device device) {
        Level level = Minecraft.getInstance().level;
        if (level == null || world instanceof Level && world != level) return false;
        Set<BlockPos> sites = ORIGINS.get(level.dimension().location());
        if (sites != null) {
            var rift = RIFTS.getOrDefault(level.dimension().location(), Map.of());
            for (var origin : sites) {
                var site = rift.getOrDefault(origin, Site.LEGACY);
                if (site.materials().containsReady(origin, pos, device, site.facing())) return true;
            }
        }
        return false;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        WORLD.enter(null);
        VISUALS.clear();
        ORIGINS.clear();
        RIFTS.clear();
    }
}
