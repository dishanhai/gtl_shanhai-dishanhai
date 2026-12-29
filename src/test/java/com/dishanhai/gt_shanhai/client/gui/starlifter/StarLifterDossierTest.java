package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterItemSpecifications;
import com.dishanhai.sh_better_ui.client.gui.display.BuiltInSvgIcons;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Placement;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Rect;
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipPositionResolver.Side;
import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.SheetGlyphInfo;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.*;

class StarLifterDossierTest {
    @Test
    void millenniumDossierKeepsTheHoveredHotbarSlotVisibleWhenSidebarsAreFull() {
        var screen = new Rect(4, 4, 632, 392);
        var slot = new Rect(240, 258, 16, 16);
        var blocked = new Placement(new Rect(4, 217, 290, 179), Side.LEFT);
        var clear = MillenniumDossier.avoidSlot(screen, blocked, slot);
        assertEquals(0, clear.bounds().intersection(slot));
        assertEquals(290 * 179, clear.bounds().intersection(screen));
        assertSame(clear, MillenniumDossier.avoidSlot(screen, clear, slot));
        assertSame(blocked, MillenniumDossier.avoidSlot(screen, blocked, new Rect(244, 261, 1, 1)));
        var full = new Placement(screen, Side.ABOVE);
        assertSame(full, MillenniumDossier.avoidSlot(screen, full, slot));
    }

    @Test
    void profilesMatchPublishedProductsAndReferenceKeepsTheFullParallelCeiling() throws Exception {
        var profiles = java.util.Arrays.stream(StarLifterTooltipProfile.values())
                .filter(profile -> !profile.millennium() && profile != StarLifterTooltipProfile.RESONANCE)
                .map(profile -> profile.item).toList();
        assertEquals(13, profiles.size());
        assertEquals(java.util.Set.copyOf(profiles), EngineeringCatalog.products().stream()
                .filter(product -> product.getProject().equals("star_lifter"))
                .map(EngineeringCatalog.Product::getItemKey).collect(java.util.stream.Collectors.toSet()));
        assertEquals(StarLifterTooltipProfile.RESONANCE, StarLifterTooltipProfile.find(
                ResourceLocation.fromNamespaceAndPath("gt_shanhai", "stellar_abyss_resonance_core")));
        var reference = StarLifterItemSpecifications.load();
        assertEquals(Long.MAX_VALUE, reference.stage(reference.stageCount() - 1).parallel());
        var text = java.text.NumberFormat.getIntegerInstance(java.util.Locale.US).format(
                reference.stage(reference.stageCount() - 1).parallel());
        assertEquals("9,223,372,036,854,775,807", text);
        assertEquals(100, reference.reserveDepths().stream().mapToInt(Integer::intValue).sum());
    }

    @Test
    void millenniumProfilesOnlyReplaceTheirOwnNativeInstructions() {
        var main = StarLifterTooltipProfile.MILLENNIUM;
        var hatch = StarLifterTooltipProfile.RESEARCH_HATCH;
        assertSame(main, StarLifterTooltipProfile.find(ResourceLocation.fromNamespaceAndPath("gt_shanhai", "millennium_stars")));
        assertNull(StarLifterTooltipProfile.find(ResourceLocation.fromNamespaceAndPath("other", "millennium_stars")));
        for (String id : List.of("millennium_miniature", "star_lifter_miniature", "heliolift_miniature",
                "starfall_spear_miniature")) {
            assertNull(StarLifterTooltipProfile.find(ResourceLocation.fromNamespaceAndPath("gt_shanhai", id)), id);
        }
        for (String key : List.of("tooltip", "compute", "ports")) {
            assertTrue(MillenniumDossier.replaces(main, "gt_shanhai.multiblock.millennium_stars." + key));
        }
        assertTrue(MillenniumDossier.replaces(main, MillenniumDossier.KEY + "hazard"));
        assertFalse(MillenniumDossier.replaces(main, "gt_shanhai.multiblock.millennium_stars.budget"));
        assertFalse(MillenniumDossier.replaces(main, "gt_shanhai.millennium_research_hatch.bonus"));
        assertTrue(MillenniumDossier.replaces(hatch, "gt_shanhai.millennium_research_hatch.bonus"));
        assertFalse(MillenniumDossier.replaces(hatch, "other.tooltip"));
    }

