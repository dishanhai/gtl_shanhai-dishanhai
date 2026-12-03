package com.dishanhai.gt_shanhai.common.machine.aetherophasic;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.structure.GTStructureBinary;
import com.dishanhai.gt_shanhai.api.structure.GTStructureResources;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData;
import com.mojang.logging.LogUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraftforge.event.OnDatapackSyncEvent;
import net.minecraftforge.event.server.ServerStartedEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.thread.EffectiveSide;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.function.Supplier;

/** The first live GTBSS consumer; matching and preview use separate side snapshots. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class AetherophasicStructureReload {
    private static final ResourceLocation ID = new ResourceLocation(GTDishanhaiMod.MOD_ID, "aetherophasic_engine");
    private static final int MAX_BYTES = 256 * 1024;
    private static final String VERSION = "1";
    private static final byte[] BUILT_IN = new byte[0];
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    private static final net.minecraftforge.network.simple.SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(
            new ResourceLocation(GTDishanhaiMod.MOD_ID, "structure_reload"), () -> VERSION,
            VERSION::equals, VERSION::equals);

    private record Snapshot(byte[] binary, BlockPattern pattern) {}
    private record Update(byte[] binary) {}

    private static MultiblockMachineDefinition definition;
    private static Supplier<BlockPattern> builtIn;
    private static volatile Snapshot serverSnapshot;
    private static volatile Snapshot clientSnapshot;

    private AetherophasicStructureReload() {}

    public static void init() {
        CHANNEL.messageBuilder(Update.class, 0, NetworkDirection.PLAY_TO_CLIENT)
                .encoder((update, buffer) -> buffer.writeByteArray(update.binary()))
                .decoder(buffer -> new Update(buffer.readByteArray(MAX_BYTES)))
                .consumerMainThread((update, context) -> acceptClient(update.binary())).add();
    }

    static void bind(MultiblockMachineDefinition machine) {
        definition = machine;
        builtIn = machine.getPatternFactory();
        machine.setPatternFactory(() -> pattern(EffectiveSide.get().isServer()));
    }

    static BlockPattern pattern(boolean serverSide) {
        var snapshot = serverSide ? serverSnapshot : clientSnapshot;
        return snapshot == null ? builtIn.get() : snapshot.pattern();
    }

    private static Snapshot prepare(byte[] binary) throws IOException {
        if (binary == null || binary.length == 0) return null;
        var layout = new AetherophasicEngineLayout(GTStructureBinary.decode(binary, null));
        return new Snapshot(binary, AetherophasicEngineStructure.createPattern(definition, layout));
    }

    @SubscribeEvent
    public static void onStart(ServerStartedEvent event) {
        refresh(event.getServer());
    }

    @SubscribeEvent
    public static void onDatapackSync(OnDatapackSyncEvent event) {
        if (event.getPlayer() == null && !refresh(event.getPlayerList().getServer())) return;
        var update = new Update(serverSnapshot == null ? BUILT_IN : serverSnapshot.binary());
        if (event.getPlayer() == null) CHANNEL.send(PacketDistributor.ALL.noArg(), update);
        else CHANNEL.send(PacketDistributor.PLAYER.with(event::getPlayer), update);
    }

    @SubscribeEvent
    public static void onStop(ServerStoppedEvent event) {
        serverSnapshot = null;
    }

    public static void clearClient() {
        clientSnapshot = null;
    }

    private static void acceptClient(byte[] binary) {
        if (Arrays.equals(binary, clientSnapshot == null ? BUILT_IN : clientSnapshot.binary())) return;
        try {
            clientSnapshot = prepare(binary);
        } catch (IOException | RuntimeException failure) {
            LOG.error("Rejected synced structure {}", ID, failure);
        }
    }

    /** Forge calls this after the server has accepted its new data-pack snapshot. */
    private static boolean refresh(MinecraftServer server) {
        final Snapshot candidate;
        try {
            byte[] bytes = GTStructureResources.readBinaryOverride(ID, server.getResourceManager(), MAX_BYTES);
            if (Arrays.equals(bytes, serverSnapshot == null ? null : serverSnapshot.binary())) return false;
            if (bytes != null && bytes.length == 0) throw new IOException("Empty GTBSS data-pack override");
            candidate = prepare(bytes);
        } catch (IOException | RuntimeException failure) {
            LOG.error("Rejected structure reload {}; keeping the active pattern", ID, failure);
            return false;
        }
        serverSnapshot = candidate;
        for (var level : server.getAllLevels()) {
            var world = MultiblockWorldSavedData.getOrCreate(level);
            for (var state : List.copyOf(world.mapping.values())) {
                if (level.getChunkSource().getChunkNow(state.controllerPos.getX() >> 4,
                        state.controllerPos.getZ() >> 4) == null) continue;
                if (!(state.getController() instanceof AetherophasicEnginePreviewMachine machine)
                        || !machine.isFormed() || machine.isInValid()) continue;
                var lock = machine.getPatternLock();
                lock.lock();
                try {
                    world.removeMapping(state);
                    machine.onStructureInvalid();
                    machine.setFlipped(false);
                    world.addAsyncLogic(machine);
                } finally {
                    lock.unlock();
                }
            }
        }
        LOG.info("Reloaded GTBSS structure {} ({})", ID, candidate == null ? "built-in" : "data pack");
        return true;
    }
}
