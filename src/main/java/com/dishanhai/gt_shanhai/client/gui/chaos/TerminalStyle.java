package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import net.minecraft.client.gui.GuiGraphics;

final class TerminalStyle {
    static final int LINE = 0x4ca7a7ab;
    static final int TEXT = 0xfff5f5f7, MUTED = 0xffbdbdc1, ACCENT = 0xffededf1, OK = 0xffdedee1, WARN = 0xffffc680, FAIL = 0xffffa099;
    static final int HOVER = 0x66818186, SELECT = 0x504b4b51;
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
    /** Severity of actual operator evidence, not a guessed fault derived from a zero or absent packet. */
    static int evidenceSeverity(String evidence){
        return switch(evidence){
            case "fault" -> 2;
            case "link","stale","structure","offline","protect","partial","supply" -> 1;
            default -> 0;
        };
    }
    static int evidenceColor(String evidence,String state){
        int severity=evidenceSeverity(evidence);
        if(severity>0)return severity==2?FAIL:WARN;
        return switch(evidence){case "unknown","disabled","stopping"->MUTED;default->status(state);};
    }
    /** Pixel-exact, resolution-independent vector segment. Used for charts and topology as well as glyphs. */
    static void line(GuiGraphics g,int x,int y,int x2,int y2,int color){
        var pose=g.pose(); float dx=x2-x,dy=y2-y;pose.pushPose();
        try{pose.translate(x+.5,y+.5,0);pose.mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.atan2(dy,dx)));g.fill(0,0,Math.max(1,(int)Math.ceil(Math.hypot(dx,dy))),1,color);}finally{pose.popPose();}
    }
}
