package com.dishanhai.gt_shanhai.common.machine.millennium;

import io.netty.buffer.Unpooled;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.function.Consumer;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumTech.*;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumTechTest {
    private static MillenniumTech work(MillenniumTech tech, int ticks) {
        for (int i = 0; i < ticks; i++) tech = tech.work();
        return tech;
    }

    private static MillenniumTech completed() {
        return before("x").research("x");
    }

    @Test
    void graphIdsCostsPrerequisitesAndPreviewMasksStayStable() {
        var ids = List.of("g1", "g2", "g3", "g4", "c1", "c2", "c3", "c4", "s1", "s2", "s3", "s4", "x",
                "g5", "g6", "c5", "c6", "s5", "s6");
        assertEquals(ids, nodes().stream().map(Node::id).toList());
        assertEquals(612, nodes().stream().limit(13).mapToInt(Node::cost).sum());
        assertEquals(3492, nodes().stream().mapToInt(Node::cost).sum());
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            Node n = node(id);
            assertNotNull(n);
            assertEquals(1 << i, n.bit());
            assertEquals(i > 12 ? (i % 2 == 1 ? 240 : 720)
                    : i == 12 ? 144 : List.of(12, 36, 36, 72).get(i % 4).intValue(), n.cost());
            int prerequisites = i > 12 ? 0x1fff | (i % 2 == 1 ? 0 : 1 << (i - 1))
                    : i == 12 ? 0xfff : List.of(0, 1, 1, 7).get(i % 4) << (i / 4 * 4);
            MillenniumTech preview = before(id);
            assertEquals(prerequisites, preview.mask());
            assertEquals("ready", preview.status(id));
            assertEquals(preview, load(preview.save()));
            assertEquals(prerequisites | n.bit(), preview.research(id).mask());
        }
        assertEquals(List.of("g4", "c4", "s4"), node("x").prerequisites());
        assertThrows(UnsupportedOperationException.class, () -> node("x").prerequisites().clear());
        assertThrows(UnsupportedOperationException.class, () -> nodes().clear());
    }

    @Test
    void observationCountsRealTicksAcrossBatchesModesAndReloadWithoutExpiringQuotes() {
        MillenniumTech tech = load(new CompoundTag());
        assertEquals(empty(), tech);
        assertEquals("locked", tech.status("g1"));
        tech = work(tech, 160);
        assertEquals(0, tech.count("g"));
        tech = tech.finish("helium", false);
        assertEquals("short", tech.status("g1"));
        assertSame(tech, tech.research("g1"));
        assertEquals(160, tech.carry());
        tech = work(load(tech.save()), 100).finish("deuterium", true);
        assertEquals(1, tech.points());
        assertEquals(60, tech.carry());
        assertEquals(0, tech.revision());
        tech = work(tech, 2_139);
        assertEquals("short", tech.status("g1"));
        assertEquals(199, tech.carry());
        tech = tech.work();
        assertEquals(12, tech.points());
        assertEquals(0, tech.carry());
        assertEquals("ready", tech.status("g1"));
        assertEquals("ready", tech.status("c1"));
        assertEquals("ready", tech.status("s1"));
        var researched = tech.work().research("g1");
        assertEquals(0, researched.points());
        assertEquals(1, researched.carry());
        assertEquals(1, researched.revision());
        assertEquals("done", researched.status("g1"));
        assertSame(researched, researched.research("g1"));
        assertEquals("short", researched.status("c1"));
        assertEquals(16_384, tech.fuel("helium"));
        assertEquals(15_360, researched.fuel("helium"));
    }

    @Test
    void fifteenHeliumBatchesReachFirstTierAndEveryBranchCanBeCompletedWithoutSpecialization() {
        var tech = empty();
        for (int i = 0; i < 15; i++) tech = work(tech, tech.duration("helium")).finish("helium", false);
        assertEquals("ready", tech.status("g1"));
        assertEquals("locked", tech.status("c1"));
        tech = tech.research("g1");
        assertEquals(0, tech.points());
        for (int i = 0; i < 4; i++) {
            for (String job : List.of("oxygen", "deuterium", "tritium")) {
                tech = work(tech, tech.duration(job)).finish(job, true);
            }
        }
        tech = work(tech, 122_400 - 2_400 - 4 * (192 + 100 + 100));
        assertEquals(600, tech.points());
        for (Node n : nodes().subList(0, 13)) {
            if (tech.has(n.id())) continue;
            tech = tech.research(n.id());
            assertTrue(tech.has(n.id()), n.id());
        }
        assertEquals(0, tech.points());
        assertEquals(0, tech.carry());
        assertEquals(13, tech.revision());
        assertEquals("off", tech.profile());
        assertEquals(0x1fff, tech.mask());
        assertEquals(tech, load(tech.save()));
    }

    @Test
    void observationWeightsCarryAcrossTiersStrategiesAndLegacySaves() {
        var start = new MillenniumTech(0, 2, 199, "off", 7, empty().jobs());
        var mixed = load(start.save()).work("chaos").work("quasifissioning").work("mithril")
                .work("nitrogen").work("tritium");
        assertEquals(3, mixed.points());
        assertEquals(22, mixed.carry()); // 199 + 12 + 6 + 3 + 1 + 1 - 200
        assertEquals(7, mixed.revision());
        assertSame(mixed, mixed.work("compute_helium"));
        assertSame(mixed, mixed.work("unknown"));
        var max = new MillenniumTech(0, Long.MAX_VALUE, 199, "off", 1, empty().jobs());
        assertSame(max, max.work("chaos"));
        for (var fuel : MillenniumFuel.ALL) {
            int weight = List.of(1, 3, 6, 12).get(fuel.tier() - 1);
            for (String strategy : List.of("eco", "standard", "overdrive")) {
                var earned = empty();
                int ticks = fuel.duration(strategy);
                for (int i = 0; i < ticks; i++) earned = earned.work(fuel.job());
                assertEquals(ticks * weight / 200, earned.points());
                assertEquals(ticks * weight % 200, earned.carry());
                assertEquals(ticks * weight, new java.math.BigDecimal(fuel.researchPoints(strategy))
                        .multiply(java.math.BigDecimal.valueOf(200)).intValueExact());
            }
        }
    }

    @Test
    void lateStudiesUseRealJobGatesAndDoNotRaisePeakWirelessPower() {
        var legacy = completed();
        var tech = new MillenniumTech(legacy.mask(), 2880, 0, "off", 13, legacy.jobs());
        for (String id : List.of("g5", "c5", "s5")) assertEquals("locked", tech.status(id));
        for (int i = 0; i < 40; i++) tech = tech.finish("chaos", i < 23);
        for (int i = 0; i < 24; i++) tech = tech.finish("research_hatch", false);
        for (Node n : nodes().subList(13, 19)) {
            assertEquals("ready", tech.status(n.id()));
            tech = load(tech.research(n.id()).save());
        }
        assertEquals(0, tech.points());
        assertEquals(0x7ffff, tech.mask());
        assertEquals(6, MillenniumWork.gradeFor(Integer.bitCount(tech.mask())));
        assertEquals(2_097_152L, tech.cwu(true));
        assertEquals(2_097_152L, tech.cwu(false));
        assertEquals(Long.MAX_VALUE, tech.tune("c").cwu(false));
        assertEquals(2_560, tech.fuel("deuterium"));
        assertEquals(2_560, tech.fuel("tritium"));
        assertEquals(8_192, tech.fuel("research_hatch"));
        assertEquals(legacy.fuel("helium"), tech.fuel("helium"));
        assertEquals(legacy.fuel("nickel"), tech.fuel("nickel"));
        assertEquals(1_216, tech.tune("g").fuel("chaos"));
        assertWireRoundTrip(tech);
    }

    @Test
    void generatorAndIsotopeForksApplyOnlyToTheirOwnRecipesUntilBothPathsJoin() {
        var tech = work(empty(), 62_400);
        for (int i = 0; i < 4; i++) tech = tech.finish("helium", false).finish("deuterium", false);
        assertSame(tech, tech.research("g2"));
        assertSame(tech, tech.research("s2"));
        tech = tech.research("g1").research("s1").research("g2").research("s2");
        assertEquals(13_824, tech.fuel("helium"));
        assertEquals(15_360, tech.fuel("oxygen"));
        assertEquals(80, tech.duration("deuterium"));
        assertEquals(92, tech.duration("tritium"));
        for (int i = 0; i < 3; i++) tech = tech.finish("oxygen", false).finish("tritium", false);
        for (String id : List.of("g3", "g4", "s3", "s4")) assertEquals("locked", tech.status(id));
        tech = tech.finish("oxygen", false).finish("tritium", false).research("s3").research("g3");
        assertEquals(13_824, tech.fuel("oxygen"));
        assertEquals(80, tech.duration("tritium"));
        assertEquals(4_096, tech.fuel("tritium"));
        tech = tech.research("g4").research("s4");
        assertEquals(12_288, tech.fuel("oxygen"));
        assertEquals(12_288, tech.fuel("helium"));
        assertEquals(3_328, tech.fuel("deuterium"));
        assertEquals(3_328, tech.fuel("tritium"));
        assertEquals("locked", tech.status("x"));
        assertSame(tech, tech.tune("s"));
    }

    @Test
    void allGenerationTiersShareSavingsButOnlyHeliumAndOxygenGetForkDiscounts() {
        var first = before("g1").research("g1");
        var forks = before("g4");
        var joined = forks.research("g4");
        var tuned = completed().tune("g");
        for (var fuel : MillenniumFuel.ALL) {
            String job = fuel.job();
            int part = fuel.amount() / 32;
            boolean specialized = job.equals("helium") || job.equals("oxygen");
            assertEquals(fuel.ticks(), tuned.duration(job), job);
            assertEquals(fuel.amount(), empty().fuel(job), job);
            if (fuel.rod()) {
                assertEquals(1, tuned.fuel(job), job);
                assertEquals(1, before("g6").research("g6").tune("g").fuel(job), job);
                continue;
            }
            assertEquals(30 * part, first.fuel(job), job);
            assertEquals((specialized ? 27 : 30) * part, forks.fuel(job), job);
            assertEquals((specialized ? 24 : 27) * part, joined.fuel(job), job);
            assertEquals((specialized ? 20 : 23) * part, tuned.fuel(job), job);
        }
    }

    @Test
    void additionalFuelsCountTowardGenerationAndEquippedWorkWithoutSubstitutingForEitherFork() {
        var tech = work(empty(), 12_000);
        int total = 0;
        for (var fuel : MillenniumFuel.ALL) {
            if (fuel.job().equals("helium") || fuel.job().equals("oxygen")) continue;
            tech = tech.finish(fuel.job(), true);
            total++;
        }
        assertTrue(total > 0);
        assertEquals(total, tech.count("g"));
        assertEquals(total, tech.count("tx"));
        assertEquals(0, tech.count("he"));
        assertEquals(0, tech.count("o"));
        assertEquals(0, tech.count("a"));
        tech = tech.research("g1").research("c1").research("c2");
        assertTrue(tech.has("g1"));
        assertTrue(tech.has("c2"));
        assertEquals("locked", tech.status("g2"));
        assertEquals("locked", tech.status("g3"));
        assertSame(tech, tech.finish("compute_helium", true));
        assertSame(tech, tech.finish("compute_oxygen", true));
        for (String job : List.of("helium", "oxygen", "deuterium", "tritium", "research_hatch")) {
            tech = tech.finish(job, false);
        }
        assertEquals(total, tech.jobs().otherGeneration());
        assertEquals(total + 2, tech.count("g"));
        assertEquals(total, tech.count("tx"));
        assertEquals(tech, load(tech.save()));
        assertWireRoundTrip(tech);
    }

    @Test
    void extendedCountersPreserveLegacyDataAndRejectMissingMistypedAndInconsistentFields() {
        var legacy = completed().save();
        assertFalse(legacy.contains("OtherGeneration"));
        var updated = load(legacy).finish("nitrogen", true);
        var tag = updated.save();
        assertEquals(2, tag.getInt("Schema"));
        assertEquals(1, tag.getInt("OtherGeneration"));
        assertEquals(updated, load(tag));
        rejectTag(t -> t.putInt("OtherGeneration", 1));
        rejectTag(t -> {
            t.putInt("Schema", 2);
            t.putLong("OtherGeneration", 1);
        });
        rejectTag(t -> {
            t.putInt("Schema", 2);
            t.putInt("OtherGeneration", -1);
        });
        rejectTag(t -> {
            t.putInt("Schema", 2);
            t.putInt("OtherGeneration", 1);
            t.putInt("Transmitter", 2);
        });
        rejectTag(t -> {
            t.putInt("Schema", 3);
            t.putInt("OtherGeneration", 1);
        });
    }

    @Test
    void researchHatchesQualifyForComputeOnlyAndTheTwoModesConverge() {
        var tech = work(empty(), 31_200);
        assertEquals(256L, tech.cwu(false));
        assertEquals(256L, tech.cwu(true));
        for (int i = 0; i < 3; i++) tech = tech.finish("research_hatch", false);
        assertEquals("locked", tech.status("c1"));
        tech = tech.finish("research_hatch", true).research("c1");
        assertEquals(4, tech.count("a"));
        assertEquals(1, tech.count("tx"));
        assertEquals(0, tech.count("s"));
        assertEquals("locked", tech.status("s1"));
        assertEquals(1_024L, tech.cwu(true));
        assertEquals(1_024L, tech.cwu(false));
        tech = tech.research("c3");
        assertEquals(8_192L, tech.cwu(true));
        assertEquals(1_024L, tech.cwu(false));
        tech = tech.finish("helium", false).finish("oxygen", false).finish("oxygen", false);
        assertEquals("locked", tech.status("c2"));
        assertEquals("locked", tech.status("c4"));
        tech = tech.finish("helium", false).research("c2");
        assertEquals(8_192L, tech.cwu(false));
        assertEquals(8_192L, tech.cwu(true));
        assertEquals(2, tech.count("he"));
        assertEquals(2, tech.count("o"));
        tech = tech.research("c4");
        assertEquals(131_072L, tech.cwu(true));
        assertEquals(131_072L, tech.cwu(false));
        assertEquals(0, tech.points());
    }

    @Test
    void originalMasksLoadWithoutRepricingTheOppositeModeOrRequiringANewSaveSchema() {
        var old = before("c2").save();
        assertEquals(1, old.getInt("Schema"));
        old.putInt("Mask", 0x30);
        old.putLong("Revision", 2);
        var generator = load(old);
        assertEquals(8_192L, generator.cwu(false));
        assertEquals(1_024L, generator.cwu(true));
        assertEquals(old, generator.save());
    }

    @Test
    void tuningIsFreeReversibleAndExclusiveAndNeverChangesTheHatchRecipe() {
        var base = completed();
        assertSame(base, base.tune("off"));
        var fuel = base.tune("g");
        var compute = fuel.tune("c");
        var speed = compute.tune("s");
        var off = speed.tune("off");
        assertEquals(17, off.revision());
        for (var tech : List.of(base, fuel, compute, speed, off)) {
            assertEquals(0, tech.points());
            assertEquals(tech, load(tech.save()));
            assertEquals(160, tech.duration("helium"));
            assertEquals(192, tech.duration("oxygen"));
            assertEquals(8_192, tech.fuel("research_hatch"));
            assertEquals(200, tech.duration("research_hatch"));
            for (String id : List.of("helium", "oxygen")) assertEquals(tech == fuel ? 10_240 : 12_288, tech.fuel(id));
            for (String id : List.of("deuterium", "tritium")) {
                assertEquals(tech == speed ? 64 : 80, tech.duration(id));
                assertEquals(3_328, tech.fuel(id));
            }
            assertEquals(tech == compute ? Long.MAX_VALUE : 131_072L, tech.cwu(true));
            assertEquals(tech.cwu(false), tech.cwu(true));
        }
    }

    @Test
    void unknownIdsDoNotChangeAnyProgressOrClaimAnyJob() {
        var tech = completed();
        for (String id : new String[]{null, "", "custom", "HELIUM", "x "}) {
            assertNull(node(id));
            assertEquals("unknown", tech.status(id));
            assertFalse(tech.has(id));
            assertFalse(validProfile(id));
            assertSame(tech, tech.research(id));
            assertSame(tech, tech.tune(id));
            assertSame(tech, tech.finish(id, true));
            assertEquals(0, tech.count(id));
            assertEquals(0, tech.duration(id));
            assertEquals(0, tech.fuel(id));
        }
    }

    @Test
    void jobAndPointTotalsSaturateWhileExhaustedRevisionsBlockMutations() {
        var full = new Jobs(1, 0, 0, 0, 0, Integer.MAX_VALUE, Integer.MAX_VALUE);
        var saturated = new MillenniumTech(0, 0, 0, "off", 0, full).finish("nitrogen", true);
        assertEquals(Integer.MAX_VALUE, saturated.count("g"));
        assertEquals(full, saturated.jobs());
        assertEquals(saturated, load(saturated.save()));
        assertWireRoundTrip(saturated);
        var jobs = new Jobs(Integer.MAX_VALUE, 4, 5, Integer.MAX_VALUE, 4, Integer.MAX_VALUE);
        var tech = new MillenniumTech(0, Long.MAX_VALUE - 1, 199, "off", Long.MAX_VALUE, jobs);
        tech = tech.work().finish("helium", true).finish("tritium", true);
        assertEquals(Long.MAX_VALUE, tech.points());
        assertEquals(0, tech.carry());
        for (String gate : List.of("he", "t", "tx", "g", "s", "a")) assertEquals(Integer.MAX_VALUE, tech.count(gate));
        tech = work(tech, 200);
        assertSame(tech, tech.work());
        assertSame(tech, tech.research("g1"));
        var max = new MillenniumTech(completed().mask(), Long.MAX_VALUE, 199, "s", Long.MAX_VALUE, jobs);
        assertSame(max, max.tune("off"));
        assertEquals(max, load(max.save()));
        assertWireRoundTrip(max);
    }

    @Test
    void rejectMalformedFutureOrInconsistentArchivesWithoutRewritingThem() {
        for (String key : empty().save().getAllKeys()) rejectTag(tag -> tag.remove(key));
        rejectTag(tag -> tag.putInt("Schema", 2));
        rejectTag(tag -> tag.putInt("Future", 1));
        rejectTag(tag -> tag.putLong("Carry", 0));
        rejectTag(tag -> tag.putInt("Points", 0));
        rejectTag(tag -> tag.putLong("Points", -1));
        rejectTag(tag -> tag.putLong("Revision", -1));
        rejectTag(tag -> tag.putInt("Carry", -1));
        rejectTag(tag -> tag.putInt("Carry", 200));
        rejectTag(tag -> tag.putInt("Transmitter", 1));
        rejectTag(tag -> tag.putInt("ResearchHatch", -1));
        rejectTag(tag -> tag.putString("Profile", "c"));
        rejectTag(tag -> tag.putString("Profile", "invalid"));
        rejectTag(tag -> {
            tag.putLong("Revision", 1);
            tag.putInt("Mask", 1 << 13);
        });
        rejectTag(tag -> {
            tag.putLong("Revision", 1);
            tag.putInt("Mask", node("g1").bit());
        });
        rejectTag(tag -> {
            tag.putLong("Revision", 1);
            tag.putInt("Mask", node("g2").bit());
            tag.putInt("Helium", 4);
        });
    }

    private static void rejectTag(Consumer<CompoundTag> mutate) {
        CompoundTag tag = empty().save();
        mutate.accept(tag);
        CompoundTag original = tag.copy();
        assertThrows(IllegalArgumentException.class, () -> load(tag));
        assertEquals(original, tag);
    }

    @Test
    void compactWireFormatDistinguishesProfilesAndConsumesExactlyOneRecord() {
        assertTrue(assertWireRoundTrip(empty()) < 20);
        for (String profile : List.of("off", "g", "c", "s")) assertWireRoundTrip(completed().tune(profile));
        for (var n : nodes()) assertWireRoundTrip(before(n.id()));
    }

    private static int assertWireRoundTrip(MillenniumTech tech) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            tech.write(buf);
            int bytes = buf.readableBytes();
            buf.writeByte(99);
            assertEquals(tech, read(buf));
            assertEquals(99, buf.readUnsignedByte());
            assertEquals(0, buf.readableBytes());
            return bytes;
        } finally {
            buf.release();
        }
    }

    @Test
    void truncatedInvalidAndOverlongWireValuesCannotProducePartialState() {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            completed().tune("g").write(buf);
            int bytes = buf.readableBytes();
            for (int length = 0; length < bytes; length++) {
                buf.setIndex(0, length);
                assertThrows(RuntimeException.class, () -> read(buf));
            }
        } finally {
            buf.release();
        }
        rejectWire(buf2 -> buf2.setByte(0, 1));
        rejectWire(buf2 -> buf2.setByte(0, 2));
        rejectWire(buf2 -> buf2.setByte(0, 3));
        rejectWire(buf2 -> {
            buf2.writerIndex(buf2.writerIndex() - 1);
            buf2.writeVarLong(1L << 31);
        });
        rejectWire(buf2 -> buf2.setByte(0, RULES_VERSION + 1));
        rejectWire(buf2 -> buf2.setByte(3, 200));
        rejectWire(buf2 -> buf2.setByte(4, 4));
        rejectWire(buf2 -> buf2.setByte(4, 1));
        rejectWire(buf2 -> buf2.setByte(1, 0x80));
        rejectWire(buf2 -> {
            buf2.writerIndex(1);
            buf2.writeVarLong(1L << 32);
            buf2.writeZero(10);
        });
    }

    private static void rejectWire(Consumer<FriendlyByteBuf> mutate) {
        var buf = new FriendlyByteBuf(Unpooled.buffer());
        try {
            empty().write(buf);
            mutate.accept(buf);
            assertThrows(IllegalArgumentException.class, () -> read(buf));
        } finally {
            buf.release();
        }
    }
}
