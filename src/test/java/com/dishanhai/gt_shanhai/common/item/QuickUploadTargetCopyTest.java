package com.dishanhai.gt_shanhai.common.item;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import org.gtlcore.gtlcore.integration.ae2.pattern.PatternQuickUploadService.Target;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class QuickUploadTargetCopyTest {
    @Test void preservesGroupOrderingAndSidedProviderWhenPresent() throws Exception {
        var pos = new BlockPos(10, 72, 11);
        var second = new BlockPos(12, 72, 11);
        var group = List.of(pos, second);
        var oldId = new ResourceLocation("gt_shanhai", "old");
        var newId = new ResourceLocation("gt_shanhai", "new");
        Component oldName = Component.literal("old"), newName = Component.literal("new");
        var columns = Target.class.getRecordComponents();
        if (System.getProperty("gtsh.gtl40Mods") != null) {
            assertEquals(9, columns.length);
            assertEquals("provider", columns[8].getName());
        }
        var ctor = Target.class.getConstructor(Arrays.stream(columns).map(c -> c.getType()).toArray(Class<?>[]::new));
        var params = new Object[columns.length];
        Object[] common = { Level.OVERWORLD, pos, oldName, oldId, oldName, null, null, group };
        System.arraycopy(common, 0, params, 0, 8);
        if (columns.length == 9) params[8] = columns[8].getType().getConstructor(Direction.class).newInstance(Direction.WEST);
        Target source = ctor.newInstance(params);
        Target transformed = QuickUploadTargetCopy.of(source, second, newId, newName, List.of(second, pos));
        assertEquals(List.of(second, pos), transformed.bufferPositions());
        assertEquals(group, source.bufferPositions());
        assertEquals(newId, transformed.recipeTypeId());
        assertEquals(second, transformed.bufferPos());
        assertSame(newName, transformed.recipeTypeName());
        if (columns.length == 9) assertSame(params[8], columns[8].getAccessor().invoke(transformed));
    }
}
