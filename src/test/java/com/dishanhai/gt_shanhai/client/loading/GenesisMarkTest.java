package com.dishanhai.gt_shanhai.client.loading;

import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.view.ViewBox;
import org.junit.jupiter.api.Test;

import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.HashSet;

import static org.junit.jupiter.api.Assertions.*;

class GenesisMarkTest {
    private static final int SIZE = 512;

    @Test void startupMeshPreservesTheOfficialStrokesAndOpenSpaces() throws Exception {
        var official = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        try (var source = getClass().getResourceAsStream("/assets/gt_shanhai/branding/cosmos_union/group/mark.svg")) {
            assertNotNull(source);
            var svg = new SVGLoader().load(source, null, com.github.weisj.jsvg.parser.LoaderContext.createDefault());
            assertNotNull(svg);
            var graphics = official.createGraphics();
            graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            graphics.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
            svg.render(null, graphics, new ViewBox(0, 0, SIZE, SIZE));
            graphics.dispose();
        }

        var vertices = GenesisMark.load();
        int stride = GenesisMark.STRIDE;
        assertEquals(0, vertices.length % (3 * stride));
        for (float value : vertices) assertTrue(Float.isFinite(value));
        var layers = new HashSet<Float>();
        var shape = new Path2D.Float();
        for (int i = 0; i < vertices.length; i += 3 * stride) {
            if (vertices[i + 5] == 0 || vertices[i + stride + 5] == 0 || vertices[i + 2 * stride + 5] == 0) continue;
            layers.add(vertices[i + 2]);
            shape.moveTo(pixel(vertices[i]), pixel(vertices[i + 1]));
            shape.lineTo(pixel(vertices[i + stride]), pixel(vertices[i + stride + 1]));
            shape.lineTo(pixel(vertices[i + 2 * stride]), pixel(vertices[i + 2 * stride + 1]));
            shape.closePath();
        }
        assertEquals(8, layers.size());
        var raster = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        var graphics = raster.createGraphics();
        graphics.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        graphics.fill(shape);
        graphics.dispose();

        int intersection = 0, union = 0;
        for (int y = 0; y < SIZE; y++) {
            for (int x = 0; x < SIZE; x++) {
                boolean expected = (official.getRGB(x, y) >>> 24) >= 128;
                boolean actual = (raster.getRGB(x, y) >>> 24) >= 128;
                if (expected || actual) union++;
                if (expected && actual) intersection++;
            }
        }
        assertTrue(union > 5_000);
        float overlap = (float) intersection / union;
        assertTrue(overlap > .97f, "Official SVG coverage overlap: " + overlap);
    }

    private static float pixel(float value) { return (value + .5f) * SIZE; }
}
