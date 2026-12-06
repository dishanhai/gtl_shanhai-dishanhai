package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import com.dishanhai.gt_shanhai.network.StarLifterSyncPacket;
import com.dishanhai.gt_shanhai.network.StarLifterVisualPacket;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.Vec3Argument;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/** 汇总命令装置和已成型主机，并向客户端同步位置、比例和动画起始 tick。 */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class StarLifterWorld {
    static final String DATA_NAME = "gt_shanhai_star_lifters";
    private static final Map<ResourceLocation, ClientInstallations> CLIENT = new ConcurrentHashMap<>();

    private record ClientInstallations(Map<String, StarLifterInstallation> byName,
                                       List<StarLifterInstallation> ordered) {
        static final ClientInstallations EMPTY = new ClientInstallations(Map.of(), List.of());
    }

    private StarLifterWorld() {}

    public static List<StarLifterInstallation> installations(Level level) {
        return level instanceof ServerLevel server ? data(server).snapshot
                : CLIENT.getOrDefault(level.dimension().location(), ClientInstallations.EMPTY).ordered();
    }

    public static List<StarLifterInstallation> acceptSnapshot(StarLifterSyncPacket packet, double tick) {
        var previous = CLIENT.getOrDefault(packet.dimension(), ClientInstallations.EMPTY);
        var byName = packet.fullSnapshot() ? new LinkedHashMap<String, StarLifterInstallation>()
                : new LinkedHashMap<>(previous.byName());
        var affected = new ArrayList<StarLifterInstallation>();
        if (packet.removed() != null) {
            var removed = byName.remove(packet.removed());
            if (removed != null) affected.add(removed);
        }
        for (var installation : packet.installations()) {
            var prior = previous.byName().get(installation.name());
            if (prior != null) {
                installation.reconcileSnapshot(prior, tick);
                affected.add(prior);
            }
            byName.put(installation.name(), installation);
        }
        CLIENT.put(packet.dimension(), new ClientInstallations(
                Collections.unmodifiableMap(byName), List.copyOf(byName.values())));
        return packet.fullSnapshot() ? previous.ordered() : affected;
    }

    public static void clearClient() {
        CLIENT.clear();
    }

    public static void acceptVisuals(ResourceLocation dimension, List<StarLifterVisualPacket.Update> updates, double tick,
                                     BiConsumer<StarLifterInstallation, StarLifterVisualState> transitioned) {
        var byName = CLIENT.getOrDefault(dimension, ClientInstallations.EMPTY).byName();
        for (var update : updates) {
            var installation = byName.get("controller:" + update.controller());
            if (installation == null || installation.startTick() != update.installationTick()) continue;
            var prior = installation.visual();
            if (Double.isFinite(tick)) installation.acceptVisual(update.visual(), tick);
            else installation.setVisual(update.visual());
            if (update.materials() != null) installation.setMaterials(update.materials());
            if (prior.mode() != update.visual().mode() || prior.spectrum() != update.visual().spectrum()) {
                transitioned.accept(installation, prior);
            }
        }
    }

    static StarLifterInstallation findController(Level level, String name, long start) {
        if (!(level instanceof ServerLevel)) {
            var installation = CLIENT.getOrDefault(level.dimension().location(), ClientInstallations.EMPTY).byName().get(name);
            return installation != null && installation.startTick() == start ? installation : null;
        }
        for (var installation : installations(level)) {
            if (installation.startTick() == start && installation.name().equals(name)) return installation;
        }
        return null;
    }

    public static boolean isReplaced(Level level, BlockPos pos) {
        for (var installation : installations(level)) {
            if (StarLifterStructure.replaces(installation, pos)) return true;
        }
        return false;
    }

    static void activateController(ServerLevel level, BlockPos pos, Vec3 center, float heading, long startTick,
                                   StarLifterVisualState visual, int controllerTier) {
        var data = data(level);
        var current = data.controllers.get(pos);
        if (current != null && current.heading() == heading) return;
        var installation = new StarLifterInstallation("controller:" + pos.asLong(), center,
                StarLifterInstallation.DEFAULT_RADIUS, heading, startTick);
        installation.setVisual(visual);
        installation.refreshMaterials(level, controllerTier);
        data.controllers.put(pos.immutable(), installation);
        data.refreshSnapshot();
        send(level, StarLifterSyncPacket.upsert(level.dimension().location(), installation));
    }

    static void materialChanged(ServerLevel level, BlockPos controller, BlockPos part, BlockState state) {
        var installation = data(level).controllers.get(controller);
        if (installation != null) installation.materialChanged(part, state);
    }

    static final int VISUAL_SYNC_TICKS = 5;

    @SubscribeEvent
    public static void updateVisuals(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)
                || level.getGameTime() % VISUAL_SYNC_TICKS != 0) return;
        List<StarLifterVisualPacket.Update> updates = null;
        for (var entry : data(level).controllers.entrySet()) {
            var pos = entry.getKey();
            var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
            if (chunk == null || !(MetaMachine.getMachine(chunk, pos) instanceof StarLifterControllerMachine machine)) continue;
            var installation = entry.getValue();
            var visual = machine.visualState(level);
            boolean visualChanged = !visual.equals(installation.visual());
            if (visualChanged) installation.setVisual(visual);
            var previous = installation.materials();
            var materials = installation.refreshMaterials(level, machine.materialControllerTier(level));
            if (!visualChanged && previous == materials) continue;
            if (updates == null) updates = new ArrayList<>();
            updates.add(new StarLifterVisualPacket.Update(pos.asLong(), installation.startTick(), visual,
                    materials == previous ? null : materials));
        }
        if (updates != null) {
            var target = PacketDistributor.DIMENSION.with(level::dimension);
            StarLifterVisualPacket.sendBatches(level.dimension().location(), updates,
                    packet -> ShanhaiNetwork.CHANNEL.send(target, packet));
        }
    }

    static void deactivateController(ServerLevel level, BlockPos pos) {
        var data = data(level);
        var removed = data.controllers.remove(pos);
        if (removed == null) return;
        data.refreshSnapshot();
        send(level, StarLifterSyncPacket.remove(level.dimension().location(), removed.name()));
    }

    static CaptureReserve captureReserve(ServerLevel level, BlockPos center) {
        var data = data(level);
        return data.reserves.computeIfAbsent(center, ignored -> new CaptureReserve(data, 0, 0));
    }

    /** The reserve belongs to the stellar center, including across controller replacement. */
    static final class CaptureReserve {
        private final Data data;
        private long spent;
        private int blockedCost;

        private CaptureReserve(Data data, long spent, int blockedCost) {
            this.data = data;
            this.spent = spent;
            this.blockedCost = blockedCost;
        }

        long remaining() { return Math.max(0, StellarCaptureRules.current().workTicks() - spent); }
        long spent() { return spent; }
        int blockedCost() { return blockedCost; }

        boolean depleted() {
            return remaining() == 0;
        }

        void block(int cost) {
            if (blockedCost == cost) return;
            blockedCost = cost;
            data.setDirty();
        }

        boolean extract(int cost) {
            boolean wasDepleted = depleted();
            int debit = (int) Math.min(cost, remaining());
            if (debit > 0) spent += debit;
            boolean changed = debit > 0 || blockedCost != 0;
            blockedCost = 0;
            if (changed) data.setDirty();
            return !wasDepleted && depleted();
        }

        void replenish() {
            restore(0, 0);
        }

        void restore(long spent, int blockedCost) {
            this.spent = spent;
            this.blockedCost = blockedCost;
            data.setDirty();
        }

        CompoundTag afterImage(ServerLevel level) {
            var image = new CompoundTag();
            image.putString("Dimension", level.dimension().location().toString());
            var saved = new CompoundTag();
            saved.put("data", data.save(new CompoundTag()));
            saved.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
            image.put("SavedData", saved);
            return image;
        }

        void markSaved() { data.setDirty(false); }
    }

    public static List<VoxelShape> collisions(Level level, Entity entity, AABB query) {
        if (entity != null && entity.isSpectator()) return List.of();
        List<VoxelShape> result = null;
        for (StarLifterInstallation installation : installations(level)) {
            if (!installation.bounds().intersects(query)) continue;
            if (result == null) result = new ArrayList<>();
            installation.collision(level.getGameTime()).append(query, result);
        }
        return result == null ? List.of() : result;
    }

    @SubscribeEvent
    public static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("shanhai").then(Commands.literal("star_lifter")
                .requires(source -> source.hasPermission(2))
                .then(Commands.literal("install").then(Commands.argument("name", StringArgumentType.word())
                        .then(Commands.argument("center", Vec3Argument.vec3())
                                .executes(ctx -> install(ctx.getSource(), StringArgumentType.getString(ctx, "name"),
                                        Vec3Argument.getVec3(ctx, "center"), StarLifterInstallation.DEFAULT_RADIUS, 0))
                                .then(Commands.argument("radius", FloatArgumentType.floatArg(
                                                StarLifterInstallation.MIN_RADIUS, StarLifterInstallation.MAX_RADIUS))
                                        .executes(ctx -> install(ctx.getSource(), StringArgumentType.getString(ctx, "name"),
                                                Vec3Argument.getVec3(ctx, "center"), FloatArgumentType.getFloat(ctx, "radius"), 0))
                                        .then(Commands.argument("heading", FloatArgumentType.floatArg(-180, 180))
                                                .executes(ctx -> install(ctx.getSource(), StringArgumentType.getString(ctx, "name"),
                                                        Vec3Argument.getVec3(ctx, "center"), FloatArgumentType.getFloat(ctx, "radius"),
                                                        FloatArgumentType.getFloat(ctx, "heading"))))))))
                .then(Commands.literal("remove").then(Commands.argument("name", StringArgumentType.word())
                        .suggests((ctx, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(
                                data(ctx.getSource().getLevel()).entries.keySet(), builder))
                        .executes(ctx -> remove(ctx.getSource(), StringArgumentType.getString(ctx, "name")))))
                .then(Commands.literal("list").executes(ctx -> list(ctx.getSource())))));
    }

    private static int install(CommandSourceStack source, String name, Vec3 center, float radius, float heading) {
        if (name.length() > 64 || name.startsWith("controller:") || !Level.isInSpawnableBounds(BlockPos.containing(center))) {
            source.sendFailure(Component.translatable("gt_shanhai.star_lifter.install.invalid"));
            return 0;
        }
        ServerLevel level = source.getLevel();
        var data = data(level);
        var installation = new StarLifterInstallation(name, center, radius, heading, level.getGameTime());
        if (data.entries.putIfAbsent(name, installation) != null) {
            source.sendFailure(Component.translatable("gt_shanhai.star_lifter.install.exists", name));
            return 0;
        }
        data.changed();
        send(level, StarLifterSyncPacket.upsert(level.dimension().location(), installation));
        source.sendSuccess(() -> Component.translatable("gt_shanhai.star_lifter.install.created", name, radius, heading), true);
        return 1;
    }

    private static int remove(CommandSourceStack source, String name) {
        ServerLevel level = source.getLevel();
        var data = data(level);
        if (data.entries.remove(name) == null) {
            source.sendFailure(Component.translatable("gt_shanhai.star_lifter.install.missing", name));
            return 0;
        }
        data.changed();
        send(level, StarLifterSyncPacket.remove(level.dimension().location(), name));
        source.sendSuccess(() -> Component.translatable("gt_shanhai.star_lifter.install.removed", name), true);
        return 1;
    }

    private static int list(CommandSourceStack source) {
        var entries = data(source.getLevel()).entries;
        source.sendSuccess(() -> Component.translatable(entries.isEmpty() ? "gt_shanhai.star_lifter.install.empty"
                : "gt_shanhai.star_lifter.install.list", String.join(", ", entries.keySet())), false);
        return entries.size();
    }

    private static void send(ServerLevel level, StarLifterSyncPacket packet) {
        ShanhaiNetwork.CHANNEL.send(PacketDistributor.DIMENSION.with(level::dimension), packet);
    }

    @SubscribeEvent
    public static void join(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player);
    }

    @SubscribeEvent
    public static void changeDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) send(player);
    }

    private static void send(ServerPlayer player) {
        var level = player.serverLevel();
        var target = PacketDistributor.PLAYER.with(() -> player);
        StarLifterSyncPacket.sendFull(level.dimension().location(), installations(level),
                packet -> ShanhaiNetwork.CHANNEL.send(target, packet));
    }

    private static Data data(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(Data::load, Data::new, DATA_NAME);
    }

    private static final class Data extends SavedData {
        private final Map<String, StarLifterInstallation> entries = new LinkedHashMap<>();
        private final Map<BlockPos, StarLifterInstallation> controllers = new LinkedHashMap<>();
        private final Map<BlockPos, CaptureReserve> reserves = new LinkedHashMap<>();
        private List<StarLifterInstallation> snapshot = List.of();

        static Data load(CompoundTag tag) {
            var data = new Data();
            for (Tag entry : tag.getList("Installations", Tag.TAG_COMPOUND)) {
                try {
                    var installation = StarLifterInstallation.load((CompoundTag) entry);
                    if (installation.isController()) throw new IllegalArgumentException("Reserved Star Lifter name");
                    data.entries.putIfAbsent(installation.name(), installation);
                } catch (IllegalArgumentException exception) {
                    GTDishanhaiMod.LOGGER.warn("跳过损坏的摘星者装置记录", exception);
                }
            }
            for (Tag entry : tag.getList("CaptureReserves", Tag.TAG_COMPOUND)) {
                var reserve = (CompoundTag) entry;
                if (!reserve.contains("Center", Tag.TAG_LONG)) continue;
                data.reserves.put(BlockPos.of(reserve.getLong("Center")), new CaptureReserve(data,
                        Math.max(0, reserve.getLong("Spent")), Math.max(0, reserve.getInt("BlockedCost"))));
            }
            data.refreshSnapshot();
            return data;
        }

        void changed() {
            refreshSnapshot();
            setDirty();
        }

        void refreshSnapshot() {
            var installations = new ArrayList<>(entries.values());
            installations.addAll(controllers.values());
            snapshot = List.copyOf(installations);
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            var list = new ListTag();
            entries.values().forEach(entry -> list.add(entry.save()));
            tag.put("Installations", list);
            var capture = new ListTag();
            reserves.forEach((center, reserve) -> {
                if (reserve.spent == 0 && reserve.blockedCost == 0) return;
                var entry = new CompoundTag();
                entry.putLong("Center", center.asLong());
                entry.putLong("Spent", reserve.spent);
                entry.putInt("BlockedCost", reserve.blockedCost);
                capture.add(entry);
            });
            tag.put("CaptureReserves", capture);
            return tag;
        }
    }
}
