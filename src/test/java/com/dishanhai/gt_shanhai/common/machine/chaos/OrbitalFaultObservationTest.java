package com.dishanhai.gt_shanhai.common.machine.chaos;

import com.dishanhai.gt_shanhai.common.machine.chaos.ChaosConstruction.OrbitalFault;
import com.gregtechceu.gtceu.api.machine.feature.multiblock.IMultiController;
import com.gregtechceu.gtceu.api.pattern.MultiblockState;
import com.gregtechceu.gtceu.api.pattern.error.PatternError;
import com.gregtechceu.gtceu.api.pattern.error.PatternStringError;
import net.minecraft.core.BlockPos;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class OrbitalFaultObservationTest {
    private static final BlockPos CONTROLLER = new BlockPos(5120, 166, 4096);
    private static final BlockPos LADDER = new BlockPos(5153, 135, 4095);

    @Test
    void repeatedContentionRetainsFaultAndComputationStateUntilTheObservationExpires() throws Exception {
        var fixture = new ControllerFixture();
        var computation = new OrbitalComputation();
        var observed = fixture.observe(null, 100);
        assertEquals(LADDER, observed.position());
        assertEquals("missing ladder", observed.message().getString());
        advance(computation, 100, observed);

        fixture.state.error = null;
        var at120 = fixture.contended(() -> fixture.observe(observed, 120));
        var at160 = fixture.contended(() -> fixture.observe(at120, 160));
        assertSame(observed, at120);
        assertSame(observed, at160);
        assertEquals(1, fixture.reads);
        advance(computation, 120, at120);
        advance(computation, 160, at160);
        assertEquals(OrbitalComputation.State.FAULT, computation.getState());
        assertEquals(100, computation.getStateSince());

        var expired = fixture.contended(() -> fixture.observe(at160, 180));
        assertNull(expired);
        advance(computation, 180, expired);
        assertEquals(OrbitalComputation.State.UNFORMED, computation.getState());
    }

    @Test
    void aSuccessfulLockReadReplacesOrClearsTheObservation() {
        var fixture = new ControllerFixture();
        var previous = fixture.observe(null, 100);
        fixture.position = CONTROLLER.above();
        fixture.state.error = new PatternStringError("wrong casing");
        var updated = fixture.observe(previous, 120);
        assertEquals(CONTROLLER.above(), updated.position());
        assertEquals("wrong casing", updated.message().getString());
        assertEquals(120, updated.observedTick());
        assertFalse(fixture.lock.isLocked());

        for (PatternError unavailable : new PatternError[]{null, MultiblockState.UNINIT_ERROR, MultiblockState.UNLOAD_ERROR}) {
            fixture.state.error = unavailable;
            assertNull(fixture.observe(updated, 140));
            assertFalse(fixture.lock.isLocked());
        }
    }

    @Test
    void unidentifiedAndReplacementControllersNeverReuseAnotherControllersFault() throws Exception {
        var fixture = new ControllerFixture();
        var observed = fixture.observe(null, 100);
        var replacement = new ControllerFixture();
        assertNull(replacement.contended(() -> replacement.observe(observed, 120)));
        assertNull(fixture.contended(() -> fixture.observe(null, 120)));
        assertNull(OrbitalFault.observe(observed, null, 120, position -> {
            throw new AssertionError("a missing or formed controller must not look up the old fault chunk");
        }));
        assertEquals(0, replacement.reads);
    }

    @Test
    void aFaultChunkUnloadingOrTimeMovingBackClearsTheCachedObservation() throws Exception {
        var fixture = new ControllerFixture();
        var observed = fixture.observe(null, 100);
        assertNull(fixture.contended(() -> fixture.observe(observed, 80)));
        fixture.loaded = false;
        assertNull(fixture.contended(() -> fixture.observe(observed, 120)));
        assertNull(fixture.observe(observed, 120));
        fixture.loaded = true;
        fixture.state.error = MultiblockState.UNINIT_ERROR;
        assertNull(fixture.observe(null, 140));
    }

    private static void advance(OrbitalComputation computation, long tick, OrbitalFault fault) {
        computation.advance(tick, false, false, fault != null, 64, 7, 6, 12, 4, fault == null);
    }

    private static final class ControllerFixture {
        private final ReentrantLock lock = new ReentrantLock();
        private BlockPos position = LADDER;
        private boolean loaded = true;
        private int reads;
        private final MultiblockState state = new MultiblockState(null, CONTROLLER) {
            @Override
            public BlockPos getPos() {
                return position;
            }
        };
        private final IMultiController controller = (IMultiController) Proxy.newProxyInstance(
                IMultiController.class.getClassLoader(), new Class<?>[]{IMultiController.class}, (proxy, method, args) -> {
                    return switch (method.getName()) {
                        case "getPatternLock" -> lock;
                        case "getMultiblockState" -> {
                            assertTrue(lock.isHeldByCurrentThread());
                            reads++;
                            yield state;
                        }
                        default -> throw new AssertionError("unexpected GT entry point " + method);
                    };
                });

        private ControllerFixture() {
            state.error = new PatternStringError("missing ladder");
        }

        private OrbitalFault observe(OrbitalFault previous, long gameTick) {
            return OrbitalFault.observe(previous, controller, gameTick, pos -> loaded && pos.equals(position));
        }

        private <T> T contended(Callable<T> observe) throws Exception {
            lock.lock();
            try {
                var task = new FutureTask<>(observe);
                Thread.ofVirtual().start(task);
                return task.get(2, TimeUnit.SECONDS);
            } finally {
                lock.unlock();
            }
        }
    }
}
