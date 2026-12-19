package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEKey;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import com.dishanhai.gt_shanhai.api.ae.DShanhaiVirtualCellSavedData;
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumResearch;
import com.gregtechceu.gtceu.api.machine.MetaMachine;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ByteTag;
import net.minecraft.nbt.IntTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.level.storage.DimensionDataStorage;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraftforge.event.server.ServerAboutToStartEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.math.BigInteger;
import java.io.File;
import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static java.math.BigInteger.ZERO;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class StellarEvolutionSavedData extends SavedData {
    private static final String DATA_ID = "gt_shanhai_stellar_evolution";
    private static final int SCHEMA = 3;
    private static final int SPECTRUM_BATCH_VERSION = 1;
    private static final List<String> LEGACY_STAR_TYPES = List.of("red_dwarf", "yellow_dwarf",
            "white_main_sequence", "blue_giant", "red_supergiant", "blue_supergiant", "supermassive",
            "universal_source");
    private static final int MAX_INPUT_DIGITS = 4096;
    private static final String PORT_COMMIT = "PendingPortChunks";

    private final Map<UUID, StellarEvolutionProgress> owners = new LinkedHashMap<>();
    private final Map<GlobalPos, Map<UUID, Site>> sites = new LinkedHashMap<>();
    private final Map<UUID, Map<GlobalPos, Site>> sitesByOwner = new LinkedHashMap<>();
    private final Map<UUID, Star> stars = new LinkedHashMap<>();
    private long starTopologyRevision;
    private final Map<UUID, StellarLegacyRecord> legacy = new LinkedHashMap<>();
    private CompoundTag pendingPorts;
    private boolean unavailable;
    private boolean checkedNaturalReserves;

    enum Commit { ACTIVATE, TRANSFER, UPGRADE, RESEARCH, REACTIVATE }

    static boolean canMutate() {
        return com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard.allowsMutation();
    }

    boolean available() { return !unavailable && pendingPorts == null; }

    static StellarEvolutionSavedData get(MinecraftServer server) {
        var data = loadLedger(server.overworld().getDataStorage(), ledgerFile(server));
        if (!data.checkedNaturalReserves && data.available() && canMutate()) {
            var rules = StellarEvolutionConfig.current();
            if (rules != null) {
                int changed = data.rebalanceNaturalReserves(rules);
                data.checkedNaturalReserves = true;
                if (changed > 0) GTDishanhaiMod.LOGGER.info("Rebalanced reserves of {} natural stars", changed);
            }
        }
        return data;
    }

    static StellarEvolutionSavedData loadLedger(DimensionDataStorage storage, Path file) {
        return storage.computeIfAbsent(StellarEvolutionSavedData::load, () -> {
            var data = new StellarEvolutionSavedData();
            if (!Files.notExists(file)) {
                GTDishanhaiMod.LOGGER.error("Stellar operations suspended. Preserve and restore the unreadable ledger at {}", file);
                data.unavailable = true;
            }
            return data;
        }, DATA_ID);
    }

    public record PersonnelEvidence(Set<String> technologies, Set<String> certifications, Set<Integer> certifiedTiers, int tier,
                                    GlobalPos site, boolean started, boolean finalStageSettled,
                                    boolean researchComplete, boolean legacyClaimed) {}

    /** Reads account progress and committed site receipts without loading any chunks or changing research. */
    public static PersonnelEvidence personnelEvidence(MinecraftServer server, UUID owner) {
        var data = server.overworld().getDataStorage().get(StellarEvolutionSavedData::load, DATA_ID);
        if (data == null || !data.available()) return null;
        return data.personnelEvidence(owner, StellarEvolutionConfig.current());
    }

    PersonnelEvidence personnelEvidence(UUID owner, StellarEvolutionRules rules) {
        var research = progress(owner);
        var legacy = legacy(owner);
        if (research == null && legacy == null) return null;
        var technologies = new LinkedHashSet<String>();
        int tier = 0;
        if (rules != null && research != null) {
            for (var id : rules.technologies().keySet()) if (research.level(id) > 0) technologies.add(id);
            tier = rules.stages().get(Math.min(research.stage(), rules.stages().size() - 1)).tier();
        }
        var certifications = new LinkedHashSet<String>();
        var certifiedTiers = new LinkedHashSet<Integer>();
        GlobalPos site = null;
        boolean started = false;
        boolean finalStageSettled = false;
        int highestStage = -1;
        long highestSequence = -1;
        for (var entry : sitesByOwner.getOrDefault(owner, Map.of()).entrySet()) {
            var owned = entry.getValue();
            long sequence = owned.stock.sequence();
            if (owned.highestSettledStage > highestStage
                    || owned.highestSettledStage == highestStage && sequence > highestSequence) {
                site = entry.getKey();
                highestStage = owned.highestSettledStage;
                highestSequence = sequence;
            }
            started |= sequence > 0;
            finalStageSettled |= sequence > 0 && rules != null
                    && owned.highestSettledStage == rules.stages().size() - 1;
            for (int candidate = 1; candidate <= 4; candidate++) {
                if (owned.certifications.contains(Integer.toString(candidate), Tag.TAG_COMPOUND)) {
                    certifiedTiers.add(candidate);
                }
            }
            if (rules == null) continue;
            var records = owned.certifications.getCompound("Nodes");
            for (var id : records.getAllKeys()) {
                var node = rules.engineering().getNodes().get(id);
                if (node != null && records.getCompound(id).contains("passed", Tag.TAG_COMPOUND)
                        && (node.getKind() == StellarEngineeringCertification.Kind.STRUCTURE_CERTIFICATION
                        || node.getKind() == StellarEngineeringCertification.Kind.SYSTEM_CERTIFICATION)) {
                    certifications.add(id);
                }
            }
        }
        return new PersonnelEvidence(Set.copyOf(technologies), Set.copyOf(certifications), Set.copyOf(certifiedTiers),
                tier, site, started,
                finalStageSettled, rules != null && research != null && StellarCulture.treeComplete(rules, research),
                legacy != null && legacy.claimed());
    }

    private void putSite(GlobalPos position, Site site) {
        sites.computeIfAbsent(position, ignored -> new LinkedHashMap<>()).put(site.owner, site);
        sitesByOwner.computeIfAbsent(site.owner, ignored -> new LinkedHashMap<>()).put(position, site);
    }

    public static StarLifterControllerMachine nearbyPersonnelTerminal(ServerPlayer player, String certification) {
        var level = player.serverLevel();
        var data = level.getServer().overworld().getDataStorage().get(StellarEvolutionSavedData::load, DATA_ID);
        if (data == null || !data.available() || player.isSpectator() || player.containerMenu != player.inventoryMenu) {
            return null;
        }
        StarLifterControllerMachine nearest = null;
        double distance = Double.POSITIVE_INFINITY;
        for (var entry : data.sitesByOwner.getOrDefault(player.getUUID(), Map.of()).entrySet()) {
            var position = entry.getKey();
            if (position.dimension() != level.dimension()) continue;
            double candidate = player.distanceToSqr(Vec3.atCenterOf(position.pos()));
            if (candidate >= distance || candidate > 64 || !level.hasChunkAt(position.pos())) continue;
            var certificates = entry.getValue().certifications.getCompound("Nodes");
            if (!certification.isEmpty() && !certificates.getCompound(certification).contains("passed", Tag.TAG_COMPOUND)) {
                continue;
            }
            if (MetaMachine.getMachine(level, position.pos()) instanceof StarLifterControllerMachine machine
                    && machine.canManageEvolution(player, entry.getValue().owner)) {
                nearest = machine;
                distance = candidate;
            }
        }
        return nearest;
    }

    @SubscribeEvent
    public static void recoverPorts(ServerAboutToStartEvent event) throws IOException {
        var server = event.getServer();
        var destination = ledgerFile(server);
        var root = readStartupLedger(destination);
        if (root == null) return;
        var data = root.getCompound("data");
        if (!data.contains(PORT_COMMIT)) return;
        if (!data.contains(PORT_COMMIT, Tag.TAG_COMPOUND)) {
            throw new IOException("Invalid stellar port recovery marker: " + destination);
        }
        try {
            load(data);
        } catch (RuntimeException failure) {
            throw new IOException("Could not load stellar ledger before port recovery: " + destination, failure);
        }
        var pending = data.getCompound(PORT_COMMIT);
        int recovered = recoverPending(server.getWorldPath(LevelResource.ROOT), destination, pending);
        if (pending.getBoolean("SingleplayerOwner")) {
            // The server can already hold level.dat's old embedded player tag.
            var loadedPlayer = server.getWorldData().getLoadedPlayerTag();
            if (loadedPlayer != null) {
                for (var key : java.util.List.copyOf(loadedPlayer.getAllKeys())) loadedPlayer.remove(key);
                loadedPlayer.merge(pending.getCompound("PlayerData"));
            }
        }
        data.remove(PORT_COMMIT);
        writeAtomic(destination, root);
        GTDishanhaiMod.LOGGER.info("Recovered {} stellar port chunk(s) and reconciled after-images", recovered);
    }

    static int recoverPending(Path world, Path ledger, CompoundTag pending) throws IOException {
        var groups = pendingChunks(pending);
        var files = portAfterImages(world, ledger, pending);
        for (var dimension : groups.keySet()) {
            var region = dimensionFolder(world, dimension).resolve("region");
            if (Files.exists(region) && !Files.isDirectory(region)) throw new IOException("Invalid stellar port region: " + region);
        }
        for (var file : files.keySet()) {
            if (Files.isDirectory(file)) throw new IOException("Invalid stellar port file: " + file);
        }
        if (groups.isEmpty() && files.isEmpty()) throw new IOException("Empty stellar transfer commit");
        recoverChunkAfterImages(world, groups);
        writeAfterImages(files);
        return groups.values().stream().mapToInt(ListTag::size).sum();
    }

    static CompoundTag readStartupLedger(Path file) {
        if (Files.notExists(file)) return null;
        try {
            return NbtIo.readCompressed(file.toFile());
        } catch (IOException | RuntimeException failure) {
            GTDishanhaiMod.LOGGER.error("Cannot read stellar ledger before startup. Stellar operations will remain suspended: {}", file, failure);
            return null;
        }
    }

    static Map<ResourceKey<Level>, ListTag> pendingChunks(CompoundTag pending) throws IOException {
        var groups = new LinkedHashMap<ResourceKey<Level>, ListTag>();
        if (pending.contains("ChunkDimensions")) {
            for (var entry : compoundList(pending, "ChunkDimensions")) {
                var group = (CompoundTag) entry;
                if (!group.contains("Chunks")) throw new IOException("Missing stellar port chunk group");
                readChunkGroup(groups, group);
            }
        } else {
            readChunkGroup(groups, pending);
        }
        return groups;
    }

    static void recoverChunkAfterImages(Path world, Map<ResourceKey<Level>, ListTag> groups) throws IOException {
        for (var group : groups.entrySet()) {
            var directory = dimensionFolder(world, group.getKey()).resolve("region");
            StellarPortJournal.writeBeforeWorldLoad(directory, group.getValue());
        }
    }

    private static void readChunkGroup(Map<ResourceKey<Level>, ListTag> groups, CompoundTag group) throws IOException {
        if (!group.contains("Chunks")) return;
        var chunks = compoundList(group, "Chunks");
        if (chunks.isEmpty()) return;
        var dimension = readDimension(group);
        if (groups.putIfAbsent(dimension, chunks) != null) {
            throw new IOException("Duplicate stellar port chunk dimension: " + dimension.location());
        }
        var positions = new LinkedHashSet<Long>();
        for (var item : chunks) {
            var entry = (CompoundTag) item;
            if (!entry.contains("xPos", Tag.TAG_INT) || !entry.contains("zPos", Tag.TAG_INT)
                    || !positions.add(ChunkPos.asLong(entry.getInt("xPos"), entry.getInt("zPos")))) {
                throw new IOException("Invalid stellar port chunk after-image: " + dimension.location());
            }
        }
    }

    private static ListTag compoundList(CompoundTag root, String key) throws IOException {
        if (!(root.get(key) instanceof ListTag list) || (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND)) {
            throw new IOException("Invalid stellar port list: " + key);
        }
        return list;
    }

    private static ResourceKey<Level> readDimension(CompoundTag root) throws IOException {
        var id = ResourceLocation.tryParse(root.getString("Dimension"));
        if (id == null || id.getPath().isEmpty()) throw new IOException("Invalid stellar port dimension");
        return ResourceKey.create(Registries.DIMENSION, id);
    }

    private static Path dimensionFolder(Path world, ResourceKey<Level> dimension) throws IOException {
        var root = world.toAbsolutePath().normalize();
        var folder = DimensionType.getStorageFolder(dimension, root).normalize();
        if (!folder.startsWith(root)) throw new IOException("Stellar port dimension is outside the world");
        return folder;
    }

    void commit(ServerLevel level, Commit kind) {
        commit(level, kind, null);
    }

    void commit(ServerLevel level, Commit kind, StellarPortJournal movement) {
        var server = level.getServer();
        if (!canMutate() || unavailable || pendingPorts != null) throw new IllegalStateException("Stellar ledger is unavailable");
        boolean durable = false;
        var profiler = server.getProfiler();
        profiler.push("snapshot_ports");
        try {
            if (movement != null) {
                var chunks = movement.snapshot();
                var wireless = movement.snapshotWireless(level);
                var virtualCells = movement.snapshotVirtualCells(level);
                var classicReserve = movement.snapshotClassicReserve(level);
                if (chunks.isEmpty() && wireless == null && virtualCells == null && movement.hasPortReceipt()) {
                    throw new IllegalStateException("Stellar port transfer has no persisted receipt");
                }
                var player = movement.player();
                if (!chunks.isEmpty() || wireless != null || virtualCells != null || classicReserve != null || player != null) {
                    pendingPorts = new CompoundTag();
                    pendingPorts.put("ChunkDimensions", chunks);
                    if (wireless != null) pendingPorts.put("WirelessEnergy", wireless);
                    if (virtualCells != null) pendingPorts.put("VirtualCells", virtualCells);
                    if (classicReserve != null) pendingPorts.put("ClassicReserves", classicReserve);
                    if (player != null) {
                        pendingPorts.putUUID("Player", player.getUUID());
                        pendingPorts.put("PlayerData", player.saveWithoutId(new CompoundTag()));
                        pendingPorts.putBoolean("SingleplayerOwner", server.isSingleplayerOwner(player.getGameProfile()));
                    }
                }
            }
            profiler.popPush("write_ledger");
            var destination = ledgerFile(server);
            var checkpoint = saveImage();
            writeAtomic(destination, checkpoint);
            durable = true;
            setDirty(false);
            if (movement != null) {
                movement.committed();
                if (pendingPorts != null) {
                    profiler.popPush("apply_after_images");
                    finishPorts(level, destination, checkpoint);
                }
                movement.markClassicReserveSaved();
            }
        } catch (IOException | RuntimeException failure) {
            if (!durable) pendingPorts = null;
            throw abort(level, kind, failure);
        } finally {
            profiler.pop();
        }
    }

    IllegalStateException abort(ServerLevel level, Commit kind, Throwable failure) {
        if (unavailable && failure instanceof IllegalStateException stopped) return stopped;
        unavailable = true;
        level.getServer().halt(false);
        return new IllegalStateException("Could not commit stellar " + kind, failure);
    }

    static void writePlayerAfterImage(Path root, CompoundTag pending) throws IOException {
        var files = new LinkedHashMap<Path, CompoundTag>();
        preparePlayerAfterImages(root, pending, files);
        writeAfterImages(files);
    }

    private static void preparePlayerAfterImages(Path root, CompoundTag pending, Map<Path, CompoundTag> files) throws IOException {
        if (!pending.contains("Player") && !pending.contains("PlayerData") && !pending.getBoolean("SingleplayerOwner")) return;
        if (!pending.hasUUID("Player") || !pending.contains("PlayerData", Tag.TAG_COMPOUND)) {
            throw new IOException("Invalid stellar player after-image");
        }
        var player = pending.getCompound("PlayerData");
        files.put(root.resolve("playerdata").resolve(pending.getUUID("Player") + ".dat"), player);
        if (pending.getBoolean("SingleplayerOwner")) {
            var file = root.resolve("level.dat");
            var source = Files.exists(file) ? file : root.resolve("level.dat_old");
            if (!Files.exists(source)) return;
            var world = NbtIo.readCompressed(source.toFile());
            if (!world.contains("Data", Tag.TAG_COMPOUND)) throw new IOException("Missing level.dat world data");
            world.getCompound("Data").put("Player", player);
            files.put(file, world);
        }
    }

    private void finishPorts(ServerLevel level, Path destination, CompoundTag checkpoint) throws IOException {
        var pending = pendingPorts;
        var files = portAfterImages(level.getServer().getWorldPath(LevelResource.ROOT), destination, pending);
        var targets = new LinkedHashMap<ServerLevel, ListTag>();
        for (var group : pendingChunks(pending).entrySet()) {
            var target = level.getServer().getLevel(group.getKey());
            if (target == null) throw new IOException("Stellar port dimension unavailable: " + group.getKey().location());
            targets.put(target, group.getValue());
        }
        var profiler = level.getServer().getProfiler();
        profiler.push("sync_regions");
        try {
            StellarPortJournal.writeLive(targets);
            profiler.popPush("sync_other_stores");
            writeAfterImages(files);
        } finally {
            profiler.pop();
        }
        // Keep the redo record until all changed stores are durable.
        pendingPorts = null;
        profiler.push("retire_redo");
        try {
            checkpoint.getCompound("data").remove(PORT_COMMIT);
            writeAtomic(destination, checkpoint);
            if (pending.contains("VirtualCells")) {
                DShanhaiVirtualCellSavedData.get(level.getServer()).setDirty(false);
            }
        } catch (IOException | RuntimeException failure) {
            pendingPorts = pending;
            throw failure;
        } finally {
            profiler.pop();
        }
    }

    private static Map<Path, CompoundTag> portAfterImages(Path world, Path ledger, CompoundTag pending) throws IOException {
        var directory = ledger.getParent();
        var files = new LinkedHashMap<Path, CompoundTag>();
        if (pending.contains("WirelessEnergy")) {
            files.put(directory.resolve("gtceu_wireless_energy.dat"), savedDataAfterImage(pending, "WirelessEnergy"));
        }
        if (pending.contains("VirtualCells")) {
            files.put(DShanhaiVirtualCellSavedData.dataFile(directory), savedDataAfterImage(pending, "VirtualCells"));
        }
        if (pending.contains("ClassicReserves")) {
            var capture = pending.getCompound("ClassicReserves");
            var folder = dimensionFolder(world, readDimension(capture));
            files.put(folder.resolve("data").resolve(StarLifterWorld.DATA_NAME + ".dat"),
                    savedDataAfterImage(capture, "SavedData"));
        }
        preparePlayerAfterImages(world, pending, files);
        return files;
    }

    static void writeVirtualCellsAfterImage(Path directory, CompoundTag pending) throws IOException {
        if (!pending.contains("VirtualCells")) return;
        writeAtomic(DShanhaiVirtualCellSavedData.dataFile(directory), savedDataAfterImage(pending, "VirtualCells"));
    }

    private static CompoundTag savedDataAfterImage(CompoundTag pending, String key) throws IOException {
        var snapshot = pending.getCompound(key);
        if (!snapshot.contains("DataVersion", Tag.TAG_INT) || !snapshot.contains("data", Tag.TAG_COMPOUND)) {
            throw new IOException("Invalid stellar saved data after-image: " + key);
        }
        return snapshot;
    }

    private static void writeAfterImages(Map<Path, CompoundTag> files) throws IOException {
        for (var file : files.entrySet()) writeAtomic(file.getKey(), file.getValue());
    }

    record Star(UUID id, UUID owner, String typeId, long seed, boolean artificial, StellarReserve reserve) {
        int requiredStage(StellarEvolutionRules rules) {
            var profile = rules.starType(typeId);
            return artificial ? 14 : profile == null ? Integer.MAX_VALUE : profile.stage();
        }

        BigInteger researchFactor(StellarEvolutionRules rules) {
            var profile = rules.starType(typeId);
            return artificial || profile == null ? ZERO : profile.researchFactor();
        }
    }

    static final class Site {
        final UUID owner;
        final UUID home;
        final ArrayList<UUID> targets;
        final StellarBatchLedger<AEKey> stock;
        final StellarTerminalLog engineeringLog = new StellarTerminalLog();
        CompoundTag certifications = new CompoundTag();
        CompoundTag taskHistory = new CompoundTag();
        StellarModernizationProject modernization;
        StellarExperimentBook experiments = new StellarExperimentBook();
        BigInteger energyBudget = ZERO;
        int controllerTier = 1;
        int progress;
        private int minimumHarvestStage;
        int exportCursor;
        long userLimit = Long.MAX_VALUE;
        boolean requireFullBatch;
        boolean holdOutput;
        StellarStarPriority priority = StellarStarPriority.BALANCED;
        net.minecraft.resources.ResourceLocation harvestRecipe = StellarHarvestRecipe.ID;
        net.minecraft.resources.ResourceLocation pendingHarvestRecipe;
        long lastParallel;
        String lastLimit = "request";
        CompoundTag lastHarvest = new CompoundTag();
        int highestSettledStage = -1;

        // Stage changes never retroactively improve a partially harvested batch.
        private int coveredStage(int operatingStage) {
            return progress == 0 ? operatingStage : Math.min(minimumHarvestStage, operatingStage);
        }

        int millenniumBonus(int operatingStage) {
            return MillenniumResearch.bonusPercent(coveredStage(operatingStage));
        }

        void advanceProgress(int operatingStage) {
            minimumHarvestStage = coveredStage(operatingStage);
            progress++;
        }

        void resetProgress() {
            progress = 0;
            minimumHarvestStage = 0;
        }

        private boolean migrateSpectrum(CompoundTag saved) {
            var active = StellarPlasmaSpectrum.canonical(harvestRecipe);
            var pending = StellarPlasmaSpectrum.canonical(pendingHarvestRecipe);
            boolean changed = !active.equals(harvestRecipe);
            if (active.equals(StellarPlasmaSpectrum.ID)) {
                // The merged recipe reuses the heavy-quark ID. Old single-output work cannot pay for a new batch.
                if (progress > 0 && (changed || !saved.contains("SpectrumBatchVersion"))) {
                    resetProgress();
                    changed = true;
                }
                if (active.equals(pending)) pending = null;
            }
            changed |= !java.util.Objects.equals(pending, pendingHarvestRecipe);
            harvestRecipe = active;
            pendingHarvestRecipe = pending;
            return changed;
        }

        long minimumBatch() {
            return requireFullBatch && !StellarPlasmaSpectrum.isPlasma(harvestRecipe) ? userLimit : 1;
        }

        Site(UUID owner, UUID home, StellarBatchLedger<AEKey> stock) {
            this.owner = owner;
            this.home = home;
            this.stock = stock;
            targets = new ArrayList<>();
            targets.add(home);
        }

        boolean permitsTarget(Star star) {
            return star != null && (star.id().equals(home) || star.owner().equals(owner));
        }
    }

    Site site(GlobalPos pos) {
        var local = sites.get(pos);
        return local == null || local.size() != 1 ? null : local.values().iterator().next();
    }

    Site site(GlobalPos pos, UUID owner) {
        return owner == null ? site(pos) : sitesByOwner.getOrDefault(owner, Map.of()).get(pos);
    }
    Star star(UUID id) { return stars.get(id); }
    long starTopologyRevision() { return starTopologyRevision; }
    StellarEvolutionProgress progress(UUID owner) { return owners.get(owner); }
    StellarLegacyRecord legacy(UUID player) { return legacy.get(player); }

    boolean claimLegacy(MinecraftServer server, StellarLegacyRecord record) {
        var file = ledgerFile(server);
        return prepareLegacy(file, record) && finishLegacy(file, record.player());
    }

    boolean prepareLegacy(Path file, StellarLegacyRecord record) {
        if (!canMutate() || legacy.putIfAbsent(record.player(), record) != null) return false;
        // The first checkpoint records the exact roll before the research grant is visible.
        if (checkpoint(file)) return true;
        legacy.remove(record.player());
        return false;
    }

    boolean finishLegacy(MinecraftServer server, UUID player) {
        return finishLegacy(ledgerFile(server), player);
    }

    boolean finishLegacy(Path file, UUID player) {
        var record = legacy.get(player);
        if (!canMutate() || record == null || record.claimed()) return false;
        var before = owners.get(record.account());
        if (before == null) return false;
        owners.put(record.account(), before.withLegacy(record.grant()));
        legacy.put(player, record.committed());
        if (checkpoint(file)) return true;
        owners.put(record.account(), before);
        legacy.put(player, record);
        return false;
    }

    private static Path ledgerFile(MinecraftServer server) {
        return server.getWorldPath(LevelResource.ROOT).resolve("data").resolve(DATA_ID + ".dat");
    }

    private boolean checkpoint(Path destination) {
        if (unavailable || pendingPorts != null) return false;
        try {
            saveAtomic(destination);
            setDirty(false);
            return true;
        } catch (IOException failure) {
            com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.error("Could not checkpoint stellar evolution", failure);
            return false;
        }
    }

    @Override
    public void save(File file) {
        if (!canMutate() || unavailable || pendingPorts != null || !isDirty()) return;
        try {
            saveAtomic(file.toPath());
            setDirty(false);
        } catch (IOException failure) {
            com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.error("Could not save stellar evolution to {}", file, failure);
        }
    }

    private void saveAtomic(Path destination) throws IOException {
        writeAtomic(destination, saveImage());
    }

    private CompoundTag saveImage() {
        var root = new CompoundTag();
        root.put("data", save(new CompoundTag()));
        root.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        return root;
    }

    private static void writeAtomic(Path destination, CompoundTag root) throws IOException {
        Files.createDirectories(destination.getParent());
        var staging = Files.createTempFile(destination.getParent(), DATA_ID, ".tmp");
        try {
            NbtIo.writeCompressed(root, staging.toFile());
            try (var channel = FileChannel.open(staging, StandardOpenOption.WRITE)) {
                channel.force(true);
            }
            Files.move(staging, destination, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } finally {
            Files.deleteIfExists(staging);
        }
    }

    Site claim(GlobalPos position, GlobalPos center, UUID owner, long worldSeed, long legacySpent, StellarEvolutionRules rules) {
        if (!available()) return null;
        var existing = site(position, owner);
        if (existing != null) return existing;
        var id = UUID.nameUUIDFromBytes((center.dimension().location() + ":" + center.pos().asLong())
                .getBytes(StandardCharsets.UTF_8));
        stars.computeIfAbsent(id, ignored -> {
            var star = generate(id, owner, 0, worldSeed, rules);
            star.reserve().extract(1, BigInteger.valueOf(legacySpent).min(star.reserve().accessible(1)));
            return star;
        });
        owners.computeIfAbsent(owner, ignored -> new StellarEvolutionProgress());
        var site = new Site(owner, id, new StellarBatchLedger<>());
        putSite(position, site);
        setDirty();
        return site;
    }

    UUID discover(Site site, int slot, int stage, long worldSeed, StellarEvolutionRules rules) {
        var id = siteStarId(site, "survey", slot);
        var existing = stars.get(id);
        if (existing != null) return stage >= existing.requiredStage(rules) ? id : null;
        int type = slot % rules.starTypes().size();
        if (stage < rules.starTypes().get(type).stage()) return null;
        stars.put(id, generate(id, site.owner, type, worldSeed, rules));
        setDirty();
        return id;
    }

    private UUID siteStarId(Site site, String purpose, int slot) {
        String home = site.home.toString();
        if (!stars.get(site.home).owner().equals(site.owner)) home += ":" + site.owner;
        return UUID.nameUUIDFromBytes((home + ":" + purpose + ":" + slot).getBytes(StandardCharsets.UTF_8));
    }

    private static Star generate(UUID id, UUID owner, int type, long worldSeed, StellarEvolutionRules rules) {
        var profile = rules.starTypes().get(type);
        long seed = worldSeed ^ id.getMostSignificantBits() ^ id.getLeastSignificantBits();
        var amount = StellarReserve.naturalAmount(seed, profile.minReserve(), profile.maxReserve());
        return new Star(id, owner, profile.id(), seed, false, new StellarReserve(amount, rules.depths()));
    }

    int rebalanceNaturalReserves(StellarEvolutionRules rules) {
        int changed = 0;
        for (var entry : stars.entrySet()) {
            var star = entry.getValue();
            if (star.artificial()) continue;
            var reserve = star.reserve().rebalanceDefault(star.seed(), rules.starType(star.typeId()), rules.depths());
            if (reserve == star.reserve()) continue;
            entry.setValue(new Star(star.id(), star.owner(), star.typeId(), star.seed(), false, reserve));
            changed++;
        }
        if (changed > 0) {
            starTopologyRevision++;
            setDirty();
        }
        return changed;
    }

    UUID createArtificial(Site site, int slot, UUID reconstruct, BigInteger units, StellarEvolutionRules rules,
                          StellarBatchLedger.Recipe<AEKey> recipe) {
        if (units.signum() <= 0) return null;
        var research = progress(site.owner);
        var previous = reconstruct == null ? null : stars.get(reconstruct);
        if (reconstruct != null && (previous == null || !previous.owner().equals(site.owner) && !reconstruct.equals(site.home)
                || previous.reserve().remaining().signum() != 0)) return null;
        UUID id = previous == null ? siteStarId(site, "artificial", slot) : previous.id();
        if (previous == null && stars.containsKey(id)) return null;
        var materialCost = new LinkedHashMap<AEKey, BigInteger>();
        var multiplier = units.multiply(StellarEvolutionProgress.MAX_YIELD_MULTIPLIER).add(BigInteger.ONE);
        recipe.outputs().forEach((key, quantity) -> materialCost.put(key, quantity.multiply(multiplier)));
        var energyCost = recipe.energy().multiply(units);
        var researchCost = units.multiply(BigInteger.TEN.pow(24));
        if (!site.stock.canInvest(materialCost, energyCost) || research.ledger().available().compareTo(researchCost) < 0) return null;
        var newLayers = new StellarReserve(units, rules.depths());
        var original = newLayers.originalLayers();
        if (previous != null) {
            var historical = previous.reserve().originalLayers();
            var combined = new ArrayList<BigInteger>(StellarReserve.DEPTHS);
            for (int i = 0; i < StellarReserve.DEPTHS; i++) combined.add(historical.get(i).add(original.get(i)));
            original = combined;
        }
        var star = new Star(id, previous == null ? site.owner : previous.owner(), "artificial",
                previous == null ? id.getLeastSignificantBits() : previous.seed(),
                true, new StellarReserve(original, newLayers.remainingLayers()));
        site.stock.invest(materialCost, energyCost);
        research.ledger().spend(researchCost);
        stars.put(id, star);
        starTopologyRevision++;
        setDirty();
        return id;
    }

    static BigInteger parseAmount(String value) {
        if (value.length() > MAX_INPUT_DIGITS) throw new IllegalArgumentException("Invalid stellar amount");
        return parseSavedAmount(value);
    }

    static BigInteger parseSavedAmount(String value) {
        if (value.isEmpty() || !value.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw new IllegalArgumentException("Invalid stellar amount");
        }
        return new BigInteger(value);
    }

    static BigInteger amount(CompoundTag tag, String key) {
        if (!tag.contains(key, Tag.TAG_STRING)) throw new IllegalArgumentException("Invalid stellar amount: " + key);
        return parseSavedAmount(tag.getString(key));
    }

    private static ListTag records(CompoundTag tag, String key) {
        if (!(tag.get(key) instanceof ListTag list) || (!list.isEmpty() && list.getElementType() != Tag.TAG_COMPOUND)) {
            throw new IllegalArgumentException("Invalid stellar ledger list: " + key);
        }
        return list;
    }

    private static int requiredInt(CompoundTag tag, String key) {
        if (tag.get(key) instanceof IntTag value) return value.getAsInt();
        throw new IllegalArgumentException("Invalid stellar ledger integer: " + key);
    }

    private static long requiredLong(CompoundTag tag, String key) {
        if (tag.get(key) instanceof LongTag value) return value.getAsLong();
        throw new IllegalArgumentException("Invalid stellar ledger long: " + key);
    }

    private static boolean requiredBoolean(CompoundTag tag, String key) {
        if (tag.get(key) instanceof ByteTag value) {
            byte stored = value.getAsByte();
            if (stored == 0 || stored == 1) return stored == 1;
        }
        throw new IllegalArgumentException("Invalid stellar ledger boolean: " + key);
    }

    private static String readStarType(CompoundTag star, int schema) {
        if (star.contains("TypeId", Tag.TAG_STRING) && !star.getString("TypeId").isBlank()) return star.getString("TypeId");
        if (schema == 1 && star.contains("Type", Tag.TAG_INT)) {
            int index = star.getInt("Type");
            var customOrder = StellarEvolutionConfig.legacyStarTypes();
            var order = customOrder.isEmpty() ? LEGACY_STAR_TYPES : customOrder;
            if (index >= 0 && index < order.size()) return order.get(index);
        }
        throw new IllegalArgumentException("Invalid stellar type");
    }

    static StellarEvolutionSavedData load(CompoundTag tag) {
        int schema = tag.getInt("Schema");
        if (schema < 1 || schema > SCHEMA) throw new IllegalArgumentException("Unknown stellar evolution schema");
        var data = new StellarEvolutionSavedData();
        if (tag.contains(PORT_COMMIT, Tag.TAG_COMPOUND)) data.pendingPorts = tag.getCompound(PORT_COMMIT);
        for (Tag entry : records(tag, "Stars")) {
            var star = (CompoundTag) entry;
            var original = star.getList("Original", Tag.TAG_STRING).stream().map(value -> parseSavedAmount(value.getAsString())).toList();
            var remaining = star.getList("Remaining", Tag.TAG_STRING).stream().map(value -> parseSavedAmount(value.getAsString())).toList();
            var id = star.getUUID("Id");
            boolean artificial = star.getBoolean("Artificial");
            String typeId = artificial ? "artificial" : readStarType(star, schema);
            data.stars.put(id, new Star(id, star.getUUID("Owner"), typeId, star.getLong("Seed"), artificial,
                    new StellarReserve(original, remaining)));
        }
        for (Tag entry : records(tag, "Owners")) {
            var owner = (CompoundTag) entry;
            var ledger = new StellarResearchLedger(amount(owner, "Earned"), amount(owner, "Spent"), amount(owner, "Remainder"),
                    owner.contains("MillenniumRemainder") ? requiredInt(owner, "MillenniumRemainder") : 0);
            if (!(owner.get("Technology") instanceof CompoundTag techs)) {
                throw new IllegalArgumentException("Invalid stellar ledger compound: Technology");
            }
            var levels = new LinkedHashMap<String, Integer>();
            for (String id : techs.getAllKeys()) levels.put(id, requiredInt(techs, id));
            var progress = new StellarEvolutionProgress(ledger, requiredInt(owner, "Stage"), levels,
                    requiredLong(owner, "Revision"));
            progress.restorePromotions(owner.getCompound("Promotions"));
            progress.restoreQueuePause(owner.getBoolean("QueuePaused"));
            if (owner.contains("QueueReserve")) progress.restoreQueueReserve(amount(owner, "QueueReserve"));
            for (var value : records(owner, "Queue")) {
                var order = (CompoundTag) value;
                if (!(order.get("Id") instanceof StringTag id)) {
                    throw new IllegalArgumentException("Invalid stellar research order ID");
                }
                progress.restoreQueue(new StellarEvolutionProgress.ResearchOrder(id.getAsString(), requiredInt(order, "Levels")));
            }
            data.owners.put(owner.getUUID("Id"), progress);
        }
        for (Tag entry : records(tag, "Sites")) {
            var saved = (CompoundTag) entry;
            var pos = GlobalPos.CODEC.parse(NbtOps.INSTANCE, saved.get("Position")).result().orElseThrow();
            var owner = saved.getUUID("Owner");
            var home = saved.getUUID("Home");
            if (!data.stars.containsKey(home) || !data.owners.containsKey(owner)) {
                throw new IllegalArgumentException("Stellar installation references missing data");
            }
            var stock = new StellarBatchLedger<>(readStock(saved, "Inputs"), readStock(saved, "Outputs"),
                    amount(saved, "Energy"), requiredLong(saved, "Sequence"));
            var site = new Site(owner, home, stock);
            site.certifications = saved.getCompound("Certifications");
            site.engineeringLog.load(saved.getCompound("TerminalObservations"));
            var taskHistory = saved.getCompound("ResearchTasks");
            if (!taskHistory.isEmpty()) {
                if (taskHistory.getInt("Version") != 1) throw new IllegalArgumentException("Unknown stellar task history version");
                site.taskHistory = taskHistory.getCompound("Completed");
            }
            if (saved.contains("Modernization", Tag.TAG_COMPOUND)) {
                site.modernization = StellarModernizationProject.load(saved.getCompound("Modernization"));
            }
            if (saved.contains("Experiments", Tag.TAG_COMPOUND)) {
                site.experiments = StellarExperimentBook.load(saved.getCompound("Experiments"));
            }
            if (saved.contains("EnergyBudget")) site.energyBudget = amount(saved, "EnergyBudget");
            var targets = records(saved, "Targets");
            if (targets.size() > StellarEvolutionRules.MAX_CONNECTIONS) throw new IllegalArgumentException("Oversized stellar network");
            if (!targets.isEmpty()) site.targets.clear();
            targets.stream().map(value -> ((CompoundTag) value).getUUID("Id")).forEach(id -> {
                if (!site.permitsTarget(data.star(id))) throw new IllegalArgumentException("Invalid stellar network target: " + id);
                if (!site.targets.contains(id)) site.targets.add(id);
            });
            site.controllerTier = requiredInt(saved, "ControllerTier");
            if (site.controllerTier < 1 || site.controllerTier > 4) throw new IllegalArgumentException("Invalid controller tier");
            site.progress = requiredInt(saved, "Progress");
            // A legacy batch has no record of paid computation. Preserve its progress at the base rate.
            if (site.progress > 0 && saved.contains("MinimumHarvestStage")) {
                site.minimumHarvestStage = requiredInt(saved, "MinimumHarvestStage");
                if (site.minimumHarvestStage < 0 || site.minimumHarvestStage > 14) {
                    throw new IllegalArgumentException("Invalid minimum harvest stage");
                }
            }
            site.userLimit = requiredLong(saved, "UserLimit");
            site.requireFullBatch = requiredBoolean(saved, "RequireFullBatch");
            site.holdOutput = requiredBoolean(saved, "HoldOutput");
            var priority = StellarStarPriority.parse(saved.getString("Priority"));
            if (priority != null) site.priority = priority;
            if (saved.contains("HarvestRecipe", Tag.TAG_STRING)) {
                var recipe = net.minecraft.resources.ResourceLocation.tryParse(saved.getString("HarvestRecipe"));
                if (recipe != null) site.harvestRecipe = recipe;
            }
            if (saved.contains("PendingHarvestRecipe", Tag.TAG_STRING)) {
                site.pendingHarvestRecipe = net.minecraft.resources.ResourceLocation.tryParse(saved.getString("PendingHarvestRecipe"));
            }
            site.lastParallel = saved.getLong("LastParallel");
            site.lastLimit = saved.getString("LastLimit");
            site.lastHarvest = saved.getCompound("LastHarvest");
            if (saved.contains("HighestSettledStage", Tag.TAG_INT)) {
                site.highestSettledStage = saved.getInt("HighestSettledStage");
            }
            if (site.progress < 0 || site.userLimit < 0 || site.lastParallel < 0) throw new IllegalArgumentException("Invalid stellar runtime values");
            if (saved.contains("SpectrumBatchVersion") && requiredInt(saved, "SpectrumBatchVersion") != SPECTRUM_BATCH_VERSION) {
                throw new IllegalArgumentException("Unknown stellar spectrum batch version");
            }
            if (site.migrateSpectrum(saved)) data.setDirty();
            data.putSite(pos, site);
        }
        for (var raw : records(tag, "Legacy")) {
            var record = StellarLegacyRecord.load((CompoundTag) raw);
            data.legacy.put(record.player(), record);
        }
        if (schema < SCHEMA) data.setDirty();
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putInt("Schema", SCHEMA);
        if (pendingPorts != null) tag.put(PORT_COMMIT, pendingPorts);
        var savedStars = new ListTag();
        stars.forEach((id, star) -> {
            var saved = new CompoundTag();
            saved.putUUID("Id", id);
            saved.putUUID("Owner", star.owner());
            saved.putString("TypeId", star.typeId());
            saved.putLong("Seed", star.seed());
            saved.putBoolean("Artificial", star.artificial());
            putLayers(saved, "Original", star.reserve().originalLayers());
            putLayers(saved, "Remaining", star.reserve().remainingLayers());
            savedStars.add(saved);
        });
        tag.put("Stars", savedStars);
        var savedOwners = new ListTag();
        owners.forEach((id, research) -> {
            var saved = new CompoundTag();
            saved.putUUID("Id", id);
            saved.putInt("Stage", research.stage());
            saved.putLong("Revision", research.revision());
            saved.putString("Earned", research.ledger().earned().toString());
            saved.putString("Spent", research.ledger().spent().toString());
            saved.putString("Remainder", research.ledger().remainder().toString());
            if (research.ledger().millenniumRemainder() != 0) {
                saved.putInt("MillenniumRemainder", research.ledger().millenniumRemainder());
            }
            var techs = new CompoundTag();
            research.technologies().forEach(techs::putInt);
            saved.put("Technology", techs);
            if (!research.promotions().isEmpty()) saved.put("Promotions", research.promotions());
            var queue = new ListTag();
            for (var order : research.queue()) {
                var line = new CompoundTag();
                line.putString("Id", order.id());
                line.putInt("Levels", order.levels());
                queue.add(line);
            }
            saved.put("Queue", queue);
            if (research.queuePaused()) saved.putBoolean("QueuePaused", true);
            if (research.queueReserve().signum() > 0) saved.putString("QueueReserve", research.queueReserve().toString());
            savedOwners.add(saved);
        });
        tag.put("Owners", savedOwners);
        var savedSites = new ListTag();
        sites.forEach((position, local) -> local.values().forEach(site -> {
            var saved = new CompoundTag();
            saved.put("Position", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, position).result().orElseThrow());
            saved.putUUID("Owner", site.owner);
            saved.putUUID("Home", site.home);
            if (site.engineeringLog.started()) saved.put("TerminalObservations", site.engineeringLog.save());
            saved.putInt("ControllerTier", site.controllerTier);
            if (!site.certifications.isEmpty()) saved.put("Certifications", site.certifications);
            if (!site.taskHistory.isEmpty()) {
                var tasks = new CompoundTag();
                tasks.putInt("Version", 1);
                tasks.put("Completed", site.taskHistory);
                saved.put("ResearchTasks", tasks);
            }
            if (site.modernization != null) saved.put("Modernization", site.modernization.saveForLedger());
            if (site.experiments.hasData()) saved.put("Experiments", site.experiments.save());
            if (site.energyBudget.signum() > 0) saved.putString("EnergyBudget", site.energyBudget.toString());
            saved.putInt("Progress", site.progress);
            if (site.progress > 0 && StellarPlasmaSpectrum.ID.equals(site.harvestRecipe)) {
                saved.putInt("SpectrumBatchVersion", SPECTRUM_BATCH_VERSION);
            }
            if (site.minimumHarvestStage > 0) saved.putInt("MinimumHarvestStage", site.minimumHarvestStage);
            saved.putLong("UserLimit", site.userLimit);
            saved.putBoolean("RequireFullBatch", site.requireFullBatch);
            saved.putBoolean("HoldOutput", site.holdOutput);
            saved.putString("Priority", site.priority.id());
            saved.putString("HarvestRecipe", site.harvestRecipe.toString());
            if (site.pendingHarvestRecipe != null) saved.putString("PendingHarvestRecipe", site.pendingHarvestRecipe.toString());
            saved.putLong("LastParallel", site.lastParallel);
            saved.putString("LastLimit", site.lastLimit);
            if (!site.lastHarvest.isEmpty()) saved.put("LastHarvest", site.lastHarvest);
            if (site.highestSettledStage >= 0) saved.putInt("HighestSettledStage", site.highestSettledStage);
            saved.putLong("Sequence", site.stock.sequence());
            saved.putString("Energy", site.stock.energy().toString());
            saveStock(saved, "Inputs", site.stock.inputs());
            saveStock(saved, "Outputs", site.stock.outputs());
            var targets = new ListTag();
            for (var id : site.targets) {
                var target = new CompoundTag();
                target.putUUID("Id", id);
                targets.add(target);
            }
            saved.put("Targets", targets);
            savedSites.add(saved);
        }));
        tag.put("Sites", savedSites);
        var records = new ListTag();
        legacy.values().forEach(record -> records.add(record.save()));
        tag.put("Legacy", records);
        return tag;
    }

    private static void putLayers(CompoundTag tag, String key, Iterable<BigInteger> layers) {
        var list = new ListTag();
        for (var layer : layers) list.add(net.minecraft.nbt.StringTag.valueOf(layer.toString()));
        tag.put(key, list);
    }

    static Map<AEKey, BigInteger> readStock(CompoundTag tag, String name) {
        var amounts = new LinkedHashMap<AEKey, BigInteger>();
        for (Tag entry : records(tag, name)) {
            var stock = (CompoundTag) entry;
            var key = AEKey.fromTagGeneric(stock.getCompound("Key"));
            if (key == null) throw new IllegalArgumentException("Unknown resource key in stellar inventory");
            amounts.merge(key, amount(stock, "Amount"), BigInteger::add);
        }
        return amounts;
    }

    static void saveStock(CompoundTag tag, String name, Map<AEKey, BigInteger> stock) {
        var list = new ListTag();
        stock.forEach((key, amount) -> {
            var entry = new CompoundTag();
            entry.put("Key", key.toTagGeneric());
            entry.putString("Amount", amount.toString());
            list.add(entry);
        });
        tag.put(name, list);
    }
}
