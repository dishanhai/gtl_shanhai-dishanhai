package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

final class SealedRiftOrbitalIntegrationTest {
    @Test
    void enclosedArchivePreservesEveryExistingBlockEveryAnchorAndEveryPreviousMandatoryVoid() throws Exception {
        var open = cells(ChaosStructure.load("orbital_rift"));
        var sealedStructure = ChaosStructure.load("orbital_rift_sealed");
        var sealed = cells(sealedStructure);
        assertEquals(170_787, open.values().stream().filter(s->!s.isEmpty()).count());
        assertEquals(174_426, sealed.values().stream().filter(s->!s.isEmpty()).count());
        assertEquals(56_331, sealed.values().stream().filter(String::isEmpty).count());
        open.forEach((key,value)->assertEquals(value,sealed.get(key),key::toString));
        assertSame(OrbitalLayout.RIFT.topology(), OrbitalLayout.SEALED.topology());
        assertEquals(new BlockPos(0,32,9), OrbitalLayout.SEALED.controller());
        assertEquals("gt_shanhai:casing_quantum_glass",sealed.get(new BlockPos(0,51,9)));
        assertEquals("gt_shanhai:chaos_ceramic",sealed.get(new BlockPos(0,51,12)));
        for (int x=4;x<=6;x++) for (int y=32;y<=33;y++) assertFalse(sealed.containsKey(new BlockPos(x,y,14)));
        assertEquals(174_426, OrbitalTerminalMesh.surface(sealedStructure,2).blocks());
        assertEquals(152_691, cells(ChaosStructure.load("orbital")).values().stream().filter(s->!s.isEmpty()).count());
    }

    @Test
    void conservativeCollisionFloodHasNoSecondExitInThePackedProductionArchive() throws Exception {
        var structure = cells(ChaosStructure.load("orbital_rift_sealed"));
        var blocked = new HashSet<BlockPos>();
        var full = Set.of("chaos_armor","chaos_ceramic","chaos_alloy","chaos_deck","casing_quantum_glass",
                "chaos_phase_crystal","chaos_beam","chaos_stabilizer","chaos_logic","chaos_data_bus","chaos_matter_duct","chaos_heat_sink");
        structure.forEach((p,b)->{
            if (b.startsWith("gt_shanhai:") && full.contains(b.substring("gt_shanhai:".length()).split("\\[",2)[0])) blocked.add(p);
        });
        var portal = new HashSet<BlockPos>();
        for(int y=32;y<=36;y++) for(int z=-1;z<=1;z++){
            var p=new BlockPos(21,y,z);
            assertEquals("",structure.get(p),p::toString);
            portal.add(p);
        }
        assertTrue(reachesOutside(blocked));
        blocked.addAll(portal);
        assertFalse(reachesOutside(blocked));
    }

    @Test
    void threeSavedIdentitiesRetainCorrectRiftSemanticsAndFacing() {
        assertSame(OrbitalLayout.LEGACY,OrbitalLayout.find("orbital"));
        assertSame(OrbitalLayout.RIFT,OrbitalLayout.find("orbital_rift"));
        assertSame(OrbitalLayout.SEALED,OrbitalLayout.find("orbital_rift_sealed"));
        for(var layout:OrbitalLayout.values()){
            var t=new CompoundTag();
            t.putString("layout",layout.preset);
            var receipt=OrbitalControllerBlockEntity.VisualState.read(t);
            assertEquals(layout!=OrbitalLayout.LEGACY,receipt.rift());
            assertEquals(layout==OrbitalLayout.SEALED,receipt.sealedHall());
            for(var facing:Direction.Plane.HORIZONTAL)
                assertEquals(layout==OrbitalLayout.LEGACY||facing==Direction.NORTH,OrbitalStructureScan.validFacing(layout,facing));
        }
    }

    @Test
    void newConstructionUsesSealedHallWhileOldPersistenceAndExplicitBuildsKeepTheirIdentity() {
        assertSame(OrbitalLayout.SEALED, OrbitalLayout.DEFAULT);
        assertSame(OrbitalLayout.SEALED, OrbitalLayout.forBuild("orbital", null));
        for (var previous : OrbitalLayout.values()) {
            assertSame(previous, OrbitalLayout.find(previous.preset));
            assertSame(previous, OrbitalLayout.forBuild("orbital", previous));
        }
        assertSame(OrbitalLayout.LEGACY, OrbitalLayout.forBuild("orbital_legacy", null));
        assertSame(OrbitalLayout.RIFT, OrbitalLayout.forBuild("orbital_rift", null));
        assertSame(OrbitalLayout.SEALED, OrbitalLayout.forBuild("orbital_rift_sealed", null));
        assertNull(OrbitalLayout.find("orbital_legacy"));
        assertNull(OrbitalLayout.forBuild("full", null));
    }

    @Test
    void builtLegacyMarkersStillSelectLegacyButMissingEnclosureNeverSelectsOpenRift() throws Exception {
        for (var layout : OrbitalLayout.values()) {
            var packed = cells(ChaosStructure.load(layout.preset));
            packed.remove(new BlockPos(0,51,9));
            packed.remove(new BlockPos(0,51,12));
            assertSame(layout == OrbitalLayout.LEGACY ? OrbitalLayout.LEGACY : OrbitalLayout.SEALED,
                    OrbitalLayout.recognizeUnregistered(layout.controller(), (position, key) -> {
                        var material = packed.get(position);
                        var expected = "gt_shanhai:" + key;
                        return material != null && (material.equals(expected) || material.startsWith(expected + "["));
                    }));
        }
        assertSame(OrbitalLayout.SEALED, OrbitalLayout.recognizeUnregistered(BlockPos.ZERO, (p, key) -> false));
    }

    private static boolean reachesOutside(Set<BlockPos> blocked){
        var seen=new HashSet<BlockPos>();
        var pending=new ArrayDeque<BlockPos>();
        var core=new BlockPos(0,33,0);
        seen.add(core);pending.add(core);
        while(!pending.isEmpty()){
            var p=pending.removeFirst();
            if(Math.abs(p.getX())==24 || p.getY()==28 || p.getY()==54 || p.getZ()==-20 || p.getZ()==21) return true;
            for(int dx=-1;dx<=1;dx++) for(int dy=-1;dy<=1;dy++) for(int dz=-1;dz<=1;dz++){
                var n=p.offset(dx,dy,dz);
                if(!blocked.contains(n) && seen.add(n)) pending.add(n);
            }
        }
        return false;
    }

    private static Map<BlockPos,String> cells(ChaosStructure design) {
        var cells = new HashMap<BlockPos,String>();
        for(var section:design.sections) for(int entry:section.entries()){
            int m=ChaosStructure.Section.material(entry);
            cells.put(ChaosStructure.position(BlockPos.ZERO,section,entry),m==0?"":design.palette[m-1]);
        }
        return cells;
    }
}