    @Test
    void everyComponentHasDistinctLocalizedPagesWithItsTier() throws Exception {
        var originalLanguage = Language.getInstance();
        var fontSet = new FontSet(null, ResourceLocation.fromNamespaceAndPath("gt_shanhai", "dossier_test")) {
            @Override public GlyphInfo getGlyphInfo(int cp, boolean filterFishy) {
                return new GlyphInfo() {
                    @Override public float getAdvance() {
                        return Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN ? 9 : 6;
                    }
                    @Override public BakedGlyph bake(Function<SheetGlyphInfo, BakedGlyph> baker) {
                        throw new AssertionError("Layout should not allocate a glyph texture");
                    }
                };
            }
        };
        var font = new Font(id -> fontSet, false);
        try {
            for (var locale : List.of("zh_cn", "zh_tw", "en_us")) {
                var translations = new HashMap<String, String>();
                try (var stream = com.dishanhai.gt_shanhai.api.pack.TextAssetPack.openBuiltin("lang/" + locale + ".json")) {
                    assertNotNull(stream);
                    Language.loadFromJson(stream, translations::put);
                }
                Language.inject(new Language() {
                    @Override public String getOrDefault(String key, String fallback) {
                        return translations.getOrDefault(key, originalLanguage.getOrDefault(key, fallback));
                    }
                    @Override public boolean has(String key) { return translations.containsKey(key) || originalLanguage.has(key); }
                    @Override public boolean isDefaultRightToLeft() { return false; }
                    @Override public FormattedCharSequence getVisualOrder(FormattedText text) {
                        return originalLanguage.getVisualOrder(text);
                    }
                });
                checkMillennium(font, locale, translations);
                var names = java.util.Arrays.stream(StarLifterTooltipProfile.values())
                        .filter(StarLifterTooltipProfile::tiered)
                        .map(StarLifterTooltipProfile::nameKey).toList();
                assertEquals(12, names.size(), locale);
                for (String name : names) {
                    assertTrue(translations.containsKey(name), locale + " " + name);
                    String part = name + ".dossier.";
                    for (String suffix : List.of("role", "overview", "engineering", "archive")) {
                        assertTrue(translations.containsKey(part + suffix), locale + " " + part + suffix);
                        assertFalse(translations.get(part + suffix).isBlank());
                    }
                    for (int width : new int[]{205, 344}) {
                        var dossier = new StarLifterDossier(font, width, 205, locale, name, part, 4);
                        assertTrue(dossier.fitsViewport, locale + " " + name + " width=" + width);
                        int titleColumn = width - (dossier.preview ? 88 : 2 * StarLifterDossier.PAD + 4);
                        assertTrue(font.width(dossier.wordmark) <= titleColumn - 16, locale + " " + name);
                        assertEquals(name, dossier.nameKey);
                        assertEquals(4, dossier.tier);
                        var title = new StringBuilder();
                        dossier.titleText.accept((index, style, cp) -> { title.appendCodePoint(cp); return true; });
                        assertEquals(translations.get(name), title.toString());
                        String overview = body(dossier, StarLifterDossier.OVERVIEW);
                        assertTrue(overview.contains(compact(translations.get(part + "role"))));
                        assertTrue(overview.contains(compact(translations.get(part + "overview"))));
                        String material = translations.get("gt_shanhai.star_lifter.material.4");
                        assertNotNull(material, locale);
                        assertTrue(overview.contains(compact(translations.get("gt_shanhai.star_lifter.evolution.tier")
                                .formatted(material))), locale + " " + name + " width=" + width + " " + overview);
                        assertTrue(body(dossier, StarLifterDossier.ENGINEERING)
                                .contains(compact(translations.get(part + "engineering"))));
                        assertTrue(body(dossier, StarLifterDossier.PROJECT)
                                .contains(compact(translations.get(part + "archive"))));
                    }
                    assertFalse(new StarLifterDossier(font, 62, 91, locale, name, part, 1).fitsViewport);
                }
                int viewportHeight = 245;
                int footerHeight = 4 * (font.lineHeight + 2);
                var resonance = new StarLifterDossier(font, 205, viewportHeight, locale,
                        StarLifterTooltipProfile.RESONANCE, 0, null, 1, footerHeight);
                assertTrue(resonance.fitsViewport, locale);
                for (int line = 0; line < 3; line++) {
                    var instruction = translations.get(StarLifterTooltipProfile.RESONANCE_TEXT + line);
                    assertNotNull(instruction, locale);
                    assertTrue(body(resonance, StarLifterDossier.OVERVIEW).contains(compact(instruction)), locale);
                }
                var conduit = new StarLifterDossier(font, 205, viewportHeight, locale,
                        StarLifterTooltipProfile.CONDUIT, 1, null, 1, footerHeight);
                assertTrue(conduit.fitsViewport, locale);
                for (var mode : conduit.pages) {
                    for (var page : mode) {
                        assertTrue(page.metadataY() + footerHeight + StarLifterDossier.PAD <= viewportHeight, locale);
                    }
                }
                for (int width : new int[]{205, 344}) {
                    var paged = new StarLifterDossier(font, width, 155, locale,
                            StarLifterTooltipProfile.CONDUIT, 1, null, 1, footerHeight);
                    var engineering = paged.pages[StarLifterDossier.ENGINEERING];
                    assertTrue(engineering.length > 1, locale);
                    for (var page : engineering) {
                        int controls = 0;
                        var footer = page.footer();
                        for (int i = 0; i < footer.length; i++) {
                            var span = footer[i];
                            if (span.icon() < StarLifterDossier.CONTROL_TILE) continue;
                            controls++;
                            assertEquals(font.lineHeight + 1, span.iconSize(), locale);
                            assertTrue(span.y() + span.iconSize() <= page.metadataY(), locale);
                            if (i + 1 < footer.length && footer[i + 1].y() == span.y()) {
                                assertTrue(span.x() + span.iconSize() <= footer[i + 1].x(), locale);
                            }
                        }
                        assertEquals(3, controls, locale);
                    }
                    var rebound = new StarLifterDossier(font, width, 155, locale,
                            StarLifterTooltipProfile.CONDUIT, 1, null, 1, footerHeight,
                            new StarLifterDossier.Controls("J", false, "K", false, false));
                    var reboundPages = rebound.pages[StarLifterDossier.ENGINEERING];
                    assertTrue(reboundPages.length > 1, locale);
                    for (var page : reboundPages) {
                        var footer = new StringBuilder();
                        java.util.Arrays.stream(page.footer()).filter(span -> span.text() != null)
                                .forEach(span -> span.text().accept((index, style, cp) -> { footer.appendCodePoint(cp); return true; }));
                        assertTrue(footer.toString().contains("J"));
                        assertTrue(footer.toString().contains("K"));
                        assertTrue(java.util.Arrays.stream(page.footer())
                                .noneMatch(span -> span.icon() >= StarLifterDossier.CONTROL_TILE));
                    }
                }
            }
        } finally {
            Language.inject(originalLanguage);
        }
    }

