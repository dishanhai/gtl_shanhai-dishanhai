package com.dishanhai.gt_shanhai.network;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Client-thread receiver. Forge delivers this channel in order; part zero begins a new snapshot. */
public final class StarLifterSnapshotInbox {
    private static final class Batch {
        int nextPart;
        final ArrayList<StarLifterInstallation> sites = new ArrayList<>();
        final ArrayList<Runnable> changes = new ArrayList<>();
    }

    private final Map<ResourceLocation, Batch> pending = new HashMap<>();

    public void accept(StarLifterSyncPacket packet, Consumer<StarLifterSyncPacket> publish) {
        var dimension = packet.dimension();
        if (!packet.fullSnapshot()) {
            afterSnapshot(dimension, () -> publish.accept(packet));
            return;
        }
        if (packet.part() == 0) {
            pending.remove(dimension);
            if (packet.last()) {
                publish.accept(packet);
                return;
            }
            pending.put(dimension, new Batch());
        }
        var batch = pending.get(dimension);
        if (batch == null || packet.part() != batch.nextPart) {
            pending.remove(dimension);
            throw new IllegalArgumentException("Out-of-order stellar snapshot");
        }
        batch.nextPart++;
        batch.sites.addAll(packet.installations());
        if (packet.last()) {
            pending.remove(dimension);
            publish.accept(new StarLifterSyncPacket(dimension, batch.sites));
            batch.changes.forEach(Runnable::run);
        }
    }

    public void afterSnapshot(ResourceLocation dimension, Runnable change) {
        var batch = pending.get(dimension);
        if (batch == null) change.run();
        else batch.changes.add(change);
    }

    public void clear() { pending.clear(); }
}
