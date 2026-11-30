package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.stacks.AEKey;
import com.dishanhai.gt_shanhai.GTDishanhaiMod;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.dimension.DimensionType;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static java.math.BigInteger.ZERO;

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
public final class StellarEvolutionSavedData extends SavedData {
    private static final String DATA_ID = "gt_shanhai_stellar_evolution";
    private static final int SCHEMA = 2;
    private static final List<String> LEGACY_STAR_TYPES = List.of("red_dwarf", "yellow_dwarf",
            "white_main_sequence", "blue_giant", "red_supergiant", "blue_supergiant", "supermassive",
            "universal_source");
    private static final int MAX_DECIMAL_DIGITS = 4096;
    private static final String PORT_COMMIT = "PendingPortChunks";

    private final Map<UUID, StellarEvolutionProgress> owners = new LinkedHashMap<>();
    private final Map<GlobalPos, Site> sites = new LinkedHashMap<>();
    private final Map<UUID, Star> stars = new LinkedHashMap<>();
    private final Map<UUID, StellarLegacyRecord> legacy = new LinkedHashMap<>();
    private CompoundTag pendingPorts;
    private boolean unavailable;

    enum Commit { ACTIVATE, TRANSFER, UPGRADE, RESEARCH }

    static boolean canMutate() {
        return com.dishanhai.gt_shanhai.common.time.replay.ReplaySaveGuard.allowsMutation();
    }

