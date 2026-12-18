package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.SheetGlyphInfo;
import com.dishanhai.sh_better_ui.client.gui.scaled.MpTypography;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import org.junit.jupiter.api.Test;

import java.util.function.Function;

import static com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role.*;
import static org.junit.jupiter.api.Assertions.*;

class TerminalTypographyTest {
    private final TerminalTypography type = new TerminalTypography();

    // The real Minecraft font/splitter, with deterministic advances and no GPU or OS font dependency.
    private static Font font(boolean proportional) {
        var set = new FontSet(null, new ResourceLocation("gt_shanhai","terminal_text_test")) {
            @Override public GlyphInfo getGlyphInfo(int cp, boolean filterFishy) {
                return new GlyphInfo() {
                    @Override public float getAdvance() {
                        if (proportional && cp == '1') return 3;
                        return Character.UnicodeScript.of(cp) == Character.UnicodeScript.HAN ? 9 : 6;
                    }
                    @Override public BakedGlyph bake(Function<SheetGlyphInfo, BakedGlyph> baker) {
                        throw new AssertionError("Text layout must not bake glyphs");
                    }
                };
            }
        };
        return new Font(id -> set, false);
    }
    private static String plain(FormattedCharSequence sequence) {
        var out = new StringBuilder();
        sequence.accept((index,style,cp) -> {out.appendCodePoint(cp); return true;});
        return out.toString();
    }

    @Test void stellarConsolesReuseUncutRunsAcrossColumnsButRetainEllipsisAndReload() {
        var letters = TerminalTypography.forMillennium();
        var f = font(false);
        var label = Component.literal("Power limit");
        letters.width(f, label, 10, BODY);
        var wide = letters.fit(f, label, 180, 10, BODY);
        assertSame(wide, letters.fit(f, label, 130, 10, BODY));
        assertFalse(wide.abbreviated());
        assertTrue(letters.fit(f, label, 24, 10, BODY).abbreviated());
        assertNotSame(wide, letters.fit(font(true), label, 180, 10, BODY));
    }

    @Test void localizedLayoutNeverShrinksToFitAndRespectsFixedRows() {
        assertEquals(13, TITLE.em(320,240,25));
        assertEquals(16, TITLE.em(720,450,25));
        assertEquals(18, TITLE.em(1100,650,25));
        assertEquals(10, BODY.em(320,240,14)); assertEquals(11,ACTION.em(320,240,18));
        assertEquals(11, TITLE.em(720,450,11)); // smaller original Star Lifter title slot
        var f = font(false);
        for (String message : new String[]{"警报：能源不足","警報：能源不足","Energy unavailable"}) {
            var label = Component.literal(message);
            var full = type.fit(f, label, 250,10,ALERT);
            assertEquals(message, plain(full.ink()));
            var cut = type.fit(f, label, 42,10,ALERT);
            assertTrue(cut.abbreviated());
            assertTrue(cut.width() * 10.0 / f.lineHeight <= 42);
            assertEquals(message, label.getString());
        }
    }

    @Test void changingGameLanguageRefreshesTheSameCachedControl() throws Exception {
        var previous = Language.getInstance();
        var key = "gui.gt_shanhai.chaos_terminal.r6.brand";
        var message = Component.translatable(key);
        var f = font(false);
        TerminalTypography.Line last = null;
        try {
            for (String locale : new String[]{"zh_cn","zh_tw","en_us"}) {
                var strings = new java.util.HashMap<String,String>();
                try (var in = com.dishanhai.gt_shanhai.api.pack.TextAssetPack.openBuiltin("lang/" + locale + ".json")) {
                    assertNotNull(in,locale);
                    Language.loadFromJson(in, strings::put);
                }
                assertTrue(strings.containsKey(key),locale);
                Language.inject(new Language() {
                    public String getOrDefault(String k, String fallback) { return strings.getOrDefault(k, fallback); }
                    public boolean has(String k) { return strings.containsKey(k); }
                    public boolean isDefaultRightToLeft() { return false; }
                    public FormattedCharSequence getVisualOrder(FormattedText text) { return previous.getVisualOrder(text); }
                });
                var hit = type.fit(f,message,250,13,TITLE);
                assertNotSame(last,hit);
                assertEquals(strings.get(key),plain(hit.ink()),locale);
                last = hit;
            }
        } finally {
            Language.inject(previous);
        }
    }

    @Test void exactLargeNumbersUseOneHonestMantissaOrOnlyEllipsis() {
        var f = font(false);
        for (String value : new String[]{"9223372036854775807", "-9223372036854775808", "98765432101234567890123456789"}) {
            var raw = Component.literal(value);
            assertEquals(value, plain(type.fit(f, raw,350,9,FIGURE).ink()));
            var shortValue = type.fit(f, raw,60,9,FIGURE);
            assertTrue(shortValue.abbreviated());
            assertEquals(TerminalTypography.scientific(value),plain(shortValue.ink()));
            assertEquals("…",plain(type.fit(f,raw,15,9,FIGURE).ink()));
            assertEquals("",plain(type.fit(f,raw,2,9,FIGURE).ink()));
            assertEquals(value,raw.getString());
        }
        assertEquals("≈9.22e18",TerminalTypography.scientific("9223372036854775807"));
        assertEquals("≈-9.22e18",TerminalTypography.scientific("-9223372036854775808"));
    }

