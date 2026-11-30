package com.dishanhai.gt_shanhai.common.machine.starlifter

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarCaptureSandbox.Action
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarCaptureSandbox.Stage
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StellarCaptureSandboxTest {
    @Test fun powerAndOutputFailuresPreserveExactBalancesAndUndoRestoresState() {
        val sandbox = StellarCaptureSandbox(16, 4)
        assertFalse(sandbox.execute(Action.START))
        listOf(Action.INSPECT, Action.FORM, Action.RAISE, Action.POWER, Action.OUTPUT, Action.START, Action.RUN)
            .forEach { assertTrue(sandbox.execute(it)) }
        assertEquals(Stage.POWER, sandbox.state.stage)
        assertEquals(16L, sandbox.state.reserve)
        sandbox.execute(Action.POWER)
        sandbox.execute(Action.STEP)
        assertEquals(14L, sandbox.state.reserve)
        val partial = sandbox.state
        sandbox.execute(Action.RUN)
        assertEquals(Stage.OUTPUT, sandbox.state.stage)
        assertEquals(8L, sandbox.state.reserve)
        sandbox.execute(Action.OUTPUT)
        sandbox.execute(Action.STEP)
        assertEquals(Stage.COMPLETE, sandbox.state.stage)
        assertEquals(8L, sandbox.state.reserve)
        repeat(3) { sandbox.undo() }
        assertEquals(partial, sandbox.state)
    }

    @Test fun reserveStopsWorkAtTheLastAffordableTick() {
        val sandbox = StellarCaptureSandbox(7, 5)
        listOf(Action.INSPECT, Action.FORM, Action.RAISE, Action.START, Action.RUN).forEach(sandbox::execute)
        assertEquals(Stage.RESERVE, sandbox.state.stage)
        assertEquals(1L, sandbox.state.reserve)
        assertEquals(3, sandbox.state.progress)
        assertFalse(sandbox.execute(Action.RUN))
        sandbox.reset()
        assertEquals(Stage.INSPECT, sandbox.state.stage)
        assertEquals(7L, sandbox.state.reserve)
        assertFalse(sandbox.canUndo)
    }
}
