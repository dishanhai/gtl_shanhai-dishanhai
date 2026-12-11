package com.dishanhai.gt_shanhai.common.machine.chaos;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

final class OrbitalOrientationTest {
    private static final BlockPos ORIGIN = new BlockPos(-65, 12, 95);

    @Test
    void controllerAndSingleEntranceFollowThePlacedFacing() {
        var archive = OrbitalLayout.SEALED;
        var gate = new BlockPos(21,33,0);
        var controllerPositions = List.of(ORIGIN.offset(0,32,9), ORIGIN.offset(-9,32,0),
                ORIGIN.offset(0,32,-9), ORIGIN.offset(9,32,0));
        var gatePositions = List.of(ORIGIN.offset(21,33,0), ORIGIN.offset(0,33,21),
                ORIGIN.offset(-21,33,0), ORIGIN.offset(0,33,-21));
        for (var orientation : OrbitalOrientation.values()) {
            var controller = orientation.world(ORIGIN,archive.controller());
            assertEquals(controllerPositions.get(orientation.ordinal()),controller);
            assertEquals(ORIGIN,archive.origin(controller,orientation));
            assertEquals(gatePositions.get(orientation.ordinal()),orientation.world(ORIGIN,gate));
            assertEquals(gate,orientation.local(ORIGIN,gatePositions.get(orientation.ordinal())));
            assertEquals(orientation.front(),orientation.rotation().rotate(Direction.NORTH));
        }
    }

    @Test
    void directionalPaletteChecksOrdinaryMinecraftBlockStates() throws Exception {
        var ladder = ChaosConstruction.parseState("minecraft:ladder[facing=east,waterlogged=false]");
        var stairs = ChaosConstruction.parseState("minecraft:polished_deepslate_stairs[facing=south,half=top,shape=inner_left]");
        for (var orientation : OrbitalOrientation.values()) {
            var l = ladder.blockState().rotate(orientation.rotation());
            var s = stairs.blockState().rotate(orientation.rotation());
            assertTrue(ChaosConstruction.matches(l, ladder, orientation));
            assertTrue(ChaosConstruction.matches(s, stairs, orientation));
            assertFalse(ChaosConstruction.matches(l.rotate(net.minecraft.world.level.block.Rotation.CLOCKWISE_90), ladder, orientation));
            assertFalse(ChaosConstruction.matches(s.setValue(net.minecraft.world.level.block.StairBlock.HALF,
                    net.minecraft.world.level.block.state.properties.Half.BOTTOM),stairs,orientation));
        }
    }

    @Test
    void rotatedRequiredChunksMatchAllRealArchiveCellsAndAir() throws Exception {
        var archive = ChaosStructure.load("orbital_rift_sealed");
        for (var orientation : OrbitalOrientation.values()) {
            var expected = new HashSet<ChunkPos>();
            for (var section : archive.sections) for (int cell : section.entries())
                expected.add(new ChunkPos(ChaosStructure.position(ORIGIN,section,cell,orientation)));
            assertEquals(expected,new HashSet<>(archive.requiredChunks(ORIGIN,orientation)),orientation.name());
        }
    }

    @Test
    void oldWestFacingLegacySavesKeepUnrotatedFootprintAndLedger() throws Exception {
        var tag = new CompoundTag();
        tag.putString("size","orbital");
        tag.putLong("origin",ORIGIN.asLong());
        tag.putLong("universeSeed",908231L);
        tag.putBoolean("everCertified",true);
        // Legacy did not persist orientation, even for a controller whose block faces west.
        assertSame(OrbitalOrientation.NORTH,OrbitalLayout.LEGACY.orientation(Direction.WEST));
        var asymmetric = OrbitalLayout.LEGACY.topology().anchors.values().stream()
                .map(a -> a.offset()).filter(p -> p.getX() != 0 && p.getZ() != 0).findFirst().orElseThrow();
        var operation = new OrbitalComputation();
        assertTrue(operation.offer(0));
        tag.put("operation",operation.save());
        var saved = reopen(tag);
        assertEquals(ORIGIN.asLong(),saved.getLong("origin"));
        assertEquals("orbital",saved.getString("size"));
        assertEquals(908231L,saved.getLong("universeSeed"));
        assertTrue(saved.getBoolean("everCertified"));
        assertEquals(tag.getCompound("operation"),saved.getCompound("operation"));
        assertEquals(ORIGIN.offset(asymmetric),OrbitalOrientation.read(saved).world(ORIGIN,asymmetric));
    }

    @Test
    void oldRiftSavesDoNotMoveAndNewRiftRotationsSurviveReopen() throws Exception {
        for (String layout : List.of("orbital_rift","orbital_rift_sealed")) {
            var tag = new CompoundTag();
            tag.putString("size",layout);
            tag.putLong("origin",ORIGIN.asLong());
            assertSame(OrbitalOrientation.NORTH,OrbitalOrientation.read(reopen(tag)));
            for (var orientation : OrbitalOrientation.values()) {
                orientation.write(tag);
                var saved = reopen(tag);
                var receipt = new CompoundTag();
                receipt.putString("layout",layout);
                OrbitalOrientation.read(saved).write(receipt);
                assertSame(orientation,OrbitalControllerBlockEntity.VisualState.read(receipt).orientation());
                var controller = orientation.world(ORIGIN,OrbitalLayout.find(layout).controller());
                assertEquals(ORIGIN,OrbitalTerminalTopology.origin(controller,receipt));
            }
        }
    }

    private static CompoundTag reopen(CompoundTag tag) throws Exception {
        var jobType = Class.forName(ChaosConstruction.class.getName() + "$Job");
        var load = jobType.getDeclaredMethod("load",CompoundTag.class);
        load.setAccessible(true);
        var save = jobType.getDeclaredMethod("save",CompoundTag.class);
        save.setAccessible(true);
        return (CompoundTag)save.invoke(load.invoke(null,tag),new CompoundTag());
    }
}
