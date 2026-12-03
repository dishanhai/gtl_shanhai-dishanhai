package com.dishanhai.gt_shanhai.common.machine.starlifter;

import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class StellarResearchStartupTest {
    @Test
    void startsFromEveryRealRootAndSchedulesCyclesAfterTheAcyclicLayers() {
        var schedule = new StellarResearchLayers(Map.of(
                "a", List.of(), "b", List.of(), "joint", List.of("a", "b"),
                "child", List.of("joint"), "cycle1", List.of("cycle2"), "cycle2", List.of("cycle1"),
                "unknown", List.of("missing")));
        assertEquals(0, schedule.layer("a"));
        assertEquals(0, schedule.layer("b"));
        assertEquals(1, schedule.layer("joint"));
        assertEquals(2, schedule.layer("child"));
        assertEquals(3, schedule.layer("cycle1"));
        assertEquals(3, schedule.layer("cycle2"));
        assertEquals(3, schedule.layer("unknown"));
    }

    @Test
    void longChainsFitTheSameRevealWindow() {
        var nodes = new LinkedHashMap<String, List<String>>();
        nodes.put("0", List.of());
        for (int i = 1; i < 20_000; i++) nodes.put(Integer.toString(i), List.of(Integer.toString(i - 1)));
        var schedule = new StellarResearchLayers(nodes);
        assertEquals(19_999, schedule.layer("19999"));
        assertEquals(1.0, schedule.fraction("19999"));
    }

    @Test
    void reversesFromTheSampledFrameAndCanSkip() {
        try (var startup = new StellarResearchStartup()) {
            startup.open(1000, true, false);
            assertEquals(StellarResearchStartup.State.INITIALIZING, startup.getState());
            startup.sample(1900);
            assertEquals(StellarResearchStartup.State.REVEALING, startup.getState());
            float first = startup.getPosition();
            startup.collapse(1900);
            assertEquals(first, startup.getPosition());
            startup.sample(1940);
            assertTrue(startup.getPosition() < first);
            float reversed = startup.getPosition();
            startup.open(1940, false, false);
            assertEquals(reversed, startup.getPosition());
            assertTrue(startup.skip());
            assertEquals(StellarResearchStartup.State.INTERACTIVE, startup.getState());
            assertFalse(startup.skip());
            startup.collapse(2000);
            startup.sample(2400);
            assertEquals(StellarResearchStartup.State.CLOSED, startup.getState());
        }
    }

    @Test
    void onlyACompletedOrSkippedEntranceCountsAsSeen() {
        try (var startup = new StellarResearchStartup()) {
            startup.open(1000, true, false);
            startup.collapse(1150);
            startup.sample(1600);
            assertEquals(StellarResearchStartup.State.CLOSED, startup.getState());
            assertFalse(startup.getCompleted());

            startup.open(2000, true, false);
            assertEquals(StellarResearchStartup.Mode.PROTOCOL, startup.getMode());
            startup.sample(3680);
            startup.collapse(3700);
            startup.sample(4100);
            assertTrue(startup.getCompleted());

            startup.reset();
            startup.open(4200, true, false);
            assertFalse(startup.getCompleted());
            assertTrue(startup.skip());
            assertTrue(startup.getCompleted());
        }
    }

    @Test
    void usesSeparateFullFastAndReducedMotionDurations() {
        try (var startup = new StellarResearchStartup()) {
            startup.open(1000, true, false);
            startup.sample(2679);
            assertEquals(StellarResearchStartup.State.REVEALING, startup.getState());
            startup.sample(2680);
            assertEquals(StellarResearchStartup.State.INTERACTIVE, startup.getState());
            startup.reset();
            startup.open(4000, false, false);
            assertEquals(StellarResearchStartup.Mode.RESTORE, startup.getMode());
            startup.sample(4360);
            assertEquals(StellarResearchStartup.State.INTERACTIVE, startup.getState());
            startup.reset();
            startup.open(5000, true, true);
            assertEquals(StellarResearchStartup.Mode.STILL, startup.getMode());
            assertEquals(1.0, startup.getExpanded());
            startup.sample(5120);
            assertEquals(StellarResearchStartup.State.INTERACTIVE, startup.getState());
        }
    }

    @Test
    void aCloseThatElapsedBehindTheReloadOverlayStartsAFreshReducedEntry() {
        try (var startup = new StellarResearchStartup()) {
            startup.open(1000, true, false);
            startup.skip();
            startup.collapse(1900);
            startup.open(2400, false, true);
            assertEquals(StellarResearchStartup.Mode.STILL, startup.getMode());
            assertEquals(0f, startup.getPosition());
            startup.sample(2520);
            assertEquals(StellarResearchStartup.State.INTERACTIVE, startup.getState());
        }
    }

    @Test
    void reopenedWorkspaceOnlyAnimatesTechnologiesActuallyUnlockedDuringItsAbsence() {
        var previous = new CompoundTag();
        previous.putInt("already_complete", 1);
        previous.putInt("rolled_back", 2);
        var actual = previous.copy();
        actual.putInt("new", 1);
        actual.putInt("rolled_back", 1);
        var state = new CompoundTag();
        state.putInt("stage", 1);
        var research = new CompoundTag();
        research.put("levels", actual);
        var ceremonies = new CompoundTag();
        ceremonies.put("certifications", new CompoundTag());
        var presentation = new StellarResearchPresentation();
        var event = presentation.observe(state, research, ceremonies, new CompoundTag(), 1000, false, previous);
        assertNotNull(event);
        assertEquals(StellarResearchPresentation.Kind.UNLOCK, event.getKind());
        assertEquals(java.util.Set.of("new"), event.getIds());
        assertEquals(1, event.getCount());
        assertNull(new StellarResearchPresentation().observe(state, research, ceremonies, new CompoundTag(),
                1000, false, null));
    }
}
