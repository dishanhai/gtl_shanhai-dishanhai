// Author: dishanhai
package com.dishanhai.gt_shanhai.client.renderer.chaos;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosDeviceBlock.Device;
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
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = Dist.CLIENT)
public final class OrbitalMaterialPlayback {
    private static final Map<ResourceLocation, Set<BlockPos>> ORIGINS = new ConcurrentHashMap<>();
    private static final Map<ResourceLocation, Map<BlockPos, OrbitalOrientation>> RIFTS = new ConcurrentHashMap<>();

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
        for (var origin : changed) refresh(game, level, origin, rift.get(origin));
    }

    public static void acceptLayouts(ResourceLocation dimension, Map<BlockPos, OrbitalOrientation> rift) {
        var previous = rift.isEmpty() ? RIFTS.remove(dimension) : RIFTS.put(dimension, Map.copyOf(rift));
        if (previous == null) previous = Map.of();
        var game = Minecraft.getInstance();
        var level = game.level;
        if (level == null || !dimension.equals(level.dimension().location()) || previous.equals(rift)) return;
        for (var origin : ORIGINS.getOrDefault(dimension, Set.of())) {
            var old = previous.get(origin);
            var next = rift.get(origin);
            if (old != next) {
                refresh(game, level, origin, old);
                refresh(game, level, origin, next);
            }
        }
    }

    private static void refresh(Minecraft game, Level level, BlockPos origin, OrbitalOrientation orientation) {
        OrbitalMaterialLayout.forEachSection(origin, orientation != null, orientation == null ? OrbitalOrientation.NORTH : orientation, section -> {
            int x = SectionPos.x(section), z = SectionPos.z(section);
            if (level.getChunkSource().hasChunk(x, z)) game.levelRenderer.setSectionDirty(x, SectionPos.y(section), z);
        });
    }

    static boolean running(BlockAndTintGetter world, BlockPos pos, Device device) {
        Level level = Minecraft.getInstance().level;
        if (level == null || world instanceof Level && world != level) return false;
        Set<BlockPos> sites = ORIGINS.get(level.dimension().location());
        if (sites != null) {
            var rift = RIFTS.getOrDefault(level.dimension().location(), Map.of());
            for (var origin : sites) if (OrbitalMaterialLayout.contains(origin, pos, device, rift.containsKey(origin), rift.getOrDefault(origin, OrbitalOrientation.NORTH))) return true;
        }
        return false;
    }

    @SubscribeEvent
    public static void logout(ClientPlayerNetworkEvent.LoggingOut event) {
        ORIGINS.clear();
        RIFTS.clear();
    }
}
