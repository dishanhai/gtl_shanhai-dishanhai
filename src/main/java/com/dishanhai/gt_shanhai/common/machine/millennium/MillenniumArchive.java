package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.common.machine.MachineEditAccess;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import org.jetbrains.annotations.Nullable;

import java.util.UUID;
import java.util.function.Supplier;

/** Controller-local ledger. Only the server can admit work, bind an owner or change the selected effects. */
public final class MillenniumArchive {
    static final String ROOT = "MillenniumResearch";
    private static final String TRANSFER = "MillenniumTransfer";
    private static final int SCHEMA = 3;
    private final Runnable dirty;
    private final Supplier<MillenniumTransfers> transfers;

    private UUID owner;
    private volatile MillenniumTech current = MillenniumTech.empty();
    private volatile MillenniumWork work = MillenniumWork.idle(1, "off");
    private boolean legacyRing;
    private int creativeGrade = 1;
    private int cursor;
    private long retryAfter;
    private long retryOrder;
    private MillenniumTech batch;
    private String job = "";
    private Tag preserved;
    private UUID ticket;
    private boolean removed, deposited, moved;
    private UUID placementKey;
    private CompoundTag placementData;

    MillenniumArchive(MillenniumControllerMachine machine) {
        this(machine::markDirty, () -> machine.getLevel() instanceof ServerLevel server
                ? MillenniumTransfers.of(server) : null);
    }

    MillenniumArchive(Runnable dirty, Supplier<MillenniumTransfers> transfers) {
        this.dirty = dirty;
        this.transfers = transfers;
    }

    public MillenniumTech current() { return current; }
    public MillenniumWork work() { return work; }
    UUID owner() { return owner; }
    int cursor() { return cursor; }

    private static int grade(MillenniumTech tech, boolean legacyRing, int creativeGrade) {
        return Math.max(creativeGrade, Math.max(legacyRing ? 5 : 1,
                MillenniumWork.gradeFor(Integer.bitCount(tech.mask()))));
    }

    boolean certifiedCreative(int target) {
        if (preserved != null || target <= work.grade() || target > 6
                || current.revision() >= Long.MAX_VALUE - 1) return false;
        current = current.revised();
        creativeGrade = target;
        if (work.busy()) {
            work = work.retainedAfterCreative(target);
            cursor = 0; // The already paid cells are now certified in the actual site.
        } else idle();
        dirty.run();
        return true;
    }

    private void idle() {
        cursor = 0;
        work = MillenniumWork.idle(grade(current, legacyRing, creativeGrade), current.profile());
    }
    public MillenniumTech active() { return batch == null ? current : batch; }
    void advanceRevision() { current = current.revised(); }
    public String job() { return job; }

    void begin(String job) {
        begin(job, current);
    }

    /** A paid automatic profile belongs to this batch only. Leave manual tuning unchanged. */
    void begin(String job, MillenniumTech admitted) {
        this.job = current.duration(job) > 0 ? job : "";
        batch = this.job.isEmpty() ? MillenniumTech.empty() : admitted;
        dirty.run();
    }

    // An old save can have a paid GT recipe but no research record. Never reprice it.
    void restoreLegacy(String job) {
        if (batch == null && current.duration(job) > 0) {
            batch = MillenniumTech.empty();
            this.job = job;
            dirty.run();
        }
    }

    void working() {
        if (preserved != null || job.isEmpty()) return;
        current = current.work(job);
        dirty.run();
    }

    void finish(boolean transmitter) {
        if (preserved == null && !job.isEmpty()) current = current.finish(job, transmitter);
        clearBatch();
    }

    void clearBatch() {
        if (batch == null) return;
        batch = null;
        job = "";
        dirty.run();
    }

    void placed(@Nullable Player player) {
        if (!moved && owner == null && preserved == null && player instanceof ServerPlayer real
                && !(real instanceof FakePlayer)) owner = real.getUUID();
        dirty.run();
    }

    String access(ServerPlayer player, MillenniumControllerMachine machine) {
        boolean edit = !player.isSpectator() && !(player instanceof FakePlayer)
                && MachineEditAccess.allowed(player, machine.getPos());
        return access(player.getUUID(), edit, player.hasPermissions(2));
    }

