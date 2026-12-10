package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class WorkbenchEvidenceTest {
    private static String key(Component component) {
        return ((TranslatableContents) component.getContents()).getKey().replace("gui.gt_shanhai.chaos_terminal.","");
    }

    private static OrbitalTerminalPacket packet(long sequence, long sample, long tick, CompoundTag fields) {
        return new OrbitalTerminalPacket(new ResourceLocation("minecraft:overworld"),BlockPos.ZERO,17,sequence,
                sample,tick,sequence==1,true,0,OrbitalTerminalPacket.Result.NONE,fields);
    }

    @Test void aCurrentUnformedControllerIsNotALastKnownFormationOrARunningSample() {
        var live = new TerminalTelemetry();
        var data = new CompoundTag();
        data.putBoolean("formed",false);
        data.putBoolean("enabled",true);
        data.putString("state","dormant");
        data.putLong("load",0);
        live.accept(packet(1,20,260,data),100);
        var fresh = new ChaosWorkbenchReadings(live,101);
        assertAll(
                () -> assertFalse(fresh.getCurrent()),
                () -> assertEquals("structure",fresh.getCondition()),
                () -> assertEquals("no",key(fresh.flags("formed"))),
                () -> assertEquals("yes",key(fresh.flags("enabled"))),
                () -> assertEquals("lastValue",key(fresh.value("load",""))),
                () -> assertEquals("workbench.unreported",key(fresh.flags("energized"))));
        assertEquals("lastValue",key(new ChaosWorkbenchReadings(live,6800).flags("formed")));
    }

    @Test void onlyAnAuthoritativeDeltaRefreshesControllerEvidence() {
        var live = new TerminalTelemetry();
        var data = new CompoundTag();
        data.putBoolean("formed",true);
        data.putBoolean("enabled",false);
        live.accept(packet(1,8,10,data),100);
        live.accept(packet(2,8,240,null),7200);
        var heartbeat = new ChaosWorkbenchReadings(live,7201);
        assertEquals(TerminalTelemetry.Link.LIVE,live.link(7201));
        assertEquals("lastValue",key(heartbeat.flags("enabled")));
        assertFalse(heartbeat.getCurrent());

        live.accept(packet(3,8,241,new CompoundTag()),7250);
        var delta = new ChaosWorkbenchReadings(live,7251);
        assertEquals("no",key(delta.flags("enabled")));
        assertFalse(delta.getCurrent());
        assertEquals("stale",delta.getCondition());
    }

    @Test void validNumericalZeroRemainsDifferentFromMissingReading() {
        var live = new TerminalTelemetry();
        var data = new CompoundTag();
        data.putBoolean("formed",true);
        data.putLong("load",0);
        live.accept(packet(1,20,20,data),100);
        var readings = new ChaosWorkbenchReadings(live,101);
        assertTrue(readings.getCurrent());
        assertEquals("0",readings.value("load","").getString());
        assertEquals("workbench.unreported",key(readings.value("completed","")));
        assertEquals("workbench.unreported",key(readings.flags("enabled")));
    }
}
