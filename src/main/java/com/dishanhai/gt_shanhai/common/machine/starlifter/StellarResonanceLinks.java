package com.dishanhai.gt_shanhai.common.machine.starlifter;

import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuStarLiftingModule;
import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuVisionCoreMachine;
import com.google.common.collect.HashBiMap;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;

/** 一份存档索引同时保留两端关系，获准的一端可在远端离线时解除链接。 */
public final class StellarResonanceLinks extends SavedData {
    private static final String DATA_ID = "gt_shanhai_stellar_resonance_links";
    private static final String STAR = "StarLifter";
    private static final String MODULE = "GuixuModule";
    private final HashBiMap<GlobalPos, GlobalPos> pairs = HashBiMap.create();

    public enum Result { LINKED, ALREADY_LINKED, STAR_OCCUPIED, MODULE_OCCUPIED, UNAVAILABLE, DENIED }

    public static StellarResonanceLinks get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(StellarResonanceLinks::load,
                StellarResonanceLinks::new, DATA_ID);
    }

    public Result connect(ServerPlayer player, GlobalPos star, GlobalPos module) {
        if (!StellarEvolutionSavedData.canMutate() || !player.serverLevel().dimension().equals(module.dimension())) {
            return Result.DENIED;
        }
        var server = player.serverLevel().getServer();
        if (!(loadedMachine(server, star) instanceof StarLifterControllerMachine controller)
                || !controller.isStructureAvailable()
                || !(loadedMachine(server, module) instanceof GuixuStarLiftingModule remote)
                || remote.isInValid() || !remote.isFormed()) return Result.UNAVAILABLE;
        if (!canConfigure(player, controller, controller.placedOwner())
                || !canConfigure(player, remote, remote.resonanceOwner())) return Result.DENIED;
        return connect(star, module);
    }

    public static boolean canConfigure(ServerPlayer player, GlobalPos address) {
        return switch (loadedMachine(player.serverLevel().getServer(), address)) {
            case StarLifterControllerMachine star -> canConfigure(player, star, star.placedOwner());
            case GuixuStarLiftingModule module -> canConfigure(player, module, module.resonanceOwner());
            case null, default -> false;
        };
    }

    private static boolean canConfigure(ServerPlayer player, MetaMachine machine, @Nullable UUID owner) {
        return !machine.isInValid() && machine.getLevel() instanceof ServerLevel level
                && level.mayInteract(player, machine.getPos())
                && canConfigureOwner(owner, player.getUUID(), player.hasPermissions(2));
    }

    static boolean canConfigureOwner(@Nullable UUID owner, UUID actor, boolean operator) {
        return operator || actor.equals(owner);
    }

    Result connect(GlobalPos star, GlobalPos module) {
        var existing = pairs.get(star);
        if (module.equals(existing)) return Result.ALREADY_LINKED;
        if (existing != null) return Result.STAR_OCCUPIED;
        if (pairs.containsValue(module)) return Result.MODULE_OCCUPIED;
        pairs.put(star, module);
        setDirty();
        return Result.LINKED;
    }

    public boolean unlink(GlobalPos address) {
        var removed = pairs.remove(address);
        if (removed == null) removed = pairs.inverse().remove(address);
        if (removed == null) return false;
        setDirty();
        return true;
    }

    @Nullable
    public GlobalPos starFor(GlobalPos module) {
        return pairs.inverse().get(module);
    }

    @Nullable
    GlobalPos moduleFor(GlobalPos star) {
        return pairs.get(star);
    }

    record Endpoint(GlobalPos address, GuixuVisionCoreMachine host, String state) {
        boolean resonant() { return "online".equals(state) || "working".equals(state); }
    }

    Endpoint endpoint(ServerLevel source, BlockPos pos, boolean formed) {
        var address = moduleFor(GlobalPos.of(source.dimension(), pos));
        if (address == null) return new Endpoint(null, null, "unbound");
        var remote = source.getServer().getLevel(address.dimension());
        if (remote == null) return new Endpoint(address, null, "unavailable");
        var target = address.pos();
        var chunk = remote.getChunkSource().getChunkNow(target.getX() >> 4, target.getZ() >> 4);
        if (chunk == null) return new Endpoint(address, null, "unloaded");
        if (!(MetaMachine.getMachine(chunk, target) instanceof GuixuStarLiftingModule module) || module.isInValid()) {
            return new Endpoint(address, null, "unavailable");
        }
        var host = module.getHost() instanceof GuixuVisionCoreMachine core ? core : null;
        String state = !formed || !module.isFormed() || host == null || !host.isFormed() ? "offline"
                : module.getRecipeLogic().isWorking() ? "working" : "online";
        return new Endpoint(address, host, state);
    }

    public static boolean starReady(MinecraftServer server, GlobalPos address) {
        return loadedMachine(server, address) instanceof StarLifterControllerMachine star && star.isStructureAvailable();
    }

    /** An independent Heliolift link requires the physical owner at both ends, including after replacement. */
    public static boolean supportsLift(ServerPlayer owner, GlobalPos address, boolean requireWork) {
        var server = owner.serverLevel().getServer();
        return StellarEvolutionSavedData.canMutate()
                && loadedMachine(server, address) instanceof StarLifterControllerMachine star
                && star.getLevel() instanceof ServerLevel level && level == server.getLevel(address.dimension())
                && star.getPos().equals(address.pos()) && owner.getUUID().equals(star.placedOwner())
                && star.isStructureAvailable() && !level.captureBlockSnapshots && !level.restoringBlockSnapshots
                && (!requireWork || star.harvestingNow(level)) && MachineEditAccess.allowed(owner, level, address.pos());
    }

    @Nullable
    private static MetaMachine loadedMachine(MinecraftServer server, GlobalPos address) {
        var level = server.getLevel(address.dimension());
        if (level == null) return null;
        var pos = address.pos();
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? null : MetaMachine.getMachine(chunk, pos);
    }

    static StellarResonanceLinks load(CompoundTag data) {
        var links = new StellarResonanceLinks();
        for (Tag entry : data.getList("Links", Tag.TAG_COMPOUND)) {
            var pair = (CompoundTag) entry;
            if (!pair.contains(STAR, Tag.TAG_COMPOUND) || !pair.contains(MODULE, Tag.TAG_COMPOUND)) continue;
            var star = GlobalPos.CODEC.parse(NbtOps.INSTANCE, pair.get(STAR)).result();
            var module = GlobalPos.CODEC.parse(NbtOps.INSTANCE, pair.get(MODULE)).result();
            if (star.isPresent() && module.isPresent() && !links.pairs.containsValue(module.get())) {
                links.pairs.putIfAbsent(star.get(), module.get());
            }
        }
        return links;
    }

    @Override
    public CompoundTag save(CompoundTag data) {
        var entries = new ListTag();
        pairs.forEach((star, module) -> {
            var pair = new CompoundTag();
            pair.put(STAR, GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, star).result().orElseThrow());
            pair.put(MODULE, GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, module).result().orElseThrow());
            entries.add(pair);
        });
        data.put("Links", entries);
        return data;
    }
}
