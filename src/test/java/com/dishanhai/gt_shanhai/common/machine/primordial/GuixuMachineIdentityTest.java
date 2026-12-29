package com.dishanhai.gt_shanhai.common.machine.primordial;

import com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineLink;
import com.gregtechceu.gtceu.api.pattern.BlockPattern;
import com.gregtechceu.gtceu.api.pattern.TraceabilityPredicate;
import com.gregtechceu.gtceu.api.pattern.util.RelativeDirection;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class GuixuMachineIdentityTest {
    @Test
    void establishedLegacyLinkPinsTheFirstValidatedControllerExactlyOnce() {
        var original = UUID.randomUUID();
        var writes = new java.util.ArrayList<String>();
        assertTrue(GuixuEngineLink.matchesOrPin("", original, writes::add));
        assertEquals(original.toString(), writes.getFirst());
        assertTrue(GuixuEngineLink.matchesOrPin(writes.getFirst(), original, writes::add));
        assertFalse(GuixuEngineLink.matchesOrPin(writes.getFirst(), UUID.randomUUID(), writes::add));
        assertFalse(GuixuEngineLink.matchesOrPin("invalid", original, writes::add));
        assertEquals(1, writes.size());
    }

    @Test
    void moduleFootprintIsBoundedByCacheableTemplateCellsInEveryOrientation() throws Exception {
        var solid = new TraceabilityPredicate();
        var ignored = new TraceabilityPredicate() {
            @Override public boolean isAny() { return true; }
        };
        var original = new BlockPattern(new TraceabilityPredicate[][][]{{{solid, solid, ignored}}},
                new RelativeDirection[]{RelativeDirection.LEFT, RelativeDirection.UP, RelativeDirection.FRONT},
                new int[][]{{1, 1}}, new int[5]);
        var pattern = assertInstanceOf(PrimordialStructurePattern.class, PrimordialStructurePattern.optimize(original));
        var relative = BlockPattern.class.getDeclaredMethod("setActualRelativeOffset", int.class, int.class,
                int.class, Direction.class, Direction.class, boolean.class);
        relative.setAccessible(true);
        var controller = new BlockPos(-7, 94, 12);
        for (var facing : Direction.Plane.HORIZONTAL) {
            for (var upwards : Direction.Plane.HORIZONTAL) {
                for (boolean flipped : new boolean[]{false, true}) {
                    var allowed = pattern.templatePositions(controller, facing, upwards, flipped);
                    var next = (BlockPos) relative.invoke(original, 1, 0, 0, facing, upwards, flipped);
                    assertEquals(2, allowed.size());
                    assertTrue(allowed.contains(controller.asLong()));
                    assertTrue(allowed.contains(controller.offset(next).asLong()));
                    assertFalse(allowed.contains(controller.offset(next).offset(next).asLong()));
                    assertFalse(allowed.contains(controller.offset(4096, 0, 0).asLong()));
                }
            }
        }
    }

    @Test
    void identityPersistsAcrossReloadButNotReplacementOrMissingData() {
        var dirty = new AtomicInteger();
        var first = new GuixuMachineIdentity();
        var original = first.get(dirty::incrementAndGet);
        var saved = new CompoundTag();
        first.save(saved);
        var loaded = new GuixuMachineIdentity();
        loaded.load(saved);
        assertEquals(original, loaded.get(dirty::incrementAndGet));
        assertEquals(original, first.get(dirty::incrementAndGet));
        assertEquals(1, dirty.get());
        var replacement = new GuixuMachineIdentity();
        replacement.load(new CompoundTag());
        assertNotEquals(original, replacement.get(dirty::incrementAndGet));
        assertEquals(2, dirty.get());
    }
}
