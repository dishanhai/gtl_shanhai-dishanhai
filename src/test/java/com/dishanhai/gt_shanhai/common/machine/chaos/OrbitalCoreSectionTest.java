package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalCoreSectionTest {
    @Test void readsDeckBaysAndTheOneOpeningFromTheProductionArchive() {
        var section = OrbitalCoreSection.request().join();
        assertNotNull(section);
        assertEquals(32, section.deckY());
        assertEquals(new OrbitalCoreSection.Footprint(-21,-17,21,18), section.floor());
        assertEquals(List.of("C1","C2","C3","R1","R2","R3"),
                section.bays().stream().map(OrbitalCoreSection.Bay::id).toList());
        assertEquals(3, section.bays().stream().filter(OrbitalCoreSection.Bay::planned).count());
        assertNotNull(section.gallery());
        assertEquals(List.of("controller","facility_data","facility_relay","facility_samples"),
                section.anchors().stream().map(OrbitalTerminalTopology.Part::id).toList());
        var gate = section.entrance();
        assertNotNull(gate);
        assertEquals(new OrbitalCoreSection.Footprint(21,-1,21,1), gate.opening());
        for (int z = -1; z <= 1; z++) {
            int row = z;
            assertFalse(section.walls().stream().anyMatch(wall -> wall.contains(21,row)),"opening is not filled with invented wall");
        }
        assertEquals(Direction.EAST, gate.worldDirection(OrbitalOrientation.NORTH));
        assertEquals(Direction.SOUTH, gate.worldDirection(OrbitalOrientation.EAST));
        assertEquals(Direction.WEST, gate.worldDirection(OrbitalOrientation.SOUTH));
        assertEquals(Direction.NORTH, gate.worldDirection(OrbitalOrientation.WEST));
        assertEquals(new OrbitalCoreSection.Footprint(-1,21,1,21), gate.opening().oriented(OrbitalOrientation.EAST));
    }

    @Test void neverSuppliesAnEntranceForAnOpenLegacyHallOrAnAmbiguousEdge() {
        assertNull(OrbitalCoreSection.read(ChaosConstruction.orbitalStructure(OrbitalLayout.RIFT),
                OrbitalTerminalTopology.parts(true)));
        var floor = new OrbitalCoreSection.Footprint(-6,-4,8,3);
        var north = OrbitalCoreSection.entrance(floor, new OrbitalCoreSection.Footprint(0,-4,1,-4));
        assertNotNull(north);
        assertEquals(Direction.NORTH,north.outward());
        assertNull(OrbitalCoreSection.entrance(floor,new OrbitalCoreSection.Footprint(-6,-4,-6,-4)));
        assertNull(OrbitalCoreSection.entrance(floor,new OrbitalCoreSection.Footprint(0,0,1,1)));
    }
}
