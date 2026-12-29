package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.Block;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class GuixuAnnihilationScopeTest {
    @Test
    void scopedOutlierRejectsWholePlanAndFlattenedLegacyDropsOnlyUnownedCells() {
        var controller = new BlockPos(-193, 70, 80);
        var far = controller.offset(5000, 0, 5000);
        for (var facing : Direction.Plane.HORIZONTAL) {
            var axes = GuixuAnnihilation.HostAxes.of(facing, Direction.NORTH, false);
            assertEquals('~', axes.symbol(BlockPos.ZERO));
            assertEquals(' ', axes.symbol(far.subtract(controller)));
            // Neither symbol needs a registry lookup, so this exercises the production filter without a game.
            var cells = new Long2ObjectOpenHashMap<Block>();
            cells.put(controller.asLong(), null);
            assertTrue(GuixuAnnihilation.validateHostBlocks(controller, axes, cells, false));
            cells.put(far.asLong(), null);
            var legacy = cells.clone();
            assertFalse(GuixuAnnihilation.validateHostBlocks(controller, axes, cells, false));
            assertTrue(GuixuAnnihilation.validateHostBlocks(controller, axes, legacy, true));
            assertEquals(1, legacy.size());
            assertFalse(legacy.containsKey(far.asLong()));
            assertFalse(GuixuAnnihilation.validateHostBlocks(far, axes, legacy, true));
        }
    }

    @Test
    void sameOwnerCannotReplaceSavedAnchorDuringRecertification() {
        var anchor = new CompoundTag();
        var instance = UUID.randomUUID();
        anchor.putLong("Controller", 12);
        anchor.putUUID("Owner", UUID.randomUUID());
        anchor.putUUID("Instance", instance);
        var modules = new ListTag();
        modules.add(anchor);
        var tag = new CompoundTag();
        tag.put("Host", new CompoundTag());
        tag.put("Modules", modules);
        var restored = GuixuAnnihilation.load(GuixuAnnihilation.load(tag).save());
        assertTrue(restored.matchesAnchor(12, instance));
        assertFalse(restored.matchesAnchor(12, UUID.randomUUID()));
        assertFalse(restored.matchesAnchor(13, instance));
    }

    @Test
    void reloadedFootprintRequiresCurrentControllerDimensionInstanceAndCenter() {
        var controller = new BlockPos(114, 80, -15);
        var saved = new GuixuAnnihilation.Origin("minecraft:overworld", controller.asLong(), UUID.randomUUID());
        var tag = new CompoundTag();
        saved.save(tag);
        var restored = GuixuAnnihilation.Origin.read(tag);
        assertEquals(saved, restored);
        var otherWorld = new GuixuAnnihilation.Origin("minecraft:the_end", saved.controller(), saved.instance());
        var moved = new GuixuAnnihilation.Origin(saved.dimension(), controller.east().asLong(), saved.instance());
        var replacement = new GuixuAnnihilation.Origin(saved.dimension(), saved.controller(), UUID.randomUUID());
        for (var facing : Direction.Plane.HORIZONTAL) {
            var center = GuixuHostGeometry.centerWorld(controller, facing);
            assertTrue(GuixuAnnihilation.validOrigin(restored, saved, center, facing, true));
            assertFalse(GuixuAnnihilation.validOrigin(restored, otherWorld, center, facing, true));
            assertFalse(GuixuAnnihilation.validOrigin(restored, moved, GuixuHostGeometry.centerWorld(controller.east(), facing), facing, true));
            assertFalse(GuixuAnnihilation.validOrigin(restored, replacement, center, facing, true));
            assertFalse(GuixuAnnihilation.validOrigin(restored, saved, center, facing, false));
            assertFalse(GuixuAnnihilation.validOrigin(restored, saved, center.above(), facing, true));
            assertTrue(GuixuAnnihilation.validOrigin(null, saved, center, facing, true));
            assertFalse(GuixuAnnihilation.validOrigin(null, saved, center.east(), facing, true));
        }
        tag.getCompound("Origin").remove("Instance");
        assertNotNull(GuixuAnnihilation.Origin.read(tag));
        assertNotEquals(saved, GuixuAnnihilation.Origin.read(tag));
    }

    @Test
    void invalidOrDuplicateModuleCannotDowngradeToOwnerOnlyEvenAfterReload() {
        var instance = UUID.randomUUID();
        var entry = new CompoundTag();
        entry.putLong("Controller", 12);
        entry.putUUID("Owner", UUID.randomUUID());
        entry.putUUID("Instance", instance);
        var missing = entry.copy();
        missing.remove("Instance");
        var malformed = entry.copy();
        malformed.putIntArray("Instance", new int[]{1, 2, 3});
        var other = entry.copy();
        other.putUUID("Instance", UUID.randomUUID());
        for (var entries : new CompoundTag[][]{{missing}, {malformed}, {entry, missing}, {malformed, entry},
                {entry, entry}, {entry, other}, {other, entry, entry}}) {
            var tag = new CompoundTag();
            tag.put("Host", new CompoundTag());
            tag.putBoolean("LegacyHost", true);
            new GuixuAnnihilation.Origin("minecraft:overworld", 42, UUID.randomUUID()).save(tag);
            var modules = new ListTag();
            for (var candidate : entries) modules.add(candidate.copy());
            var unaffected = entry.copy();
            unaffected.putLong("Controller", 13);
            modules.add(unaffected);
            tag.put("Modules", modules);
            var matrix = GuixuAnnihilation.load(tag);
            for (int pass = 0; pass < 2; pass++) {
                assertFalse(matrix.matchesAnchor(12, instance));
                assertFalse(matrix.matchesAnchor(12, other.getUUID("Instance")));
                assertTrue(matrix.matchesAnchor(13, instance));
                assertEquals(1, matrix.save().getList("Modules", net.minecraft.nbt.Tag.TAG_COMPOUND).size());
                matrix = GuixuAnnihilation.load(matrix.save());
            }
        }
    }

    @Test
    void onlyOriginalAnchorMaySurviveAPatternFailure() {
        UUID owner = UUID.randomUUID(), machine = UUID.randomUUID();
        assertTrue(GuixuAnnihilation.matchesModule(owner, machine, owner, machine, false, true, true));
        assertFalse(GuixuAnnihilation.matchesModule(owner, machine, owner, UUID.randomUUID(), false, true, true));
        assertFalse(GuixuAnnihilation.matchesModule(owner, machine, UUID.randomUUID(), machine, false, false, true));
        assertFalse(GuixuAnnihilation.matchesModule(owner, machine, owner, machine, true, false, true));
        assertFalse(GuixuAnnihilation.matchesModule(owner, machine, owner, machine, false, true, false));
        assertFalse(GuixuAnnihilation.matchesModule(owner, null, owner, machine, false, false, false));
        assertFalse(GuixuAnnihilation.matchesModule(owner, null, owner, machine, false, true, true));
        assertFalse(GuixuAnnihilation.matchesModule(owner, machine, owner, null, false, false, false));
        assertFalse(GuixuAnnihilation.matchesModule(null, machine, null, machine, false, false, false));
        assertTrue(GuixuAnnihilation.matchesModule(owner, machine, owner, machine, false, false, false));
    }
}
