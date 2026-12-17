package com.dishanhai.gt_shanhai.common.machine.asteria;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaPlatformTest {
    private static final BlockPos CENTER = new BlockPos(-235, 120, 175);

    // Independent world coordinates from the V3 model, anchored at the center of the ring's central block.
    private static AABB expected(Direction front) {
        return switch (front) {
            case SOUTH -> new AABB(-239, 106.837, 318, -230, 107, 326);
            case NORTH -> new AABB(-239, 106.837, 25, -230, 107, 33);
            case EAST -> new AABB(-92, 106.837, 171, -84, 107, 180);
            case WEST -> new AABB(-385, 106.837, 171, -377, 107, 180);
            default -> throw new IllegalArgumentException();
        };
    }

    private static AABB player(double x, double feet, double z) {
        return new AABB(x - .3, feet, z - .3, x + .3, feet + 1.8, z + .3);
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void fixedPlatformStartsAtTheControlPanelAndCatchesAFallingPlayer(Direction front) {
        var control = CENTER.relative(front, 142).below(11);
        var layout = AsteriaLayout.at(control, front);
        assertEquals(CENTER, layout.center());
        var expected = expected(front);
        var box = AsteriaPlatform.bounds(layout);
        assertEquals(expected.minX, box.minX);
        assertEquals(expected.minY, box.minY, 1e-10);
        assertEquals(expected.minZ, box.minZ);
        assertEquals(expected.maxX, box.maxX);
        assertEquals(expected.maxY, box.maxY);
        assertEquals(expected.maxZ, box.maxZ);
        var deck = new AsteriaPlatform(layout);
        var center = expected.getCenter();
        var falling = player(center.x, expected.maxY + 2.125, center.z);
        assertTrue(deck.collision(falling).isEmpty());
        var surface = deck.collision(falling.expandTowards(0, -3, 0));
        assertFalse(surface.isEmpty());
        double dy = surface.collide(Direction.Axis.Y, falling, -3);
        assertEquals(-2.125, dy, 1e-10);
        var standing = falling.move(0, dy, 0);
        assertTrue(deck.collision(standing).isEmpty());
        assertTrue(deck.supports(standing));
        assertTrue(deck.collision(expected.move(1024, 0, -1024)).isEmpty());
        assertTrue(deck.collision(new AABB(control)).isEmpty());
    }

    @ParameterizedTest
    @EnumSource(value = Direction.class, names = {"NORTH", "SOUTH", "EAST", "WEST"})
    void contactRequiresFootprintOverlapAtTheTopPlane(Direction front) {
        var deck = new AsteriaPlatform(new AsteriaLayout(CENTER, front));
        var box = expected(front);
        var center = box.getCenter();
        var standing = player(center.x, box.maxY, center.z);
        assertTrue(deck.supports(standing.move(0, 1e-8, 0)));
        assertTrue(deck.supports(standing.move(0, -1e-8, 0)));
        assertFalse(deck.supports(standing.move(0, .001, 0)));
        assertFalse(deck.supports(standing.move(0, -.001, 0)));
        assertFalse(deck.supports(standing.move(0, -1.8 - .163, 0)));
        assertTrue(deck.supports(player(box.minX - .299, box.maxY, box.maxZ + .299)));
        assertTrue(deck.supports(player(box.maxX + .299, box.maxY, box.minZ - .299)));
        assertFalse(deck.supports(player(box.minX - .3, box.maxY, center.z)));
        assertFalse(deck.supports(player(box.maxX + .3, box.maxY, center.z)));
        assertFalse(deck.supports(player(center.x, box.maxY, box.minZ - .3)));
        assertFalse(deck.supports(player(center.x, box.maxY, box.maxZ + .3)));
    }
}
