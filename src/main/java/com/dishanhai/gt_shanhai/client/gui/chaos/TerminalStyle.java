package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.theme.token.ThemeTokens;
import net.minecraft.client.gui.GuiGraphics;

final class TerminalStyle {
    static final int SPACE=0xff0a141a,SHELL=0xff13232c,PANEL=0xe014252c,LINE=0x476e8992,
            TEXT=0xffedf5f3,MUTED=0xffadbec5,ACCENT=0xff86dfd0,OK=0xff9bd9ae,WARN=0xffffc577,FAIL=0xffff9391;
    static final int ROW=18, GAP=6;
    final boolean reduced,low,highContrast;
    final int accent;
    TerminalStyle(){
        var scope=ShBetterUiApi.themes().global();
        var preferences=UiPreferences.configured().withTheme(scope);
        highContrast=preferences.highContrast();
        reduced=preferences.reducedMotion();low=scope.preferences().lowPerformance();
        accent=ShBetterUiApi.motion().lerpColor(ACCENT,scope.resolve(ThemeTokens.ACCENT).argb(),.08f);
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
