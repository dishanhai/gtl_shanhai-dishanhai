package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.client.renderer.heliolift.HelioliftRenderer;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftControllerMachine;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ChunkWatchEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;

import java.util.IdentityHashMap;
import java.util.Map;

/**
 * Only GT formation decides whether to replace the structure. A player at the far rim need
 * not be tracking either the east controller or the lower anchor. Send one small message
 * on the first watched chunk, the last unwatch and actual state changes. No tickets or polling.
 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class HelioliftFormation {
    private static final String VERSION = "1";
    private static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(GTDishanhaiMod.MOD_ID, "heliolift_formation"), () -> VERSION,
            NetworkRegistry.acceptMissingOr(VERSION), NetworkRegistry.acceptMissingOr(VERSION));
    private static final Map<ServerLevel, Map<HelioliftControllerMachine, Station>> LEVELS = new IdentityHashMap<>();

    private HelioliftFormation() {}

    @SubscribeEvent
    public static void setup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> CHANNEL.messageBuilder(Update.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder(Update::write).decoder(Update::read)
                .consumerMainThread((message, ctx) -> HelioliftRenderer.update(ctx.get().getNetworkManager(),
                        message.dimension(), message.center(), message.shape().layout())).add());
    }

    enum Shape {
        NONE, STANDARD, AB, O, UNIFIED, EXPANDED;

        static Shape of(HelioliftLayout layout) {
            if (layout.universal()) return layout.dockStart() < layout.buildSize() ? EXPANDED : UNIFIED;
            return switch (layout.tier()) {
                case STANDARD -> STANDARD;
                case AB -> AB;
                case O -> O;
            };
        }

        HelioliftLayout layout() {
            return switch (this) {
                case NONE -> null;
                case STANDARD -> HelioliftLayout.of(HelioliftLayout.Tier.STANDARD);
                case AB -> HelioliftLayout.of(HelioliftLayout.Tier.AB);
                case O -> HelioliftLayout.of(HelioliftLayout.Tier.O);
                case UNIFIED -> HelioliftLayout.unified();
                case EXPANDED -> HelioliftLayout.expanded();
            };
        }
    }

    record Update(ResourceLocation dimension, BlockPos center, Shape shape) {
        Update {
            if (Math.abs((long) center.getX()) > 30_000_000 || Math.abs((long) center.getZ()) > 30_000_000
                    || !BlockPos.of(center.asLong()).equals(center)) throw new IllegalArgumentException("Position");
            center = center.immutable();
        }

        void write(FriendlyByteBuf buf) {
            buf.writeResourceLocation(dimension);
            buf.writeBlockPos(center);
            buf.writeEnum(shape);
        }

        static Update read(FriendlyByteBuf buf) {
            var dimension = buf.readResourceLocation();
            var center = buf.readBlockPos();
            int index = buf.readUnsignedByte();
            if (index >= Shape.values().length) throw new IllegalArgumentException("Unknown Heliolift shape");
            var update = new Update(dimension, center, Shape.values()[index]);
            if (buf.isReadable()) throw new IllegalArgumentException("Trailing formation data");
            return update;
        }

        void send(ServerPlayer player) {
            var wire = player.connection.connection;
            if (wire.isConnected() && (wire.isMemoryConnection() || CHANNEL.isRemotePresent(wire)))
                CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), this);
        }
    }

    record Bounds(int minX, int minZ, int maxX, int maxZ) {
        static Bounds of(BlockPos center, HelioliftLayout grid) {
            int x0 = grid.universal() ? grid.buildWidth() / 2 : grid.tier().width() / 2;
            int z0 = grid.buildDepth() / 2;
            return new Bounds((center.getX() - x0) >> 4, (center.getZ() - z0) >> 4,
                    (center.getX() - x0 + grid.buildWidth() - 1) >> 4,
                    (center.getZ() - z0 + grid.buildDepth() - 1) >> 4);
        }

        boolean contains(ChunkPos p) {
            return p.x >= minX && p.x <= maxX && p.z >= minZ && p.z <= maxZ;
        }
    }

    private static final class Station {
        final Map<ServerPlayer, LongOpenHashSet> viewers = new IdentityHashMap<>();
        final Update show, hide;
        final Bounds bounds;

        Station(ServerLevel level, BlockPos center, HelioliftLayout grid) {
            show = new Update(level.dimension().location(), center, Shape.of(grid));
            hide = new Update(show.dimension, center, Shape.NONE);
            bounds = Bounds.of(center, grid);
        }

        void watch(ServerPlayer player, ChunkPos pos) {
            if (!bounds.contains(pos)) return;
            var watched = viewers.computeIfAbsent(player, p -> new LongOpenHashSet());
            if (watched.add(pos.toLong()) && watched.size() == 1) show.send(player);
        }

        void unwatch(ServerPlayer player, ChunkPos pos) {
            var watched = viewers.get(player);
            if (watched != null && watched.remove(pos.toLong()) && watched.isEmpty()) {
                viewers.remove(player);
                hide.send(player);
            }
        }
    }

    public static void formed(HelioliftControllerMachine machine) {
        if (!(machine.getLevel() instanceof ServerLevel level)) return;
        var grid = machine.constructionLayout();
        var existing = LEVELS.get(level);
        if (existing != null && existing.containsKey(machine)) {
            if (existing.get(machine).show.shape == Shape.of(grid)) return;
            invalidated(machine);
        }
        var site = new Station(level, machine.getPos().subtract(grid.controller()), grid);
        LEVELS.computeIfAbsent(level, key -> new IdentityHashMap<>()).put(machine, site);
        var bounds = site.bounds;
        var chunks = level.getChunkSource().chunkMap;
        for (int z = bounds.minZ; z <= bounds.maxZ; z++)
            for (int x = bounds.minX; x <= bounds.maxX; x++) {
                var pos = new ChunkPos(x, z);
                for (var player : chunks.getPlayers(pos, false)) site.watch(player, pos);
            }
    }

    public static void invalidated(HelioliftControllerMachine machine) {
        if (!(machine.getLevel() instanceof ServerLevel level)) return;
        var sites = LEVELS.get(level);
        if (sites == null) return;
        var site = sites.remove(machine);
        if (site != null) site.viewers.keySet().forEach(site.hide::send);
        if (sites.isEmpty()) LEVELS.remove(level);
    }

    @Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
    public static final class Events {
        @SubscribeEvent
        public static void watch(ChunkWatchEvent.Watch event) {
            var sites = LEVELS.get(event.getLevel());
            if (sites != null) for (var site : sites.values()) site.watch(event.getPlayer(), event.getPos());
        }

        @SubscribeEvent
        public static void unwatch(ChunkWatchEvent.UnWatch event) {
            var sites = LEVELS.get(event.getLevel());
            if (sites != null) for (var site : sites.values()) site.unwatch(event.getPlayer(), event.getPos());
        }

        @SubscribeEvent
        public static void changedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
            if (!(event.getEntity() instanceof ServerPlayer player) || event.getFrom().equals(event.getTo())) return;
            // A shorter view distance can leave previously watched outer chunks without a final UnWatch.
            // The new level may already have sent its own first watch for this same player.
            var oldSites = LEVELS.get(player.server.getLevel(event.getFrom()));
            if (oldSites != null) for (var site : oldSites.values()) site.viewers.remove(player);
        }

        private static void forget(ServerPlayer player) {
            for (var sites : LEVELS.values()) for (var site : sites.values()) site.viewers.remove(player);
        }

        @SubscribeEvent
        public static void cloned(PlayerEvent.Clone event) {
            if (event.getOriginal() instanceof ServerPlayer player) forget(player);
        }

        @SubscribeEvent
        public static void logout(PlayerEvent.PlayerLoggedOutEvent event) {
            if (event.getEntity() instanceof ServerPlayer player) forget(player);
        }

        @SubscribeEvent
        public static void unload(LevelEvent.Unload event) {
            if (event.getLevel() instanceof ServerLevel level) LEVELS.remove(level);
        }
    }
}
