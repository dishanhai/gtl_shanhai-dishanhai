package com.dishanhai.gt_shanhai.client.gui.terminal;

import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.Style;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ChaosSystemFaceTest {
    @Test void picksPlatformWithoutSilentlyUsingAnUnrelatedFace() {
        assertEquals("Microsoft YaHei",ChaosSystemFace.family("Windows 11"));
        assertEquals("PingFang SC",ChaosSystemFace.family("Mac OS X"));
        assertEquals("PingFang SC",ChaosSystemFace.family("Darwin"));
        assertNull(ChaosSystemFace.family("Linux"));
        assertNull(ChaosSystemFace.family("FreeBSD"));
        assertNull(ChaosSystemFace.resolve("GTSH definitely missing font xyz"));
        assertNull(ChaosSystemFace.resolve(null));
    }
    @Test void optionalBridgeWritesAndVerifiesJustItsOwnKeyOrRestoresIt() {
        var table = new java.util.HashMap<ResourceLocation, Object>();
        var fallback = new Object();
        var selected = new Object();
        var placeholder = new Object();
        table.put(Style.DEFAULT_FONT, fallback);
        table.put(ChaosSystemFace.ID, placeholder);
        assertFalse(ChaosModernUiFace.writeAndVerify(table, selected, () -> fallback));
        assertSame(placeholder, table.get(ChaosSystemFace.ID));
        assertThrows(IllegalStateException.class, () ->
                ChaosModernUiFace.writeAndVerify(table, selected, () -> { throw new IllegalStateException(); }));
        assertSame(placeholder, table.get(ChaosSystemFace.ID));
        assertTrue(ChaosModernUiFace.writeAndVerify(table, selected, () -> table.get(ChaosSystemFace.ID)));
        assertSame(fallback, table.get(Style.DEFAULT_FONT));
        assertSame(selected, table.get(ChaosSystemFace.ID));
        assertEquals(2, table.size());
    }
    @Test void proofMatchesNativeFaceIdentityAndKeepsTheVanillaPathSeparable() {
        var selected = new String("font");
        var binding = new ChaosModernUiFace.Binding("family", new Object(), new Object[]{selected}, "test");
        assertTrue(binding.owns(selected));
        assertFalse(binding.owns(new String("font")));
        assertFalse(binding.owns(null));
        assertFalse(ChaosModernUiFace.supports(true, true));
        assertFalse(ChaosModernUiFace.supports(false, false));
        assertTrue(ChaosModernUiFace.supports(false, true));
    }
    @Test void splitsByActualCodePointAndRetainsExplicitIconStylesAndOriginalText() {
        var icon=new ResourceLocation("test","icon");
        var raw=Component.literal("甲𠮷B").append(Component.literal("X").setStyle(Style.EMPTY.withFont(icon)));
        var styled=ChaosSystemFace.style(raw,true,cp->cp=='甲' || cp=='B');
        var faces=new ArrayList<ResourceLocation>();
        styled.visit((style,span)->{if(!span.isEmpty()) faces.add(style.getFont());return Optional.empty();},Style.EMPTY);
        assertEquals(raw.getString(),styled.getString());
        assertEquals(List.of(ChaosSystemFace.ID,Style.DEFAULT_FONT,ChaosSystemFace.ID,icon),faces);
    }
    @Test void glyphMaskUsesLocalRasterizerAndContainsActualAntialiasing() {
        var v=ChaosSystemGlyphs.vector(new Font(Font.SANS_SERIF,Font.PLAIN,30),'A');
        var r=v.getPixelBounds(v.getFontRenderContext(),0,0);
        byte[] mask=ChaosSystemGlyphs.coverage(v,r);
        int ink=0,partial=0;
        for(byte b:mask) {int a=b&255;if(a>0)ink++; if(a>0&&a<255)partial++;}
        assertEquals(r.width*r.height,mask.length);
        assertTrue(ink>0 && partial>0 && ink<mask.length);
    }
    @Test void actualPlatformEitherUsesTheExactFamilyOrReturnsDefaultWithoutGlyphPreload() {
        var chosen=ChaosSystemFace.current();
        var glyphs=new ChaosSystemGlyphs();
        assertTrue(glyphs.getSupportedGlyphs().isEmpty());
        if(chosen!=null) {
            assertEquals(ChaosSystemFace.family(System.getProperty("os.name")),chosen.getFamily(java.util.Locale.ROOT));
            var glyph=glyphs.getGlyph('星');
            assertNotNull(glyph);
            assertTrue(glyph.getAdvance()>0);
            assertNull(glyphs.getGlyph(0x10FFFF));
            System.out.println("Installed Chaos face: "+chosen.getFamily(java.util.Locale.ROOT)+"; 星 advance="+glyph.getAdvance());
        } else assertNull(glyphs.getGlyph('星'));
    }
}
