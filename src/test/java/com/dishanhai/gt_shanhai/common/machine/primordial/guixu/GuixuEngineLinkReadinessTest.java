package com.dishanhai.gt_shanhai.common.machine.primordial.guixu;

import com.dishanhai.gt_shanhai.common.machine.primordial.PrimordialOmegaEngineMachine;
import net.minecraft.core.BlockPos;
import org.gtlcore.gtlcore.api.machine.multiblock.IModularMachineModule;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class GuixuEngineLinkReadinessTest {
    @Test
    void unloadingHidesRemoteSlotsAndKeepsTheClaimUntilTheTargetIsMissing() throws Exception {
        var access = Unsafe.class.getDeclaredField("theUnsafe");
        access.setAccessible(true);
        var host = (Host) ((Unsafe) access.get(null)).allocateInstance(Host.class);
        var remotePosition = new BlockPos(140, 70, -60);
        setField(host, "linkedEngineDim", "minecraft:the_end");
        setField(host, "linkedEnginePos", remotePosition.asLong());
        setField(host, "engineLinkReady", true);
        setField(host, "engineModulesClaimed", true);

        assertEquals(GuixuHostGeometry.SLOT_COUNT + 16, host.getMaxModuleCount());
        host.reconcileLinkedEngine(GuixuEngineLink.Resolved.UNLOADED);
        assertFalse(host.isEngineLinkReady());
        assertEquals(GuixuHostGeometry.SLOT_COUNT, host.getMaxModuleCount());
        assertTrue(host.isLinkedTo("minecraft:the_end", remotePosition));
        assertEquals(0, host.releaseScans);

        host.reconcileLinkedEngine(GuixuEngineLink.Resolved.MISSING);
        assertEquals(1, host.releaseScans);
        assertTrue(host.isLinkedTo("minecraft:the_end", remotePosition));
        host.reconcileLinkedEngine(GuixuEngineLink.Resolved.MISSING);
        assertEquals(1, host.releaseScans);
    }

    private static void setField(Host host, String name, Object value) throws Exception {
        var field = GuixuVisionCoreMachine.class.getDeclaredField(name);
        field.setAccessible(true);
        field.set(host, value);
    }

    private static final class Host extends GuixuVisionCoreMachine {
        int releaseScans;

        Host() { super(null); }

        @Override public BlockPos[] getModuleScanPositions() { return new BlockPos[0]; }

        @Override public Set<IModularMachineModule<PrimordialOmegaEngineMachine, ?>> getModuleSet() {
            releaseScans++;
            return Set.of();
        }
    }
}
