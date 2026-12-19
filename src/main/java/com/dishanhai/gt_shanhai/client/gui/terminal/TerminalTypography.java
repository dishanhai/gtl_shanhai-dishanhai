package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.dishanhai.sh_better_ui.client.gui.scaled.MpTypography;
import com.dishanhai.sh_better_ui.client.gui.text.UiRichText;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.contents.LiteralContents;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FormattedCharSequence;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Scoped terminal lettering. All sizes and glyph advances are GUI units, never framebuffer pixels. */
public final class TerminalTypography {
    public enum Role {
        TITLE(13, 16, 18, true), BODY(10, 11, 12, false), ACTION(11, 12, 14, true),
        LABEL(9, 10, 11, false), FIGURE(16, 20, 24, true), ALERT(10, 12, 13, true);
        final int compact, standard, spacious;
        final boolean strong;
        Role(int compact, int standard, int spacious, boolean strong) {
            this.compact = compact; this.standard = standard; this.spacious = spacious; this.strong = strong;
        }

        // Fixed legacy slots are a hard contract: don't enlarge a panel, cover a neighbouring
        // control, or shrink a string horizontally. Overflow is disclosed by the existing tooltip.
        public int em(int guiWidth, int guiHeight, int slot) {
            int preferred = guiWidth < 540 || guiHeight < 330 ? compact
                    : guiWidth >= 900 && guiHeight >= 480 ? spacious : standard;
            return Math.min(preferred, slot);
        }
    }

    private record Key(Component source, Role role, int available) {}
    record GlyphAt(Component glyph, int x) {}
    private record WrapKey(Component source, int available) {}
    record Line(FormattedCharSequence ink, int width, boolean abbreviated, boolean number, List<GlyphAt> cells) {}

