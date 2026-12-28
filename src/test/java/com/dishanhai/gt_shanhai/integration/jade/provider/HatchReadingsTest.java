package com.dishanhai.gt_shanhai.integration.jade.provider;

import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide;
import com.dishanhai.gt_shanhai.common.machine.part.HatchGuide.Kind;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class HatchReadingsTest {
    private static Object[] args(Component line) {
        return assertInstanceOf(TranslatableContents.class, line.getContents()).getArgs();
    }

    private static String key(Component line) {
        String path = assertInstanceOf(TranslatableContents.class, line.getContents()).getKey();
        String prefix = HatchGuide.TEXT + "jade.";
        assertTrue(path.startsWith(prefix));
        return path.substring(prefix.length());
    }

    private static List<String> labels(HatchReadings readings) {
        return readings.rows().stream().map(row -> key(row.label())).toList();
    }

    private static HatchReadings.Row find(HatchReadings readings, String label) {
        return readings.rows().stream().filter(row -> key(row.label()).equals(label)).findFirst().orElseThrow();
    }

    private static HatchReadings read(Kind kind, CompoundTag part, CompoundTag payload, boolean detail) {
        var out = new HatchReadings();
        out.append(new HatchGuide(kind, 9), part, payload, detail);
        return out;
    }

    @Test
    void installedDoesNotMeanRunningAndOnlyStandaloneMachinesCanOmitTheHost() {
        var part = new CompoundTag();
        assertEquals("unknown", key(HatchJadePanel.mount(Kind.THREAD, null)));
        assertEquals("unknown", key(HatchJadePanel.mount(Kind.THREAD, part)));
        assertEquals("standalone", key(HatchJadePanel.mount(Kind.SYNTHESIS, part)));
        part.putBoolean("installed", false);
        assertEquals("standalone", key(HatchJadePanel.mount(Kind.DISK, part)));
        assertEquals("detached", key(HatchJadePanel.mount(Kind.THREAD, part)));
        part.putBoolean("installed", true);
        assertEquals("attached", key(HatchJadePanel.mount(Kind.DISK, part)));
    }

    @Test
    void divergenceDetailsSeparateAnInstalledLimitFromTheActualContribution() {
        var part = new CompoundTag();
        part.putInt("parallel", 1);
        part.putInt("threads", 1);
        part.putInt("parallelLimit", 32);
        part.putInt("threadLimit", 8);
        part.putBoolean("parallelOn", false);
        part.putBoolean("threadOn", true);
        assertEquals(List.of("parallel", "threads"), labels(read(Kind.DIVERGENCE, part, null, false)));
        var details = read(Kind.DIVERGENCE, part, null, true);
        assertEquals("1", find(details, "threads").value().getString());
        assertArrayEquals(new Object[]{HatchReadings.text("on"), Component.literal("8")},
                args(find(details, "thread_slot").value()));
        assertArrayEquals(new Object[]{HatchReadings.text("off"), Component.literal("32")},
                args(find(details, "parallel_slot").value()));
        part.putInt("threads", 0);
        part.putInt("threadLimit", 0);
        part.putInt("parallelLimit", 0);
        var empty = read(Kind.DIVERGENCE, part, null, true);
        assertEquals("need_seed", key(find(empty, "thread_slot").value()));
        assertEquals("need_particle", key(find(empty, "parallel_slot").value()));
    }

    @Test
    void identityAloneCannotRevealADisabledContributor() {
        for (var kind : Kind.values()) {
            if (HatchJadeProvider.Source.forKind(kind) == null) continue;
            for (boolean detail : List.of(true, false)) {
                var out = read(kind, new CompoundTag(), null, detail);
                assertTrue(out.rows().isEmpty(), kind.name());
            }
        }
    }

    @Test
    void aSharedPoolNeedsCompleteSamplesAndARealZeroIsDifferentFromNoSample() {
        var data = new CompoundTag();
        var part = new CompoundTag();
        data.putLong("capacity", 96);
        data.putBoolean("enabled", true);
        data.putInt("owners", 2);
        data.putInt("sampled", 0);
        assertEquals(List.of("capacity", "extra"), labels(read(Kind.THREAD, part, data, false)));
        assertEquals("unknown", key(find(read(Kind.THREAD, part, data, true), "activity").value()));
        data.putInt("owners", 0);
        assertEquals(List.of("capacity", "extra", "booster"), labels(read(Kind.THREAD, part, data, true)));
        data.putInt("owners", 2);
        data.putInt("sampled", 1);
        for (var field : List.of("running", "waiting", "parallel", "reserved")) data.putLong(field, 0L);
        data.putBoolean("independent", false);
        var partial = read(Kind.THREAD, part, data, true);
        for (var readings : List.of(partial, read(Kind.THREAD, part, data, false))) {
            var activity = find(readings, "activity").value();
            assertEquals("partial", key(activity));
            assertEquals("net.ratio", key((Component) args(activity)[0]));
        }
        assertFalse(labels(partial).contains("reserved"));
        data.putInt("sampled", 2);
        var complete = read(Kind.THREAD, part, data, true);
        assertEquals("net.ratio", key(find(complete, "activity").value()));
        assertTrue(labels(complete).contains("reserved"));
        data.putBoolean("independent", true);
        var separate = read(Kind.THREAD, part, data, true);
        assertFalse(labels(separate).contains("reserved"));
        assertEquals("independent", key(find(separate, "pools").value()));
    }

    @Test
    void narrationDoesNotIncludeColorCommandsOrLoseOrdinaryNames() {
        assertEquals("Booster", HatchReadings.plain("&$ultimateRainbow-Booster"));
        assertEquals("Module", HatchReadings.plain("§eModule"));
        assertEquals("R&D-x", HatchReadings.plain("R&D-x"));
    }

    @Test
    void aMissingTargetNeitherMeansUnboundNorJustifiesShowingBufferData() {
        var data = new CompoundTag();
        var part = new CompoundTag();
        data.putBoolean("proxy", true);
        data.putBoolean("bound", false);
        data.putInt("patternSlots", 320);
        assertTrue(read(Kind.PATTERN, part, data, true).rows().isEmpty());
        assertEquals("unresolved", key(find(read(Kind.PROXY, part, data, true), "target").value()));
        data.putBoolean("configured", false);
        var empty = read(Kind.PROXY, part, data, false);
        assertEquals(List.of("target"), labels(empty));
        assertEquals("unbound", key(find(empty, "target").value()));
        data.putBoolean("configured", true);
        assertEquals("unresolved", key(find(read(Kind.PROXY, part, data, false), "target").value()));
        data.putBoolean("bound", true);
        data.putIntArray("boundPos", new int[]{-5, 300, 7});
        data.putBoolean("formed", false);
        data.putBoolean("hostTypesPartial", true);
        data.put("hostTypeIds", new ListTag());
        data.put("patternTypeIds", new ListTag());
        data.putString("patternTypes", "stale");
        data.putInt("warningCount", 2);
        data.putInt("stuckWarningCount", 1);
        var found = read(Kind.PROXY, part, data, true);
        assertArrayEquals(new Object[]{-5, 300, 7}, args(find(found, "target").value()));
        assertEquals("detached", key(find(found, "target_mount").value()));
        assertEquals("unknown", key(find(found, "hostTypes").value()));
        assertEquals("unmarked", key(find(found, "markedTypes").value()));
        assertTrue(find(found, "warnings").warning());
    }

    @Test
    void hubAvoidsBinaryFloatArtifactsAndKeepsTheLowerLimit() {
        var data = new CompoundTag();
        var part = new CompoundTag();
        part.putLong("hubCapacity", 1L);
        data.putLong("parallel", 32);
        data.putLong("thread", 0);
        data.putBoolean("threadOn", true);
        data.putFloat("durMin", .001f);
        data.putFloat("durMul", 1f + .05f + .05f);
        data.putFloat("durMax", 2f);
        assertArrayEquals(new Object[]{"1.1", "0.001", "2"}, args(find(read(Kind.HUB, part, data, true), "duration").value()));
        data.putFloat("durMul", Float.NaN);
        assertFalse(labels(read(Kind.HUB, part, data, true)).contains("duration"));
    }

    @Test
    void hudScalesWithTheHostAndLeavesRoomForTheNativeIcon() {
        assertEquals(164, HatchJadePanel.measure(480, 1f, 290, 8, true, false));
        assertEquals(206, HatchJadePanel.measure(480, 1f, 290, 8, true, true));
        assertEquals(88, HatchJadePanel.measure(320, 2f, 100, 8, true, true));
        assertTrue(HatchJadePanel.measure(320, 1f, 290, 8, true, false)
                < HatchJadePanel.measure(320, 1f, 290, 8, false, false));
    }
}