    String access(UUID player, boolean edit, boolean admin) {
        if (preserved != null) return "damaged";
        if (owner == null) return edit && admin ? "bind" : "unbound";
        return edit && owner.equals(player) ? "write" : "read";
    }

    // Called only after the native menu, distance, live block and edit rights have been checked again.
    String apply(UUID player, String access, String action, String target, long revision) {
        if (preserved != null) return "damaged";
        if (current.revision() != revision) return "stale";
        if ("bind".equals(action)) {
            if (!"bind".equals(access) || owner != null || !target.isEmpty()) return "denied";
            owner = player;
        } else {
            if (!"write".equals(access) || !player.equals(owner)) return "denied";
            if ("pause".equals(action) || "resume".equals(action)) {
                boolean pause = "pause".equals(action);
                boolean material = work.state().equals("material");
                if (!work.busy() || !work.node().equals(target) || revision == Long.MAX_VALUE
                        || !material && pause != (work.running() || work.state().equals("offline"))) return "invalid";
                // Reserve the last increment for completion. Only retry this order, never pause it again.
                if (revision == Long.MAX_VALUE - 1) {
                    if (pause) return "invalid";
                } else current = current.revised();
                work = work.at(work.ticks(), pause ? "paused" : "running", "", 0);
                dirty.run();
                return pause ? "paused" : "accepted";
            }
            if (work.busy()) return "busy";
            if ("research".equals(action)) {
                String status = current.status(target);
                if ("short".equals(status) || "locked".equals(status)) return status;
                if (!"ready".equals(status) || current.revision() >= Long.MAX_VALUE - 1) return "invalid";
                current = current.revised();
                work = MillenniumWork.begin(grade(current, legacyRing, creativeGrade), current, target, creativeGrade == 6);
                dirty.run();
                return "accepted";
            }
            if (!"tune".equals(action)) return "invalid";
            MillenniumTech next = current.tune(target);
            if (next == current) return "invalid";
            current = next;
            idle();
        }
        dirty.run();
        return "success";
    }

    void delivered(int count) {
        cursor = count;
        dirty.run();
    }

    boolean supplyRetryDue(long tick) {
        if (!work.state().equals("material")) return false;
        if (retryOrder == work.id() && tick < retryAfter) return false;
        retryOrder = work.id();
        retryAfter = tick + 100;
        return true;
    }

    void supplyAvailable() {
        if (work.state().equals("material")) work = work.at(work.ticks(), "running", "", 0);
    }

    void hold(String reason, int delivered, String missing, int left) {
        if (!work.running() && !work.state().equals("material")) return;
        cursor = delivered;
        work = work.at(work.ticks(), reason, missing, left);
        dirty.run();
    }

    void online() {
        if (work.state().equals("offline")) {
            work = work.at(work.ticks(), "running", "", 0);
            dirty.run();
        }
    }

    // Caller advances only after this tick's placement receipts and (on the last tick) full GT validation.
    boolean advance(int delivered) {
        if (!work.running()) return false;
        cursor = delivered;
        int ticks = work.ticks() + 1;
        if (ticks < work.duration()) {
            work = work.at(ticks, "running", "", 0);
            dirty.run();
            return false;
        }
        MillenniumTech next = current.research(work.node());
        if (next == current) throw new IllegalStateException("Unfunded Millennium order");
        current = next;
        idle();
        dirty.run();
        return true;
    }

    void save(CompoundTag tag) {
        if (preserved != null) {
            tag.put(ROOT, preserved.copy());
            return;
        }
        CompoundTag data = new CompoundTag();
        data.putInt("Schema", creativeGrade == 1 ? 2 : SCHEMA);
        data.putBoolean("LegacyRing", legacyRing);
        if (creativeGrade > 1) data.putByte("CreativeGrade", (byte) creativeGrade);
        if (work.busy()) {
            CompoundTag order = new CompoundTag();
            order.putLong("Id", work.id());
            order.putString("Node", work.node());
            order.putInt("Cost", MillenniumTech.node(work.node()).cost());
            order.putInt("Ticks", work.ticks());
            order.putInt("Cursor", cursor);
            order.putString("State", work.state());
            order.putString("Missing", work.missing());
            order.putInt("Remaining", work.remaining());
            if (work.originGrade() > 0) {
                order.putByte("OriginGrade", (byte) work.originGrade());
                order.putByte("OriginDuration", (byte) work.duration());
            }
            data.put("Order", order);
        }
        if (owner != null) data.putUUID("Owner", owner);
        data.put("Current", current.save());
        if (batch != null && !job.isEmpty()) {
            data.putString("Job", job);
            data.put("Batch", batch.save());
        }
        tag.put(ROOT, data);
    }

