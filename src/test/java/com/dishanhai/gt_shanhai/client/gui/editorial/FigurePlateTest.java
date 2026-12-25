package com.dishanhai.gt_shanhai.client.gui.editorial;

import org.junit.jupiter.api.Test;
import com.dishanhai.sh_common_lib.api.client.announcement.AnnouncementCatalog;
import com.dishanhai.sh_common_lib.api.ulk.markdown.Markdown;
import com.dishanhai.sh_common_lib.api.ulk.markdown.MarkdownDocument.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

class FigurePlateTest {
    static final Path ROOT=Path.of("src/main/resources/assets/gt_shanhai");
    static final String MIN="{\"schema\":1,\"layers\":[{\"still\":\"v5/ink.png\"}]}";
    static FigurePlate plate(){return FigurePlate.parse(MIN);}
    @Test void onlyCompleteOptInMarkersChangeProse(){
        assertNull(FigurePlate.marker("ordinary announcement"));assertNull(FigurePlate.marker("{{figure:x}}"));
        assertNull(FigurePlate.marker("{{figure:../x}} Caption"));assertNull(FigurePlate.marker("{{figure:x@network}} Caption"));
        var m=FigurePlate.marker("{{figure:x@left}}  色层 · Reading");assertEquals("x",m.id());assertEquals("色层 · Reading",m.caption());assertEquals(FigurePlate.Placement.LEFT,m.override());
    }
    @Test void boundedPresetsAndLocalNamesOnly() {
        for(String bad:List.of("https://a/ink.png","a/../ink.png","javascript:noop","a/evil.webm","/tmp/ink.png","a%2fb.png"))
            assertThrows(RuntimeException.class,()->FigurePlate.parse(MIN.replace("v5/ink.png",bad)));
        for(String t:List.of("p.svg","folder/p.jpg","folder/p.jpeg")) assertDoesNotThrow(()->FigurePlate.parse(MIN.replace("v5/ink.png",t)));
        assertThrows(RuntimeException.class,()->FigurePlate.parse(MIN.replace("\"schema\":1","\"schema\":2")));
        assertThrows(RuntimeException.class,()->FigurePlate.parse(MIN.replace("\"schema\":1","\"schema\":1,\"side\":1.5")));
        assertThrows(RuntimeException.class,()->FigurePlate.parse(MIN.replace("\"layers\"","\"placement\":\"eval\",\"layers\"")));
    }
    @Test void placementStackScrollAndContrast() {
        for(var place:FigurePlate.Placement.values())for(int w=1;w<960;w++)for(boolean hc:List.of(false,true)){
            var b=plate().compose(43,97,w,hc,place);
            assertTrue(b.x()>=43 && b.x()+b.width()<=43+w);
            assertTrue(b.width()>0 && b.height()<=172 && b.textLeft()+b.textRight()<w);
            if(w<224||hc){assertEquals(0,b.textLeft()+b.textRight());assertTrue(b.before()>=b.height());assertFalse(b.underprint());}
            if(w>=224&&!hc&&place==FigurePlate.Placement.LEFT)assertTrue(b.textLeft()>b.width());
            assertFalse(b.visible(0,95));assertTrue(b.visible(97,1));assertFalse(b.visible(b.y()+b.height(),40));
        }
    }
    @Test void editableFiguresMatchAllPackedBilingualCaptionsAndAtlasBounds() throws Exception{
        var notes = new AnnouncementCatalog(Path.of("config/gt_shanhai/changelog")).documents().stream()
                .filter(doc -> doc.version().equals("5.0.0")).findFirst().orElseThrow();
        for (boolean english : List.of(false, true)) {
            var body = Markdown.parse(notes.body(english));
            String visible = body.plainText();
            assertFalse(visible.contains("{{figure:"));
            assertFalse(visible.contains("gtsh-figure-"));
            var captions = FigureCaption.index(body.blocks());
            assertEquals(3, captions.size());
            assertEquals(List.of("millennium_shell", "order_trace", "asteria_rings"),
                    body.blocks().stream().filter(captions::containsKey).map(b -> captions.get(b).id()).toList());
            for (var caption : captions.values()) {
                String text = caption.text().content().plainText();
                assertFalse(text.isBlank());
                assertTrue(visible.contains(text));
            }
        }
        for(String id:List.of("millennium_shell","order_trace","asteria_rings")){
            var p=FigurePlate.parse(Files.readString(ROOT.resolve("editorial/figures/"+id+".json")));
            assertEquals(3,p.labels().size());assertFalse(p.altZh().isEmpty());assertFalse(p.altEn().isEmpty());
            for(var label:p.labels()){assertFalse(label.zh().isEmpty());assertFalse(label.en().isEmpty());assertTrue(label.x()>=0 && label.x()<=1);}
            for(var l:p.layers()){
                var dir=ROOT.resolve("textures/editorial");assertEquals(l.frames()-1,FigurePlate.frame(0,l,true));assertEquals(0,FigurePlate.frame(0,l,false));
                assertEquals(15,FigurePlate.frame(999999,l,false));
                var im=EditorialAssets.decode(Files.readAllBytes(dir.resolve(l.still())),new EditorialAssets.Image(l.still(),p.width(),p.height()));
                var at=EditorialAssets.decode(Files.readAllBytes(dir.resolve(l.atlas())),new EditorialAssets.Image(l.atlas(),p.width()*l.columns(),p.height()*4));
                int moving=0;for(int y=0;y<im.getHeight();y+=3)for(int x=0;x<im.getWidth();x+=3){
                    assertEquals(im.getRGB(x,y),at.getRGB(p.width()*3+x,p.height()*3+y));
                    if(at.getRGB(x,y)!=at.getRGB(p.width()*2+x,p.height()*2+y))moving++;
                }assertTrue(moving>10);
            }
        }
    }
    @Test void legacyFigureKeepsTheCaptionAndItsFormatting() {
        var blocks = Markdown.parse("""
                {{figure:millennium_shell}} 嵌套球壳 · 剖面示意
                {{figure:order_trace@left}} **Accepted** [details](https://example.com/)
                """).blocks();
        var captions = FigureCaption.index(blocks);
        assertEquals(2, captions.size());
        var shell = captions.get(blocks.getFirst());
        assertEquals("millennium_shell", shell.id());
        assertEquals("嵌套球壳 · 剖面示意", shell.text().content().plainText());
        var order = captions.get(blocks.get(1));
        assertEquals(FigurePlate.Placement.LEFT, order.placement());
        var text = order.text().content();
        assertEquals("Accepted details", text.plainText());
        assertTrue(text.spans().getFirst().formats().contains(Format.BOLD));
        assertNotNull(text.spans().getLast().link());
    }

