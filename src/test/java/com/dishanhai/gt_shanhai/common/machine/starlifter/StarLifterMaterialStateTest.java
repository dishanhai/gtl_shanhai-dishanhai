package com.dishanhai.gt_shanhai.common.machine.starlifter;

import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.*;

class StarLifterMaterialStateTest {
    private static int controller() {
        return StarLifterMaterialLayout.fixtures().stream().filter(cell -> cell.symbol() == '~').findFirst().orElseThrow().slot();
    }

    @Test
    void realNetworkTierDoesNotPromoteUntouchedPartsAndInitialSnapshotsAreSettled() {
        byte[] tiers = new byte[StarLifterMaterialLayout.size()];
        Arrays.fill(tiers, (byte) 1);
        tiers[controller()] = 4;
        var restored = StarLifterMaterialState.initial(tiers, 3, 9000);
        assertEquals(4, restored.target(controller()));
        assertEquals(4f, restored.from(controller()));
        assertEquals(112f, restored.networkAge(9000));

        var upgrade = restored.update(tiers, 4, 9040);
        assertEquals(1, upgrade.target(0));
        assertEquals(1f, upgrade.from(0));
        assertEquals(3f, upgrade.previousNetwork());
        assertEquals(0f, upgrade.networkAge(9040));
        assertSame(upgrade, upgrade.update(tiers, 4, 9130));
    }

    @Test
    void overlappingUpdatesKeepTheirAbsoluteAgesAndRoundTrip() {
        byte[] tiers = new byte[StarLifterMaterialLayout.size()];
        Arrays.fill(tiers, (byte) 1);
        int fixture = controller();
        var state = StarLifterMaterialState.initial(tiers, 1, 100);
        tiers[fixture] = 2;
        state = state.update(tiers, 2, 110);
        tiers[0] = 2;
        state = state.update(tiers, 2, 125);
        assertEquals(15, state.age(fixture));
        assertEquals(0, state.age(0));
        tiers[fixture] = 3;
        state = state.update(tiers, 3, 147);
        assertTrue(state.from(fixture) > 1 && state.from(fixture) < 2);
        assertTrue(state.previousNetwork() > 1 && state.previousNetwork() < 2);
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        try {
            state.write(wire);
            var received = StarLifterMaterialState.read(wire);
            assertEquals(22, received.age(0));
            assertEquals(3, received.target(fixture));
            assertEquals(state.from(fixture), received.from(fixture));
            assertEquals(112f, received.networkAge(10_000));
            assertFalse(wire.isReadable());
        } finally {
            wire.release();
        }
    }

    @Test
    void restCoordinatesRoundTripAtWorldBorderForAllFacings() {
        assertTrue(StarLifterMaterialLayout.positions().size() > 40_000);
        assertTrue(StarLifterMaterialLayout.size() < StarLifterMaterialLayout.MAX_SLOTS);
        var local = new BlockPos(13, -9, 47);
        for (int heading : new int[]{0, 90, -90, -180}) {
            var site = new StarLifterInstallation("preview", new Vec3(29_990_000.5, 90.5, -29_990_000.5), 68, heading, 10);
            var world = StarLifterStructure.materialWorld(site, local);
            assertEquals(local, StarLifterStructure.materialLocal(site, world));
        }
    }
}
