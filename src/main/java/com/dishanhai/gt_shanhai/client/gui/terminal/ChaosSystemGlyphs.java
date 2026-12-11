package com.dishanhai.gt_shanhai.client.gui.terminal;

import com.mojang.blaze3d.font.GlyphInfo;
import com.mojang.blaze3d.font.GlyphProvider;
import com.mojang.blaze3d.font.SheetGlyphInfo;
import com.mojang.blaze3d.platform.NativeImage;
import it.unimi.dsi.fastutil.ints.IntSet;
import it.unimi.dsi.fastutil.ints.IntSets;
import net.minecraft.client.gui.font.glyphs.BakedGlyph;
import net.minecraft.client.gui.font.glyphs.EmptyGlyph;

import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.font.FontRenderContext;
import java.awt.font.GlyphVector;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferByte;
import java.util.function.Function;

/** Only newly used glyphs are rasterized. Baking, caching, upload target and teardown belong to vanilla FontSet. */
public final class ChaosSystemGlyphs implements GlyphProvider {
    private static class RasterContext {
        static final FontRenderContext FRC = new FontRenderContext(null,true,true);
    }
    private static final int S = ChaosSystemFace.SCALE;
    @Override public IntSet getSupportedGlyphs() { return IntSets.EMPTY_SET; } // no global preload or obfuscated candidates
    @Override public GlyphInfo getGlyph(int cp) {
        Font f = ChaosSystemFace.current();
        if (f == null || !Character.isValidCodePoint(cp)) return null;
        try {
            return f.canDisplay(cp) ? fromFont(f,cp) : null;
        } catch (RuntimeException | LinkageError | InternalError | java.awt.AWTError unavailable) {
            ChaosSystemFace.disable();
            return null;
        }
    }

    private static GlyphInfo fromFont(Font f,int cp) {
        var vector = vector(f,cp);
        var bounds = vector.getPixelBounds(RasterContext.FRC, 0, 0);
        float advance = (float)vector.getGlyphPosition(vector.getNumGlyphs()).getX() / S;
        return new GlyphInfo() {
            @Override public float getAdvance() { return advance; }
            @Override public BakedGlyph bake(Function<SheetGlyphInfo,BakedGlyph> stitch) {
                if (bounds.isEmpty()) return EmptyGlyph.INSTANCE;
                return stitch.apply(new SheetGlyphInfo() {
                    @Override public float getOversample() { return S; }
                    @Override public int getPixelWidth() { return bounds.width; }
                    @Override public int getPixelHeight() { return bounds.height; }
                    @Override public boolean isColored() { return false; }
                    @Override public float getBearingX() { return (float)bounds.x/S; }
                    // Vanilla subtracts 3 GU at draw time; align the baseline to the 8-GU text baseline.
                    @Override public float getBearingY() { return 11f+(float)bounds.y/S; }
                    @Override public void upload(int x, int y) {
                        byte[] mask;
                        try { mask=coverage(vector(f,cp),bounds); }
                        catch (RuntimeException | LinkageError | InternalError | java.awt.AWTError unavailable) {
                            // Next layout resolves the original text through the regular game face.
                            ChaosSystemFace.disable(); return;
                        }
                        var image = new NativeImage(NativeImage.Format.LUMINANCE,bounds.width,bounds.height,false);
                        try {
                            for(int j=0;j<bounds.height;j++) for(int i=0;i<bounds.width;i++)
                                image.setPixelLuminance(i,j,mask[j*bounds.width+i]);
                            // Transfer ownership to vanilla, including its queued render-thread upload.
                            image.upload(0,x,y,0,0,bounds.width,bounds.height,false,true);
                            ChaosSystemFace.uploaded(f);
                        } catch (RuntimeException | Error failed) {
                            image.close();
                            throw failed;
                        }
                    }
                });
            }
        };
    }

    static GlyphVector vector(Font f,int cp) {
        char[] chars=Character.toChars(cp);
        return f.layoutGlyphVector(RasterContext.FRC,chars,0,chars.length,Font.LAYOUT_LEFT_TO_RIGHT);
    }

    static byte[] coverage(GlyphVector v, Rectangle r) {
        var image=new BufferedImage(r.width,r.height,BufferedImage.TYPE_BYTE_GRAY);
        var g=image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING,RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS,RenderingHints.VALUE_FRACTIONALMETRICS_ON);
            g.setColor(Color.WHITE);
            g.drawGlyphVector(v,-r.x,-r.y);
        } finally { g.dispose(); }
        return ((DataBufferByte)image.getRaster().getDataBuffer()).getData();
    }
}
