package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

final class ChaosRuntimeArchiveTest {
    private final Path legacy = Path.of(System.getProperty("gt_shanhai.chaos.legacyResources"));

    @Test
    void nonOrbitalPresetsRestoreTheOriginalChecksummedCts() throws Exception {
        for (String preset : new String[]{"small", "standard", "full"}) {
            byte[] packed = ChaosResources.member(ChaosResources.preset(preset)).orElseThrow();
            try (var file = Files.newInputStream(legacy.resolve(preset + ".cts"));
                 InputStream original = new java.util.zip.GZIPInputStream(file)) {
                assertArrayEquals(original.readAllBytes(), ChaosResources.restoreStructure(packed), preset);
            }
            assertEquals(ChaosStructure.load(preset).radius,
                    ChaosStructure.read(Files.newInputStream(legacy.resolve(preset + ".cts"))).radius);
        }
    }

    @Test
    void orbitalGtGridPreservesEveryConstructionPredicateAndVisitOrder() throws Exception {
        ChaosStructure legacyOrbital;
        try (var input = Files.newInputStream(legacy.resolve("orbital.cts"))) {
            legacyOrbital = ChaosStructure.read(input);
        }
        var orbital = ChaosStructure.load("orbital");
        var shiftedOrigin = new BlockPos(-9, 128, 13);
        var expectedChunks = new HashSet<ChunkPos>();
        assertEquals(legacyOrbital.radius, orbital.radius);
        assertEquals(legacyOrbital.sections.size(), orbital.sections.size());
        for (int group = 0; group < legacyOrbital.sections.size(); group++) {
            var oldSection = legacyOrbital.sections.get(group);
            var section = orbital.sections.get(group);
            assertEquals(oldSection.stage(), section.stage());
            assertEquals(oldSection.x(), section.x());
            assertEquals(oldSection.y(), section.y());
            assertEquals(oldSection.z(), section.z());
            assertEquals(oldSection.entries().length, section.entries().length);
            for (int i = 0; i < oldSection.entries().length; i++) {
                int oldEntry = oldSection.entries()[i];
                int entry = section.entries()[i];
                expectedChunks.add(new ChunkPos(ChaosStructure.position(shiftedOrigin, oldSection, oldEntry)));
                assertEquals(ChaosStructure.Section.cell(oldEntry), ChaosStructure.Section.cell(entry));
                assertEquals(legacyOrbital.parts[ChaosStructure.Section.part(oldEntry)],
                        orbital.parts[ChaosStructure.Section.part(entry)]);
                int oldMaterial = ChaosStructure.Section.material(oldEntry);
                int material = ChaosStructure.Section.material(entry);
                assertEquals(oldMaterial == 0 ? "minecraft:air" : legacyOrbital.palette[oldMaterial - 1],
                        material == 0 ? "minecraft:air" : orbital.palette[material - 1]);
            }
        }
        assertEquals(expectedChunks, Set.copyOf(orbital.requiredChunks(shiftedOrigin)));
    }

    @Test
    void footprintRetainsMandatoryAirAndVerticesAtEveryChunkEdge() throws Exception {
        var orbital = ChaosStructure.load("orbital");
        for (var origin : java.util.List.of(new BlockPos(5120, 128, -4096), new BlockPos(31, 128, -16),
                new BlockPos(-16, 128, 31), new BlockPos(-1, 128, -1), new BlockPos(1, 128, 1))) {
            var expected = new HashSet<ChunkPos>();
            for (var section : orbital.sections) {
                for (int entry : section.entries()) {
                    expected.add(new ChunkPos(ChaosStructure.position(origin, section, entry)));
                }
            }
            assertEquals(expected, Set.copyOf(orbital.requiredChunks(origin)), origin.toShortString());
        }
    }

    @Test
    void topologyRestoresEveryGeometryRecordAndItsTravelOrder() throws Exception {
        OrbitalEffectTopology expected;
        try (var source = Files.newInputStream(legacy.resolve("orbital-effects.json.gz"))) {
            expected = OrbitalEffectTopology.readLegacy(source);
        }
        var actual = OrbitalEffectTopology.get();
        for (var kind : OrbitalEffectTopology.Kind.values()) {
            assertEquals(expected.anchors(kind), actual.anchors(kind), kind.name());
            assertEquals(expected.surfaces(kind), actual.surfaces(kind), kind.name());
            var paths = expected.paths(kind);
            assertEquals(paths.size(), actual.paths(kind).size(), kind.name());
            for (int i = 0; i < paths.size(); i++) compare(paths.get(i), actual.paths(kind).get(i));
        }
    }

    private static void compare(OrbitalEffectTopology.Path expected, OrbitalEffectTopology.Path actual) {
        String id = expected.id();
        assertEquals(id, actual.id());
        assertEquals(expected.sector(), actual.sector(), id);
        assertEquals(expected.index(), actual.index(), id);
        assertEquals(expected.lane(), actual.lane(), id);
        assertEquals(expected.normal(), actual.normal(), id);
        assertEquals(expected.source(), actual.source(), id);
        assertEquals(expected.target(), actual.target(), id);
        assertEquals(expected.powered(), actual.powered(), id);
        assertEquals(expected.offset(), actual.offset(), id);
        assertEquals(expected.points(), actual.points(), id);
        assertEquals(expected.bounds(), actual.bounds(), id);
        assertEquals(expected.length(), actual.length(), id);
        double distance = 0;
        for (int i = 0; i < expected.points().size(); i++) {
            assertEquals(expected.clearance(distance), actual.clearance(distance), id);
            double next = expected.nextSampleDistance(distance, true);
            assertEquals(next, actual.nextSampleDistance(distance, true), id);
            assertEquals(expected.clearance((distance + next) / 2), actual.clearance((distance + next) / 2), id);
            distance = next;
        }
    }
}
