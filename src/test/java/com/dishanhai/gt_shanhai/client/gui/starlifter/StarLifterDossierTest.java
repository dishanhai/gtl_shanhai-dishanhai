package com.dishanhai.gt_shanhai.client.gui.starlifter;

import com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterItemSpecifications;
import com.dishanhai.sh_better_ui.client.gui.display.BuiltInSvgIcons;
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
    void profilesMatchPublishedProductsAndReferenceKeepsTheFullParallelCeiling() throws Exception {
        var profiles = java.util.Arrays.stream(StarLifterTooltipProfile.values())
                .filter(profile -> profile != StarLifterTooltipProfile.RESONANCE)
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
                String prefix = "block.gt_shanhai.star_lifter_";
                var names = translations.keySet().stream()
                        .filter(key -> key.startsWith(prefix) && key.indexOf('.', prefix.length()) < 0).toList();
                assertEquals(12, names.size(), locale);
                for (String name : names) {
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
