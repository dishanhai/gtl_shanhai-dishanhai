package com.dishanhai.gt_shanhai.client.gui.recipe;

import com.dishanhai.gt_shanhai.client.gui.recipe.EngineeringRecipeScene.IdentityPlacement;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class EngineeringRecipeIdentityLayoutTest {
    @Test
    void fitsBelowNavigationInTheReportedGuiScaleFourLayout() {
        assertEquals(new IdentityPlacement(82, false), IdentityPlacement.inGaps(77, 151, 310, 388));
    }

    @Test
    void usesTheSpaceBelowTheLastRecipeWhenTheHeaderGapIsSmall() {
        assertEquals(new IdentityPlacement(315, false), IdentityPlacement.inGaps(77, 97, 310, 388));
    }

    @Test
    void usesTheCompactIdentityInAShortGap() {
        assertEquals(new IdentityPlacement(82, true), IdentityPlacement.inGaps(77, 103, 371, 388));
    }

    @Test
    void leavesTheControlsClearWhenRecipesFillThePanel() {
        assertNull(IdentityPlacement.inGaps(77, 84, 381, 388));
    }
}
