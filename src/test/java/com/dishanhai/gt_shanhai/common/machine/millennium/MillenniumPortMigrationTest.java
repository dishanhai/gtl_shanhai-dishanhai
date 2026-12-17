package com.dishanhai.gt_shanhai.common.machine.millennium;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControlPanel.migratePortEntities;
import static org.junit.jupiter.api.Assertions.*;

class MillenniumPortMigrationTest {
    private static final ChunkPos CHUNK = new ChunkPos(-2, 3);

    @Test
    void migratesAllFiveTypesInPlaceWithoutChangingPackedStateOrContents() {
        var retired = Map.of("input_bus", 'K', "dynamo", 'L', "output_bus", 'M', "product_hatch", 'O', "reagent_hatch", 'Q');
        var targets = Map.of('K', "iv_input_bus", 'L', "uev_energy_output_hatch", 'M', "iv_output_bus",
                'O', "iv_output_hatch", 'Q', "iv_input_hatch");
        retired.forEach((name, expectedRole) -> {
            var tag = entity("gt_shanhai:millennium_" + name);
            var data = chunkData(tag);
            var expected = tag.copy();
            expected.putString("id", "gtceu:" + targets.get(expectedRole));
            assertTrue(migratePortEntities(data, CHUNK, (pos, role) -> {
                assertEquals(new BlockPos(-17, 70, 49), pos);
                assertEquals(expectedRole, role);
                return new ResourceLocation("gtceu", targets.get(role));
            }));
            assertEquals(expected, tag);
            assertFalse(migratePortEntities(data, CHUNK, (pos, role) -> fail("already migrated")));
        });
    }

    @Test
    void ignoresOtherNamespacesRetainedPartsMalformedPositionsAndAbsentTargets() {
        var invalid = entity("gt_shanhai:millennium_input_bus");
        invalid.remove("y");
        var outside = entity("gt_shanhai:millennium_output_bus");
        outside.putInt("z", 65);
        var data = chunkData(invalid, outside, entity("other:millennium_input_bus"),
                entity("gt_shanhai:millennium_transmitter"), entity("gt_shanhai:millennium_fuel_hatch"));
        assertFalse(migratePortEntities(data, CHUNK, (pos, role) -> fail("not an eligible port")));
        var missing = chunkData(entity("gt_shanhai:millennium_dynamo"));
        var original = missing.copy();
        assertFalse(migratePortEntities(missing, CHUNK, (pos, role) -> null));
        assertEquals(original, missing);
    }

    private static CompoundTag entity(String id) {
        var tag = new CompoundTag();
        tag.putString("id", id);
        tag.putInt("x", -17);
        tag.putInt("y", 70);
        tag.putInt("z", 49);
        tag.putBoolean("keepPacked", true);
        var contents = new CompoundTag();
        contents.putLong("energyStored", 42_000_000_000L);
        contents.putString("fluid", "minecraft:water");
        contents.putIntArray("slots", new int[]{1, 2, 64});
        tag.put("machine", contents);
        return tag;
    }

    private static CompoundTag chunkData(CompoundTag... tags) {
        var data = new CompoundTag();
        var list = new ListTag();
        for (var tag : tags) list.add(tag);
        data.put("block_entities", list);
        return data;
    }
}
