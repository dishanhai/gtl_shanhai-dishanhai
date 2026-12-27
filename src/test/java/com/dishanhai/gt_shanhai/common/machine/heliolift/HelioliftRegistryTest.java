package com.dishanhai.gt_shanhai.common.machine.heliolift;

import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLayout.Tier;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Control;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftLedger.Station;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Port;
import com.dishanhai.gt_shanhai.common.machine.heliolift.HelioliftSite.Reading;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class HelioliftRegistryTest {
    static final ResourceLocation WORLD = new ResourceLocation("minecraft:overworld");
    static final ResourceLocation OTHER = new ResourceLocation("minecraft:the_end");
    static final BlockPos CENTER = new BlockPos(-346, 120, -513);
    static final UUID OWNER = UUID.fromString("19b17157-24dc-4a8e-9274-fb47e986bef0");

    static Station bind(HelioliftLedger ledger, Tier tier) {
        ledger.enabled = true;
        assertTrue(ledger.issue("sol", "alpha", switch (tier) { case STANDARD -> "G"; case AB -> "B"; case O -> "O"; }));
        var star = ledger.get("sol");
        assertTrue(ledger.bind(star, 0, new HelioliftSite(WORLD, CENTER, tier), OWNER));
        return star.station;
    }

    static void fund(HelioliftAccount account) {
        for (var key : LiftSupply.values()) {
            long n = account.room(key);
            if (n > 0) account.deposit(key, n);
        }
    }

    static void install(Station station, int target) {
        var a = station.account;
        var price = a.getPrice();
        while (a.getUnlocked() < target) {
            assertTrue(a.upgrade(Math.min(target, price.nextLimit(a.getUnlocked()))));
            while (a.getMode() == HelioliftAccount.Mode.UPGRADE) {
                fund(a);
                for (int i = 0; i < 20 && a.getMode() == HelioliftAccount.Mode.UPGRADE; i++)
                    assertTrue(a.tick(a.getLastStep() + 1, station.site.all, 0, n -> false) > 0);
            }
        }
        a.check();
    }

    @Test void onlyExplicitSingleStarsAndOneWinnerAcrossDimensionsAndReservations() {
        var registry = new HelioliftLedger(UUID.randomUUID());
        assertFalse(registry.enabled);
        for (String rejected : List.of("", "g", "GB", "O+", "black_hole", "neutron", "pulsar", "binary", "unknown", "G "))
            assertFalse(registry.issue("system", "uid", rejected));
        assertFalse(registry.issue("..", "uid", "G"));
        assertFalse(registry.issue("sys", "uuid".repeat(18), "O"));
        for (String type : List.of("F", "G", "K", "M", "A", "B", "O")) {
            String id = type.toLowerCase(java.util.Locale.ROOT);
            assertTrue(registry.issue("system-" + id, id, type));
            assertFalse(registry.issue("system-" + id, "second", "G"));
            assertFalse(registry.issue("binary", id, "G"));
        }
        var g = registry.get("system-g");
        var a = registry.get("system-a");
        var f = registry.get("system-f");
        var home = new HelioliftSite(WORLD, CENTER, Tier.STANDARD);
        var away = new HelioliftSite(OTHER, CENTER, Tier.STANDARD);
        assertFalse(registry.bind(g, 0, home, OWNER));
        assertTrue(registry.external(g.system, 0, "dyson.1", false));
        registry.enabled = true;
        assertFalse(registry.bind(g, 1, home, OWNER));
        assertFalse(registry.external(g.system, 0, "dyson.1", true));
        assertFalse(registry.external(g.system, 1, "dyson.2", true));
        assertTrue(registry.external(g.system, 1, "dyson.1", true));
        assertFalse(registry.bind(g, 1, home, OWNER));
        assertFalse(registry.bind(a, 0, home, OWNER));
        assertTrue(registry.bind(g, 2, home, OWNER));
        assertFalse(registry.external(g.system, 3, "dyson.1", false));
        assertFalse(registry.bind(g, 3, away, OWNER));
        assertFalse(registry.bind(f, 0, home, OWNER));
        assertFalse(registry.bind(a, 0, new HelioliftSite(WORLD, CENTER, Tier.AB), OWNER));
        assertTrue(registry.bind(f, 0, away, OWNER));
        assertEquals(registry.save(), HelioliftLedger.load(registry.save()).save());
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void dedicatedLensesAndEveryOrderedAirCellAreLocal(Tier tier) {
        var site = new HelioliftSite(WORLD, CENTER, tier);
        assertTrue(site.publicPart(site.anchor));
        assertFalse(site.publicPart(CENTER));
        assertEquals(new HelioliftSite.Optics(site.all, 0), site.observe((p, lens) -> Reading.CLEAR));
        int count = 0;
        for (int i = 0; i < site.layout.beams().size(); i++) {
            var beam = site.layout.beams().get(i);
            int bit = 1 << i;
            for (var lens : List.of(beam.source(), beam.sink())) {
                assertFalse(site.publicPart(CENTER.offset(lens)));
                for (var fault : List.of(Reading.BLOCKED, Reading.UNKNOWN)) {
                    var disturbed = site.observe((p, isLens) -> isLens && p.equals(lens) ? fault : Reading.CLEAR);
                    assertEquals(site.all ^ bit, disturbed.open());
                    assertEquals(fault == Reading.UNKNOWN ? bit : 0, disturbed.unknown());
                }
            }
            for (var cell : beam.path()) {
                count++;
                for (var fault : List.of(Reading.BLOCKED, Reading.UNKNOWN)) {
                    var disturbed = site.observe((p, isLens) -> !isLens && p.equals(cell) ? fault : Reading.CLEAR);
                    assertEquals(site.all ^ bit, disturbed.open());
                    assertEquals(fault == Reading.UNKNOWN ? bit : 0, disturbed.unknown());
                }
            }
        }
        assertEquals(List.of(54, 132, 172).get(tier.ordinal()), count);
        for (int mask = 0; mask <= site.all; mask++) {
            var blocked = new HashSet<BlockPos>();
            for (int b = 0; b < site.layout.beams().size(); b++)
                if ((mask & (1 << b)) == 0) blocked.add(site.layout.beams().get(b).path().getFirst());
            assertEquals(mask, site.observe((p, lens) -> blocked.contains(p) ? Reading.BLOCKED : Reading.CLEAR).open());
        }
    }

    @ParameterizedTest @EnumSource(Tier.class)
    void outwardContactsSectionEncodingAndSiteExclusion(Tier tier) {
        var site = new HelioliftSite(WORLD, CENTER, tier);
        var layout = site.layout;
        assertFalse(site.intersects(new HelioliftSite(OTHER, CENTER, tier)));
        assertFalse(site.intersects(new HelioliftSite(WORLD, CENTER.offset(1000, 0, 0), tier)));
        for (var port : Port.values()) {
            assertEquals(CENTER.offset(port.host(tier)).relative(port.outside), site.ports.get(port));
            assertTrue(site.publicPart(CENTER.offset(port.host(tier))));
            var shifted = site.ports.get(port).subtract(layout.anchor());
            assertTrue(site.intersects(new HelioliftSite(WORLD, shifted, tier)));
        }
        var chunks = new HashSet<Long>();
        for (int i = 0; i < layout.size(); i++) {
            var pos = CENTER.offset(layout.x(i), layout.y(i), layout.z(i));
            int packed = HelioliftInspection.pack(i, pos.getX(), pos.getY(), pos.getZ());
            assertEquals(i, packed >>> 12);
            assertEquals(Math.floorMod(pos.getY(), 16), (packed >>> 4) & 15);
            assertEquals(Math.floorMod(pos.getX(), 16), (packed >>> 8) & 15);
            assertEquals(Math.floorMod(pos.getZ(), 16), packed & 15);
            chunks.add(net.minecraft.world.level.ChunkPos.asLong(pos));
        }
        assertEquals(chunks, site.chunks.keySet());
        int min = tier.minCenterY(-64), max = tier.maxCenterY(320);
        for (int y : new int[]{min - 1, min, max, max + 1}) {
            var probe = new HelioliftSite(WORLD, new BlockPos(-1, y, -1), tier);
            assertEquals(y == min || y == max, probe.fits(-64, 320));
        }
        assertThrows(IllegalArgumentException.class, () ->
                new HelioliftSite(WORLD, new BlockPos(Integer.MIN_VALUE, 0, 0), tier));
    }

    @Test void noReuseOfControlRevisionProjectOrStarQuotaAfterRetirement() {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        var s = bind(ledger, Tier.STANDARD);
        var star = ledger.get("sol");
        var a = s.account;
        assertFalse(ledger.control(star, UUID.randomUUID(), 1, Control.UPGRADE, 1));
        assertFalse(ledger.control(star, OWNER, 0, Control.UPGRADE, 1));
        assertFalse(ledger.control(star, OWNER, 1, Control.UPGRADE, 7));
        install(s, 1);
        assertTrue(ledger.control(star, OWNER, 1, Control.RUN, 0));
        assertFalse(ledger.control(star, OWNER, 1, Control.PAUSE, 0));
        assertFalse(ledger.control(star, OWNER, 2, Control.RETIRE, 0));
        fund(a);
        a.tick(a.getLastStep() + 1, s.site.all, 0, ignored -> false);
        assertTrue(ledger.control(star, OWNER, 2, Control.PAUSE, 0));
        assertFalse(ledger.control(star, OWNER, 3, Control.UNBIND, 0));
        assertTrue(ledger.control(star, OWNER, 3, Control.RETIRE, 0));
        assertFalse(ledger.control(star, OWNER, 4, Control.UNBIND, 0));
        assertTrue(ledger.control(star, OWNER, 4, Control.REFUND, 1));
        for (var key : LiftSupply.values()) if (a.balance(key) > 0) a.refund(key, a.balance(key));
        assertTrue(ledger.control(star, OWNER, 5, Control.UNBIND, 0));
        assertEquals(1, star.history.getClosed());
        assertEquals(a.getPaidConstruction(), star.history.getConstruction().longValueExact());
        assertEquals(1, star.history.getPaidTicks());
        assertEquals(1, star.history.getLostTicks());
        for (var key : LiftSupply.values()) assertEquals(a.spent(key), star.history.spent(key).longValueExact());
        assertEquals(59, star.voided());
        assertEquals(1, star.lost());
        assertEquals(43_199, star.free());
        assertNull(ledger.project(s.id));
        var restored = HelioliftLedger.load(ledger.save());
        var t = restored.get("sol");
        assertEquals(star.history.save(), t.history.save());
        assertFalse(restored.issue("sol2", "alpha", "O"));
        assertFalse(restored.bind(t, 0, s.site, OWNER));
        assertTrue(restored.bind(t, 6, s.site, OWNER));
        assertNotEquals(s.id, t.station.id);
        assertEquals(0, t.station.account.getUnlocked());
        assertEquals(43_199, t.station.account.getGrant());
        assertEquals(0, t.station.account.getCredit());
        assertFalse(restored.control(t, OWNER, 5, Control.UNBIND, 0));
        assertEquals(restored.save(), HelioliftLedger.load(restored.save()).save());
    }

    @Test void rejectDamagedRegistrationAndDoNotSilentlyAcceptNbtTypeCoercion() {
        var ledger = new HelioliftLedger(UUID.randomUUID());
        bind(ledger, Tier.AB);
        for (int i = 0; i < 15; i++) {
            var d = ledger.save();
            var list = d.getList("SingleStars", Tag.TAG_COMPOUND);
            var star = list.getCompound(0);
            var s = star.getCompound("Station");
            switch (i) {
                case 0 -> d.putInt("Version", 2);
                case 1 -> d.putInt("Enabled", 1);
                case 2 -> list.add(star.copy());
                case 3 -> s.remove("Center");
                case 4 -> s.putString("Layout", "old");
                case 5 -> s.putLong("Generation", -1);
                case 6 -> star.putString("Spectrum", "M");
                case 7 -> star.putInt("Discarded", Integer.MAX_VALUE);
                case 8 -> star.putString("External", "dyson");
                case 9 -> s.putLong("Anchor", 0);
                case 10 -> star.putLong("Revision", 0);
                case 11 -> s.getCompound("Account").putDouble("Control", 1);
                case 12 -> star.getCompound("History").putByteArray("WATER", new byte[]{-1});
                case 13 -> star.getCompound("History").putLong("Count", 1);
                case 14 -> star.getCompound("History").putLong("Ticks", 1);
            }
            assertThrows(RuntimeException.class, () -> HelioliftLedger.load(d), "malformed case " + i);
        }
    }
}
