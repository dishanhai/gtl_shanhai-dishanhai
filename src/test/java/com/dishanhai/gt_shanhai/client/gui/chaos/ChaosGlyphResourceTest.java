package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.integration.jei.RecipeButtonSvgMesh;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChaosGlyphResourceTest {
    @Test void allEightNavigationIconsTessellateWithTheActualWorkbenchRenderer() {
        for (var page : new String[]{"overview","universe","cluster","orbit","resources","schedule","diagnostics","archive"}) {
            var mesh=RecipeButtonSvgMesh.loadResource("/assets/gt_shanhai/textures/gui/chaos_terminal/chaos_"+page+".svg");
            assertFalse(mesh.quads().isEmpty(),page);
            assertEquals(0xffffff,mesh.rgb(),page);
        }
    }
}