    @Test void anchorOnlyBindsTheAdjacentParagraphAndNeverARepeatedLineOrExample() {
        var blocks = Markdown.parse("""
                <a id="gtsh-figure-missing"></a>
                Caption
                Caption
                <a id="gtsh-figure-unrelated"></a>

                After blank
                `{{figure:x}} literal`
                ~~~
                {{figure:y}} fenced
                ~~~
                <details>
                <summary>More</summary>
                <a id="gtsh-figure-order_trace"></a>
                Caption
                </details>
                """).blocks();
        var captions = FigureCaption.index(blocks);
        assertEquals(2, captions.size());
        assertEquals("missing", captions.get(blocks.get(1)).id());
        assertFalse(captions.containsKey(blocks.get(2)));
        assertTrue(captions.values().stream().anyMatch(c -> c.id().equals("order_trace")));
    }

    @Test void onlySelfContainedVectorShapes() throws Exception {
        String header="<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 32 32'>",end="</svg>";
        var vector=(header+"<path fill='#ff7823' d='M0 0L20 0L20 20Z'/>"+end).getBytes(StandardCharsets.UTF_8);
        var v=EditorialAssets.decode(vector,new EditorialAssets.Image("demo.svg",32,32));assertNotEquals(0,v.getRGB(15,4)>>>24);
        for(String tag:List.of("<script/>","<image/>","<use/>","<foreignObject/>","<g onclick='x'/>","<path fill='url(foo)'/>"))
            assertThrows(IOException.class,()->EditorialSvg.validate((header+tag+end).getBytes()));
        assertThrows(IOException.class,()->EditorialSvg.validate(("<!DOCTYPE svg>"+header+end).getBytes()));
        assertThrows(IOException.class,()->EditorialAssets.bytes(new ByteArrayInputStream(new byte[17]),16));
        assertThrows(IOException.class,()->EditorialAssets.decode(new byte[]{0,0,0},new EditorialAssets.Image("missing.jpg",16,16)));
    }
}
