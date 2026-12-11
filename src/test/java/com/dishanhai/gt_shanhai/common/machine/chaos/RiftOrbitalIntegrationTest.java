package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.EnumSet;
import java.util.HashMap;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

final class RiftOrbitalIntegrationTest {
    @Test
    void compiledRiftGridMatchesAuthoritativeAnchorsAndLeavesLegacyAvailable() throws Exception {
        var legacy = ChaosStructure.load("orbital");
        var rift = ChaosStructure.load("orbital_rift");
        assertEquals(new BlockPos(0,38,0), OrbitalLayout.LEGACY.controller());
        assertEquals(new BlockPos(0,32,9), OrbitalLayout.RIFT.controller());
        assertEquals(152_691, solids(legacy).size());
        var cells = solids(rift);
        assertEquals(170_787, cells.size());
        int air = rift.sections.stream().filter(s->s.stage()==ChaosStructure.CLEARANCE)
                .mapToInt(s->s.entries().length).sum();
        assertEquals(56_318, air);
        for (var row : OrbitalLayout.RIFT.topology().anchors.entrySet()) {
            assertNotNull(cells.get(row.getValue().offset()), row.getKey());
        }
        assertEquals(62, OrbitalLayout.RIFT.topology().anchors.size());
        assertEquals(86, OrbitalLayout.LEGACY.topology().anchors.size());
        assertTrue(OrbitalLayout.RIFT.topology().anchors.keySet().stream().noneMatch(k -> k.startsWith("shell_")));
        assertEquals("gt_shanhai:chaos_controller", cells.get(OrbitalLayout.RIFT.controller()));
        assertNotEquals("gt_shanhai:chaos_controller", cells.get(OrbitalLayout.LEGACY.controller()));
        assertEquals("gt_shanhai:chaos_switch", cells.get(new BlockPos(-13,32,10)));
        assertEquals("gt_shanhai:chaos_storage", cells.get(new BlockPos(-12,32,-3)));
        assertEquals("gt_shanhai:chaos_decomposer", cells.get(new BlockPos(11,32,-3)));
        assertEquals(170_787, OrbitalTerminalMesh.surface(rift,2).blocks());
        var origin = new BlockPos(-211,106,38);
        assertEquals(origin, OrbitalLayout.RIFT.origin(origin.offset(OrbitalLayout.RIFT.controller())));
        assertFalse(OrbitalMaterialLayout.contains(origin, origin.offset(0,38,0), ChaosDeviceBlock.Device.CONTROLLER,true));
        assertTrue(OrbitalMaterialLayout.contains(origin, origin.offset(0,32,9), ChaosDeviceBlock.Device.CONTROLLER,true));
        var telemetry = new CompoundTag();
        telemetry.putString("layout", "orbital_rift");
        telemetry.putLong("origin", origin.asLong());
        assertEquals(origin, OrbitalTerminalTopology.origin(origin.offset(0,32,9), telemetry));
        assertTrue(OrbitalControllerBlockEntity.VisualState.read(telemetry).rift());
    }

    @Test
    void riftConsumesActualFieldBudgetDoesNotEnterDysonStageAndCompletesOnlyFedSamples() {
        var orbit = new OrbitalComputation();
        orbit.toggle(0);
        var phases = EnumSet.noneOf(OrbitalComputation.State.class);
        for (int t=0;t<=480;t+=20) {
            step(orbit,t,6,12);
            phases.add(orbit.getState());
        }
        assertFalse(phases.contains(OrbitalComputation.State.DYSON_SYNC));
        assertTrue(phases.containsAll(Set.of(OrbitalComputation.State.EXTRACTION, OrbitalComputation.State.CAUSAL_SYNC)));
        assertEquals(OrbitalComputation.State.STABLE, orbit.getState());
        assertEquals(8, orbit.getExtracted());
        assertEquals(2, orbit.getFieldSpent());
        assertEquals(0, orbit.getCompleted());
        assertEquals(0, orbit.getDysonRouteMask());
        assertEquals(0, orbit.getDysonActiveMask());

        assertTrue(orbit.offer(0));
        step(orbit,500,6,1);
        assertEquals(OrbitalComputation.State.PROTECTED, orbit.getState());
        assertEquals(0, orbit.getCursor());
        assertEquals(1, orbit.getPending());
        assertEquals(0, orbit.getFieldSpent());
        int contributed = 0, charged = 0;
        for (int t=520;orbit.getCompleted()==0 && t<1000;t+=20) {
            step(orbit,t,6,12);
            contributed += orbit.getBranchesProcessed();
            charged += orbit.getExtracted();
            assertEquals(2, orbit.getFieldSpent());
        }
        assertEquals(64, contributed);
        assertEquals(64+16*8, charged);
        assertEquals(1, orbit.getCompleted());
        assertEquals(0, orbit.getPending());
        step(orbit,1000,6,12);
        assertEquals(1, orbit.getCompleted());
        assertEquals(8, orbit.getExtracted());

        var restored = new OrbitalComputation();
        restored.read(orbit.save());
        assertEquals(1, restored.getCompleted());
        assertEquals(0, restored.getPending());
        step(restored,1020,6,12);
        assertEquals(1, restored.getCompleted());
        assertEquals(2, restored.getFieldSpent());
        restored.toggle(1021);
        step(restored,1040,6,12);
        assertFalse(restored.getEnabled());
        assertEquals(0, restored.getFieldSpent());
    }

    @Test
    void riftWithNoExtractorsOrMissingCertificationCannotRun() {
        var orbit = new OrbitalComputation();
        orbit.toggle(0);
        assertTrue(orbit.offer(0));
        for (int t=0;t<=600;t+=20) step(orbit,t,0,12);
        assertEquals(OrbitalComputation.State.PROTECTED, orbit.getState());
        assertEquals(0, orbit.getExtracted());
        assertEquals(0, orbit.getCompleted());
        assertEquals(0, orbit.getCursor());
        orbit.advanceRift(620,false,true,false,64,103,6,12,4,false);
        assertEquals(OrbitalComputation.State.UNFORMED, orbit.getState());
        assertEquals(0, orbit.getExtracted());
        assertEquals(1, orbit.getPending());
    }

    @Test
    void allHorizontalFacingsPreserveLegacyPolicyAndRiftFollowsTheController() {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            assertTrue(OrbitalStructureScan.validFacing(OrbitalLayout.LEGACY,d));
            assertTrue(OrbitalStructureScan.validFacing(OrbitalLayout.RIFT,d),d.toString());
            assertSame(OrbitalOrientation.NORTH, OrbitalLayout.LEGACY.orientation(d));
            assertSame(d, OrbitalLayout.RIFT.orientation(d).front());
        }
    }

    private static void step(OrbitalComputation site,int tick,int extractors,int power) {
        site.advanceRift(tick,true,true,false,64,103,extractors,power,4,false);
    }
    private static HashMap<BlockPos,String> solids(ChaosStructure design) {
        var cells = new HashMap<BlockPos,String>();
        for (var s : design.sections) if (s.stage()!=ChaosStructure.CLEARANCE)
            for (int value : s.entries())
                cells.put(ChaosStructure.position(BlockPos.ZERO,s,value),design.palette[ChaosStructure.Section.material(value)-1]);
        return cells;
    }
}