    static StellarEvolutionSavedData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(StellarEvolutionSavedData::load,
                StellarEvolutionSavedData::new, DATA_ID);
    }

    @SubscribeEvent
    public static void recoverPorts(ServerAboutToStartEvent event) throws IOException {
        var server = event.getServer();
        var destination = ledgerFile(server);
        if (!Files.exists(destination)) return;
        var root = NbtIo.readCompressed(destination.toFile());
        var data = root.getCompound("data");
        if (!data.contains(PORT_COMMIT, Tag.TAG_COMPOUND)) return;
        var pending = data.getCompound(PORT_COMMIT);
        var dimension = ResourceKey.create(Registries.DIMENSION, new ResourceLocation(pending.getString("Dimension")));
        var chunks = pending.getList("Chunks", Tag.TAG_COMPOUND);
        if (chunks.isEmpty() && !pending.hasUUID("Player") && !pending.contains("WirelessEnergy", Tag.TAG_COMPOUND)) throw new IOException("Empty stellar transfer commit");
        if (!chunks.isEmpty()) {
            var directory = DimensionType.getStorageFolder(dimension, server.getWorldPath(LevelResource.ROOT)).resolve("region");
            StellarPortJournal.writeBeforeWorldLoad(directory, chunks);
        }
        writeWirelessAfterImage(destination, pending);
        writePlayerAfterImage(server.getWorldPath(LevelResource.ROOT), pending);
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
        GTDishanhaiMod.LOGGER.info("Recovered {} stellar port chunk(s) in {}", chunks.size(), dimension.location());
    }

    void commit(ServerLevel level, Commit kind) {
        commit(level, kind, null);
    }

    void commit(ServerLevel level, Commit kind, StellarPortJournal movement) {
        var server = level.getServer();
        if (!canMutate() || unavailable || pendingPorts != null) throw new IllegalStateException("Stellar ledger is unavailable");
        boolean durable = false;
        try {
            if (movement != null) {
                var chunks = movement.snapshot(level);
                var wireless = movement.snapshotWireless(level);
                if (chunks.isEmpty() && wireless == null && movement.hasPortReceipt()) {
                    throw new IllegalStateException("Stellar port transfer has no persisted receipt");
                }
                var player = movement.player();
                if (!chunks.isEmpty() || wireless != null || player != null) {
                    pendingPorts = new CompoundTag();
                    pendingPorts.putString("Dimension", level.dimension().location().toString());
                    pendingPorts.put("Chunks", chunks);
                    if (wireless != null) pendingPorts.put("WirelessEnergy", wireless);
                    if (player != null) {
                        pendingPorts.putUUID("Player", player.getUUID());
                        pendingPorts.put("PlayerData", player.saveWithoutId(new CompoundTag()));
                        pendingPorts.putBoolean("SingleplayerOwner", server.isSingleplayerOwner(player.getGameProfile()));
                    }
                }
            }
            saveAtomic(ledgerFile(server));
            durable = true;
            setDirty(false);
            if (movement != null) {
                movement.committed();
                if (pendingPorts != null) finishPorts(level);
            }
        } catch (IOException | RuntimeException failure) {
            if (!durable) pendingPorts = null;
            throw abort(level, kind, failure);
        }
    }

    IllegalStateException abort(ServerLevel level, Commit kind, Throwable failure) {
        if (unavailable && failure instanceof IllegalStateException stopped) return stopped;
        unavailable = true;
        level.getServer().halt(false);
        return new IllegalStateException("Could not commit stellar " + kind, failure);
    }

    static void writePlayerAfterImage(Path root, CompoundTag pending) throws IOException {
        if (!pending.hasUUID("Player")) return;
        if (!pending.contains("PlayerData", Tag.TAG_COMPOUND)) throw new IOException("Missing stellar player after-image");
        var player = pending.getCompound("PlayerData");
        writeAtomic(root.resolve("playerdata").resolve(pending.getUUID("Player") + ".dat"), player);
        if (pending.getBoolean("SingleplayerOwner")) {
            var file = root.resolve("level.dat");
            var source = Files.exists(file) ? file : root.resolve("level.dat_old");
            if (!Files.exists(source)) return;
            var world = NbtIo.readCompressed(source.toFile());
            if (!world.contains("Data", Tag.TAG_COMPOUND)) throw new IOException("Missing level.dat world data");
            world.getCompound("Data").put("Player", player);
            writeAtomic(file, world);
        }
    }

    private void finishPorts(ServerLevel level) throws IOException {
        var pending = pendingPorts;
        var chunks = pending.getList("Chunks", Tag.TAG_COMPOUND);
        if (!chunks.isEmpty()) StellarPortJournal.writeLive(level, chunks);
        var destination = ledgerFile(level.getServer());
        writeWirelessAfterImage(destination, pending);
        writePlayerAfterImage(level.getServer().getWorldPath(LevelResource.ROOT), pending);
        // Keep the redo record until the changed chunks, player and wireless energy data are durable.
        pendingPorts = null;
        try {
            saveAtomic(destination);
        } catch (IOException | RuntimeException failure) {
            pendingPorts = pending;
            throw failure;
        }
    }

    private static void writeWirelessAfterImage(Path ledger, CompoundTag pending) throws IOException {
        if (pending.contains("WirelessEnergy", Tag.TAG_COMPOUND)) {
            // GTMThings stores its wireless accounts in the overworld data directory.
            writeAtomic(ledger.resolveSibling("gtceu_wireless_energy.dat"), pending.getCompound("WirelessEnergy"));
        }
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
        CompoundTag certifications = new CompoundTag();
        int controllerTier = 1;
        int progress;
        int exportCursor;
        long userLimit = Long.MAX_VALUE;
        boolean requireFullBatch;
        boolean holdOutput;
        StellarStarPriority priority = StellarStarPriority.BALANCED;
        net.minecraft.resources.ResourceLocation harvestRecipe = StellarHarvestRecipe.ID;
        long lastParallel;
        String lastLimit = "request";

        Site(UUID owner, UUID home, StellarBatchLedger<AEKey> stock) {
            this.owner = owner;
            this.home = home;
            this.stock = stock;
            targets = new ArrayList<>();
            targets.add(home);
        }
    }

    Site site(GlobalPos pos) { return sites.get(pos); }
    Star star(UUID id) { return stars.get(id); }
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
        var root = new CompoundTag();
        root.put("data", save(new CompoundTag()));
        root.putInt("DataVersion", net.minecraft.SharedConstants.getCurrentVersion().getDataVersion().getVersion());
        writeAtomic(destination, root);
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
        var existing = sites.get(position);
        if (existing != null) return existing.owner.equals(owner) ? existing : null;
        var id = UUID.nameUUIDFromBytes((center.dimension().location() + ":" + center.pos().asLong())
                .getBytes(StandardCharsets.UTF_8));
        stars.computeIfAbsent(id, ignored -> {
            var star = generate(id, owner, 0, worldSeed, rules);
            star.reserve().extract(1, BigInteger.valueOf(legacySpent).min(star.reserve().accessible(1)));
            return star;
        });
        owners.computeIfAbsent(owner, ignored -> new StellarEvolutionProgress());
        var site = new Site(owner, id, new StellarBatchLedger<>());
        sites.put(position, site);
        setDirty();
        return site;
    }

    UUID discover(Site site, int slot, int stage, long worldSeed, StellarEvolutionRules rules) {
        var id = UUID.nameUUIDFromBytes((site.home + ":survey:" + slot).getBytes(StandardCharsets.UTF_8));
        var existing = stars.get(id);
        if (existing != null) return stage >= existing.requiredStage(rules) ? id : null;
        int type = slot % rules.starTypes().size();
        if (stage < rules.starTypes().get(type).stage()) return null;
        stars.put(id, generate(id, site.owner, type, worldSeed, rules));
        setDirty();
        return id;
    }

    boolean canConnect(UUID id, UUID owner, int stage, StellarEvolutionRules rules) {
        var star = stars.get(id);
        return star != null && star.owner().equals(owner) && stage >= star.requiredStage(rules);
    }

    private static Star generate(UUID id, UUID owner, int type, long worldSeed, StellarEvolutionRules rules) {
        var profile = rules.starTypes().get(type);
        long seed = worldSeed ^ id.getMostSignificantBits() ^ id.getLeastSignificantBits();
        var random = new java.util.Random(seed);
        var minimum = profile.minReserve();
        var range = profile.maxReserve().subtract(minimum);
        var spread = new BigInteger(range.bitLength() + 32, random).mod(range);
        return new Star(id, owner, profile.id(), seed, false, new StellarReserve(minimum.add(spread), rules.depths()));
    }

    UUID createArtificial(Site site, int slot, UUID reconstruct, BigInteger units, StellarEvolutionRules rules,
                          StellarBatchLedger.Recipe<AEKey> recipe) {
        if (units.signum() <= 0) return null;
        var research = progress(site.owner);
        var previous = reconstruct == null ? null : stars.get(reconstruct);
        if (reconstruct != null && (previous == null || !previous.owner().equals(site.owner)
                || previous.reserve().remaining().signum() != 0)) return null;
        UUID id = previous == null ? UUID.nameUUIDFromBytes((site.home + ":artificial:" + slot)
                .getBytes(StandardCharsets.UTF_8)) : previous.id();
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
        var star = new Star(id, site.owner, "artificial", previous == null ? id.getLeastSignificantBits() : previous.seed(),
                true, new StellarReserve(original, newLayers.remainingLayers()));
        site.stock.invest(materialCost, energyCost);
        research.ledger().spend(researchCost);
        stars.put(id, star);
        setDirty();
        return id;
    }

    static BigInteger parseAmount(String value) {
        if (value.isEmpty() || value.length() > MAX_DECIMAL_DIGITS
                || !value.chars().allMatch(c -> c >= '0' && c <= '9')) {
            throw new IllegalArgumentException("Invalid stellar amount");
        }
        return new BigInteger(value);
    }

    private static BigInteger amount(CompoundTag tag, String key) {
        return tag.contains(key, Tag.TAG_STRING) ? parseAmount(tag.getString(key)) : ZERO;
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
        if (schema != 1 && schema != SCHEMA) throw new IllegalArgumentException("Unknown stellar evolution schema");
        var data = new StellarEvolutionSavedData();
        if (tag.contains(PORT_COMMIT, Tag.TAG_COMPOUND)) data.pendingPorts = tag.getCompound(PORT_COMMIT);
        for (Tag entry : tag.getList("Stars", Tag.TAG_COMPOUND)) {
            var star = (CompoundTag) entry;
            var original = star.getList("Original", Tag.TAG_STRING).stream().map(value -> parseAmount(value.getAsString())).toList();
            var remaining = star.getList("Remaining", Tag.TAG_STRING).stream().map(value -> parseAmount(value.getAsString())).toList();
            var id = star.getUUID("Id");
            boolean artificial = star.getBoolean("Artificial");
            String typeId = artificial ? "artificial" : readStarType(star, schema);
            data.stars.put(id, new Star(id, star.getUUID("Owner"), typeId, star.getLong("Seed"), artificial,
                    new StellarReserve(original, remaining)));
        }
        for (Tag entry : tag.getList("Owners", Tag.TAG_COMPOUND)) {
            var owner = (CompoundTag) entry;
            var ledger = new StellarResearchLedger(amount(owner, "Earned"), amount(owner, "Spent"), amount(owner, "Remainder"));
            var levels = new LinkedHashMap<String, Integer>();
            var techs = owner.getCompound("Technology");
            for (String id : techs.getAllKeys()) levels.put(id, techs.getInt(id));
            var progress = new StellarEvolutionProgress(ledger, owner.getInt("Stage"), levels, owner.getLong("Revision"));
            progress.restorePromotions(owner.getCompound("Promotions"));
            progress.restoreQueuePause(owner.getBoolean("QueuePaused"));
            for (var value : owner.getList("Queue", Tag.TAG_COMPOUND)) {
                var order = (CompoundTag) value;
                progress.restoreQueue(new StellarEvolutionProgress.ResearchOrder(order.getString("Id"), order.getInt("Levels")));
            }
            data.owners.put(owner.getUUID("Id"), progress);
        }
        for (Tag entry : tag.getList("Sites", Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) entry;
            var pos = GlobalPos.CODEC.parse(NbtOps.INSTANCE, saved.get("Position")).result().orElseThrow();
            var owner = saved.getUUID("Owner");
            var home = saved.getUUID("Home");
            if (!data.stars.containsKey(home) || !data.owners.containsKey(owner)) {
                throw new IllegalArgumentException("Stellar installation references missing data");
            }
            var stock = new StellarBatchLedger<>(readStock(saved, "Inputs"), readStock(saved, "Outputs"),
                    amount(saved, "Energy"), saved.getLong("Sequence"));
            var site = new Site(owner, home, stock);
            site.certifications = saved.getCompound("Certifications");
            var targets = saved.getList("Targets", Tag.TAG_COMPOUND);
            if (targets.size() > StellarEvolutionRules.MAX_CONNECTIONS) throw new IllegalArgumentException("Oversized stellar network");
            if (!targets.isEmpty()) site.targets.clear();
            targets.stream().map(value -> ((CompoundTag) value).getUUID("Id")).forEach(id -> {
                if (!data.stars.containsKey(id)) throw new IllegalArgumentException("Unknown stellar network target");
                if (!site.targets.contains(id)) site.targets.add(id);
            });
            site.controllerTier = saved.getInt("ControllerTier");
            if (site.controllerTier < 1 || site.controllerTier > 4) throw new IllegalArgumentException("Invalid controller tier");
            site.progress = saved.getInt("Progress");
            site.userLimit = saved.getLong("UserLimit");
            site.requireFullBatch = saved.getBoolean("RequireFullBatch");
            site.holdOutput = saved.getBoolean("HoldOutput");
            var priority = StellarStarPriority.parse(saved.getString("Priority"));
            if (priority != null) site.priority = priority;
            if (saved.contains("HarvestRecipe", Tag.TAG_STRING)) {
                var recipe = net.minecraft.resources.ResourceLocation.tryParse(saved.getString("HarvestRecipe"));
                if (recipe != null) site.harvestRecipe = recipe;
            }
            site.lastParallel = saved.getLong("LastParallel");
            site.lastLimit = saved.getString("LastLimit");
            if (site.progress < 0 || site.userLimit < 0 || site.lastParallel < 0) throw new IllegalArgumentException("Invalid stellar runtime values");
            data.sites.put(pos, site);
        }
        for (var raw : tag.getList("Legacy", Tag.TAG_COMPOUND)) {
            var record = StellarLegacyRecord.load((CompoundTag) raw);
            data.legacy.put(record.player(), record);
        }
        if (schema == 1) data.setDirty();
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
            savedOwners.add(saved);
        });
        tag.put("Owners", savedOwners);
        var savedSites = new ListTag();
        sites.forEach((pos, site) -> {
            var saved = new CompoundTag();
            saved.put("Position", GlobalPos.CODEC.encodeStart(NbtOps.INSTANCE, pos).result().orElseThrow());
            saved.putUUID("Owner", site.owner);
            saved.putUUID("Home", site.home);
            saved.putInt("ControllerTier", site.controllerTier);
            if (!site.certifications.isEmpty()) saved.put("Certifications", site.certifications);
            saved.putInt("Progress", site.progress);
            saved.putLong("UserLimit", site.userLimit);
            saved.putBoolean("RequireFullBatch", site.requireFullBatch);
            saved.putBoolean("HoldOutput", site.holdOutput);
            saved.putString("Priority", site.priority.id());
            saved.putString("HarvestRecipe", site.harvestRecipe.toString());
            saved.putLong("LastParallel", site.lastParallel);
            saved.putString("LastLimit", site.lastLimit);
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
        });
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

    private static Map<AEKey, BigInteger> readStock(CompoundTag tag, String name) {
        var amounts = new LinkedHashMap<AEKey, BigInteger>();
        for (Tag entry : tag.getList(name, Tag.TAG_COMPOUND)) {
            var stock = (CompoundTag) entry;
            var key = AEKey.fromTagGeneric(stock.getCompound("Key"));
            if (key == null) throw new IllegalArgumentException("Unknown resource key in stellar inventory");
            amounts.merge(key, amount(stock, "Amount"), BigInteger::add);
        }
        return amounts;
    }

    private static void saveStock(CompoundTag tag, String name, Map<AEKey, BigInteger> stock) {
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
