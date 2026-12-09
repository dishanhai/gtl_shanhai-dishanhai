package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import net.minecraft.client.gui.GuiGraphics;

final class TerminalStyle {
    static final int LINE=0x59798499;
    static final int TEXT=0xfff2f5fb,MUTED=0xffa9b6c8,ACCENT=0xffdce7f6,OK=0xffc8d8e6,WARN=0xffffc680,FAIL=0xffffa099;
    static final int HOVER=0xaa39465b,SELECT=0x94424f63;
    final boolean reduced,low,highContrast;
    final int accent;
    TerminalStyle(){
        var scope=ShBetterUiApi.themes().global();
        var preferences=UiPreferences.configured().withTheme(scope);
        highContrast=preferences.highContrast();
        reduced=preferences.reducedMotion();low=scope.preferences().lowPerformance();
        accent=ACCENT;
    }
    static int status(String state){
        return switch(state){
            case "fault"->FAIL;
            case "local_offline","protected","shutdown","unformed"->WARN;
            case "stable"->OK;
            case "limit","high"->0xffc7b4df; // confirmed high load, not a fault
            case "initializing","confinement","extraction","dyson_sync","causal_sync","computation_sync","expansion_sync","cluster_sync","formed"->ACCENT;
            default->MUTED;
        };
    }
    /** Pixel-exact, resolution-independent vector segment. Used for charts and topology as well as glyphs. */
    static void line(GuiGraphics g,int x,int y,int x2,int y2,int color){
        var pose=g.pose(); float dx=x2-x,dy=y2-y;pose.pushPose();
        try{pose.translate(x+.5,y+.5,0);pose.mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.atan2(dy,dx)));g.fill(0,0,Math.max(1,(int)Math.ceil(Math.hypot(dx,dy))),1,color);}finally{pose.popPose();}
    }
}