    void load(CompoundTag tag) {
        load(tag, false);
    }

    void load(CompoundTag tag, boolean previouslyFormed) {
        owner = null;
        current = MillenniumTech.empty();
        legacyRing = previouslyFormed;
        creativeGrade = 1;
        idle();
        batch = null;
        job = "";
        preserved = null;
        if (!tag.contains(ROOT)) return;
        CompoundTag data = tag.getCompound(ROOT);
        try {
            int schema = data.getInt("Schema");
            boolean old = schema == 1;
            boolean creative = schema == SCHEMA;
            int floor = creative ? data.getByte("CreativeGrade") : 1;
            boolean pending = data.contains("Order");
            if (!data.contains("Schema", Tag.TAG_INT) || schema < 1 || schema > SCHEMA
                    || creative && (!data.contains("CreativeGrade", Tag.TAG_BYTE) || floor < 1 || floor > 6)
                    || old && pending || !old && (!data.contains("LegacyRing", Tag.TAG_BYTE)
                    || (data.getByte("LegacyRing") & ~1) != 0)
                    || data.getCompound("Current").isEmpty()
                    || data.contains("Owner") && !data.hasUUID("Owner")
                    || data.contains("Job") != data.contains("Batch")
                    || data.size() != (old ? 2 : creative ? 4 : 3) + (pending ? 1 : 0)
                    + (data.contains("Owner") ? 1 : 0) + (data.contains("Job") ? 2 : 0)) {
                throw new IllegalArgumentException("Invalid Millennium archive");
            }
            MillenniumTech loaded = MillenniumTech.load(data.getCompound("Current"));
            MillenniumTech locked = null;
            String id = data.getString("Job");
            if (data.contains("Batch")) {
                if (data.getCompound("Batch").isEmpty() || loaded.duration(id) == 0) {
                    throw new IllegalArgumentException("Invalid paid Millennium batch");
                }
                locked = MillenniumTech.load(data.getCompound("Batch"));
                if ((locked.mask() & ~loaded.mask()) != 0 || locked.revision() > loaded.revision()
                        || locked.revision() == loaded.revision() && !locked.profile().equals(loaded.profile())) {
                    throw new IllegalArgumentException("Inconsistent Millennium batch");
                }
            }
            boolean keepRing = old ? previouslyFormed || !loaded.equals(MillenniumTech.empty()) || locked != null
                    : data.getBoolean("LegacyRing");
            int grade = grade(loaded, keepRing, floor);
            MillenniumWork task = pending ? readOrder(data.getCompound("Order"), grade, loaded, creative && floor == grade)
                    : MillenniumWork.idle(grade, loaded.profile());
            if (pending && !data.hasUUID("Owner")) throw new IllegalArgumentException("Unowned order");
            owner = data.hasUUID("Owner") ? data.getUUID("Owner") : null;
            legacyRing = keepRing;
            creativeGrade = floor;
            work = task;
            cursor = data.getCompound("Order").getInt("Cursor");
            current = loaded;
            batch = locked;
            job = id;
        } catch (IllegalArgumentException invalid) {
            // Future schemas and damaged data must survive a save without being overwritten by defaults.
            preserved = tag.get(ROOT).copy();
        }
    }

