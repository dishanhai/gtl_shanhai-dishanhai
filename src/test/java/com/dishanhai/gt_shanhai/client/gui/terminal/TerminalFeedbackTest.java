package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class TerminalFeedbackTest {
    @Test void pageAccentIsBoundedAndIndependentOfFrameCount() {
        try (var sparse = new TerminalFeedback(); var dense = new TerminalFeedback()) {
            sparse.pageChanged(100, false);
            dense.pageChanged(100, false);
            assertEquals(0f, sparse.pageAccent(100, false));
            for (int ms = 101; ms < 190; ms++) dense.pageAccent(ms, false);
            assertEquals(1f, sparse.pageAccent(190, false), 1e-5f);
            assertEquals(sparse.pageAccent(190, false), dense.pageAccent(190, false));
            assertEquals(0f, sparse.pageAccent(280, false));
        }
    }

    @Test void repeatedPageChangesStartFromWhatIsAlreadyVisible() {
        try (var f = new TerminalFeedback()) {
            f.pageChanged(100, false);
            float before = f.pageAccent(150, false);
            assertTrue(before > 0 && before < 1);
            f.pageChanged(150, false);
            assertEquals(before, f.pageAccent(150, false), 1e-5f);
            assertEquals(0f, f.pageAccent(330, false));
            f.pageChanged(400, false);
            assertEquals(0f, f.pageAccent(450, true));
            assertEquals(0f, f.pageAccent(475, false));
            f.pageChanged(500, true);
            assertEquals(0f, f.pageAccent(525, false));
        }
    }

    @Test void drawerCanReverseHalfOpenWithoutJumpingOrRestartingOnUnchangedInput() {
        try (var drawer = new InterruptibleAnimation(Spring.PANEL, 0f)) {
            TerminalFeedback.drawer(drawer, true, 1000, false);
            assertEquals(.5f, drawer.sample(1105), 1e-5f);
            TerminalFeedback.drawer(drawer, false, 1105, false);
            assertEquals(.5f, drawer.sample(1105), 1e-5f);
            TerminalFeedback.drawer(drawer, false, 1125, false);
            assertEquals(.25f, drawer.sample(1140), 1e-5f);
            assertEquals(0f, drawer.sample(1175));
            TerminalFeedback.drawer(drawer, true, 1200, true);
            assertEquals(1f, drawer.sample(1200));
            TerminalFeedback.drawer(drawer, false, 1200, false);
            assertEquals(0f, drawer.sample(1340));
        }
    }

    @Test void warningRunsOncePerOnsetOrEscalationNotPerReceipt() {
        try (var feedback = new TerminalFeedback()) {
            assertEquals(0f, feedback.warningAccent(0, 0, false));
            assertEquals(1f, feedback.warningAccent(1, 10, false));
            for (int t = 11; t < 110; t++) feedback.warningAccent(1, t, false);
            assertEquals(.25f, feedback.warningAccent(1, 110, false));
            assertEquals(0f, feedback.warningAccent(1, 210, false));
            assertEquals(0f, feedback.warningAccent(1, 1150, false));
            assertEquals(1f, feedback.warningAccent(2, 1175, false));
            assertEquals(0f, feedback.warningAccent(1, 1200, false));
            assertEquals(0f, feedback.warningAccent(0, 1225, false));
            assertEquals(1f, feedback.warningAccent(1, 1250, false));
            assertEquals(0f, feedback.warningAccent(1, 1260, true));
            assertEquals(0f, feedback.warningAccent(1, 1280, false));
            assertEquals(0f, feedback.warningAccent(2, 1300, true));
            assertEquals(0f, feedback.warningAccent(2, 1310, false));
        }
    }
}
