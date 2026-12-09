package com.dishanhai.gt_shanhai.client.gui.chaos;

/** Shared input and paint geometry. Only currently visible Toasts and the optional inspector reserve space. */
record TerminalLayout(int width,int height,int pad,int headRight,int top,int bottom,boolean full) {
    static TerminalLayout of(int width,int height,boolean full,SceneRect toast) {
        int pad=width>=535?12:7,edge=toast.h()>0?Math.min(width-pad,toast.x()-pad):width-pad;
        return new TerminalLayout(width,height,pad,edge,full?3:pad+31,height-29,full);
    }
    int content(){return full?0:pad;}
    int right(){return full?width:width-pad;}
    int dockY(){return bottom+4;}
    SceneRect modulePicker(SceneRect toast, boolean overview){
        int y = top + (overview ? 58 : 5);
        if (bottom - y < 89) y = Math.max(top + 4, bottom - 89);
        int w = Math.min(268, Math.max(1, rightAt(y, toast) - pad));
        return new SceneRect(pad, y, w, Math.min(114, bottom - y - 3));
    }
    SceneRect moduleSlot(SceneRect menu,int index){
        int row=(menu.h()-10)/4,cell=(menu.w()-10)/2;
        return new SceneRect(menu.x()+5+index%2*cell,menu.y()+5+index/2*row,cell-2,row-2);
    }
    record SceneRect(int x,int y,int w,int h) {
        float clipCenterX(int screenWidth){return (2*x+w)/(float)screenWidth-1;}
        boolean contains(double px,double py){return px>=x&&py>=y&&px<x+w&&py<y+h;}
    }
    private int rightAt(int y,SceneRect toast){return toast.h()>y?Math.min(right(),toast.x()-pad):right();}
    SceneRect workspace(int y,SceneRect drawer,SceneRect toast) {
        int edge=rightAt(y,toast),left=content();
        if(drawer.h()>0)edge=Math.min(edge,drawer.x()-8);
        return new SceneRect(left,y,Math.max(1,edge-left),Math.max(1,bottom-y));
    }
    SceneRect structureRect(SceneRect work,boolean overview) {
        int header = overview ? 18 : 2;
        int footer = overview && work.h() >= 112 ? 31 : 15;
        return new SceneRect(work.x()+2,work.y()+header,Math.max(1,work.w()-4),Math.max(1,work.h()-header-footer));
    }
    SceneRect inspector(int naturalWidth,int naturalHeight,int controlsBottom,SceneRect toast) {
        int x=width-pad-naturalWidth,top=Math.max(controlsBottom,toast.h()>controlsBottom?toast.h()+4:controlsBottom);
        int h=Math.min(naturalHeight,bottom-top-4);
        return h<59?TerminalToastArea.EMPTY:new SceneRect(x,top,naturalWidth,h);
    }
    record CommandBand(int x,int width,int primary,int direct,int more,int detail) {}
    CommandBand commands(int mainLabel,int directLabel,boolean tools,int detailLabel,SceneRect toast) {
        int available=Math.max(1,rightAt(dockY(),toast)-pad);
        int more=tools?48:0,detail=Math.clamp(detailLabel+23,45,73),primary=Math.clamp(mainLabel+30,68,150);
        int direct=directLabel==0?0:Math.clamp(directLabel+31,57,145);
        int gaps=tools?8:4;
        if(available<primary+more+detail+gaps){more=tools?20:0;detail=20;}
        primary=Math.min(primary,Math.max(1,available-more-detail-gaps));
        if(available<primary+direct+more+detail+gaps+4)direct=0;
        int total=primary+direct+more+detail+gaps+(direct==0?0:4);
        return new CommandBand(pad+Math.max(0,available-total),total,primary,direct,more,detail);
    }
    SceneRect confirmation(CommandBand band, int desiredWidth, SceneRect toast) {
        int y = dockY() - 60;
        if (toast.h() > y && toast.h() <= y + 5) y = toast.h();
        int edge = rightAt(y, toast);
        int w = Math.min(desiredWidth, Math.max(1, edge - pad));
        int x = Math.max(pad, Math.min(band.x() + band.width() - w, edge - w));
        return new SceneRect(x, y, w, dockY() - y - 7);
    }
    int paletteColumns(int w){return height<200&&w>=91?3:w<151?1:2;}
    SceneRect palette(int count,SceneRect toast,CommandBand band){
        if(count==0)return TerminalToastArea.EMPTY;
        int y=bottom-8-19*count-3;
        int right=rightAt(y,toast),x=pad,w=Math.min(202,Math.max(1,right-x));
        int cols=paletteColumns(w),h=8+19*((count+cols-1)/cols);
        // Width being conservative permits the entire menu to remain valid if a tall Toast is visible.
        return new SceneRect(Math.max(x,Math.min(band.x()+band.width()-w,right-w)),bottom-h-3,w,h);
    }
}
