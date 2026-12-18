package com.dishanhai.gt_shanhai.client.loading;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SponsorIllustrationTest {
    @Test void holdsEachImpressionThenReturnsToStaticInkAtTheEndOfEachPass() {
        assertEquals(0, SponsorIllustration.impression(0));
        assertEquals(0, SponsorIllustration.impression(224));
        assertEquals(1, SponsorIllustration.impression(225));
        assertEquals(2, SponsorIllustration.impression(450));
        assertEquals(1, SponsorIllustration.impression(675));
        assertEquals(0, SponsorIllustration.impression(900));
        assertEquals(0, SponsorIllustration.impression(SponsorMeteor.PERIOD));
    }

    @Test void motifsHaveAntialiasedEdgesAndSolidInkAtDifferentDensities() {
        for (int side : new int[]{38, 76, 125, 152}) {
            var atlas = SponsorIllustration.rasterize(side);
            assertEquals(3 * side, atlas.getHeight());
            assertEquals(SponsorIllustration.values().length * side, atlas.getWidth());
            for (int row = 0; row < 3; row++) {
                for (var motif : SponsorIllustration.values()) {
                    int edge = 0, ink = 0, changed = 0, offset = motif.ordinal() * side;
                    for (int y = 0; y < side; y++) {
                        for (int x = 0; x < side; x++) {
                            int pixel = atlas.getRGB(offset + x, row * side + y);
                            int alpha = pixel >>> 24;
                            if (alpha > 0 && alpha < 255) edge++;
                            if (pixel == 0xff1d182b) ink++;
                            if (pixel != atlas.getRGB(offset + x, y)) changed++;
                            if (x == 0 || x == side - 1 || y == 0 || y == side - 1) {
                                assertEquals(0, alpha, "Atlas gutter must stay clear");
                            }
                        }
                    }
                    assertTrue(edge >= side, motif + " hard edge at " + side);
                    assertTrue(ink > 0, motif + " no opaque ink at " + side);
                    if (row > 0) assertTrue(changed > side, motif + " impression missing at " + side);
                }
            }
        }
    }
}
