package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.integration.jei.RecipeButtonSvgMesh;
import java.util.HashSet;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

final class SpatialGeometryTest {
    @Test void visibleToastStackHasIndependentReadableControlsAndInspector(){
        for(int slots:new int[]{2,3,5})for(int[] dim:new int[][]{{320,180},{320,240},{384,256},{480,360},{720,450}}){
            int w=dim[0],h=dim[1];var layout=TerminalLayout.of(w,h,false,false);
            var toast=new TerminalLayout.SceneRect(w-160,0,160,slots*32);
            int y=layout.top()+22,buttonW=Math.min(160,layout.actionRoom(y,toast));
            assertTrue(buttonW>=60);assertTrue(y>=toast.h()||layout.content()+buttonW<=toast.x());
            var area=layout.inspector(layout.side()>0?layout.side():Math.min(170,w/2),y+22,w<590,toast);
            var work=layout.workspace(y+22,area,toast);
            assertTrue(area.h()==0||area.y()>=toast.h()||area.x()+area.w()<=toast.x());
            if(area.h()>0){assertTrue(area.h()>=36);assertTrue(area.x()>=layout.content());assertTrue(work.x()+work.w()<=area.x());}
            if(toast.h()>work.y())assertTrue(work.x()+work.w()<=toast.x());
        }
        var t=new TerminalTelemetry();t.sampled=100;t.serverTick=119;t.receipt=50;
        assertEquals(60,TerminalTelemetry.nextInterval(40));assertTrue(t.fresh(50+60*50+750));
        assertFalse(t.fresh(50+60*50+1100));
    }
    @Test void fullscreenProjectionFollowsRealToastSafeAreaAndReturnsToOriginalCentre(){
        var l=TerminalLayout.of(320,240,false,true);var clear=new TerminalLayout.SceneRect(0,0,0,0);
        var toast=new TerminalLayout.SceneRect(160,0,160,160);
        assertEquals(0f,l.workspace(83,clear,clear).clipCenterX(320));
        var safe=l.workspace(83,clear,toast);
        float centre=(safe.clipCenterX(320)+1)*160;
        assertEquals(77.5f,centre);
        assertTrue(centre-25>=safe.x()&&centre+25<toast.x()); // 25px representative rim; native fixture checks the real projected rim
    }
    @Test void shellAndBottomDockDoNotCoverEachOtherAcrossScales(){
        for(int w:new int[]{268,320,384,480,535,589,590,720,960})for(int h:new int[]{160,200,240,360,450,640}){
            for(boolean compact:new boolean[]{false,true}){var l=TerminalLayout.of(w,h,compact,false);
                assertTrue(l.navY()+l.navHeight()<=l.dockY());assertTrue(l.content()>=l.pad()+l.nav());
                assertTrue(l.dockY()+18<=h);assertTrue(l.innerWidth()>=215);
                if(l.side()>0)assertTrue(l.right()<w-l.side());}
            var fs=TerminalLayout.of(w,h,false,true);assertEquals(0,fs.content());assertEquals(w,fs.right());
        }
    }
    @Test void closingWideInspectorActuallyReturnsSpaceToTheSubject(){
        for(int width:new int[]{590,720,960}){var opened=TerminalLayout.of(width,450,false,false);
            var closed=TerminalLayout.of(width,450,false,false,true);
            assertEquals(0,closed.side());assertTrue(closed.innerWidth()-opened.innerWidth()>=opened.side());
        }
    }
    @Test void everyNativeDockAndRailGlyphUsesAnIndividualIconNotAnAtlas(){
        for(var name:new String[]{"workbench_panels","overview","locate","diagnostic","archive"})
            assertFalse(RecipeButtonSvgMesh.loadResource("/assets/gt_shanhai/textures/gui/star_lifter/"+name+".svg").quads().isEmpty(),name);
    }
    @Test void nativeToastIsClearAndOverlayDrawerCannotConsumeActionRow(){
        for(int w:new int[]{268,320,384,480,535,589,590,720,960})
            for(int h:new int[]{160,180,240,360,450}){
                var layout=TerminalLayout.of(w,h,false,false);
                assertTrue(layout.pad()+layout.identityWidth()<=w-160);
                int actionBottom=layout.top()+22+17;
                assertTrue(layout.drawerY(true,actionBottom)>actionBottom);
                assertTrue(layout.drawerY(false,actionBottom)<=actionBottom);
            }
    }
    @Test void modelProjectionAndPickingRemainInsideTheUnoccludedWorkArea(){
        for(int w:new int[]{268,320,384,480,535,589,590,720,960})
            for(int h:new int[]{160,180,240,360,450}){
                var l=TerminalLayout.of(w,h,false,false);int controls=l.top()+44;
                for(boolean overview:new boolean[]{true,false})for(boolean drawer:new boolean[]{true,false}){
                    var empty=new TerminalLayout.SceneRect(0,0,0,0);
                    var aside=drawer?l.inspector(Math.min(170,Math.max(116,w/2)),controls,true,empty):empty;
                    var work=l.workspace(controls,aside,empty);var view=l.structureRect(work,overview);
                    assertTrue(view.x()>=l.content()&&view.y()>controls);
                    assertTrue(view.x()+view.w()<=l.right()&&view.y()+view.h()<=l.bottom());
                    assertFalse(view.contains(view.x()+2,controls-3));assertFalse(view.contains(view.x()+2,l.dockY()));
                    if(drawer&&aside.h()>0)assertTrue(view.x()+view.w()<=aside.x());
                }
            }
    }
    @Test void fiveNativeToastsPreserveMainWorkAndRestoreTheRequestedDrawerAfterExpiry(){
        var l=TerminalLayout.of(320,240,false,false);
        var five=new TerminalLayout.SceneRect(160,0,160,160);var clear=new TerminalLayout.SceneRect(0,0,0,0);
        var tmp=l.inspector(160,83,true,five);assertEquals(0,tmp.h()); // requested, temporarily suspended
        var work=l.workspace(83,tmp,five);var view=l.structureRect(work,true);
        assertTrue(view.w()>=100&&view.h()>=60);assertTrue(view.x()>=l.content());assertTrue(view.x()+view.w()<five.x());
        var back=l.inspector(160,83,true,clear);assertTrue(back.w()>=140&&back.h()>100);
        assertTrue(l.workspace(83,back,clear).w()>=100);assertTrue(back.x()>l.nav()+l.pad());
    }
    @Test void opticalRadiusMatchesProjectedSphereAndNeverUsesAQuarterScreenCap(){
        double focal=450/(2*Math.tan(Math.toRadians(28)));
        int far=com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,49,2.62,focal);
        int close=com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,4.6,2.62,focal);
        assertEquals((int)Math.ceil(focal*2.62/Math.sqrt(49.*49-2.62*2.62)),far);
        assertTrue(close>225);assertTrue(com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(1,4.6,2.62,focal)>close);
        assertTrue(com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport.opticalExtent(0,2,2.62,focal)>450);
    }
    @Test void nineUniqueArtworkMeshesParseWithProductionTessellator(){
        var signatures=new HashSet<>();
        for(var id:new String[]{"identity","overview","universe","cluster","orbit","resources","schedule","diagnostics","archive"}){
            var icon=RecipeButtonSvgMesh.loadResource("/assets/gt_shanhai/textures/gui/chaos_terminal/"+id+".svg");
            assertFalse(icon.quads().isEmpty(),id);assertTrue(signatures.add(icon.quads()),id);
        }
    }
}