    private static void checkMillennium(Font font, String locale, java.util.Map<String, String> translations) {
        var keys = translations.keySet().stream().filter(k -> k.startsWith("gt_shanhai.tooltip.millennium.")
                && k.endsWith(".inscription")).map(k -> k.split("\\.")[3]).toList();
        assertEquals(13, keys.size());
        int footer = 2 * (font.lineHeight + 2);
        var bindings = new StarLifterDossier.Controls("J", false, "K", false, false, "F7", "F8", false);
        for (String part : keys) {
            var id = ResourceLocation.fromNamespaceAndPath("gt_shanhai", "millennium_" + part);
            var profile = StarLifterTooltipProfile.find(id);
            assertNotNull(profile, part);
            assertFalse(profile.tiered());
            assertEquals(part.equals("stars"), profile.controller());
            for (int width : new int[]{205, 290}) {
                String context = locale + " " + id + " " + width;
                var dossier = new StarLifterDossier(font, width, 245, locale, profile, 0, null, 1, footer, bindings);
                assertTrue(dossier.fitsViewport, context);
                int headerWidth = dossier.preview ? width - MillenniumTooltipArt.TITLE_X - StarLifterDossier.PAD
                        : dossier.textWidth;
                assertTrue(font.width(dossier.titleText) * dossier.titleScale <= headerWidth + .01f, context);
                assertTrue(font.width(dossier.subtitle) <= headerWidth, context);
                assertTrue(font.width(dossier.wordmark) <= headerWidth, context);
                assertEquals(0, font.width(dossier.label), context);
                if (profile.controller() && width == 290) assertTrue(dossier.preview, context);
                for (int mode = 0; mode < 3; mode++) {
                    String body = body(dossier, mode);
                    assertFalse(body.isBlank() || body.contains("gt_shanhai.") || body.contains("%1$"), context + body);
                    for (var page : dossier.pages[mode]) {
                        assertTrue(page.metadataY() + footer + StarLifterDossier.PAD <= 245, context);
                        assertTrue(page.spans().length > 0, context);
                        for (var line : page.footer()) {
                            if (line.text() != null) assertTrue(line.x() + font.width(line.text()) <= width, context);
                        }
                    }
                }
                String overview = body(dossier, StarLifterDossier.OVERVIEW);
                String engineering = body(dossier, StarLifterDossier.ENGINEERING);
                String research = body(dossier, StarLifterDossier.PROJECT);
                var hints = new StringBuilder();
                for (var span : dossier.pages[StarLifterDossier.OVERVIEW][0].footer()) {
                    if (span.text() != null) span.text().accept((index, style, cp) -> { hints.appendCodePoint(cp); return true; });
                }
                assertTrue(hints.toString().contains("F7") && hints.toString().contains("F8"), context);
                assertFalse(hints.toString().contains(translations.get("gt_shanhai.star_lifter.dossier.ctrl")), context);
                assertTrue(research.contains("200"), context);
                if (profile.controller()) {
                    assertTrue(overview.contains("16"), context);
                    for (var value : List.of("121", "128", "187", "256", "64")) assertTrue(engineering.contains(value), context);
                    assertTrue(dossier.pages[StarLifterDossier.ENGINEERING].length > 1, context);
                    assertTrue(dossier.canRead(StarLifterDossier.ENGINEERING), context);
                    var unbound = new StarLifterDossier.Controls("", false, "", false, false, "F7", "F8", false);
                    var noPaging = new StarLifterDossier(font, width, 245, locale, profile, 0, null, 1, footer, unbound);
                    assertFalse(noPaging.canRead(StarLifterDossier.ENGINEERING), context);
                    var wheel = new StarLifterDossier.Controls("", false, "", false, true, "F7", "F8", false);
                    var inInventory = new StarLifterDossier(font, width, 245, locale, profile, 0, null, 1, footer, wheel);
                    assertTrue(inInventory.canRead(StarLifterDossier.ENGINEERING), context);
                    var custom = new StarLifterDossier.Controls("J", false, "K", false, true, "F7", "F8", true);
                    var detailed = new StarLifterDossier(font, width, 245, locale, profile, 0, null, 1, footer, custom);
                    assertTrue(body(detailed, StarLifterDossier.ENGINEERING).startsWith(overview), context);
                    var footerText = new StringBuilder();
                    for (var span : detailed.pages[StarLifterDossier.ENGINEERING][0].footer()) {
                        if (span.text() != null) span.text().accept((i, style, cp) -> { footerText.appendCodePoint(cp); return true; });
                    }
                    assertTrue(footerText.toString().contains("F7") && footerText.toString().contains("F8"), context);
                } else {
                    assertTrue(overview.contains(compact(translations.get("gt_shanhai.tooltip.millennium." + part + ".detail"))), context);
                }
                if (profile == StarLifterTooltipProfile.RESEARCH_HATCH) {
                    assertTrue(engineering.contains("64") && research.contains("80%"), context);
                }
            }
        }
    }

