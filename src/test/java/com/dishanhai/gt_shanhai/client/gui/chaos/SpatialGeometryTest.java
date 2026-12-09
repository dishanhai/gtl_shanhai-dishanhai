package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.integration.jei.RecipeButtonSvgMesh;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class SpatialGeometryTest {
    private static final TerminalLayout.SceneRect CLEAR=TerminalToastArea.EMPTY;
    @Test void temporaryModulePickerFitsBelowTheIdentityAndAvoidsActualToasts(){
        for(boolean overview:new boolean[]{false,true})for(int slots:new int[]{0,2,3,5})for(int w:new int[]{268,320,384,480,720}){
            var toast=slots==0?CLEAR:new TerminalLayout.SceneRect(w-160,0,160,slots*32);
            var layout=TerminalLayout.of(w,240,false,toast);
            var menu=layout.modulePicker(toast,overview);var centers=new HashSet<String>();
            for(int i=0;i<8;i++){
                var slot=layout.moduleSlot(menu,i);
                assertTrue(slot.w()>=16&&slot.h()>=16);
                assertTrue(slot.x()+slot.w()<=menu.x()+menu.w());
                assertTrue(slot.y()>=toast.h()||slot.x()+slot.w()<=toast.x());
                assertTrue(centers.add(slot.x()+":"+slot.y()));
                assertTrue(slot.y()+slot.h()<layout.dockY());
            }
            if(slots==0)assertEquals(w-layout.pad(),layout.headRight());
        }
        var t=new TerminalTelemetry();t.sampled=100;t.serverTick=119;t.receipt=50;
        assertEquals(60,TerminalTelemetry.nextInterval(40));assertTrue(t.fresh(50+60*50+750));
        assertFalse(t.fresh(50+60*50+1100));
    }
    @Test void fullscreenProjectionFollowsRealToastSafeAreaAndReturnsToOriginalCentre(){
        var l=TerminalLayout.of(320,240,true,CLEAR);
        var toast=new TerminalLayout.SceneRect(160,0,160,160);
        assertEquals(0f,l.workspace(3,CLEAR,CLEAR).clipCenterX(320));
        var safe=l.workspace(3,CLEAR,toast);
        float centre=(safe.clipCenterX(320)+1)*160;
        assertEquals((160-l.pad())/2f,centre);
        assertTrue(centre-25>=safe.x()&&centre+25<toast.x()); // Native fixture checks the actual projected rim.
    }
    @Test void onlyAnExplicitContextTrayReservesWorkspaceWidth(){
        for(int width:new int[]{320,590,720,960}){
            var l=TerminalLayout.of(width,450,false,CLEAR);
            var closed=l.workspace(l.top(),CLEAR,CLEAR);
            assertEquals(width-2*l.pad(),closed.w());
            var tray=l.inspector(136,184,l.top(),CLEAR);
            var open=l.workspace(l.top(),tray,CLEAR);
            if(l.metrics().compact()){assertEquals(closed,open);assertEquals(closed.w(),tray.w());}
            else{assertEquals(tray.x()-l.metrics().gap(),open.x()+open.w());assertTrue(closed.w()-open.w()>=tray.w());}
            assertTrue(tray.y()+tray.h()<l.dockY());
        }
    }
    @Test void everyProductionControlReferencesBothALoadableAtlasAndAParseableStandaloneFallback(){
        assertAll(java.util.Arrays.stream(SpatialChrome.Glyph.values()).map(icon -> () -> {
            assertNotNull(getClass().getResource("/assets/gt_shanhai/textures/gui/ultimate_terminal/"+icon.atlas+".svg"),icon.name());
            assertFalse(RecipeButtonSvgMesh.loadResource(icon.fallback).quads().isEmpty(),icon.name());
        }));
    }
    @Test void modelProjectionAndPickingStayWithinTheUnoccludedCanvas(){
        for(int w:new int[]{268,320,384,480,535,589,590,720,960})
            for(int h:new int[]{160,180,240,360,450}){
                var l=TerminalLayout.of(w,h,false,CLEAR);
                for(boolean overview:new boolean[]{true,false})for(boolean drawer:new boolean[]{true,false}){
                    var aside=drawer?l.inspector(Math.min(188,Math.max(116,w/2)),184,l.top(),CLEAR):CLEAR;
                    var work=l.workspace(l.top(),aside,CLEAR);var view=l.structureRect(work,overview);
                    assertTrue(view.x()>=l.content()&&view.y()>l.top());
                    assertTrue(view.x()+view.w()<=l.right()&&view.y()+view.h()<=l.bottom());
                    assertFalse(view.contains(view.x()+2,l.top()-3));assertFalse(view.contains(view.x()+2,l.dockY()));
                    if(aside.h()>0&&!l.metrics().compact())assertTrue(view.x()+view.w()<=aside.x());
                }
            }
    }
    @Test void fiveNativeToastsPreserveNarrowWorkspaceAndRestoreTheRequestedDrawerAfterExpiry(){
        var five=new TerminalLayout.SceneRect(160,0,160,160);
        var l=TerminalLayout.of(320,240,false,five);
        var tmp=l.inspector(145,184,l.top(),five);assertEquals(0,tmp.h());
        var work=l.workspace(l.top(),tmp,five);var view=l.structureRect(work,true);
        assertTrue(view.w()>=100&&view.h()>=60);assertTrue(view.x()+view.w()<five.x());
        l=TerminalLayout.of(320,240,false,CLEAR);
        var back=l.inspector(145,184,l.top(),CLEAR);assertEquals(320-2*l.pad(),back.w());assertTrue(back.h()>100);
        assertTrue(l.workspace(l.top(),back,CLEAR).w()>=120);
    }
    @Test void opticalRadiusMatchesProjectedSphereAndNeverUsesAQuarterScreenCap(){
        double focal=450/(2*Math.tan(Math.toRadians(28)));
        int far=com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,49,2.62,focal);
        int close=com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,4.6,2.62,focal);
        assertEquals((int)Math.ceil(focal*2.62/Math.sqrt(49.*49-2.62*2.62)),far);
        assertTrue(close>225);assertTrue(com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(1,4.6,2.62,focal)>close);
        assertTrue(com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,2,2.62,focal)>450);
    }
    @Test void actionsAndPaletteHaveIndependentUsableTargetsAcrossScales(){
        for(int w:new int[]{268,320,384,480,590,720,960})for(int h:new int[]{160,180,240,360,450})
            for(int count:new int[]{0,1,4,5})for(int occupied:new int[]{0,64,160}){
                var toast=occupied==0?CLEAR:new TerminalLayout.SceneRect(w-160,0,160,occupied);
                var l=TerminalLayout.of(w,h,false,toast);
                var cmd=l.commands(79,52,count>0?20:-1,25,toast);
                assertTrue(cmd.primary()>=24&&cmd.detail()>=20);
                assertEquals(count>0,cmd.more()>0);assertTrue(cmd.x()>=l.pad());
                assertTrue(cmd.x()+cmd.width()<=(occupied>l.dockY()?toast.x():w)-l.pad());
                if(w>=320&&occupied==0)assertTrue(cmd.direct()>=54);
                var menu=l.palette(count,toast,cmd);
                if(count==0)assertEquals(0,menu.w());else{
                    assertTrue(menu.y()+menu.h()<=l.dockY());assertTrue(menu.w()>=64);assertTrue(menu.x()>=l.content());
                    if(menu.y()<occupied)assertTrue(menu.x()+menu.w()<=toast.x());
                }
            }
    }
    @Test void shippedFoldVectorsProduceReadableAntialiasedCoverageAtRealSmallDensities() throws Exception {
        var names=new String[]{"identity","overview","universe","cluster","orbit","resources","schedule","diagnostics","archive",
                "fullscreen","exit-fullscreen","filter","refresh","inspector","start","stop"};
        var distinct=new HashSet<Integer>();
        for(String name:names)for(int side:new int[]{13,26}){
            var path="/assets/gt_shanhai/textures/gui/ultimate_terminal/chaos/"+name+".svg";
            try(var input=getClass().getResourceAsStream(path)){
                assertNotNull(input,path);
                var document=new com.github.weisj.jsvg.parser.SVGLoader().load(input,null,com.github.weisj.jsvg.parser.LoaderContext.builder().build());
                assertNotNull(document,path);
                var img=new java.awt.image.BufferedImage(side,side,java.awt.image.BufferedImage.TYPE_INT_ARGB);
                var g=img.createGraphics();try{
                    g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING,java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
                    document.render(null,g,new com.github.weisj.jsvg.view.ViewBox(0,0,side,side));
                }finally{g.dispose();}
                int[] pixels=img.getRGB(0,0,side,side,null,0,side);
                assertTrue(java.util.Arrays.stream(pixels).anyMatch(v->(v>>>24)>127),name);
                assertTrue(java.util.Arrays.stream(pixels).anyMatch(v->(v>>>24)>0&&(v>>>24)<250),name);
                if(side==26)assertTrue(distinct.add(java.util.Arrays.hashCode(pixels)),name);
            }
        }
    }
    @Test void sharedChromeScalesActionAndPaletteInNativeGuiUnits() {
        for(int[] s:new int[][]{{320,240},{427,267},{720,450},{1440,900},{1600,600},{481,271}}) {
            var l=TerminalLayout.of(s[0],s[1],false,CLEAR);
            var band=l.commands(79,52,20,25,CLEAR);
            assertTrue(l.metrics().actionHeight()>=18);
            assertTrue(l.dockY()+l.metrics().actionHeight()<=s[1]);
            var menu=l.palette(4,CLEAR,band);
            assertTrue(menu.h()>=2*l.metrics().actionHeight());
            assertTrue(menu.y()+menu.h()<l.dockY());
            assertTrue(band.x()>=0 && band.x()+band.width()<=s[0]);
            if(s[0]==1440) assertTrue(band.primary()>120);
        }
    }
    @Test void dockReservesTheMeasuredToolCaptionWhenThereIsRoom() {
        var wide=TerminalLayout.of(720,450,false,CLEAR);
        for (int label : new int[]{18,22,32}) {
            var slot=wide.commands(72,54,label,21,CLEAR);
            assertTrue(slot.more()>=label+26,"full measured caption plus glyph/insets");
        }
        assertEquals(0,wide.commands(72,0,-1,21,CLEAR).more());
        assertEquals(26,TerminalLayout.of(320,240,false,CLEAR).commands(72,54,32,21,CLEAR).more());
    }
    @Test void approvedChaosWorkspaceKeepsActionsInTheirOwnStrip(){
        var wide=TerminalLayout.of(720,450,false,CLEAR);
        var drawer=wide.inspector(wide.metrics().drawerWidth(),1000,wide.top(),new TerminalLayout.SceneRect(548,0,172,64));
        assertEquals(new TerminalLayout.SceneRect(484,68,224,332),drawer);
        assertEquals(new TerminalLayout.SceneRect(12,46,696,354),wide.workspace(wide.top(),CLEAR,CLEAR));
        assertEquals(464,wide.workspace(wide.top(),drawer,CLEAR).w());
        var small=TerminalLayout.of(320,240,false,CLEAR);
        assertEquals(new TerminalLayout.SceneRect(8,38,304,160),small.workspace(small.top(),CLEAR,CLEAR));
        assertEquals(104,small.commands(55,30,20,30,CLEAR).primary());
        assertEquals(26,small.metrics().dockActionHeight());
        assertEquals(206,small.dockY());
    }
    @Test void fullWidthNativeToastOnTinyPhysicalWindowUsesTwoMenuRowsOrDefers() {
        var toast=new TerminalLayout.SceneRect(0,0,160,64);
        var layout=TerminalLayout.of(160,120,false,toast);
        var menu=layout.modulePicker(toast,true);
        assertEquals(4,layout.moduleColumns(menu));
        var trigger=layout.moduleTrigger(144,toast);
        assertTrue(trigger.h()>=18 && trigger.y()>=64 && trigger.y()+trigger.h()<layout.dockY());
        assertTrue(menu.intersects(trigger.x(),trigger.y(),trigger.w(),trigger.h()));
        for(int i=0;i<8;i++) {
            var cell=layout.moduleSlot(menu,i);
            assertTrue(cell.w()>=18 && cell.h()>=18);
            assertTrue(cell.y()>=64 && cell.x()>=0 && cell.x()+cell.w()<=160 && cell.y()+cell.h()<=120);
        }
        var blocked=new TerminalLayout.SceneRect(0,0,160,120);
        assertEquals(CLEAR,layout.modulePicker(blocked,true));
        assertEquals(CLEAR,layout.moduleSlot(CLEAR,0));
    }
    @Test void nineUniqueArtworkMeshesParseWithProductionTessellator(){
        var signatures=new HashSet<>();
        var names=java.util.stream.Stream.concat(java.util.stream.Stream.of("identity"),
                java.util.Arrays.stream(OrbitalTerminalScreen.Page.values()).map(p->p.name().toLowerCase(java.util.Locale.ROOT))).toList();
        for(var id:names){
            var icon=RecipeButtonSvgMesh.loadResource(SpatialChrome.pageMesh(id));
            assertFalse(icon.quads().isEmpty(),id);assertTrue(signatures.add(icon.quads()),id);
        }
    }
}
