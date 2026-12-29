package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Action;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Request;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket.Result;
import org.junit.jupiter.api.Test;

import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

class OrbitalTerminalSessionTest {
    private final OrbitalTerminalSessions.ControlHistory commands = new OrbitalTerminalSessions.ControlHistory();
    private final Supplier<Result> unexpected = () -> fail("unexpected second machine mutation");

    @Test
    void acknowledgementIsBoundToTheWholeRequest() {
        Request start = new Request(7, Action.START, 1, 34);
        assertEquals(Result.APPLIED, commands.apply(start, 50, () -> Result.APPLIED));
        assertEquals(Result.CONFLICT, commands.apply(new Request(7, Action.STOP, 1, 34), 51, unexpected));
        assertEquals(Result.CONFLICT, commands.apply(new Request(7, Action.START, 1, 35), 51, unexpected));
        assertEquals(Result.CONFLICT, commands.apply(new Request(8, Action.START, 1, 34), 51, unexpected));
        assertEquals(Result.APPLIED, commands.apply(new Request(7, Action.START, 1, 34), 51, unexpected));
        assertEquals(Result.APPLIED, commands.apply(new Request(7, Action.STOP, 2, 35), 51, () -> Result.APPLIED));
        assertEquals(Result.CONFLICT, commands.apply(start, 52, unexpected));
    }

    @Test
    void throttleAndDenialRemainStableAcrossRetries() {
        Request denied = new Request(7, Action.START, 1, 34);
        Request limited = new Request(7, Action.START, 2, 34);
        assertEquals(Result.CONFLICT, commands.apply(new Request(7, Action.STOP, 0, 34), 50, unexpected));
        assertEquals(Result.DENIED, commands.apply(denied, 50, () -> Result.DENIED));
        assertEquals(Result.DENIED, commands.apply(denied, 50, unexpected));
        assertEquals(Result.THROTTLED, commands.apply(limited, 50, unexpected));
        assertEquals(Result.THROTTLED, commands.apply(limited, 51, unexpected));
        assertEquals(Result.APPLIED, commands.apply(new Request(7, Action.START, 3, 34), 51, () -> Result.APPLIED));
    }

    @Test
    void replacementDisconnectionAndTimeDiscontinuityEndTheSession() {
        record Controller(int position) {}
        var original = new Controller(10);
        assertTrue(OrbitalTerminalSessions.sameSession(original, original, 123, 723));
        assertFalse(OrbitalTerminalSessions.sameSession(original, original, 123, 724));
        assertFalse(OrbitalTerminalSessions.sameSession(original, original, 123, 122));
        assertFalse(OrbitalTerminalSessions.sameSession(original, new Controller(10), 123, 124));
        assertFalse(OrbitalTerminalSessions.sameSession(original, null, 123, 124));
        assertFalse(OrbitalTerminalSessions.sameSession(null, null, 123, 124));
    }
}
