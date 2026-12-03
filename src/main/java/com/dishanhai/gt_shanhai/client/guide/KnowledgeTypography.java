// Author: dishanhai
package com.dishanhai.gt_shanhai.client.guide;

import com.dishanhai.sh_better_ui.client.gui.scaled.MpTypography;
import com.dishanhai.sh_better_ui.client.lyrics.render.LyricGlyphAccess;
import net.minecraft.client.Minecraft;
import net.minecraft.client.StringSplitter;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.font.FontSet;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.util.FormattedCharSequence;
import org.joml.Matrix4f;

import java.lang.invoke.MethodHandle;
import java.util.List;
import java.util.Optional;

/** Maps ordinary UKN text to SHBUI's face without changing explicit fonts or the global Minecraft font. */
public final class KnowledgeTypography {
    private static final ResourceLocation PING_FANG = new ResourceLocation("sh_better_ui", "system_pingfang");
    private static final ResourceLocation DEFINITION = new ResourceLocation("sh_better_ui", "font/system_pingfang.json");
    private static final MethodHandle FONT_SET = fontSetHandle();
    private static ResourceLocation fontId = MpTypography.FONT;
    public static final Font font = new ArchiveFont();

    private KnowledgeTypography() {}

    public static ResourceLocation getFontId() { return fontId; }

    public static void reload(ResourceManager resources) {
        fontId = resources.getResource(DEFINITION).isPresent() ? PING_FANG : MpTypography.FONT;
    }

    private static Font base() { return Minecraft.getInstance().font; }

    private static Style withFace(Style style) {
        return Style.DEFAULT_FONT.equals(style.getFont()) ? style.withFont(fontId) : style;
    }

    private static FormattedText withFace(String text) { return FormattedText.of(text, withFace(Style.EMPTY)); }

    private static FormattedText withFace(FormattedText text) {
        return new FormattedText() {
            @Override public <T> Optional<T> visit(ContentConsumer<T> visitor) { return text.visit(visitor); }

            @Override public <T> Optional<T> visit(StyledContentConsumer<T> visitor, Style baseStyle) {
                return text.visit((style, raw) -> visitor.accept(withFace(style), raw), baseStyle);
            }
        };
    }

    private static FormattedCharSequence withFace(FormattedCharSequence text) {
        return sink -> text.accept((index, style, codePoint) -> sink.accept(index, withFace(style), codePoint));
    }

    private static MethodHandle fontSetHandle() {
        try {
            return LyricGlyphAccess.fontSet();
        } catch (ReflectiveOperationException error) {
            throw new IllegalStateException("Cannot resolve the Minecraft font set", error);
        }
    }

    private static FontSet fontSet(ResourceLocation id) {
        var face = Style.DEFAULT_FONT.equals(id) ? fontId : id;
        try {
            return (FontSet) FONT_SET.invokeExact(base(), face);
        } catch (RuntimeException | Error error) {
            throw error;
        } catch (Throwable error) {
            throw new IllegalStateException("Cannot read the UKN font set", error);
        }
    }

    private static final class ArchiveFont extends Font {
        // The explicit styles also reach replacement text engines that bypass vanilla's font-set lookup.
        private final StringSplitter splitter = new StringSplitter((codePoint, style) ->
                fontSet(withFace(style).getFont()).getGlyphInfo(codePoint, false).getAdvance(style.isBold())) {
            @Override public float stringWidth(String text) { return base().getSplitter().stringWidth(withFace(text)); }

            @Override public float stringWidth(FormattedText text) {
                return base().getSplitter().stringWidth(withFace(text));
            }

            @Override public float stringWidth(FormattedCharSequence text) {
                return base().getSplitter().stringWidth(withFace(text));
            }

            @Override public FormattedText headByWidth(FormattedText text, int width, Style style) {
                return base().getSplitter().headByWidth(withFace(text), width, withFace(style));
            }

            @Override public List<FormattedText> splitLines(FormattedText text, int width, Style style) {
                return base().getSplitter().splitLines(withFace(text), width, withFace(style));
            }
        };

        private ArchiveFont() { super(KnowledgeTypography::fontSet, false); }

        @Override public StringSplitter getSplitter() { return splitter; }

        @Override public int width(String text) { return base().width(withFace(text)); }

        @Override public int width(FormattedText text) { return base().width(withFace(text)); }

        @Override public int width(FormattedCharSequence text) { return base().width(withFace(text)); }

        @Override public String plainSubstrByWidth(String text, int width, boolean fromEnd) {
            var original = base().getSplitter();
            var style = withFace(Style.EMPTY);
            return fromEnd ? original.plainTailByWidth(text, width, style) : original.plainHeadByWidth(text, width, style);
        }

        @Override public FormattedText substrByWidth(FormattedText text, int width) {
            return splitter.headByWidth(text, width, Style.EMPTY);
        }

        @Override public int wordWrapHeight(String text, int width) {
            return base().wordWrapHeight(withFace(text), width);
        }

        @Override public int wordWrapHeight(FormattedText text, int width) {
            return base().wordWrapHeight(withFace(text), width);
        }

        @Override public List<FormattedCharSequence> split(FormattedText text, int width) {
            return base().split(withFace(text), width);
        }

        @Override public int drawInBatch(String text, float x, float y, int color, boolean shadow, Matrix4f matrix,
                                         MultiBufferSource buffers, DisplayMode mode, int background, int light, boolean bidi) {
            return base().drawInBatch(Language.getInstance().getVisualOrder(withFace(text)), x, y, color, shadow,
                    matrix, buffers, mode, background, light);
        }

        @Override public int drawInBatch(Component text, float x, float y, int color, boolean shadow, Matrix4f matrix,
                                         MultiBufferSource buffers, DisplayMode mode, int background, int light) {
            return drawInBatch(text.getVisualOrderText(), x, y, color, shadow, matrix, buffers, mode, background, light);
        }

        @Override public int drawInBatch(FormattedCharSequence text, float x, float y, int color, boolean shadow,
                                         Matrix4f matrix, MultiBufferSource buffers, DisplayMode mode, int background, int light) {
            return base().drawInBatch(withFace(text), x, y, color, shadow, matrix, buffers, mode, background, light);
        }

        @Override public void drawInBatch8xOutline(FormattedCharSequence text, float x, float y, int color, int outlineColor,
                                                  Matrix4f matrix, MultiBufferSource buffers, int light) {
            base().drawInBatch8xOutline(withFace(text), x, y, color, outlineColor, matrix, buffers, light);
        }
    }
}