    private static String body(StarLifterDossier dossier, int mode) {
        var body = new StringBuilder();
        for (var page : dossier.pages[mode]) {
            for (var span : page.spans()) {
                if (span.text() != null) span.text().accept((index, style, cp) -> {
                    body.appendCodePoint(cp);
                    return true;
                });
            }
        }
        return compact(body.toString());
    }

    private static String compact(String text) {
        return text.replaceAll("\\s+", "");
    }

    @Test
    void compositesSharedSvgsIntoSeparateAtlasCells() throws Exception {
        try (var stream = getClass().getResourceAsStream("/assets/gt_shanhai/textures/gui/star_lifter/dossier.svg")) {
            assertNotNull(stream);
            var atlas = StarLifterDossierArt.rasterize(stream);
            assertEquals(1536, atlas.getWidth());
            assertEquals(1600, atlas.getHeight());
            for (int i = 0; i < StarLifterDossier.CONTROL_SVGS.size(); i++) {
                String name = StarLifterDossier.CONTROL_SVGS.get(i);
                if (name.equals("mouse_wheel") && !BuiltInSvgIcons.hasSource(name)) name = "mouse";
                assertArrayEquals(BuiltInSvgIcons.argbPixels(name, 64), atlas.getRGB(i * 64, 1536, 64, 64, null, 0, 64));
            }
        }
    }
}
