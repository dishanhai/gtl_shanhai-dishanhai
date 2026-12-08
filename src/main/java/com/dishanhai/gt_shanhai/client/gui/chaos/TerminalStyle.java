package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.sh_better_ui.client.api.ShBetterUiApi;
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences;
import com.dishanhai.sh_better_ui.theme.token.ThemeTokens;
import net.minecraft.client.gui.GuiGraphics;

final class TerminalStyle {
    static final int SPACE=0xff080e1c,SHELL=0xff0e182a,PANEL=0xa9111b2c,LINE=0x66506481,
            TEXT=0xffedf4ff,MUTED=0xffb6c4d9,ACCENT=0xffa3bef0,OK=0xff82d8bb,WARN=0xffffca80,FAIL=0xffff969c;
    static final int ROW=18, GAP=6;
    final boolean reduced,low,highContrast;
    final int accent;
    TerminalStyle(){
        var scope=ShBetterUiApi.themes().global();
        var preferences=UiPreferences.configured().withTheme(scope);
        highContrast=preferences.highContrast();
        reduced=preferences.reducedMotion();low=scope.preferences().lowPerformance();
        accent=ShBetterUiApi.motion().lerpColor(ACCENT,scope.resolve(ThemeTokens.ACCENT).argb(),.18f);
    }
    static int status(String state){
        return switch(state){case "fault","local_offline"->FAIL;case "protected","shutdown"->WARN;case "stable"->OK;case "limit","high"->0xffc7aaff;case "unformed","dormant",""->MUTED;default->ACCENT;};
    }
    /** Pixel-exact, resolution-independent vector segment. Used for charts and topology as well as glyphs. */
    static void line(GuiGraphics g,int x,int y,int x2,int y2,int color){
        var pose=g.pose(); float dx=x2-x,dy=y2-y;pose.pushPose();
        try{pose.translate(x+.5,y+.5,0);pose.mulPose(com.mojang.math.Axis.ZP.rotation((float)Math.atan2(dy,dx)));g.fill(0,0,Math.max(1,(int)Math.ceil(Math.hypot(dx,dy))),1,color);}finally{pose.popPose();}
    }
}
