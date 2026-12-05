package com.dishanhai.gt_shanhai.client.renderer.preview;

import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterInstallation;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialLayout;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterMaterialState;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;

import static org.junit.jupiter.api.Assertions.*;

class StarLifterTopologyIndexTest {
    @Test
    void matchesShellAndMaterialChangesInOneThirtyTwoAndOneHundredTwentyEightStationWorlds() {
        int slots = StarLifterMaterialLayout.FIXED_START + StarLifterMaterialLayout.fixtures().size();
        var wire = new FriendlyByteBuf(Unpooled.buffer());
        StarLifterMaterialState materials;
        try {
            wire.writeLong(100).writeByte(1).writeFloat(1).writeLong(0);
            wire.writeByteArray(new byte[slots * 3]);
            materials = StarLifterMaterialState.read(wire);
        } finally {
            wire.release();
        }
        for (int count : new int[]{1, 32, 128}) {
            var oldSites = new ArrayList<StarLifterInstallation>();
            var newSites = new ArrayList<StarLifterInstallation>();
            for (int i = 0; i < count; i++) {
                oldSites.add(site(i, i * 256, 100, materials));
                // Move, replace with a new identity, rebuild in place, or refresh unchanged.
                int id = i % 4 == 1 ? count + i : i;
                int x = i * 256 + (i % 4 == 0 ? 128 : 0);
                newSites.add(site(id, x, i % 4 == 2 ? 101 : 100, materials));
            }
            Collections.reverse(newSites);
            var before = new StarLifterTopologyIndex(oldSites);
            var after = new StarLifterTopologyIndex(newSites);
            int retained = 0;
            for (int i = 0; i < count; i++) {
                var old = oldSites.get(i);
                var next = newSites.get(count - 1 - i);
                assertEquals(i % 4 < 2, after.shellChanged(old));
                assertEquals(i % 4 < 2, before.shellChanged(next));
                var successor = after.materialSuccessor(old, slots);
                if (i % 4 == 0 || i % 4 == 3) {
                    assertSame(next, successor);
                    assertNull(after.materialSuccessor(old, slots - 1));
                    retained++;
                } else {
                    assertNull(successor);
                }
            }
            assertEquals(count == 1 ? 1 : count / 2, retained);
        }
    }

    private static StarLifterInstallation site(int id, int x, long tick, StarLifterMaterialState materials) {
        var site = new StarLifterInstallation("controller:" + id, new Vec3(x, 140, 0), 68, 0, tick);
        site.setMaterials(materials);
        return site;
    }
}
