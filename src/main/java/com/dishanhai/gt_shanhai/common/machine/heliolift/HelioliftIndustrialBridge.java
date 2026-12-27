package com.dishanhai.gt_shanhai.common.machine.heliolift;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridNode;
import appeng.api.networking.energy.IEnergySource;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import appeng.api.stacks.KeyCounter;
import appeng.api.storage.MEStorage;
import appeng.api.storage.StorageHelper;
import com.dishanhai.gt_shanhai.api.ae2.INetworkStorageDeltaSink;
import com.dishanhai.gt_shanhai.api.ae2.IStorageServiceRevisionAccess;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Port;
import com.dishanhai.gt_shanhai.common.machine.primordial.module.generator.PrimordialWirelessCredit;
import com.dishanhai.gt_shanhai.config.DShanhaiConfig;
import com.hepdd.gtmthings.api.misc.GlobalVariableStorage;
import com.hepdd.gtmthings.api.misc.WirelessEnergyManager;
import com.hepdd.gtmthings.data.WirelessEnergySavaedData;
import com.hepdd.gtmthings.utils.TeamUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fml.ModList;

import javax.annotation.Nullable;
import java.math.BigInteger;
import java.util.UUID;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** The three independent routes are pinned to their original endpoints for the entire settlement. */
record HelioliftIndustrialBridge(@Nullable Network input, @Nullable Network output,
                                @Nullable Wireless wireless) implements HelioliftIndustrialLink {

    static HelioliftIndustrialLink open(ServerLevel level, Station station, ServerPlayer owner) {
        if (level == null || station == null || owner == null || !level.getServer().isSameThread())
            return new HelioliftIndustrialBridge(null, null, null);
        var contacts = new Contacts(level, station, owner, station.connection, level.getServer().getTickCount());
        return new HelioliftIndustrialBridge(probe(() -> contacts.network(Port.MATERIAL)),
                probe(() -> contacts.network(Port.PRODUCT)), probe(contacts::wireless));
    }

    /** Third-party reads can fail while a node unloads. Never wrap a mutation with this helper. */
    @Nullable
    private static <T> T probe(Supplier<T> read) {
        try {
            return read.get();
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    @Nullable
    private static AEKey key(String id, boolean fluid) {
        if (id == null) return null;
        var name = ResourceLocation.tryParse(id);
        if (name == null || !name.toString().equals(id)) return null;
        if (fluid) {
            var value = BuiltInRegistries.FLUID.getOptional(name).orElse(null);
            return value == null || value == Fluids.EMPTY ? null : AEFluidKey.of(value);
        }
        var value = BuiltInRegistries.ITEM.getOptional(name).orElse(null);
        return value == null || value == Items.AIR ? null : AEItemKey.of(value);
    }

    @Override public boolean registered(String id, boolean fluid) { return key(id, fluid) != null; }

    @Override public long stock(String id, boolean fluid) {
        var key = key(id, fluid);
        if (key == null || output == null || !output.ready()) return -1;
        var amount = probe(() -> output.inventory.amount(key));
        return amount == null || amount < 0 ? -1 : amount;
    }

    @Override public long available(String id, boolean fluid) {
        var key = key(id, fluid);
        if (key == null || input == null || !input.ready()) return -1;
        var quote = new Transfer(input);
        var amount = probe(() -> StorageHelper.poweredExtraction(quote, quote, key,
                Long.MAX_VALUE, input.source, Actionable.SIMULATE));
        return amount == null || amount < 0 ? -1 : amount;
    }

    @Override public boolean accepts(String id, boolean fluid, long amount) {
        if (amount <= 0 || output == null) return false;
        var key = key(id, fluid);
        if (key == null || !output.ready()) return false;
        var quote = new Transfer(output);
        var accepted = probe(() -> StorageHelper.poweredInsert(quote, quote, key,
                amount, output.source, Actionable.SIMULATE));
        return accepted != null && accepted > 0 && output.ready();
    }

    @Override public long extract(String id, boolean fluid, long amount) {
        return transfer(input, key(id, fluid), amount, false);
    }

    @Override public long insert(String id, boolean fluid, long amount) {
        return transfer(output, key(id, fluid), amount, true);
    }

    private long transfer(@Nullable Network network, @Nullable AEKey key, long amount, boolean insert) {
        if (network == null || key == null || amount <= 0 || !network.ready()) return 0;
        // AE2 Forge already counts fluid keys in mB. Keep long all the way through to the receipt.
        var operation = new Transfer(network);
        long actual = insert
                ? StorageHelper.poweredInsert(operation, operation, key, amount, network.source)
                : StorageHelper.poweredExtraction(operation, operation, key, amount, network.source);
        // Input and output grids may also share storage through a subnet.
        if (actual > 0 && output != null) output.inventory.invalidate();
        return actual;
    }

    @Override public BigInteger energy() {
        return wireless == null ? BigInteger.ZERO : wireless.balance();
    }

    @Override public boolean debit(BigInteger amount) {
        return wireless != null && wireless.debit(amount);
    }

    @Override public void refund(BigInteger amount) {
        if (wireless == null) throw new IllegalStateException("Missing Heliolift wireless account");
        wireless.refund(amount);
    }

    /** One read phase per settlement. An AE service cache may lag after a full scan or a storage bus change. */
    static final class Inventory {
        private final MEStorage storage;
        private final Supplier<KeyCounter> exactCache;
        private KeyCounter snapshot;

        Inventory(MEStorage storage, Supplier<KeyCounter> exactCache) {
            this.storage = storage;
            this.exactCache = exactCache;
        }

        long amount(AEKey key) {
            if (snapshot == null) {
                snapshot = exactCache.get();
                if (snapshot == null) snapshot = storage.getAvailableStacks();
            }
            return snapshot.get(key);
        }

        void invalidate() { snapshot = null; }
    }

    record Network(IEnergySource energy, MEStorage storage, IActionSource source, Inventory inventory,
                   BooleanSupplier connected) {
        boolean ready() {
            return Boolean.TRUE.equals(probe(() -> connected.getAsBoolean()
                    && (!(storage instanceof INetworkStorageDeltaSink sink) || !sink.gtShanhai$isInventoryBusy())));
        }
    }

    /** AE2 15 charges between simulation and transfer, but ignores the actual power receipt. */
    private static final class Transfer implements MEStorage, IEnergySource {
        private final Network network;
        private double paid;

        Transfer(Network network) { this.network = network; }

        @Override public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
            if (mode == Actionable.MODULATE && !network.ready()) return 0;
            double drawn = network.energy.extractAEPower(amount, mode, multiplier);
            if (mode == Actionable.MODULATE) paid = drawn;
            return drawn;
        }

        private long limit(AEKey key, long amount, Actionable mode) {
            if (mode == Actionable.SIMULATE) return amount;
            if (!(paid > 0) || !network.ready()) return 0;
            // Match StorageHelper's simulated unit conversion on the power actually delivered.
            return Math.min(amount, (long) (paid * Math.max(1, key.getAmountPerOperation()) + 0.9d));
        }

        @Override public Component getDescription() { return network.storage.getDescription(); }

        @Override public long insert(AEKey key, long amount, Actionable mode, IActionSource actor) {
            long allowed = limit(key, amount, mode);
            return allowed == 0 ? 0 : receipt(network.storage.insert(key, allowed, mode, actor), allowed);
        }

        @Override public long extract(AEKey key, long amount, Actionable mode, IActionSource actor) {
            long allowed = limit(key, amount, mode);
            return allowed == 0 ? 0 : receipt(network.storage.extract(key, allowed, mode, actor), allowed);
        }

        private static long receipt(long actual, long requested) {
            if (actual < 0 || actual > requested) throw new IllegalStateException("Invalid Heliolift ME receipt");
            return actual;
        }
    }

    static final class Wireless {
        private final Supplier<BigInteger> read;
        private final Consumer<BigInteger> write;
        private BigInteger debited = BigInteger.ZERO;

        Wireless(Supplier<BigInteger> read, Consumer<BigInteger> write) {
            this.read = read;
            this.write = write;
        }

        BigInteger balance() {
            var value = probe(read);
            // Reject invalid or unpersistable upstream balances without trying to repair them.
            return PrimordialWirelessCredit.check(BigInteger.ZERO, value) == null ? value : BigInteger.ZERO;
        }

        boolean debit(BigInteger amount) {
            if (amount == null || amount.signum() <= 0) return false;
            var before = balance();
            if (before.compareTo(amount) < 0) return false;
            update(before.subtract(amount));
            debited = debited.add(amount);
            return true;
        }

        void refund(BigInteger amount) {
            if (amount == null || amount.signum() <= 0 || amount.compareTo(debited) > 0)
                throw new IllegalStateException("Unmatched Heliolift wireless refund");
            var before = read.get();
            if (PrimordialWirelessCredit.check(before, amount) != null)
                throw new IllegalStateException("Unavailable Heliolift wireless refund account");
            update(before.add(amount));
            debited = debited.subtract(amount);
        }

        private void update(BigInteger target) {
            write.accept(target);
            if (!target.equals(read.get())) throw new IllegalStateException("Unconfirmed Heliolift wireless transfer");
        }
    }

    private record Contacts(ServerLevel level, Station station, ServerPlayer owner, long connection, int tick) {
        private boolean connected(Port port) {
            var server = level.getServer();
            var session = HelioliftProduction.get(server);
            if (session == null || server.getTickCount() != tick || !session.store.authorizes(station)
                    || station.connection != connection || !station.owner.equals(owner.getUUID())
                    || server.getPlayerList().getPlayer(station.owner) != owner
                    || server.getLevel(level.dimension()) != level || !station.site.dimension.equals(level.dimension().location())
                    || level.captureBlockSnapshots || level.restoringBlockSnapshots) return false;
            var pos = station.site.ports.get(port);
            var host = pos.relative(port.outside.getOpposite());
            if (!HelioliftInspection.access(owner, level, pos) || !HelioliftInspection.access(owner, level, host)
                    || !HelioliftInspection.access(owner, level, station.site.anchor)
                    || !HelioliftInspection.anchor(level, station.site)
                    || !level.getBlockState(host).is(HelioliftBlocks.get("port"))) return false;
            var coupler = HelioliftCoupler.find(level, pos);
            return coupler != null && coupler.matches(station, port);
        }

        @Nullable
        private IGridNode node(Port port) {
            if (!connected(port)) return null;
            var pos = station.site.ports.get(port).relative(port.outside);
            if (!HelioliftInspection.access(owner, level, pos) || !mayInteract(pos)) return null;
            var chunk = HelioliftInspection.chunk(level, pos);
            if (chunk == null) return null;
            var entity = chunk.getBlockEntity(pos, LevelChunk.EntityCreationType.CHECK);
            if (entity == null || entity.isRemoved() || entity.getLevel() != level || !pos.equals(entity.getBlockPos()))
                return null;
            var node = GridHelper.getExposedNode(level, pos, port.outside.getOpposite());
            // AE2 15 has player action sources and node ownership, no legacy security station service.
            return node != null && node.getLevel() == level && node.isActive()
                    && station.owner.equals(node.getOwningPlayerProfileId()) ? node : null;
        }

        private boolean mayInteract(BlockPos pos) {
            if (!ModList.get().isLoaded("ftbchunks")) return true;
            var api = dev.ftb.mods.ftbchunks.api.FTBChunksAPI.api();
            if (!api.isManagerLoaded()) return false;
            var manager = api.getManager();
            var claim = manager.getChunk(new dev.ftb.mods.ftblibrary.math.ChunkDimPos(level, pos));
            return claim == null || manager.getBypassProtection(station.owner) ||
                    claim.getTeamData().canPlayerUse(owner, dev.ftb.mods.ftbchunks.api.FTBChunksProperties.BLOCK_INTERACT_MODE);
        }

        @Nullable
        private Network network(Port port) {
            var node = node(port);
            if (node == null) return null;
            var grid = node.getGrid();
            if (grid == null || grid.isEmpty()) return null;
            var service = grid.getStorageService();
            var storage = service.getInventory();
            var power = grid.getEnergyService();
            if (storage == null || power == null) return null;
            var source = node.getOwner() instanceof IActionHost host && host.getActionableNode() == node
                    ? IActionSource.ofPlayer(owner, host) : IActionSource.ofPlayer(owner);
            var inventory = new Inventory(storage, () -> {
                if (!(service instanceof IStorageServiceRevisionAccess revision)
                        || !(storage instanceof INetworkStorageDeltaSink sink)
                        || !DShanhaiConfig.COMMON.aeStorageDeltaCacheEnabled.get()
                        || !sink.gtShanhai$hasExactCellInventory()) return null;
                // Let AE refresh a dirty cache even on grids without watchers. Same-tick debounce may
                // leave it dirty, in which case Inventory must still take a live snapshot.
                var snapshot = service.getCachedInventory();
                return revision.gtShanhai$isInventorySnapshotCurrent() ? snapshot : null;
            });
            return new Network(power, storage, source, inventory,
                    () -> node(port) == node && node.getGrid() == grid && service.getInventory() == storage
                            && grid.getEnergyService() == power);
        }

        @Nullable
        private UUID team() {
            if (!connected(Port.ENERGY) || WirelessEnergySavaedData.INSTANCE == null) return null;
            if (ModList.get().isLoaded("ftbteams") && !dev.ftb.mods.ftbteams.api.FTBTeamsAPI.api().isManagerLoaded())
                return null;
            return TeamUtil.getTeamUUID(station.owner);
        }

        @Nullable
        private Wireless wireless() {
            var team = team();
            if (team == null) return null;
            var data = WirelessEnergySavaedData.INSTANCE;
            var ledger = GlobalVariableStorage.GlobalEnergy;
            // getUserEU repairs negative balances while reading. A quote must never alter the wireless ledger.
            return new Wireless(() -> team.equals(team()) && data == WirelessEnergySavaedData.INSTANCE
                    && ledger == GlobalVariableStorage.GlobalEnergy ? ledger.get(team) : null, amount -> {
                WirelessEnergyManager.setUserEU(station.owner, amount);
                if (!data.isDirty()) throw new IllegalStateException("Unsaved Heliolift wireless transfer");
            });
        }
    }
}