    private static MillenniumWork readOrder(CompoundTag order, int grade, MillenniumTech tech, boolean canRetain) {
        String node = order.getString("Node");
        boolean retained = order.contains("OriginGrade");
        int origin = retained ? order.getByte("OriginGrade") : grade;
        if (retained && (!canRetain || !order.contains("OriginGrade", Tag.TAG_BYTE) || origin < 1 || origin >= grade
                || !order.contains("OriginDuration", Tag.TAG_BYTE))
                || order.size() != (retained ? 10 : 8) || !order.contains("Id", Tag.TAG_LONG) || !order.contains("Cost", Tag.TAG_INT)
                || !order.contains("Ticks", Tag.TAG_INT) || !order.contains("Cursor", Tag.TAG_INT)
                || !order.contains("Remaining", Tag.TAG_INT) || !order.contains("Missing", Tag.TAG_STRING)
                || !tech.status(node).equals("ready") || order.getInt("Cost") != MillenniumTech.node(node).cost()
                || tech.revision() == Long.MAX_VALUE || order.getLong("Id") > tech.revision()
                || order.getLong("Id") <= Integer.bitCount(tech.mask())) {
            throw new IllegalArgumentException("Invalid Millennium order data");
        }
        int count = Integer.bitCount(tech.mask());
        int modeledDuration = MillenniumWork.duration(origin, count);
        int duration = retained ? order.getByte("OriginDuration") : modeledDuration;
        if (duration != 30 && duration != modeledDuration) throw new IllegalArgumentException("Invalid retained duration");
        var task = new MillenniumWork(grade, MillenniumWork.next(grade, count), node, order.getInt("Ticks"),
                duration, order.getString("State"), order.getLong("Id"),
                order.getString("Missing"), order.getInt("Remaining"), tech.profile(), retained ? origin : 0);
        if (!task.building()) {
            if (order.getInt("Cursor") != 0 || task.remaining() != 0) {
                throw new IllegalArgumentException("Unexpected materials for Millennium research");
            }
            return task;
        }
        int size = MillenniumStructure.additions(task.target()).size();
        if (order.getInt("Cursor") < 0 || order.getInt("Cursor") > size * (task.ticks() + 1) / task.duration()
                || task.remaining() > MillenniumWork.materials(task.target()).getOrDefault(task.missing(), 0)) {
            throw new IllegalArgumentException("Invalid Millennium delivery count");
        }
        return task;
    }

    // GT may ask for drops before or after onMachineRemoved, or only simulate the loot.
    // Only the intersection of a real removal and a drop gets a redeemable ticket.
    void removed(boolean restoringSnapshot) {
        if (restoringSnapshot) {
            // Forge restores the original item after a cancelled placement. Return its
            // exact receipt instead of minting a second transfer for the removed block.
            if (placementData != null) {
                transfers.get().deposit(placementKey, placementData);
                placementFinished();
            }
            return;
        }
        removed = true;
        depositIfDropped();
    }

    void saveDrop(CompoundTag item) {
        if (owner == null && !legacyRing && creativeGrade == 1 && preserved == null && current.equals(MillenniumTech.empty())) return;
        if (ticket == null) ticket = UUID.randomUUID();
        item.putUUID(TRANSFER, ticket);
        depositIfDropped();
    }

    private void depositIfDropped() {
        if (!removed || ticket == null || deposited) return;
        MillenniumTransfers store = transfers.get();
        if (store == null) return;
        CompoundTag tag = new CompoundTag();
        save(tag);
        // GT drops a controller, not its already consumed physical inputs or in-flight outputs.
        if (preserved == null) {
            tag.getCompound(ROOT).remove("Batch");
            tag.getCompound(ROOT).remove("Job");
            // The built blocks stay at the old site. A new site must verify them again before resuming.
            if (work.busy()) {
                var order = tag.getCompound(ROOT).getCompound("Order");
                order.putString("State", "paused");
                order.putInt("Cursor", 0);
                order.putString("Missing", "");
                order.putInt("Remaining", 0);
            }
        }
        store.deposit(ticket, tag);
        deposited = true;
    }

    boolean loadDrop(CompoundTag item) {
        if (moved || !item.hasUUID(TRANSFER)) return false;
        MillenniumTransfers store = transfers.get();
        if (store == null) return false;
        UUID key = item.getUUID(TRANSFER);
        CompoundTag data = store.take(key);
        if (data == null) return false;
        placementKey = key;
        placementData = data;
        load(data);
        moved = true;
        dirty.run();
        return true;
    }

    void placementFinished() {
        placementKey = null;
        placementData = null;
    }
}
