package com.dishanhai.gt_shanhai.common.machine.starlifter;

import appeng.api.config.Actionable;
import appeng.api.networking.IGrid;
import appeng.api.networking.security.IActionHost;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEItemKey;
import com.dishanhai.gt_shanhai.common.shop.ShopAeNetwork;
import com.gregtechceu.gtceu.integration.ae2.machine.feature.IGridConnectedMachine;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.UUID;

final class StellarUpgradeSupply {
    private record Network(IGrid grid, List<StellarNetworkInput.Mount> mounts, IActionSource source) {}
    record Debit(boolean playerInventory, Runnable refund) {}

    private final ServerPlayer player;
    private final List<Network> networks = new ArrayList<>();

    StellarUpgradeSupply(ServerPlayer player, StarLifterControllerMachine machine, boolean useNetworks) {
        this.player = player;
        if (!useNetworks || !machine.isStructureAvailable()) return;
        var server = player.serverLevel().getServer();
        var seen = Collections.newSetFromMap(new IdentityHashMap<IGrid, Boolean>());
        var seenArrays = new HashSet<UUID>();
        var hosts = new ArrayList<IActionHost>();
        for (var part : machine.getParts()) if (part instanceof IGridConnectedMachine host) hosts.add(host);
        hosts.addAll(ShopAeNetwork.stellarProviders(player));
        for (var host : hosts) {
            var node = host.getActionableNode();
            if (node == null || !node.isActive() || node.getLevel().getServer() != server) continue;
            var grid = node.getGrid();
            if (seen.add(grid)) {
                var mounts = StellarNetworkInput.mounts(grid, player.serverLevel(), true).stream()
                        .filter(mount -> mount.array() == null || seenArrays.add(mount.array().recoverableStorageId()))
                        .toList();
                if (!mounts.isEmpty()) networks.add(new Network(grid, mounts, IActionSource.ofPlayer(player, host)));
            }
        }
    }

    int connectedNetworks() { return networks.size(); }

    int[] stock(boolean includeInventory, int limitPerMaterial) {
        var count = includeInventory ? StellarEvolutionCommands.upgradeStock(player) : new int[StellarReserve.DEPTHS - 1];
        for (int i = 0; i < count.length; i++) {
            count[i] = Math.min(count[i], limitPerMaterial);
            var key = AEItemKey.of(StellarEvolutionCommands.upgradeMaterial(i + 1));
            for (var network : networks) {
                if (count[i] == limitPerMaterial) break;
                for (var mount : network.mounts()) {
                    if (count[i] == limitPerMaterial) break;
                    count[i] += (int) mount.storage().extract(key, limitPerMaterial - count[i], Actionable.SIMULATE, network.source());
                }
            }
        }
        return count;
    }

    Debit debit(Item material, StellarPortJournal journal) {
        var inventory = player.getInventory();
        for (var stack : inventory.items) {
            if (!stack.is(material)) continue;
            int count = stack.getCount();
            stack.shrink(1);
            inventory.setChanged();
            return new Debit(true, () -> {
                stack.setCount(count);
                inventory.setChanged();
            });
        }
        var key = AEItemKey.of(material);
        for (var network : networks) {
            for (var mount : network.mounts()) {
                if (StellarNetworkInput.extract(mount, network.source(), key, 1, journal) == 0) continue;
                network.grid().getStorageService().invalidateCache();
                return new Debit(false, () -> {
                    if (mount.storage().insert(key, 1, Actionable.MODULATE, network.source()) != 1) {
                        throw new IllegalStateException("Could not restore stellar upgrade debit");
                    }
                    if (mount.array() != null) mount.array().persist();
                    network.grid().getStorageService().invalidateCache();
                });
            }
        }
        return null;
    }
}