    @Test void decimalGridKeepsBaselineAndUnitStableUnderProportionalFont() {
        var f = font(true);
        var thin = type.fit(f,Component.literal("11.11%"),80,9,FIGURE);
        var wide = type.fit(f,Component.literal("88.88%"),80,9,FIGURE);
        assertEquals(wide.width(),thin.width());
        assertEquals(thin.width(),type.width(f,Component.literal("11.11%"),9,FIGURE));
        assertEquals(wide.width(),type.width(f,Component.literal("88.88%"),9,FIGURE));
        assertEquals(wide.cells().get(2).x(),thin.cells().get(2).x());
        assertEquals(wide.cells().get(5).x(),thin.cells().get(5).x());
        assertNull(type.fit(font(false),Component.literal("11.11%"),80,9,FIGURE).cells());
    }

    @Test void millenniumMeasuresLocalizedAmountsWithStableUnitsWithoutChangingOtherTerminals() throws Exception {
        String key = "gt_shanhai.millennium.ui.work.";
        var milli = TerminalTypography.forMillennium();
        var power = Component.translatable(key + "eut", "16,777,216");
        var change = Component.translatable(key + "eut", "88,888,888");
        var supply = Component.translatable(key + "budget_pair", Component.literal("0"), Component.literal("0"));
        var unknown = Component.translatable(key + "budget_pair", Component.translatable(key + "unknown"), Component.literal("0"));
        var invalid = Component.translatable(key + "eut", "16,77,216");
        var unrelated = Component.translatable(key + "next_step", "16,777,216");
        var previous = Language.getInstance();
        try {
            for (String locale : new String[]{"zh_cn","zh_tw","en_us"}) {
                var strings = new java.util.HashMap<String,String>();
                try (var in = com.dishanhai.gt_shanhai.api.pack.TextAssetPack.openBuiltin("lang/" + locale + ".json")) {
                    assertNotNull(in, locale);
                    Language.loadFromJson(in, strings::put);
                }
                Language.inject(new Language() {
                    public String getOrDefault(String k, String fallback) { return strings.getOrDefault(k, fallback); }
                    public boolean has(String k) { return strings.containsKey(k); }
                    public boolean isDefaultRightToLeft() { return false; }
                    public FormattedCharSequence getVisualOrder(FormattedText text) { return previous.getVisualOrder(text); }
                });
                var f = font(true);
                var actual = milli.fit(f, power, 112, 10, FIGURE);
                var varied = milli.fit(f, change, 112, 10, FIGURE);
                var units = milli.fit(f, supply, 112, 10, FIGURE);
                assertEquals("16,777,216 EU/t", plain(actual.ink()).replace('\u00a0',' '), locale);
                assertEquals("0 / 0 CWU/t", plain(units.ink()).replace('\u00a0',' '), locale);
                assertFalse(actual.abbreviated() || varied.abbreviated() || units.abbreviated(), locale);
                assertEquals(actual.width(), varied.width(), locale);
                assertEquals(actual.cells().get(11).x(), varied.cells().get(11).x(), locale);
                assertFalse(type.fit(f, power, 112, 10, FIGURE).number(), locale);
                assertFalse(milli.fit(f, unknown, 112, 10, FIGURE).number(), locale);
                assertNull(TerminalTypography.figureValue(invalid, FIGURE, true), locale);
                assertNull(TerminalTypography.figureValue(unrelated, FIGURE, true), locale);
                assertNull(TerminalTypography.figureValue(power, BODY, true), locale);
            }
        } finally {
            Language.inject(previous);
        }
    }

    @Test void multilineLabelsDiscloseTheOriginalWithoutJoiningContradictoryStates() {
        var raw = Component.literal("当前缺电").withStyle(s -> s.withColor(0xffb744))
                .append(Component.literal("\n历史：运行正常"));
        var l = type.fit(font(false),raw,250,10,ALERT);
        assertEquals("当前缺电…",plain(l.ink()));
        assertTrue(l.abbreviated());
        assertEquals("当前缺电\n历史：运行正常",raw.getString());
    }

    @Test void staleTextAndMissingValuesAreNeverCoercedIntoLiveNumbers() {
        var f = font(true);
        for (String s : new String[]{"—","上次：123","未连接","N/A","EU/t"}) {
            var l = type.fit(f,Component.literal(s),100,9,FIGURE);
            assertFalse(l.number()); assertEquals(s,plain(l.ink())); assertNull(l.cells());
        }
        assertTrue(type.fit(f,Component.literal("0"),100,9,FIGURE).number());
    }

    @Test void preservesUserFontsAndColorsAndInvalidatesOnResourceReload() {
        var source = Component.literal("异常").withStyle(s->s.withColor(0xffb744));
        assertEquals(MpTypography.FONT, TerminalTypography.face(source,BODY).getStyle().getFont());
        assertEquals(0xffb744,TerminalTypography.face(source,TITLE).getStyle().getColor().getValue());
        var icon = source.copy().withStyle(s -> s.withFont(new ResourceLocation("mod", "icons")));
        assertSame(icon, TerminalTypography.face(icon,TITLE));
        var f = font(false);
        var before = type.fit(f,source,120,10,BODY);
        assertSame(before,type.fit(f,source,120,10,BODY));
        var wrapped = type.wrap(f,source,120);
        assertSame(wrapped,type.wrap(f,source,120));
        TerminalTypography.reloaded(true);
        try {
            assertEquals(new ResourceLocation("sh_better_ui", "system_pingfang"),
                    TerminalTypography.face(source,BODY).getStyle().getFont());
            assertSame(icon, TerminalTypography.face(icon, TITLE));
        } finally {
            TerminalTypography.reloaded(false);
        }
        assertNotSame(before,type.fit(f,source,120,10,BODY));
        assertNotSame(wrapped,type.wrap(f,source,120));
    }
}