    // Owned by the open window. No private telemetry or resource handles survive its lifetime.
    private final Map<Key, Line> lines = bounded();
    private final Map<WrapKey, List<FormattedCharSequence>> wrapped = bounded();
    private static <K,V> Map<K,V> bounded() {
        return new LinkedHashMap<>(32, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<K,V> eldest) { return size() > 160; }
        };
    }

    private static final java.util.regex.Pattern DECIMAL =
            java.util.regex.Pattern.compile("-?[0-9]+(?:[.][0-9]+)?(?:[eE][+-]?[0-9]+)?%?");
    private static final java.util.regex.Pattern GROUPED =
            java.util.regex.Pattern.compile("-?[0-9]{1,3}(?:,[0-9]{3})+");
    private static final String MILLENNIUM_WORK = "gt_shanhai.millennium.ui.work.";
    private static final Set<String> MILLENNIUM_MEASUREMENTS = Set.of(
            "position", "progress", "ticks", "cwu", "eut", "volts", "amps_unit", "fluid", "item", "budget_pair");
    private final boolean platformFace;
    private final boolean millenniumFigures;
    public TerminalTypography() { this(false, false); }
    private TerminalTypography(boolean platformFace) { this(platformFace, false); }
    private TerminalTypography(boolean platformFace, boolean millenniumFigures) {
        this.platformFace = platformFace;
        this.millenniumFigures = millenniumFigures;
    }
    public static TerminalTypography forChaos() { return new TerminalTypography(true); }
    public static TerminalTypography forMillennium() { return new TerminalTypography(true, true); }
    /** Used by a caller that retains already-shaped lines across frames. */
    public long metricsGeneration() {
        return ((long)faceGeneration << 32) | (platformFace ? Integer.toUnsignedLong(ChaosSystemFace.failureGeneration()) : 0L);
    }
    public Component selectedFace(Component source, Role role) {
        if (!platformFace) return face(source, role);
        var actual = lastFont != null ? lastFont : net.minecraft.client.Minecraft.getInstance().font;
        boolean modernRenderer = actual != null && actual.getSplitter().getClass().getName()
                .startsWith("icyllis.modernui.");
        return ChaosSystemFace.style(source, role.strong, modernRenderer);
    }
    private Font lastFont;
    private Language lastLanguage;
    private int generation = -1, localFailure = -1;
    private static final ResourceLocation PING_FANG = new ResourceLocation("sh_better_ui", "system_pingfang");
    private static final ResourceLocation PING_FANG_DEFINITION = new ResourceLocation("sh_better_ui", "font/system_pingfang.json");
    // A font explicitly imported/activated by the player through SHBUI owns its normal/semibold aliases.
    private static final ResourceLocation IMPORTED_UI_FONT = new ResourceLocation("sh_better_ui", "font/user_ui.ttf");
    private static boolean hasLocalPingFang;
    private static int faceGeneration;
    private float[] digitWidths;
    private float cell, regularEm, strongEm;
    private boolean proportional;

    /** The existing terminal atlas reload hook invalidates font metrics, even for same-language resource reloads. */
    static void reloaded(ResourceManager resources) {
        reloaded(resources.getResource(PING_FANG_DEFINITION).isPresent() && resources.getResource(IMPORTED_UI_FONT).isEmpty());
    }
    static void reloaded(boolean localPingFang) {
        hasLocalPingFang = localPingFang;
        ChaosSystemFace.invalidate();
        faceGeneration++;
    }

    private void bind(Font font) {
        var language = Language.getInstance();
        int local = platformFace ? ChaosSystemFace.failureGeneration() : 0;
        if (font == lastFont && language == lastLanguage && generation == faceGeneration && local == localFailure) return;
        localFailure = local;
        lines.clear(); wrapped.clear();
        lastFont = font;
        lastLanguage = language;
        generation = faceGeneration;
        // CJK character advances reflect the actual selected resource face (SHBUI OTF vs bitmap).
        // Never assume an 11-GU TTF is the same size as Minecraft's nominal 9-GU line.
        regularEm = Math.max(font.lineHeight, font.getSplitter().stringWidth(selectedFace(Component.literal("国"), Role.BODY)));
        strongEm = Math.max(font.lineHeight, font.getSplitter().stringWidth(selectedFace(Component.literal("国"), Role.TITLE)));
        digitWidths = null;
    }

    /** Keep explicit custom/icon faces; SHBUI's installed local font and native missing-glyph fallback
     * are resolved by Minecraft's resource manager. Never scan OS fonts or install a resource pack. */
    public static Component face(Component source, Role role) {
        var style = source.getStyle();
        if (!style.getFont().equals(Style.DEFAULT_FONT)) return source;
        boolean strong = role.strong || style.isBold();
        var id = hasLocalPingFang ? PING_FANG : strong ? MpTypography.SEMIBOLD : MpTypography.FONT;
        return source.copy().setStyle(style.withFont(id).withBold(false));
    }

    private void prepareDigits(Font font) {
        if (digitWidths != null) return;
        digitWidths = new float[10];
        cell = 0; proportional = false;
        for (int i = 0; i < 10; i++) {
            var digit = selectedFace(Component.literal(Integer.toString(i)), Role.FIGURE);
            digitWidths[i] = font.getSplitter().stringWidth(digit);
            cell = Math.max(cell, digitWidths[i]);
            proportional |= digitWidths[i] != digitWidths[0];
        }
    }

    // Literal decimal readouts only. Don't reinterpret translated freshness labels, signs, units,
    // mathematical expressions, IDs, or missing-data markers as machine numbers.
    static boolean integer(String text) {
        int i = !text.isEmpty() && text.charAt(0) == '-' ? 1 : 0;
        if (i == text.length()) return false;
        for (; i < text.length(); i++) if (text.charAt(i) < '0' || text.charAt(i) > '9') return false;
        return true;
    }

    /** Long and BigInteger values are never converted through double. Keep the original for disclosure. */
    static String scientific(String text) {
        int start = text.startsWith("-") ? 1 : 0;
        int digits = text.length() - start;
        if (digits < 5 || text.charAt(start) == '0') return text;
        return "≈" + text.substring(0, start + 1) + "." + text.substring(start + 1, start + 3) + "e" + (digits - 1);
    }

    private int measured(Font font, Component styled, String numeric) {
        if (numeric == null || !proportional) return (int)Math.ceil(font.getSplitter().stringWidth(styled));
        // This path draws separate cells; don't mix their advances with pair kerning for a full run.
        float width = 0;
        for (int i = 0; i < numeric.length(); i++) {
            char c = numeric.charAt(i);
            int d = c - '0';
            width += d >= 0 && d < 10 ? cell : font.getSplitter().stringWidth(selectedFace(Component.literal(String.valueOf(c)), Role.FIGURE));
        }
        return (int)Math.ceil(width);
    }

    // The units still come from the translation. Only quantities explicitly supplied by
    // Millennium's readouts borrow tabular advances; arbitrary text, item IDs and other terminals don't.
    static String figureValue(Component component, Role role, boolean millenniumFigures) {
        if (role != Role.FIGURE || !component.getSiblings().isEmpty() || !component.getStyle().isEmpty()) return null;
        if (component.getContents() instanceof LiteralContents literal)
            return DECIMAL.matcher(literal.text()).matches() ? literal.text() : null;
        if (!millenniumFigures || !(component.getContents() instanceof TranslatableContents translated)
                || !translated.getKey().startsWith(MILLENNIUM_WORK)
                || !MILLENNIUM_MEASUREMENTS.contains(translated.getKey().substring(MILLENNIUM_WORK.length()))) return null;
        // A measurement may be unknown, pending, or contain a nested styled component. Keep
        // its text and style unchanged unless the real arguments are a decimal or grouped integers.
        final Object[] args = translated.getArgs();
        if (args.length == 0) return null;
        for (Object v : args) {
            final String n = v instanceof Component arg && arg.getContents() instanceof LiteralContents literal
                    && arg.getStyle().isEmpty() && arg.getSiblings().isEmpty() ? literal.text() : String.valueOf(v);
            if (!DECIMAL.matcher(n).matches() && !GROUPED.matcher(n).matches()) return null;
        }
        final String value = component.getString();
        return value.indexOf('\n') < 0 && !value.isEmpty() ? value : null;
    }

    private Line prepare(Font font, Key key) {
        Component styled = selectedFace(key.source, key.role);
        // A single-line control may be given a multi-line failure/translation. Show the first line
        // with its span styles and a disclosure marker, never concatenate lines into a different claim.
        boolean multiline = styled.getString().indexOf('\n') >= 0;
        if (multiline) {
            var first = Component.empty();
            styled.visit((style, part) -> {
                int br = part.indexOf('\n');
                first.append(Component.literal(br < 0 ? part : part.substring(0,br).stripTrailing() + "…").setStyle(style));
                return br < 0 ? Optional.empty() : Optional.of(true);
            }, Style.EMPTY);
            styled = first;
        }
        String value = figureValue(key.source, key.role, millenniumFigures);
        boolean number = value != null;
        if (value != null) prepareDigits(font);
        int size = measured(font, styled, value);
        boolean shorter = multiline || size > key.available;
        if (value != null && shorter) {
            String compact = integer(value) ? scientific(value) : value;
            styled = selectedFace(Component.literal(compact), key.role);
            value = compact;
            size = measured(font, styled, value);
            // Neither a partial mantissa nor a chopped exponent should masquerade as a valid reading.
            if (size > key.available) { styled = selectedFace(Component.literal("…"), key.role); size = font.width(styled); value = null; }
        }
        var glyphs = styled.getVisualOrderText();
        if (size <= key.available) return new Line(glyphs, size, shorter, number,
                proportional && value != null ? positionedDigits(font, value) : null);
        var fitted = UiRichText.fit(font, glyphs, key.available);
        return new Line(fitted, font.width(fitted), true, number, null);
    }

    private List<GlyphAt> positionedDigits(Font font, String value) {
        var result = new ArrayList<GlyphAt>(value.length());
        float left = 0;
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            int d = c - '0';
            var glyph = selectedFace(Component.literal(String.valueOf(c)), Role.FIGURE);
            boolean digit = d >= 0 && d <= 9;
            float actual = digit ? digitWidths[d] : font.getSplitter().stringWidth(glyph);
            float advance = digit ? cell : actual;
            result.add(new GlyphAt(glyph, Math.round(left + (advance - actual) * .5f)));
            left += advance;
        }
        return List.copyOf(result);
    }

    public int width(Font font, Component source, int em, Role role) {
        bind(font);
        return (int)Math.ceil(cachedLine(font, source, role, Integer.MAX_VALUE).width * (double)em / nativeEm(role));
    }

    private int sourceWidth(int width, int em, Role role) {
        return Math.max(0,(int)Math.floor(width * (double)nativeEm(role) / em));
    }

    Line fit(Font font, Component source, int width, int em, Role role) {
        bind(font);
        return cachedLine(font, source, role, sourceWidth(width, em, role));
    }

    private Line cachedLine(Font font, Component source, Role role, int room) {
        // The two stellar consoles size a label before painting it. Reuse that shaped line
        // across column widths and all outline passes, unless the text actually needs fitting.
        if (millenniumFigures && room != Integer.MAX_VALUE) {
            Line full = cachedLine(font, source, role, Integer.MAX_VALUE);
            if (full.width <= room) return full;
        }
        var key = new Key(source, role, room);
        return lines.computeIfAbsent(key, k -> prepare(font, k));
    }

    /** Match body row fitting to the very same face and scale used below. */
    public List<FormattedCharSequence> wrap(Font font, Component source, int width) {
        return wrap(font, source, width, 10);
    }

    public List<FormattedCharSequence> wrap(Font font, Component source, int width, int em) {
        bind(font);
        var key = new WrapKey(source, Math.max(1,sourceWidth(width, em, Role.BODY)));
        return wrapped.computeIfAbsent(key, k -> font.split(selectedFace(k.source, Role.BODY), k.available));
    }

    public void row(GuiGraphics g, Font font, FormattedCharSequence row, int x, int y, int color) {
        row(g, font, row, x, y, color, 10);
    }

    public void row(GuiGraphics g, Font font, FormattedCharSequence row, int x, int y, int color, int em) {
        bind(font);
        float scale = em / regularEm;
        var pose = g.pose(); pose.pushPose();
        boolean trace = platformFace && ChaosModernUiFace.beginDraw();
        try {
            pose.translate(x,y,0); pose.scale(scale,scale,1);
            g.drawString(font,row,0,0,color,false);
        } finally { ChaosModernUiFace.endDraw(trace); pose.popPose(); }
    }

    private float nativeEm(Role role) { return role.strong ? strongEm : regularEm; }

    /** Draw inside an existing label slot. True means the original needs its existing disclosure path. */
    public boolean draw(GuiGraphics g, Font font, Component source, int x, int y,
                        int width, int em, int argb, Role role) {
        if (width <= 0 || em <= 0) return true;
        Line line = fit(font, source, width, em, role);
        float scale = em / nativeEm(role);
        var pose = g.pose();
        pose.pushPose();
        boolean trace = platformFace && ChaosModernUiFace.beginDraw();
        try {
            int offset = line.number ? Math.max(0, width - (int)Math.ceil(line.width * scale)) : 0;
            pose.translate(x + offset, y, 0); pose.scale(scale, scale, 1);
            if (line.cells == null) g.drawString(font, line.ink, 0, 0, argb, false);
            else for (var digit : line.cells) g.drawString(font, digit.glyph, digit.x, 0, argb, false);
        } finally { ChaosModernUiFace.endDraw(trace); pose.popPose(); }
        return line.abbreviated;
    }
}
