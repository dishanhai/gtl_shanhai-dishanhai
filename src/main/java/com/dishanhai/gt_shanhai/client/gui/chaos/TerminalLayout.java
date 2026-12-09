package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalViewport;

/** Shared input and paint geometry. Only currently visible Toasts and the optional inspector reserve space. */
record TerminalLayout(TerminalViewport metrics,int pad,int headRight,int top,int bottom,boolean full) {
    static TerminalLayout of(int width,int height,boolean full,SceneRect toast) {
        var metrics = new TerminalViewport(width, height);
        int pad = metrics.margin(), edge = toast.h()>0 ? Math.min(width-pad,toast.x()-pad) : width-pad;
        return new TerminalLayout(metrics,pad,edge,full?3:pad+metrics.units(metrics.compact()?30:34),height-pad-metrics.dockActionHeight()-8,full);
    }
    int width(){return metrics.width();}
    int height(){return metrics.height();}
    int content(){return full?0:pad;}
    int right(){return full?width():width()-pad;}
    int dockY(){return bottom+8;}
    SceneRect moduleTrigger(int idealWidth,SceneRect toast) {
        int x=pad-3, y=x, h=metrics.units(29), w=Math.min(idealWidth,headRight-x);
        if(w<36 && toast.h()>y){
            y=toast.h()+2;h=Math.min(h,dockY()-y-2);w=Math.min(idealWidth,width()-2*x);
            if(h<metrics.actionHeight())return TerminalToastArea.EMPTY;
        }
        return new SceneRect(x,y,Math.max(1,w),h);
    }
    SceneRect modulePicker(SceneRect toast, boolean overview){
        int y = top + (overview ? 58 : 5);
        if (bottom - y < 89) y = Math.max(top + 4, bottom - 89);
        int end = bottom - 3, room = rightAt(y, toast) - pad;
        if (room < 76 && toast.h() > y) {
            // A full-width native toast can leave only a short strip. Flow across it.
            y = toast.h() + 3; end = height() - pad; room = right() - pad;
        }
        int w = Math.min(metrics.units(268), room), h = Math.min(metrics.units(114), end - y);
        return w < 46 || h < 26 ? TerminalToastArea.EMPTY : new SceneRect(pad,y,w,h);
    }
    int moduleColumns(SceneRect menu) { return menu.h()<68 && menu.w()>=108 ? 4 : 2; }
    SceneRect moduleSlot(SceneRect menu,int index){
        if(menu.w()==0)return TerminalToastArea.EMPTY;
        int columns=moduleColumns(menu), inset=columns==4?3:4, row=(menu.h()-2*inset)/(8/columns), cell=(menu.w()-8)/columns;
        return new SceneRect(menu.x()+4+index%columns*cell,menu.y()+inset+index/columns*row,cell-1,row-1);
    }
    record SceneRect(int x,int y,int w,int h) {
        float clipCenterX(int screenWidth){return (2*x+w)/(float)screenWidth-1;}
        boolean intersects(int bx,int by,int bw,int bh){return w>0 && h>0 && x<bx+bw && bx<x+w && y<by+bh && by<y+h;}
        boolean contains(double px,double py){return px>=x&&py>=y&&px<x+w&&py<y+h;}
    }
    private int rightAt(int y,SceneRect toast){return toast.h()>y?Math.min(right(),toast.x()-pad):right();}
    SceneRect workspace(int y,SceneRect drawer,SceneRect toast) {
        int edge=rightAt(y,toast),left=content();
        if(drawer.h()>0&&!metrics.compact())edge=Math.min(edge,drawer.x()-metrics.gap());
        return new SceneRect(left,y,Math.max(1,edge-left),Math.max(1,bottom-y));
    }
    SceneRect structureRect(SceneRect work,boolean overview) {
        int header = overview ? 18 : 2;
        int footer = overview && work.h() >= 112 ? 31 : 15;
        return new SceneRect(work.x()+2,work.y()+header,Math.max(1,work.w()-4),Math.max(1,work.h()-header-footer));
    }
    SceneRect inspector(int naturalWidth,int naturalHeight,int controlsBottom,SceneRect toast) {
        int top=Math.max(controlsBottom,toast.h()>controlsBottom?toast.h()+4:controlsBottom),h=Math.min(naturalHeight,bottom-top);
        if(h<59)return TerminalToastArea.EMPTY;
        if(metrics.compact())return new SceneRect(pad,top,width()-2*pad,h);
        return new SceneRect(width()-pad-naturalWidth,top,naturalWidth,h);
    }
    record CommandBand(int x,int width,int primary,int direct,int more,int detail) {}
    CommandBand commands(int mainLabel,int directLabel,int toolsLabel,int detailLabel,SceneRect toast) {
        int available=Math.max(1,rightAt(dockY(),toast)-pad);
        boolean compact=metrics.compact(),tools=toolsLabel>=0;
        int more=tools?(compact?26:Math.clamp(toolsLabel+metrics.units(26),metrics.units(44),metrics.units(84))):0,detail=compact?52:metrics.units(82),primary=compact?104:Math.clamp(mainLabel+metrics.units(30),metrics.units(144),metrics.units(170));
        int direct=directLabel==0?0:compact?54:Math.clamp(directLabel+metrics.units(24),metrics.units(80),metrics.units(145));
        int gaps=tools?8:4;
        if(available<primary+more+detail+gaps){more=tools?20:0;detail=20;}
        primary=Math.min(primary,Math.max(1,available-more-detail-gaps));
        if(available<primary+direct+more+detail+gaps+4)direct=0;
        return new CommandBand(pad,available,primary,direct,more,detail);
    }
    SceneRect confirmation(CommandBand band, int desiredWidth, SceneRect toast) {
        int y = dockY() - metrics.units(60);
        // Prefer the full-width strip below an actual Toast if it still fits the prompt and action row.
        if (toast.h() > y && rightAt(y,toast)-pad < desiredWidth
                && dockY()-toast.h()-7 >= metrics.actionHeight()+18) y = toast.h();
        int edge = rightAt(y, toast);
        int w = Math.min(desiredWidth, Math.max(1, edge - pad));
        int x = Math.max(pad, Math.min(band.x(), edge - w));
        return new SceneRect(x, y, w, dockY() - y - 7);
    }
    int paletteColumns(int w){return height()<200&&w>=91?3:w<151?1:2;}
    SceneRect palette(int count,SceneRect toast,CommandBand band){
        if(count==0)return TerminalToastArea.EMPTY;
        int step=metrics.actionHeight()+1;
        int y=bottom-8-step*count-3;
        int right=rightAt(y,toast),x=pad,w=Math.min(metrics.units(202),Math.max(1,right-x));
        int cols=paletteColumns(w),h=8+step*((count+cols-1)/cols);
        // Width being conservative permits the entire menu to remain valid if a tall Toast is visible.
        return new SceneRect(Math.max(x,Math.min(band.x()+band.primary()+metrics.gap(),right-w)),bottom-h-3,w,h);
    }
}
