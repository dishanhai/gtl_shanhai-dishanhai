package com.dishanhai.gt_shanhai.common.machine.millennium;

import com.dishanhai.gt_shanhai.network.MillenniumSyncPacket;
import com.gregtechceu.gtceu.api.machine.IMachineBlockEntity;
import com.gregtechceu.gtceu.api.machine.MultiblockMachineDefinition;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTelemetry.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumMiningIntegrationTest {
    private static final String KEY = "MillenniumMining";

    private static void request(MiningRequest request, boolean accepted) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            assertEquals(accepted, request.valid(), request::toString);
            request.write(buf);
            assertEquals(accepted ? request : null, MiningRequest.read(buf), request::toString);
            if (accepted) assertFalse(buf.isReadable());
        } finally {
            buf.release();
        }
    }

    private static void bounds(String action, int min, int max) {
        for (int value : new int[]{min - 1, min, max, max + 1}) {
            request(new MiningRequest(2, 3, 6_000_000_000L, action, value), value >= min && value <= max);
        }
    }

    @Test void miningCommandsAcceptOnlyDefinedOperationsAndValues() {
        for (var action : List.of("enable", "auto", "ring", "core", "rotate")) bounds(action, 0, 1);
        for (var action : List.of("strategy", "tier")) bounds(action, 0, 2);
        for (var action : List.of("buyAuto", "buyRing", "buyCore", "buyGallery")) bounds(action, 0, 0);
        bounds("limit", 0, 536_870_912);
        bounds("project", -1, 26);
        bounds("buyChart", 0, 26);
        request(new MiningRequest(1, 1, 0, "enable", 1), true);
        request(new MiningRequest(0, 1, 0, "enable", 1), false);
        request(new MiningRequest(1, 0, 0, "enable", 1), false);
        request(new MiningRequest(1, 1, -1, "enable", 1), false);
        request(new MiningRequest(1, 1, 0, "mint", 0), false);
    }

    @Test void purchaseCannotBeTruncatedPaddedOrReadPastItsFrame() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            var buy = new MiningRequest(4, 1, 5, "buyChart", 26);
            buy.write(buf);
            int length = buf.writerIndex();
            buf.writerIndex(length - 1);
            assertNull(MiningRequest.read(buf));
            buf.setIndex(0, length);
            buf.writeByte(0);
            assertNull(MiningRequest.read(buf));
            buf.setIndex(0, length);
            buf.setByte(16, 127);
            assertNull(MiningRequest.read(buf));
            buf.clear();
            buf.writeZero(34);
            assertNull(MiningRequest.read(buf));
        } finally {
            buf.release();
        }
    }

    @Test void telemetryKeepsPrivateMiningDataSeparateFromResearchAndGuestAcknowledgements() {
        var current = MillenniumTech.before("x").research("x").tune("g");
        var active = terms(current, "c");
        var guest = new CompoundTag();
        guest.putInt("Request", 7);
        guest.putString("Result", "denied");
        var owner = new CompoundTag();
        owner.putInt("Request", 8);
        owner.putString("Result", "ok");
        owner.putString("Status", "running");
        owner.putString("Balance", "184467440737095516160000");
        owner.putLong("Revision", 9_000_000_000L);
        owner.putLong("Stored", 8_589_934_592L);
        owner.putInt("Charts", (1 << 26) | 1);
        owner.putInt("Projection", 26);
        owner.putInt("Cell", 3);
        owner.putInt("Progress", 256);
        owner.putInt("Enhanced0", 256);
        owner.putInt("Source0", 2);
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            for (var mining : List.of(owner, guest, new CompoundTag())) {
                boolean control = mining == owner;
                var snapshot = new Snapshot(42, true, true, "working", 0, control, null, List.of(),
                        Long.MAX_VALUE - 64, Long.MAX_VALUE, 0, null, null, false, List.of(), false, true,
                        new Research(current.revised(), active, control ? "write" : "read", 32, "success"), mining);
                MillenniumTelemetry.write(buf, snapshot);
                var decoded = MillenniumTelemetry.read(buf);
                assertEquals(snapshot, decoded);
                assertNotSame(mining, decoded.mining());
                assertEquals(Long.MAX_VALUE, decoded.ratedCwu());
                assertFalse(buf.isReadable());
            }
        } finally {
            buf.release();
        }
    }

    @Test void shellPacketAllowsOnlyKnownChartIndicesAndTwoIndependentEffects() {
        var dimension = new ResourceLocation("minecraft:overworld");
        var packet = new MillenniumSyncPacket(dimension, BlockPos.ZERO, Direction.EAST, 7_000_000_000L);
        assertEquals(0, packet.pulseStyle());
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            packet.encode(buf);
            for (int style = 0; style < 256; style++) {
                buf.readerIndex(0);
                buf.setByte(buf.writerIndex() - 1, style);
                if (style >= 128 || style % 32 > 27) {
                    assertThrows(IllegalArgumentException.class, () -> new MillenniumSyncPacket(buf));
                } else {
                    var expected = new MillenniumSyncPacket(dimension, BlockPos.ZERO, Direction.EAST,
                            packet.startTick(), packet.work(), style);
                    assertEquals(expected, new MillenniumSyncPacket(buf));
                    assertFalse(buf.isReadable());
                    buf.clear();
                    expected.encode(buf);
                    assertEquals(style, buf.getUnsignedByte(buf.writerIndex() - 1));
                }
            }
            for (int style : new int[]{-1, 256}) {
                assertThrows(IllegalArgumentException.class, () -> new MillenniumSyncPacket(
                        dimension, BlockPos.ZERO, Direction.EAST, 0, packet.work(), style));
            }
        } finally {
            buf.release();
        }
    }

    @Test void galleryUsesOnlyOwnedProjectionsAndWrapsEveryMinutePerChart() {
        int owned = (1 << 26) | (1 << 5) | 1;
        assertEquals(-1, MillenniumMining.selected(0, 0));
        assertEquals(26, MillenniumMining.selected(owned, -1));
        assertEquals(0, MillenniumMining.selected(owned, 0));
        assertEquals(0, MillenniumMining.selected(owned, 1199));
        assertEquals(5, MillenniumMining.selected(owned, 1200));
        assertEquals(26, MillenniumMining.selected(owned, 2400));
        assertEquals(0, MillenniumMining.selected(owned, 3600));
    }

    private static CompoundTag paidWork() {
        var work = new PulseMining();
        for (int i = 0; i < 99; i++) {
            work.advance(work.quote(PulseMining.TRACE, 2, 4, Long.MAX_VALUE, MillenniumMining.MAX_POWER), 2);
        }
        assertEquals(1, work.blocks());
        assertEquals(3, work.cell());
        assertEquals(256, work.progress());
        var mining = new CompoundTag();
        mining.putInt("Schema", 1);
        mining.putLong("Revision", 6_000_000_000L);
        mining.putInt("Tier", 2);
        mining.putInt("Strategy", PulseMining.TRACE);
        mining.putInt("Limit", MillenniumMining.MAX_POWER);
        mining.putInt("Projection", 26);
        mining.putInt("Flags", 31);
        mining.putInt("LastCoins", 15);
        mining.putInt("LastChart", 26);
        mining.put("Work", work.save());
        var root = new CompoundTag();
        root.put(KEY, mining);
        return root;
    }

    private static CompoundTag save(MillenniumMining mining) {
        var root = new CompoundTag();
        mining.save(root);
        return root;
    }

    @Test void emptySharedAllowanceDoesNotHideAPersistedLocalTuningSwitch() {
        var mining = MillenniumMining.load(null, paidWork());
        var view = new CompoundTag();
        var empty = new PulseLedger().account(UUID.randomUUID());
        mining.writeAutoTuning(view, empty);
        assertTrue(view.getBoolean("Auto"));
        assertTrue(view.contains("AutoBatches"));
        assertEquals(0, view.getInt("AutoBatches"));
        MillenniumMining.load(null, new CompoundTag()).writeAutoTuning(view, empty);
        assertFalse(view.getBoolean("Auto"));
    }

    @Test void renewedAllowanceInvalidatesOnlyAnOptedInIdleOwnersSearch() throws ReflectiveOperationException {
        var definition = MultiblockMachineDefinition.createDefinition(new ResourceLocation("gt_shanhai", "tuning_test"));
        var holder = (IMachineBlockEntity) Proxy.newProxyInstance(IMachineBlockEntity.class.getClassLoader(),
                new Class<?>[]{IMachineBlockEntity.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getRootStorage", "getLevel" -> null;
                    case "getDefinition" -> definition;
                    default -> throw new AssertionError(method);
                });
        var host = new MillenniumControllerMachine(holder);
        var owner = UUID.randomUUID();
        var disk = paidWork();
        host.archive().save(disk);
        var archive = disk.getCompound(MillenniumArchive.ROOT);
        archive.putUUID("Owner", owner);
        archive.put("Current", MillenniumTech.before("x").research("x").tune("c").save());
        host.archive().load(disk);
        var peer = MillenniumMining.load(host, disk);
        var logic = host.getRecipeLogic();
        var chaos = MillenniumFuel.find("chaos");
        assertEquals(1728, peer.terms(chaos.id(), chaos.job(), 0).fuel(chaos.job()));
        assertEquals(1472, peer.terms(chaos.id(), chaos.job(), 16).fuel(chaos.job()));
        assertTrue(logic.isIdle());
        host.mining().tuningRestored(owner); // Opted out.
        peer.tuningRestored(UUID.randomUUID());
        assertFalse(logic.isRecipeDirty());
        var duration = com.gregtechceu.gtceu.api.machine.trait.RecipeLogic.class.getDeclaredField("duration");
        duration.setAccessible(true);
        duration.setInt(logic, 600); // A paid batch can be idle during a structure recheck.
        peer.tuningRestored(owner);
        assertFalse(logic.isRecipeDirty());
        assertEquals(600, logic.getDuration());
        duration.setInt(logic, 0);
        peer.tuningRestored(owner);
        assertTrue(logic.isRecipeDirty());
        assertEquals("c", host.archive().current().profile());
        assertEquals(0, logic.getDuration());
        assertEquals(disk.get(KEY), save(peer).get(KEY));
    }

    @Test void legacyControllersRemainOptInAndPartiallyPaidPulsesSurviveReload() throws ReflectiveOperationException {
        var legacy = MillenniumMining.load(null, new CompoundTag());
        assertEquals(0, legacy.style(null));
        assertTrue(save(legacy).isEmpty());
        var root = paidWork();
        var original = root.copy();
        var loaded = MillenniumMining.load(null, root);
        root.getCompound(KEY).getCompound("Work").putInt("Progress", 0);
        assertEquals(original, save(loaded));

        // A rejected record also round-trips verbatim. Check that this cursor can actually resume
        // without bootstrapping a controller, power network or world in the unit test.
        var cursor = MillenniumMining.class.getDeclaredField("work");
        cursor.setAccessible(true);
        var work = (PulseMining) cursor.get(loaded);
        work.advance(work.quote(PulseMining.TRACE, 2, 4, Long.MAX_VALUE, MillenniumMining.MAX_POWER), 2);
        var saved = save(loaded).getCompound(KEY).getCompound("Work");
        assertEquals(512, saved.getInt("Progress"));
        assertEquals(512, PulseMining.load(saved).enhanced(0));
    }

    private static void damaged(Consumer<CompoundTag> corrupt) {
        var root = paidWork();
        corrupt.accept(root.getCompound(KEY));
        var original = root.copy();
        var disabled = MillenniumMining.load(null, root);
        root.getCompound(KEY).putInt("Tier", -9);
        // Disabled saves must not attempt a ledger lookup, projection or settlement.
        assertEquals(0, disabled.style(null));
        disabled.tick(null);
        var resaved = save(disabled);
        assertEquals(original, resaved);
        resaved.getCompound(KEY).putInt("Flags", 0);
        assertEquals(original, save(disabled));
    }

    @Test void damagedMiningDisablesSettlementAndPreservesTheOriginalData() {
        damaged(t -> t.putInt("Schema", 2));
        damaged(t -> t.putBoolean("NewFeature", true));
        damaged(t -> t.putInt("Revision", 1));
        damaged(t -> t.putLong("Revision", 0));
        damaged(t -> t.putLong("Revision", Long.MAX_VALUE));
        damaged(t -> t.putInt("Tier", 3));
        damaged(t -> t.putInt("Strategy", -1));
        damaged(t -> t.putInt("Limit", MillenniumMining.MAX_POWER + 1));
        damaged(t -> t.putInt("Projection", 27));
        damaged(t -> t.putInt("Flags", 63));
        damaged(t -> t.putInt("LastChart", -2));
        damaged(t -> t.putInt("LastCoins", 11));
        damaged(t -> t.putInt("LastCoins", 16));
        damaged(t -> t.put("Work", new PulseMining().save()));
        damaged(t -> t.getCompound("Work").putInt("Progress", PulseMining.HASHES));
        var malformed = new CompoundTag();
        malformed.putString(KEY, "unrecognized");
        assertEquals(malformed, save(MillenniumMining.load(null, malformed)));
    }

    private static MillenniumTech terms(MillenniumTech manual, String profile) {
        return new MillenniumTech(manual.mask(), manual.points(), manual.carry(), profile, manual.revision(), manual.jobs());
    }

    @Test void paidAutoProfileSurvivesReloadWithoutChangingTheManualSelection() {
        var owner = UUID.randomUUID();
        var manual = MillenniumTech.before("x").research("x").tune("c");
        var automatic = terms(manual, "g");
        var archive = new MillenniumArchive(() -> {}, MillenniumTransfers::new);
        var root = new CompoundTag();
        archive.save(root);
        var data = root.getCompound(MillenniumArchive.ROOT);
        data.putUUID("Owner", owner);
        data.put("Current", manual.save());
        archive.load(root);
        archive.advanceRevision();
        archive.begin("chaos", automatic);
        archive.working();
        archive.save(root);
        var restored = new MillenniumArchive(() -> {}, MillenniumTransfers::new);
        restored.load(root);
        assertEquals("write", restored.access(owner, true, false));
        assertEquals("chaos", restored.job());
        assertEquals(automatic, restored.active());
        assertEquals(1_472, restored.active().fuel("chaos"));
        assertEquals(manual.revised().work("chaos"), restored.current());
        assertEquals("c", restored.work().profile());
        restored.finish(true);
        restored.finish(true);
        assertSame(restored.current(), restored.active());
        assertEquals("c", restored.active().profile());
        assertEquals(manual.count("g") + 1, restored.current().count("g"));

        root.getCompound(MillenniumArchive.ROOT).put("Current", manual.save());
        restored.load(root);
        assertEquals("damaged", restored.access(owner, true, false));
        var resaved = new CompoundTag();
        restored.save(resaved);
        assertEquals(root, resaved);
    }

    @Test void dedicatedComputationRequiresTheRevisionThatSeparatesItsAutomaticPrice() {
        var manual = MillenniumTech.before("x").research("x").tune("g");
        var automatic = terms(manual, "c");
        var id = new ResourceLocation("gt_shanhai:millennium_generation/compute_oxygen");
        var schedule = new MillenniumSchedule();
        schedule.admitted(id, automatic);
        var root = new CompoundTag();
        schedule.save(root);
        var restored = MillenniumSchedule.load(root, id, 6, manual.revised());
        assertFalse(restored.damaged());
        assertEquals(automatic, restored.computation());
        assertEquals(Long.MAX_VALUE, restored.computation().cwu(false));
        restored.delivered(id);
        assertNull(restored.computation());
        assertTrue(MillenniumSchedule.load(root, id, 6, manual).damaged());
    }
}
