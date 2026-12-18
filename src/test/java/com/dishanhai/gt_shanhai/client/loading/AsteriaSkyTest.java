package com.dishanhai.gt_shanhai.client.loading;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AsteriaSkyTest {
    @Test void allEightPlatesHaveSeparateTerminalAndWorldEntryPoints() throws IOException {
        var views = List.of("copper", "eclipse", "aurora", "spiral", "parallax", "nebula", "limb", "accretion");
        StarHarvesterPass.Source resources = path -> {
            var stream = getClass().getResourceAsStream("/assets/gt_shanhai/" + path);
            if (stream == null) throw new IOException(path);
            return stream;
        };
        for (int i = 0; i < views.size(); i++) {
            String plate = AsteriaSky.plate(resources, i);
            assertTrue(plate.contains("#define MODE " + (i + 1) + "\n#define VIEW " + views.get(i)));
            assertTrue(plate.contains("vec3 " + views.get(i) + "("));
            assertEquals(i >= 4, plate.contains("vec3 deepStars("));
            assertFalse(plate.contains("precision highp"));
            assertFalse(plate.contains("#version 300 es"));
            assertFalse(plate.contains("{{scenes}}"));
            assertTrue(plate.contains("gl_FragCoord"));
            assertTrue(plate.contains("void main()"));
            String world = AsteriaSky.code(resources, i);
            assertTrue(world.contains("vec3 worldSky("));
            assertFalse(world.contains("void main()"));
            assertFalse(world.contains("gl_FragCoord"));
        }
    }

    @Test void rejectsAPlateWithNoSceneHook() {
        assertThrows(IOException.class, () -> AsteriaSky.plate(path -> new ByteArrayInputStream(new byte[0]), 0));
    }
}
