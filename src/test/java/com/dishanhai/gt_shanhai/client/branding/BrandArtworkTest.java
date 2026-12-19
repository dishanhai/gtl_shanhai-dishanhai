package com.dishanhai.gt_shanhai.client.branding;

import com.dishanhai.gt_shanhai.common.branding.BrandRegistry;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Asset;
import com.dishanhai.gt_shanhai.common.branding.BrandRegistry.Brand;
import com.github.weisj.jsvg.parser.SVGLoader;
import com.github.weisj.jsvg.view.ViewBox;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BrandArtworkTest {
    private static final int[] SIZES = {16, 24, 32, 48, 64, 96, 128, 256, 512};
    private static final Path REPORT = Path.of(System.getProperty("gtsh.brand.report", "build/reports/cosmos-union"));

    @Test void registryResolvesAffiliationWithRealMachineAndRecipeNamespaces() {
        assertEquals(List.of("CUG", "CUHI", "ITC", "SED", "DRD", "OCB", "HRI"),
                BrandRegistry.all().stream().filter(brand -> brand.getCategory() == BrandRegistry.Category.G0 ||
                        brand.getCategory() == BrandRegistry.Category.G1).map(Brand::getCode).toList());
        assertSame(BrandRegistry.IMAGINATION, machine("primordial_omega_engine"));
        assertSame(BrandRegistry.IMAGINATION, machine("primordial_deep_space_extraction_core"));
        assertSame(BrandRegistry.HEAVY_INDUSTRIES, machine("eternal_gregtech_workshop"));
        assertSame(BrandRegistry.STELLAR, machine("star_lifter_terminal"));
        assertSame(BrandRegistry.STELLAR, machine("guixu_star_lifting_module"));
        assertSame(BrandRegistry.HORIZON, machine("guixu_vision_core"));
        assertSame(BrandRegistry.GUIXU, BrandRegistry.markForMachine(new ResourceLocation("gt_shanhai", "guixu_millennium_module")));
        assertSame(BrandRegistry.HORIZON, BrandRegistry.forRecipe(new ResourceLocation("gtceu", "millennium_engineering")));
        assertSame(BrandRegistry.RESOURCES, machine("nebula_siphon"));
        assertSame(BrandRegistry.ORBITAL, machine("gravitational_wave_antenna_transmitter"));
        assertSame(BrandRegistry.STELLAR, BrandRegistry.forRecipe(new ResourceLocation("gtceu", "star_lifting")));
        assertSame(BrandRegistry.STELLAR, BrandRegistry.forRecipe(new ResourceLocation("gtceu", "stellar_plasma_spectroscopy")));
        assertSame(BrandRegistry.HORIZON, BrandRegistry.forRecipe(new ResourceLocation("gtceu", "black_hole_compressor")));
        assertSame(BrandRegistry.RESOURCES, BrandRegistry.forRecipe(new ResourceLocation("gtceu", "nebula_siphoning")));
        assertNull(BrandRegistry.forRecipe(new ResourceLocation("gt_shanhai", "nebula_siphoning")));
        assertNull(BrandRegistry.forMachine(new ResourceLocation("gtceu", "primordial_omega_engine")));
        assertNull(machine("unrelated_machine"));
        assertSame(BrandRegistry.STAR_HARVESTER,
                BrandRegistry.markForMachine(new ResourceLocation("gt_shanhai", "star_lifter")));
        assertSame(BrandRegistry.PRIMORDIAL, BrandRegistry.markForProject("primordial"));
        assertEquals(List.of("guixu_kerr", "guixu_white", "guixu_dual"),
                BrandRegistry.subsidiaries(BrandRegistry.GUIXU).stream().map(Brand::getId).toList());
        assertEquals(List.of("starhaven_protocol", "federated_worlds", "watchers"),
                BrandRegistry.genesisArchives().stream().map(Brand::getId).toList());
        assertTrue(BrandRegistry.members(BrandRegistry.GROUP).stream().noneMatch(b ->
                b.getCategory() == BrandRegistry.Category.H0 || b.getCategory() == BrandRegistry.Category.H1));
    }

    @Test void everyVectorRendersAndTheNineSizeTiersKeepDistinctSilhouettes() throws Exception {
        Files.createDirectories(REPORT);
        var gallery = new BufferedImage(1500, 94 + BrandRegistry.all().size() * 158, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = gallery.createGraphics();
        var signatures = new HashMap<Integer, HashSet<Long>>();
        try {
            g.setColor(new Color(0x080e17));
            g.fillRect(0, 0, gallery.getWidth(), gallery.getHeight());
            g.setFont(new Font(Font.DIALOG, Font.BOLD, 26));
            g.setColor(new Color(0xf0f5fa));
            g.drawString("UNIVERSE UNITED GROUP", 30, 46);
            g.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 13));
            g.drawString("VECTOR PROOF / LOCKUPS, MONOCHROME & PHYSICAL PIXELS", 32, 71);
            g.drawString("16", 830, 71);
            g.drawString("24", 877, 71);
            g.drawString("32", 930, 71);
            g.drawString("48", 988, 71);
            g.drawString("64", 1060, 71);
            g.drawString("96", 1156, 71);
            g.drawString("128", 1282, 71);
            for (int row = 0; row < BrandRegistry.all().size(); row++) {
                var brand = BrandRegistry.all().get(row);
                var full = parse(brand, Asset.MARK);
                var compact = parse(brand, Asset.COMPACT);
                assertNotEquals(mask(full.rasterize(64)), mask(compact.rasterize(64)), brand.getCode());
                int y = 87 + row * 158;
                g.setColor(new Color(0x202b38));
                g.drawLine(26, y, gallery.getWidth() - 27, y);
                g.setColor(new Color(brand.getHighlight()));
                g.drawString(brand.getCode(), 31, y + 26);
                var horizontal = parse(brand, Asset.HORIZONTAL).rasterize(392);
                g.drawImage(tint(horizontal, horizontal.getCells().getFirst(), brand.getInk()), 83, y + 22, null);
                var vertical = parse(brand, Asset.VERTICAL).rasterize(132);
                g.setColor(new Color(0xeef1f5));
                g.fillRect(498, y + 9, 180, 140);
                var verticalInk = tint(vertical, vertical.getCells().getFirst(), 0x182435);
                g.drawImage(verticalInk, 588 - verticalInk.getWidth() / 2, y + 13, null);
                g.drawImage(colored(full.rasterize(144), brand, false), 681, y + 6, null);
                for (var asset : List.of(Asset.CHINESE, Asset.ENGLISH)) {
                    var word = parse(brand, asset).rasterize(512);
                    assertTrue(coverage(word) > 100, brand.getCode() + " " + asset);
                }
                int x = 828;
                for (int size : SIZES) {
                    assertEquals(size, BrandArtwork.Companion.tier(size));
                    var svg = size <= 48 ? compact : full;
                    var raster = svg.rasterize(size);
                    assertTrue(coverage(raster) >= size * size / 45, brand.getCode() + " at " + size);
                    assertTrue(signatures.computeIfAbsent(size, ignored -> new HashSet<>()).add(mask(raster)),
                            "Collision at " + size + " for " + brand.getCode());
                    if (size <= 128) {
                        var image = colored(raster, brand, true);
                        g.drawImage(image, x, y + 78 - size / 2, null);
                        x += size + (size <= 48 ? 24 : 29);
                    }
                    if (size >= 64) {
                        ImageIO.write(colored(raster, brand, false), "png",
                                REPORT.resolve(brand.getId() + "-" + size + ".png").toFile());
                    }
                    if (size == 512) {
                        // Compare the canonical artwork and the assembled, locked coverage.
                        var direct = render(brand.asset(Asset.MARK), size);
                        compareCoverage(direct, colored(raster, brand, true), brand.getCode());
                    }
                }
                assertTimeline(full);
            }
        } finally {
            g.dispose();
        }
        assertTrue(ImageIO.write(gallery, "png", REPORT.resolve("brand-proof.png").toFile()));
    }

    @Test void playbackIsIndependentOfFrameCountAndReversesWithoutJumping() {
        var motion = new BrandPlayback(BrandPlayback.Use.TERMINAL);
        motion.play(1_000, BrandPlayback.Motion.FULL, 1);
        assertEquals(.5f, motion.progress(1_450));
        motion.play(1_450, BrandPlayback.Motion.FULL, 0);
        assertEquals(.5f, motion.progress(1_450));
        assertEquals(.25f, motion.progress(1_675));
        motion.play(1_675, BrandPlayback.Motion.SHORT, 1);
        assertEquals(.25f, motion.progress(1_675));
        assertEquals(1f, motion.progress(2_125));
        assertEquals(1f, motion.progress(50_000));
        motion.play(50_000, BrandPlayback.Motion.FULL, 0);
        motion.skip();
        assertEquals(1f, motion.progress(50_001));
        motion.play(70_000, BrandPlayback.Motion.STATIC, 0);
        assertEquals(0f, motion.progress(70_000));
    }

    private static void assertTimeline(BrandArtwork artwork) {
        var timeline = artwork.getAnimation();
        assertNotNull(timeline);
        for (var track : timeline.getTracks()) {
            assertEquals(0f, track.fraction(0));
            assertEquals(1f, track.fraction(timeline.getLock()));
        }
        assertEquals(1f, timeline.opacity(timeline.getLock(), true));
        assertEquals(0f, timeline.opacity(1f, true));
        assertEquals(1f, timeline.opacity(1f, false));
    }

    private static Brand machine(String path) {
        return BrandRegistry.forMachine(new ResourceLocation("gt_shanhai", path));
    }

    private static InputStream open(ResourceLocation path) {
        var input = BrandArtworkTest.class.getResourceAsStream("/assets/" + path.getNamespace() + "/" + path.getPath());
        assertNotNull(input, path.toString());
        return input;
    }

    private static BrandArtwork parse(Brand brand, Asset asset) throws Exception {
        boolean layered = asset == Asset.MARK || asset == Asset.COMPACT;
        try (var svg = open(brand.asset(asset)); var motion = layered ? open(brand.animation()) : null) {
            return BrandArtwork.Companion.load(svg, motion, layered);
        }
    }

    private static BufferedImage render(ResourceLocation asset, int size) throws Exception {
        try (var input = open(asset)) {
            var svg = new SVGLoader().load(input, null, com.github.weisj.jsvg.parser.LoaderContext.createDefault());
            assertNotNull(svg);
            var image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            try {
                g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                g.setRenderingHint(java.awt.RenderingHints.KEY_STROKE_CONTROL, java.awt.RenderingHints.VALUE_STROKE_PURE);
                svg.render(null, g, new ViewBox(0, 0, size, size));
            } finally {
                g.dispose();
            }
            return image;
        }
    }

    private static BufferedImage colored(BrandArtwork.Raster raster, Brand brand, boolean mono) {
        var image = tint(raster, raster.getCells().getFirst(), mono ? 0xe2e9f0 : brand.getInk());
        var g = image.createGraphics();
        try {
            for (var cell : raster.getCells()) if (cell.getInk() != null || cell.getName().equals("accent")) {
                g.drawImage(tint(raster, cell, mono ? 0xe2e9f0 :
                        cell.getInk() == null ? brand.getHighlight() : cell.getInk()), 0, 0, null);
            }
        } finally {
            g.dispose();
        }
        return image;
    }

    private static BufferedImage tint(BrandArtwork.Raster atlas, BrandArtwork.Cell cell, int color) {
        var result = new BufferedImage(cell.getWidth(), cell.getHeight(), BufferedImage.TYPE_INT_ARGB);
        for (int y = 0; y < result.getHeight(); y++) for (int x = 0; x < result.getWidth(); x++) {
            result.setRGB(x, y, atlas.getImage().getRGB(x + cell.getX(), y + cell.getY()) & 0xff000000 | color);
        }
        return result;
    }

    private static int coverage(BrandArtwork.Raster raster) {
        var composite = colored(raster, BrandRegistry.GROUP, true);
        int count = 0;
        for (int y = 0; y < composite.getHeight(); y++) for (int x = 0; x < composite.getWidth(); x++) {
            if ((composite.getRGB(x, y) >>> 24) >= 128) count++;
        }
        return count;
    }

    private static long mask(BrandArtwork.Raster raster) {
        var composite = colored(raster, BrandRegistry.GROUP, true);
        long hash = 0xcbf29ce484222325L;
        for (int y = 0; y < composite.getHeight(); y++) for (int x = 0; x < composite.getWidth(); x++) {
            int alpha = composite.getRGB(x, y) >>> 24;
            hash = (hash ^ (alpha >= 128 ? 1 : 0)) * 0x100000001b3L;
        }
        return hash;
    }

    private static void compareCoverage(BufferedImage a, BufferedImage b, String brand) {
        int mismatches = 0;
        for (int y = 0; y < a.getHeight(); y++) for (int x = 0; x < a.getWidth(); x++) {
            if (Math.abs((a.getRGB(x, y) >>> 24) - (b.getRGB(x, y) >>> 24)) > 2) mismatches++;
        }
        assertTrue(mismatches < 32, brand + " differed by " + mismatches + " pixels");
    }
}
