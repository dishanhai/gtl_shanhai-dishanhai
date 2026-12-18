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
        var ids = List.of("g1", "g2", "g3", "g4", "c1", "c2", "c3", "c4", "s1", "s2", "s3", "s4", "x");
        assertEquals(ids, nodes().stream().map(Node::id).toList());
        assertEquals(612, nodes().stream().mapToInt(Node::cost).sum());
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            Node n = node(id);
            assertNotNull(n);
            assertEquals(1 << i, n.bit());
            assertEquals(i == 12 ? 144 : List.of(12, 36, 36, 72).get(i % 4).intValue(), n.cost());
            int prerequisites = i == 12 ? 0xfff : List.of(0, 1, 1, 7).get(i % 4) << (i / 4 * 4);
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
        for (Node n : nodes()) {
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
    void generatorAndIsotopeForksApplyOnlyToTheirOwnRecipesUntilBothPathsJoin() {
        var tech = work(empty(), 62_400);
        for (int i = 0; i < 4; i++) tech = tech.finish("helium", false).finish("deuterium", false);
        assertSame(tech, tech.research("g2"));
        assertSame(tech, tech.research("s2"));
        tech = tech.research("g1").research("s1").research("g2").research("s2");
        assertEquals(14_848, tech.fuel("helium"));
        assertEquals(15_360, tech.fuel("oxygen"));
        assertEquals(80, tech.duration("deuterium"));
        assertEquals(90, tech.duration("tritium"));
        for (int i = 0; i < 3; i++) tech = tech.finish("oxygen", false).finish("tritium", false);
        for (String id : List.of("g3", "g4", "s3", "s4")) assertEquals("locked", tech.status(id));
        tech = tech.finish("oxygen", false).finish("tritium", false).research("s3").research("g3");
        assertEquals(14_848, tech.fuel("oxygen"));
        assertEquals(80, tech.duration("tritium"));
        assertEquals(4_096, tech.fuel("tritium"));
        tech = tech.research("g4").research("s4");
        assertEquals(14_336, tech.fuel("oxygen"));
        assertEquals(14_336, tech.fuel("helium"));
        assertEquals(3_584, tech.fuel("deuterium"));
        assertEquals(3_584, tech.fuel("tritium"));
        assertEquals("locked", tech.status("x"));
        assertSame(tech, tech.tune("s"));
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
        assertEquals(65_536L, tech.cwu(true));
        assertEquals(65_536L, tech.cwu(false));
        tech = tech.research("c3");
        assertEquals(4_294_967_296L, tech.cwu(true));
        assertEquals(65_536L, tech.cwu(false));
        tech = tech.finish("helium", false).finish("oxygen", false).finish("oxygen", false);
        assertEquals("locked", tech.status("c2"));
        assertEquals("locked", tech.status("c4"));
        tech = tech.finish("helium", false).research("c2");
        assertEquals(4_294_967_296L, tech.cwu(false));
        assertEquals(4_294_967_296L, tech.cwu(true));
        assertEquals(2, tech.count("he"));
        assertEquals(2, tech.count("o"));
        tech = tech.research("c4");
        assertEquals(281_474_976_710_656L, tech.cwu(true));
        assertEquals(281_474_976_710_656L, tech.cwu(false));
        assertEquals(0, tech.points());
    }

    @Test
    void originalMasksLoadWithoutRepricingTheOppositeModeOrRequiringANewSaveSchema() {
        var old = before("c2").save();
        assertEquals(1, old.getInt("Schema"));
        old.putInt("Mask", 0x30);
        old.putLong("Revision", 2);
        var generator = load(old);
        assertEquals(1L << 32, generator.cwu(false));
        assertEquals(1L << 16, generator.cwu(true));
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
            for (String id : List.of("helium", "oxygen")) assertEquals(tech == fuel ? 13_312 : 14_336, tech.fuel(id));
            for (String id : List.of("deuterium", "tritium")) {
                assertEquals(tech == speed ? 72 : 80, tech.duration(id));
                assertEquals(3_584, tech.fuel(id));
            }
            assertEquals(tech == compute ? Long.MAX_VALUE : 1L << 48, tech.cwu(true));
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
