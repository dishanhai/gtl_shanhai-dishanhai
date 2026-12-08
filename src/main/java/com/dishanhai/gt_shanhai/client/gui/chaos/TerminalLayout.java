package com.dishanhai.gt_shanhai.client.gui.chaos;

/** Interactive frame geometry. Narrow windows trade the inspector for an explicit drawer. */
public record TerminalLayout(int width,int height,int nav,int side,int top,int bottom,int content,int right) {
    public static TerminalLayout of(int w,int h,boolean compact,boolean full){
        return of(w,h,compact,full,false);
    }
    public static TerminalLayout of(int w,int h,boolean compact,boolean full,boolean hideWideInspector){
        int nav=full?0:!compact&&w>=535?95:!compact&&w>=300?39:27;
        int side=!full&&!hideWideInspector&&w>=590?Math.min(168,(w-38)/5):0;
        int pad=w>=535?9:5;
        return new TerminalLayout(w,h,nav,side,h<210?32:39,h-(h<210?27:32),
                full?0:nav+2*pad,full?w:w-side-(side==0?pad:pad*2));
    }
    /** Vanilla ToastComponent measures its own default toast at 160 GUI pixels. */
    public int identityWidth(){return Math.max(0,width-2*pad()-160);}
    public record SceneRect(int x,int y,int w,int h){
        public float clipCenterX(int screenWidth){return (2*x+w)/(float)screenWidth-1;}
        public boolean contains(double px,double py){return px>=x&&py>=y&&px<x+w&&py<y+h;}
    }
    public SceneRect workspace(int controlsBottom,SceneRect drawer,SceneRect toast){
        int edge=right;
        if(toast.h>controlsBottom)edge=Math.min(edge,toast.x-pad());
        if(drawer.w>0 && drawer.h>0)edge=Math.min(edge,drawer.x-3);
        return new SceneRect(content,controlsBottom,Math.max(1,edge-content),Math.max(1,bottom-controlsBottom));
    }
    /** The displayed viewport, projection and hit test use the actual unobscured work rectangle. */
    public SceneRect structureRect(SceneRect work,boolean overview){
        int dx=3,dy=overview?19:3;
        return new SceneRect(work.x+dx,work.y+dy,Math.max(1,work.w-2*dx),Math.max(1,work.h-dy-16));
    }
    public int drawerY(boolean overlay,int actionBottom){return overlay?Math.max(navY(),actionBottom+3):navY();}
    public int actionRoom(int y,SceneRect toast){
        return toast.h>y?Math.max(0,Math.min(right,toast.x-pad())-content):innerWidth();
    }
    public SceneRect inspector(int naturalWidth,int actionBottom,boolean overlay,SceneRect toast){
        int x=width-pad()-naturalWidth,w=naturalWidth,top=drawerY(overlay,actionBottom);
        if(toast.h>top&&x+w>toast.x){
            top=toast.h+3;
            // Never move the drawer onto the rail, scene or primary action. Keep the user's
            // open preference: this is temporary occlusion by the real vanilla Toast stack.
            if(bottom-top<56)return new SceneRect(0,0,0,0);
        }
        return new SceneRect(x,top,w,Math.max(0,bottom-top));
    }
    public record CommandBand(int x,int width,int primary,int more,int detail) {}
    public CommandBand commands(int title,boolean hasTools,int detailLabel,SceneRect toast){
        int available=(toast.h>dockY()?toast.x:width)-2*pad(),gaps=hasTools?6:3;
        int detail=Math.clamp(detailLabel+24,46,76),more=hasTools?58:0;
        if(available<78+detail+more+gaps){detail=Math.min(detail,Math.max(24,available/4));if(hasTools)more=Math.min(more,Math.max(21,available/4));}
        int primary=Math.min(Math.clamp(title+30,78,133),available-detail-more-gaps);
        int total=primary+more+detail+gaps;
        return new CommandBand(pad()+(available-total)/2,total,primary,more,detail);
    }
    public SceneRect palette(int count,SceneRect toast){
        if(count==0)return new SceneRect(0,0,0,0);
        int left=nav==0?pad():content,minRight=width-pad(),w=Math.min(200,minRight-left);
        int cols=w<154?1:2,h=8+19*((count+cols-1)/cols),y=bottom-h-2;
        if(toast.h>y){minRight=Math.min(minRight,toast.x-pad());w=Math.min(w,Math.max(1,minRight-left));
            cols=w<154?1:2;h=8+19*((count+cols-1)/cols);y=bottom-h-2;}
        return new SceneRect(Math.max(left,Math.min((width-w)/2,minRight-w)),y,w,h);
    }
    public int innerWidth(){return Math.max(1,right-content);}
    public boolean shortNav(){return nav<60;}
    public int pad(){return width>=535?9:5;}
    public int dockY(){return bottom+3;}
    public int navY(){return top+4;}
    public int navStep(){return Math.clamp((bottom-navY()-6)/9,8,21);}
    public int navHeight(){return navStep()*9+4;}
}
