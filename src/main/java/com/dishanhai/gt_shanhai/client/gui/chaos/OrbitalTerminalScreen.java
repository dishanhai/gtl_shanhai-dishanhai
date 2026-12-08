package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport;
import com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalStructure;
import com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalSounds;
import org.joml.Vector4f;
import net.minecraft.client.gui.components.Tooltip;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology;
import com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalTerminalTopology.Part;
import com.dishanhai.gt_shanhai.network.OrbitalTerminalPacket;
import com.dishanhai.gt_shanhai.network.ShanhaiNetwork;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import static com.dishanhai.gt_shanhai.client.gui.chaos.TerminalStyle.*;

public final class OrbitalTerminalScreen extends Screen {
    enum Page { OVERVIEW, UNIVERSE, CLUSTER, ORBIT, RESOURCES, SCHEDULE, DIAGNOSTICS, ARCHIVE }
    static Component tr(String key,Object... args){return Component.translatable("gui.gt_shanhai.chaos_terminal."+key,args);}
    private static final String[] GROUPS={"all","controller","ring","shell","node","cluster","extractor","capture","decomposer","facility","microcosm"};
    private final ResourceLocation dimension;
    private final BlockPos host;
    private final long session;
    private final TerminalTelemetry live=new TerminalTelemetry();
    private final int[] scroll=new int[Page.values().length];
    private final ArrayList<Part> visibleParts=new ArrayList<>();
    private final List<Tab> tabs=new ArrayList<>();
    private TerminalLayout layout;private TerminalStyle theme;
    private Page page=Page.OVERVIEW;
    private OrbitalTerminalViewport viewport;
    private final SpatialChrome chrome=new SpatialChrome();
    private OrbitalTerminalStructure structure;
    private final OrbitalTerminalStructure.View[] cameras=new OrbitalTerminalStructure.View[Page.values().length];
    private boolean previewWasEnabled=previewEnabled();
    private OrbitalTerminalViewport structureTarget;
    private TerminalLayout.SceneRect modelRect,workRect,drawerRect=TerminalToastArea.EMPTY;
    private String markerMode="none";private int markerExtent;
    private final Vector4f marker=new Vector4f();
    private Boolean requestedInspector;
    private boolean raw,volume=true,isolate,observationData;
    private String cachedFaultJson;
    private Component cachedFaultMessage;
    private OrbitalTerminalViewport.Target detailTarget;
    private Long detailSeed;
    private boolean detailPointer,detailHistorical;
    private int detailWidth=-1;
    private List<net.minecraft.util.FormattedCharSequence> detailLines=List.of();
    private int sideScroll,sideLimit;
    private TerminalLayout.SceneRect toast=TerminalToastArea.EMPTY;
    private boolean pointerDispatch,extraTools;
    private TerminalLayout.CommandBand commands;
    private TerminalLayout.SceneRect palette=TerminalToastArea.EMPTY;
    private String primaryId;
    private net.minecraft.client.gui.components.events.GuiEventListener focusAfterClick;
    private String focusAfterResize,rememberedFocus;private long drawerChanged;private float drawerFrom=1,drawerTo=1;
    private int inspectX,inspectY,inspectW,inspectH,archiveSection;
    private final int[] chapterScroll=new int[4];
    private long alertAt;private Component notice;private int noticeColor;private String seenOutcome="";
    private TerminalTelemetry.Link seenLink;private Long seenFault;
    private long seed, lastRequest, transition,opened=Util.getMillis();
    private boolean compact,full,low,reduced,flat,stopped;
    private int group, layer, part,frameX,frameY,frameW,frameH,mapX,mapY,mapW,mapH,bodyTop,maxScroll;
    private int interval=20;
    private double drag; private boolean dragging; private int cachedFilter=Integer.MIN_VALUE;
    private final TerminalControl control=new TerminalControl();
    private final int[] groupByPage=new int[Page.values().length],layerByPage=new int[Page.values().length];
    private final String[] selectionByPage=new String[Page.values().length];
    private String selectedId;
    private Component overflow;
    private int pointerX,pointerY;
    private final Map<String,Tab> controls=new HashMap<>();
    private final List<Tab> menuItems=new ArrayList<>(4);
    private OrbitalTerminalScreen(OrbitalTerminalPacket p){super(tr("title"));dimension=p.dimension();host=p.host();session=p.session();}

    public static void receive(OrbitalTerminalPacket p){
        var mc=Minecraft.getInstance();
        if(mc.level==null || mc.player==null || !mc.level.dimension().location().equals(p.dimension()))return;
        if(p.open()){
            var screen=new OrbitalTerminalScreen(p);screen.live.accept(p,Util.getMillis());mc.setScreen(screen);
        }else if(mc.screen instanceof OrbitalTerminalScreen s && s.session==p.session() && s.host.equals(p.host()) && s.dimension.equals(p.dimension())){
            if(s.live.accept(p,Util.getMillis())){if(p.replyTo()>0 && s.control.matches(p.replyTo()) && Boolean.getBoolean("gt_shanhai.terminal.trace"))
                com.dishanhai.gt_shanhai.GTDishanhaiMod.LOGGER.info("[TERMINAL-CONTROL] client session={} request={} result={}",p.session(),p.replyTo(),p.result());
                s.control.receipt(p.replyTo(),p.result());s.observeControl(Util.getMillis());}
        }
    }
    @Override public void resize(Minecraft client,int width,int height){
        String previous=currentFocus();
        if(previous.equals("-"))previous=focusAfterResize;
        super.resize(client,width,height);
        // Widgets are new and drawer controls have no valid bounds until the next layout.
        focusAfterResize=previous;
    }
    private void restoreResizedFocus(){
        String id=focusAfterResize;if(id==null)return;focusAfterResize=null;
        Tab next=controls.get(id);
        for(int i=0;next==null&&i<tabs.size();i++)if(id.equals("page."+key(Page.values()[i])))next=tabs.get(i);
        if(next==null||!next.visible||!next.active)next=controls.get(id.equals("observationData")?"inspect":primaryId);
        if(next!=null&&next.visible&&next.active)restoreFocus(next);
    }
    @Override protected void init(){
        if(theme==null){SpatialAudio.LINK.play();theme=new TerminalStyle();low=theme.low;reduced=theme.reduced||low;flat=low||theme.highContrast;}
        rebuild(null);
    }
    private final class Tab extends AbstractButton {
        final Runnable action;final boolean nav;final int idx;
        Tab(int x,int y,int w,int h,Component c,Runnable r,boolean n,int index){super(x,y,w,h,c);action=r;nav=n;idx=index; if((n&&layout.shortNav())||font.width(c)>w-8)setTooltip(Tooltip.create(c));}
        public void onPress(){
            if(!nav&&controls.get("action")!=this)StarLifterTerminalSounds.ADJUST.play();
            if(secondary)extraTools=false;
            action.run();
            if(secondary)rebuild("moreTools");
        }
        protected void updateWidgetNarration(NarrationElementOutput n){defaultButtonNarrationText(n);}
        private SpatialChrome.Glyph glyph;private Component caption;private boolean primary,secondary;
        protected void renderWidget(GuiGraphics g,int mx,int my,float dt){
            boolean selected=nav&&page.ordinal()==idx,hover=isHoveredOrFocused();int x=getX(),y=getY(),fg=active?TEXT:0xff8c9aa4;
            if(nav){
                if(selected){g.fill(x,y+1,x+width,y+height-1,0xff163739);g.fill(x,y+4,x+2,y+height-4,ACCENT);}
                else if(hover)g.fill(x,y+1,x+width,y+height-1,0xff22343d);
                int sz=layout.nav()<45?9:13;
                if(layout.nav()>30)SpatialChrome.pageIcon(g,key(Page.values()[idx]),x+4,y+(height-sz)/2,sz,selected?ACCENT:MUTED);
                Component name=layout.shortNav()?tr("r6.nav."+key(Page.values()[idx])):getMessage();
                int dx=layout.nav()<=30?3:layout.shortNav()?15:22;
                label(g,name,x+dx,y+(height-8)/2,width-dx-1,selected?ACCENT:TEXT);
            }else{
                if(primary){
                    int fill=!active?0xff29383d:this==controls.get("action")&&control.armed()?WARN:hover?0xffb6f5e9:ACCENT;
                    g.fill(x,y,x+width,y+height,fill);fg=active?0xff09282b:0xffabb7bc;
                }else if(hover){g.fill(x,y+1,x+width,y+height-1,0xff2a4248);fg=ACCENT;}
                else if(secondary){g.fill(x,y+1,x+width,y+height-1,0xff23353e);}
                int dx=5;
                if(glyph!=null&&width>=44){int sz=11;SpatialChrome.toolIcon(g,glyph,x+5,y+(height-sz)/2,sz,fg);dx=20;}
                label(g,caption!=null?caption:getMessage(),x+dx,y+(height-8)/2,width-dx-2,fg);
            }
            if(isFocused())g.renderOutline(x,y,width,height,primary?0xfff0fffb:ACCENT);
        }
    }
    private Tab button(String id,int x,int y,int w,Component text,Runnable run){
        var b=addRenderableWidget(new Tab(x,y,Math.max(15,w),17,text,run,false,-1));controls.put(id,b);return b;
    }
    private void rebuild(String focus){
        clearWidgets();tabs.clear();controls.clear();menuItems.clear();layout=TerminalLayout.of(width,height,compact,full,!inspectorVisible()&&width>=590);
        chrome.dirty();
        int pad=layout.pad();
        if(!full){
            int spacing=layout.navStep(),start=layout.navY();
            for(Page p:Page.values()){
                int i=p.ordinal();
                var t=addRenderableWidget(new Tab(pad+2,start+2+i*spacing,layout.nav()-4,spacing-1,tr("page."+key(p)),()->select(p),true,i));tabs.add(t);
            }
            var toggle=button("nav",pad+2,start+2+spacing*8,layout.nav()-4,tr(compact?"expand":"collapse"),()->{compact=!compact;rebuild("nav");});
            toggle.glyph=layout.shortNav()?null:SpatialChrome.Glyph.DETAILS;toggle.caption=tr(compact?"r6.expand":"r6.collapse");toggle.setTooltip(Tooltip.create(toggle.getMessage()));
        }
        int cx=layout.content(), y=layout.top()+22;int space=layout.innerWidth();
        if(full)y=layout.top()+3;
        int n=switch(page){case OVERVIEW->4;case UNIVERSE->5;case ORBIT->5;case CLUSTER->3;case ARCHIVE->5;case SCHEDULE->1;case DIAGNOSTICS->1;default->0;};
        int w=n>0?Math.min(88,(space-3*(n-1))/n):0;
        switch(page){
            case OVERVIEW->{
                button("diagnosticDetail",cx,y,w,tr("spatial.conditionsAction"),()->select(Page.DIAGNOSTICS));
                button("resetModel",cx+w+3,y,w,tr("spatial.fit"),()->{if(structure!=null){structure.reset();invalidateScene();}});
                button("partFocus",cx+2*(w+3),y,w,tr("nextPart"),()->{if(structure!=null)nextStructure();});
                button("raw",cx+3*(w+3),y,w,tr(raw?"spatial.closeData":"spatial.raw"),()->{raw=!raw;rebuild("raw");});
            }
            case UNIVERSE->{
                var moreData=button("observationData",0,0,32,tr(observationData?"r63.hideParams":"r63.showParams"),()->setObservationData(!observationData));
                moreData.visible=false;
                button("resetCamera",cx+(w+3)*4,y,w,tr("spatial.fit"),()->{if(viewport!=null){viewport.reset();invalidateScene();}});
                button("full",cx,y,w,tr(full?"restore":"fullscreen"),()->{full=!full;rebuild("full");});
                button("core",cx+w+3,y,w,tr("lockCore"),()->{if(viewport!=null){viewport.lock(-1);SpatialAudio.SAMPLE.play();}});
                button("object",cx+(w+3)*2,y,w,tr("nextObject"),()->{if(viewport!=null&&viewport.count()>0)viewport.lock(Math.floorMod(viewport.selection()+1,viewport.count()));});
                button("quality",cx+(w+3)*3,y,w,tr(low?"qualityLow":"qualityStd"),()->{low=!low;rebuild("quality");});
            }
            case CLUSTER,ORBIT->{
                if(page==Page.ORBIT){
                    button("geometry",cx+3*(w+3),y,w,tr(isVolume()?"spatial.map":"spatial.volume"),()->{volume=!volume;dragging=false;rebuild("geometry");invalidateScene();});
                    var iso=button("isolate",cx+4*(w+3),y,w,tr(isolate?"spatial.allParts":"spatial.isolate"),()->{isolate=!isolate;rebuild("isolate");invalidateScene();});iso.active=isVolume();controls.get("geometry").active=previewEnabled();
                }
                button("filter",cx,y,w,tr("filter",tr("group."+GROUPS[group])),()->{do {group=(group+1)%GROUPS.length;} while(page==Page.CLUSTER && !(group==0||group==1||group==4||group==5));part=0;selectedId=null;scroll[page.ordinal()]=0;rebuild("filter");});
                button("layer",cx+w+3,y,w,tr("slice."+layer),()->{layer=(layer+1)%3;part=0;selectedId=null;if(page==Page.ORBIT&&isVolume()&&structure!=null)structure.sectionView(layer);rebuild("layer");invalidateScene();});
                button("object",cx+(w+3)*2,y,w,tr("nextPart"),()->{if(!visibleParts.isEmpty()){part=(part+1)%visibleParts.size();selectedId=visibleParts.get(part).id();scroll[page.ordinal()]=0;if(isVolume()&&page==Page.ORBIT)focusPart();}});
            }
            case RESOURCES->button("supplyConditions",cx,y,90,tr("r6.supplyConditions"),()->select(Page.DIAGNOSTICS));
            case SCHEDULE->button("action",cx,y,Math.min(space,160),tr(control.armed()?"confirm":live.data.getBoolean("enabled")?"stop":"start"),this::changeMachine);
            case DIAGNOSTICS->button("refresh",cx,y,Math.min(space,100),tr("refresh"),()->{request(OrbitalTerminalPacket.Action.REFRESH);lastRequest=Util.getMillis();});
            case ARCHIVE->{
                button("chapter",cx+4*(w+3),y,w,tr("spatial.chapter",archiveSection+1),()->{
                    chapterScroll[archiveSection]=scroll[page.ordinal()];archiveSection=(archiveSection+1)%4;
                    scroll[page.ordinal()]=chapterScroll[archiveSection];rebuild("chapter");
                });
                button("motion",cx,y,w,tr(reduced?"motionOff":"motionOn"),()->{reduced=!reduced;rebuild("motion");});
                button("sample",cx+w+3,y,w,tr("cadence",interval),()->{interval=TerminalTelemetry.nextInterval(interval);rebuild("sample");});
                button("material",cx+(w+3)*2,y,w,tr(flat?"materialFlat":"materialLayer"),()->{flat=!flat;rebuild("material");});
                button("quality",cx+(w+3)*3,y,w,tr(low?"qualityLow":"qualityStd"),()->{low=!low;rebuild("quality");});
            }
        }
        if(!previewEnabled()){
            for(String id:new String[]{"core","object","resetCamera","resetModel","partFocus"})
                if((page==Page.UNIVERSE||page==Page.OVERVIEW)&&controls.containsKey(id))controls.get(id).active=false;
        }
        // One action belongs to this page. Navigation, inspection and configuration are different jobs.
        primaryId=switch(page){case OVERVIEW->"diagnosticDetail";case UNIVERSE->"full";case CLUSTER->"filter";case ORBIT->"geometry";case RESOURCES->"supplyConditions";case SCHEDULE->"action";case DIAGNOSTICS->"refresh";case ARCHIVE->"chapter";};
        String[] tools=switch(page){case OVERVIEW->new String[]{"resetModel","partFocus","raw"};case UNIVERSE->new String[]{"core","object","resetCamera","quality"};
            case ORBIT->new String[]{"filter","layer","object","isolate"};case CLUSTER->new String[]{"layer","object"};case ARCHIVE->new String[]{"material","quality","sample","motion"};default->new String[0];};
        Tab main=controls.get(primaryId);Component detail=tr("r6.openDetails");
        commands=layout.commands(font.width(main.getMessage()),tools.length>0,font.width(detail),toast);
        int bx=commands.x(),dy=layout.dockY();
        main.setX(bx);main.setY(dy);main.setWidth(commands.primary());main.primary=true;
        main.glyph=switch(page){case OVERVIEW,RESOURCES->SpatialChrome.Glyph.CONDITIONS;case UNIVERSE->full?SpatialChrome.Glyph.EXIT:SpatialChrome.Glyph.FULL;
            case CLUSTER->SpatialChrome.Glyph.FILTER;case ORBIT->SpatialChrome.Glyph.MODEL;case SCHEDULE->live.data.getBoolean("enabled")?SpatialChrome.Glyph.STOP:SpatialChrome.Glyph.START;
            case DIAGNOSTICS->SpatialChrome.Glyph.REFRESH;case ARCHIVE->SpatialChrome.Glyph.MANUAL;};
        bx+=commands.primary()+3;
        if(tools.length>0){Tab more=button("moreTools",bx,dy,commands.more(),tr(extraTools?"spatial.hideTools":"spatial.moreTools"),()->{extraTools=!extraTools;rebuild(extraTools?"firstTool":"moreTools");});
            more.glyph=SpatialChrome.Glyph.TOOLS;more.caption=tr("r6.tools");more.setTooltip(Tooltip.create(more.getMessage()));bx+=commands.more()+3;}
        Tab inspect=button("inspect",bx,dy,commands.detail(),tr("spatial.inspector"),this::toggleInspector);
        inspect.glyph=SpatialChrome.Glyph.DETAILS;inspect.caption=detail;inspect.setTooltip(Tooltip.create(tr(inspectorVisible()?"r6.closeDetails":"r6.openDetails")));
        palette=extraTools?layout.palette(tools.length,toast):TerminalToastArea.EMPTY;
        int cols=palette.w()<154?1:2;int bw=(palette.w()-8-3*(cols-1))/cols;
        for(int k=0;k<tools.length;k++){
            Tab item=controls.get(tools[k]);item.visible=extraTools;item.secondary=true;menuItems.add(item);
            if(!extraTools)continue;
            item.setX(palette.x()+4+k%cols*(bw+3));item.setY(palette.y()+4+k/cols*19);item.setWidth(bw);
            item.setTooltip(Tooltip.create(item.getMessage()));}
        bodyTop=full?layout.top()+2:layout.top()+24;frameH=mapH=0;
        if("firstTool".equals(focus))restoreFocus(menuItems.stream().filter(t->t.active).findFirst().orElse(controls.get("moreTools")));
        else if(focus!=null && controls.containsKey(focus))restoreFocus(controls.get(focus));
    }
    private void restoreFocus(net.minecraft.client.gui.components.events.GuiEventListener target){setFocused(target);if(pointerDispatch)focusAfterClick=target;}
    private boolean inspectorVisible(){return requestedInspector!=null?requestedInspector:!full&&width>=590;}
    private float drawerFraction(long now){return drawerFrom+(drawerTo-drawerFrom)*(float)(1-Math.exp(-Math.max(0,now-drawerChanged)/36d));}
    private void toggleInspector(){
        long now=Util.getMillis();boolean wasOpen=inspectorVisible();drawerFrom=drawerFraction(now);
        if(!wasOpen){
            rememberedFocus=null;
            for(var entry:controls.entrySet())if(entry.getValue()==getFocused())rememberedFocus=entry.getKey();
        }
        requestedInspector=!wasOpen;drawerTo=inspectorVisible()?1:0;
        if(drawerChanged==0||now-drawerChanged>=160)drawerFrom=wasOpen?1:0;
        drawerChanged=now;dragging=false;rebuild(wasOpen&&rememberedFocus!=null?rememberedFocus:"inspect");
    }
    private void select(Page p){if(page==p)return;StarLifterTerminalSounds.NAVIGATE.play();dragging=false;groupByPage[page.ordinal()]=group;layerByPage[page.ordinal()]=layer;selectionByPage[page.ordinal()]=selectedId;
        if(structure!=null&&isStructurePage(page))cameras[page.ordinal()]=structure.view();
        page=p;focusAfterResize=null;extraTools=false;sideScroll=sideLimit=0;if(structure!=null&&isStructurePage(p))structure.view(cameras[p.ordinal()]);group=groupByPage[p.ordinal()];layer=layerByPage[p.ordinal()];selectedId=selectionByPage[p.ordinal()];part=0;cachedFilter=Integer.MIN_VALUE;full=false;control.disarm();transition=Util.getMillis();rebuild(null); if(tabs.size()>p.ordinal())restoreFocus(tabs.get(p.ordinal()));}
    private static String key(Enum<?> e){return e.name().toLowerCase(Locale.ROOT);}
    private void request(OrbitalTerminalPacket.Action a){ShanhaiNetwork.CHANNEL.sendToServer(new OrbitalTerminalPacket.Request(session,a));}
    private boolean allowed(long now){return live.valid(now) && live.number("controlRevision")!=null && live.data.contains("enabled");}
    private void observeControl(long now){control.observe(allowed(now),live.data.getBoolean("enabled"),live.data.getLong("controlRevision"));}
    private void changeMachine(){
        long now=Util.getMillis();if(!allowed(now)||control.pending())return;
        if(!control.armed()){control.arm(live.data.getBoolean("enabled"),live.data.getLong("controlRevision"));rebuild("action");return;}
        observeControl(now);var request=control.submit(session,now);
        if(request!=null){StarLifterTerminalSounds.SUBMIT.play();ShanhaiNetwork.CHANNEL.sendToServer(request);}
        rebuild("action");
    }
    @Override public void tick(){if(minecraft==null||minecraft.level==null)return;
        try(var timing=com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile.begin("Chaos.Terminal.ClientTick",false)){

        if(previewWasEnabled!=previewEnabled()){
            previewWasEnabled=previewEnabled();
            if(!previewWasEnabled){if(structure!=null&&isStructurePage(page))cameras[page.ordinal()]=structure.view();releasePreviews();}
            cachedFilter=Integer.MIN_VALUE;rebuild(null);
        }
        long now=Util.getMillis();observeControl(now);control.tick(now);observeNotice(now);
        if(live.connected && now-lastRequest>=interval*50L){lastRequest=now;request(OrbitalTerminalPacket.Action.REFRESH);}
        Tab b=controls.get("action");if(b!=null){b.glyph=live.data.getBoolean("enabled")?SpatialChrome.Glyph.STOP:SpatialChrome.Glyph.START;b.active=allowed(now)&&!control.pending();b.setMessage(tr(control.armed()?"confirm":live.data.getBoolean("enabled")?"stop":"start"));}}}
    private void observeNotice(long now){
        var link=live.link(now);var fault=live.number("faultPos");
        if(seenLink!=null&&seenLink!=link)showNotice(tr("link."+key(link)),link==TerminalTelemetry.Link.LIVE?OK:WARN,now);
        seenLink=link;
        if(fault!=null&&!Objects.equals(seenFault,fault)){showNotice(tr("field",tr("faultPosition"),coord()),FAIL,now);SpatialAudio.FAULT.play();}
        seenFault=fault;
        if(!seenOutcome.equals(control.outcome)){seenOutcome=control.outcome;
            if(!seenOutcome.isEmpty()&&!seenOutcome.equals("pending")){
                boolean applied=seenOutcome.equals("applied");
                showNotice(tr("ack."+seenOutcome),applied?OK:WARN,now);
                (applied?StarLifterTerminalSounds.SUCCESS:StarLifterTerminalSounds.REJECT).play();
            }
        }
    }
    private void showNotice(Component value,int color,long now){notice=value;noticeColor=color;alertAt=now;}
    private void overlay(GuiGraphics g,long now){
        int x=layout.content()+4,w=Math.min(layout.innerWidth()-8,186);
        if(w<=20)return;
        if(notice!=null&&now-alertAt<3400){
            int y=layout.bottom()-26;chrome.panel(g,x,y,w,15,true);g.fill(x+2,y+3,x+4,y+12,noticeColor);
            label(g,notice,x+8,y+4,w-14,noticeColor);return;
        }
        if(reduced||full||now-opened>950)return;
        // State comes from the received session, not a simulated series of successful checks.
        int y=layout.bottom()-26;chrome.panel(g,x,y,w,15,true);
        label(g,tr("spatial.boot",tr("link."+key(live.link(now)))),x+6,y+4,w-12,MUTED);
    }
    private String currentFocus(){
        var current=getFocused();if(current==null)return "-";
        for(var e:controls.entrySet())if(e.getValue()==current)return e.getKey();
        for(int i=0;i<tabs.size();i++)if(tabs.get(i)==current)return "page."+key(Page.values()[i]);
        return "-";
    }
    /** Opt-in native capture fixture readout; never used as a data source for this UI. */
    public String captureState(){
        if(!Boolean.getBoolean("gt_shanhai.terminal.trace"))return "";
        return "page="+key(page)+" seed="+live.numberText("seed")+" state="+live.state()+" formed="+live.data.getBoolean("formed")
            +" energized="+live.data.getBoolean("energized")+" computing="+live.data.getBoolean("computing")+" branches="+live.numberText("branchesProcessed")+" pending="+live.numberText("pending")+" load="+live.numberText("load")+" sample="+live.sampled
            +" gui="+width+"x"+height+" full="+full+" low="+low+" reduced="+reduced+" flat="+(flat||low||theme.highContrast)
            +" toast="+toast.x()+","+toast.y()+","+toast.w()+","+toast.h()+" inspector="+inspectorVisible()+" focus="+currentFocus()+" drawer="+inspectX+","+inspectY+","+inspectW+","+inspectH
            +" projectedBody="+(page==Page.UNIVERSE&&viewport!=null&&viewport.focusPoint(marker)?Math.round(width*marker.x)+","+Math.round(height*marker.y):"-")
            +" marker="+markerMode+","+markerExtent+" work="+bounds(workRect)+" scene="+(modelRect==null?"-":modelRect.x()+","+modelRect.y()+","+modelRect.w()+","+modelRect.h())
            +" layer="+layer+" isolate="+isolate+" volume="+volume+" selection="+(selectedId==null?"-":selectedId)
            +" menuRect="+bounds(palette)+" menuNavEdge="+(layout.content()-layout.pad())+" primary="+primaryId+" commandY="+commandsY()+" dockY="+layout.dockY()+" navCount="+tabs.size()+" menu="+extraTools+" visibleTools="+controls.values().stream().filter(t->t.secondary&&t.visible).count()
            +" navPath="+SpatialChrome.navPath()+" navIcon="+captureNavIcon()+" advanced="+observationData+" dataScroll="+sideScroll+","+sideLimit+" dataRows="+(observationData?detailLines.size():0)+" evidence="+live.operatorEvidence(Util.getMillis())+" targetVia="+(target()==null?"free":viewport.fromPointer()?"pointer":"catalogue")+" solidHit="+(structure==null?"-":structure.hitOwner())+" previewAllocated="+(structureTarget!=null||viewport!=null||structure!=null)+" previewEnabled="+previewEnabled()+" camera="+(modelPage()&&structure!=null?structure.cameraState():page==Page.UNIVERSE&&viewport!=null?viewport.cameraState():"-");
    }
    private String captureNavIcon(){
        if(full||tabs.isEmpty()||layout.nav()<=30)return "-";
        var nav=tabs.get(0);int side=layout.nav()<45?9:13;
        return (nav.getX()+4)+","+(nav.getY()+(nav.getHeight()-side)/2)+","+side;
    }
    private int commandsY(){var primary=controls.get(primaryId);return primary!=null?primary.getY():-1;}
    private static String bounds(TerminalLayout.SceneRect r){return r==null?"-":r.x()+","+r.y()+","+r.w()+","+r.h();}
    public String capturePickPoint(String type){
        if(!Boolean.getBoolean("gt_shanhai.terminal.trace"))return "";
        if(type.equals("structure")&&modelRect!=null&&modelPage()){
            var target=viewport==null?structureTarget:viewport;return target==null?"":target.traceSolidPoint(structure,modelRect.x(),modelRect.y(),modelRect.w(),modelRect.h());
        }
        if(!currentUniverse())return "";
        return viewport.traceWorldPoint(type.equals("visible"),width,height,layout.content()+8,bodyTop+12,
            Math.min(layout.right()-8,inspectW>0?inspectX-2:width),layout.bottom()-19);
    }
    public boolean isPauseScreen(){return false;}
    private void releasePreviews(){
        if(structureTarget!=null){structureTarget.close();structureTarget=null;}
        if(structure!=null){structure.close();structure=null;}
        if(viewport!=null){viewport.close();viewport=null;}
    }
    public void removed(){chrome.close();releasePreviews();if(!stopped){stopped=true;if(minecraft!=null&&minecraft.getConnection()!=null)request(OrbitalTerminalPacket.Action.CLOSE);}super.removed();}
    private void label(GuiGraphics g,Component t,int x,int y,int w,int color){
        if(w<=0)return;String s=t.getString();if(font.width(t)<=w){g.drawString(font,t,x,y,color,false);return;}String dots="…";String clipped=font.plainSubstrByWidth(s,Math.max(0,w-font.width(dots)))+dots;
        if(pointerX>=x&&pointerX<x+w&&pointerY>=y-2&&pointerY<y+11)overflow=t;
        g.drawString(font,clipped,x,y,color,false);}
    private void invalidateScene(){chrome.dirty();if(structureTarget!=null)structureTarget.invalidate();if(viewport!=null)viewport.invalidate();}
    private void nextStructure(){
        var list=OrbitalTerminalTopology.parts();int n=structure.selection();for(int j=0;j<list.size();j++){
            n=(n+1)%list.size();if(switch(list.get(n).group()){case "controller","ring","shell","node"->true;default->false;})break;
        }structure.select(n,true);SpatialAudio.SAMPLE.play();invalidateScene();
    }
    private void backdrop(GuiGraphics g,long now){
        if(page!=Page.UNIVERSE&&!modelPage())return;
        Long id=live.number("seed");boolean valid=id!=null&&live.valid(now)&&previewEnabled();
        if(valid&&(viewport==null||seed!=id)){
            if(viewport!=null)viewport.close();seed=id;viewport=new OrbitalTerminalViewport(id);
            if(structureTarget!=null){structureTarget.close();structureTarget=null;}
        }
        float sec=minecraft.level==null?0:(minecraft.level.getGameTime()%240000L)/20f;
        float power=valid?(live.data.getBoolean("energized")?1f:.45f):0,matter=valid&&live.data.getBoolean("materialWorking")?.7f:0;
        int mask=valid?live.data.getInt("extractorMask"):0;
        if(modelPage()){
            if(structure==null){structure=new OrbitalTerminalStructure();structure.view(cameras[page.ordinal()]);}
            if(page==Page.ORBIT){prepareParts();var p=visibleParts.isEmpty()?null:visibleParts.get(part);
                structure.isolate(isolate&&p!=null?p.module():null,layer);}
            else structure.isolate(null,0);
            var target=viewport;
            if(target==null){if(structureTarget==null)structureTarget=new OrbitalTerminalViewport();target=structureTarget;}
            modelRect=layout.structureRect(workRect,page==Page.OVERVIEW);
            target.drawArchive(g,modelRect.x(),modelRect.y(),modelRect.w(),modelRect.h(),structure,sec,power,matter,mask,low,reduced);
        }else if(valid){
            viewport.center(workRect.clipCenterX(width));viewport.draw(g,0,0,width,height,sec,power,matter,mask,low,reduced);
        }
    }
    private static boolean previewEnabled(){return com.dishanhai.gt_shanhai.config.OrbitalClientConfig.quality()!=com.dishanhai.gt_shanhai.config.OrbitalClientConfig.Quality.OFF;}
    @Override public void render(GuiGraphics g,int mx,int my,float delta){
        if(layout==null)return;
        try(var ignored=com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile.begin("Chaos.Terminal.Shell",true);var hud=new TerminalHudState()){
            renderWorkspace(g,mx,my,delta);
        }
    }
    private void renderWorkspace(GuiGraphics g,int mx,int my,float delta){
        var current=TerminalToastArea.viewport(minecraft.getToasts(),width);
        if(!toast.equals(current)){toast=current;String focus=currentFocus();rebuild(focus);if(focus.startsWith("page.")&&tabs.size()>page.ordinal())restoreFocus(tabs.get(page.ordinal()));}
        overflow=null;pointerX=mx;pointerY=my;
        int x=layout.content(),w=layout.innerWidth(),pad=layout.pad();long now=Util.getMillis();
        boolean show=inspectorVisible();drawerRect=TerminalToastArea.EMPTY;
        if(show||!reduced&&drawerChanged>0&&now-drawerChanged<160){
            float progress=reduced||drawerChanged==0?(show?1:0):drawerFraction(now);
            int nominal=width>=590&&!full?Math.min(168,(width-38)/5):Math.min(170,Math.max(116,width/2));
            if(progress>.015f){
                var area=layout.inspector(nominal,bodyTop,width<590||full,toast);
                int dx=Math.round((nominal+pad)*(1-progress));
                if(area.h()>0)drawerRect=new TerminalLayout.SceneRect(area.x()+dx,area.y(),area.w(),area.h());
            }
        }
        inspectX=drawerRect.x();inspectY=drawerRect.y();inspectW=drawerRect.w();inspectH=drawerRect.h();
        workRect=layout.workspace(bodyTop,drawerRect,toast);markerMode="none";markerExtent=0;
        chrome.scene(g,width,height,mx,my,now-opened,low,flat,theme.highContrast,reduced,()->backdrop(g,now));
        if(!full){
            Component brand=tr("r6.brand").copy().withStyle(net.minecraft.ChatFormatting.BOLD),groupName=tr("r6.group"),link=tr("r6.link."+key(live.link(now)));
            int cap=layout.identityWidth(),titleW=font.width(brand),groupW=font.width(groupName),linkW=font.width(link);
            boolean withGroup=cap>=62+titleW+groupW+linkW;
            int bw=Math.min(cap,42+titleW+linkW+(withGroup?groupW+13:0));
            int by=5,bh=Math.min(24,layout.top()-9),cy=by+(bh-8)/2;
            chrome.panel(g,pad,by,bw,bh,true);
            SpatialChrome.pageIcon(g,"identity",pad+6,by+(bh-14)/2,14,ACCENT);
            int tx=pad+25;label(g,brand,tx,cy,Math.min(titleW,bw-30),TEXT);tx+=titleW+8;
            if(withGroup){label(g,groupName,tx,cy,groupW,MUTED);tx+=groupW+10;}
            if(tx+linkW+6<=pad+bw){g.fill(tx,cy+3,tx+3,cy+6,linkColor());label(g,link,tx+6,cy,linkW,linkColor());}
            chrome.panel(g,pad,layout.navY(),layout.nav(),layout.navHeight(),true);
            // State is a single operator-facing headline; the chrome above is connection only.
            Component section=page==Page.OVERVIEW?conditionHeadline():tr("page."+key(page));
            int titleWidth=Math.min(workRect.w(),font.width(section)+13),px=workRect.x(),py=layout.top()+3;
            g.fill(px,py,px+titleWidth,py+15,0xe512222a);
            g.fill(px,py+3,px+2,py+12,page==Page.OVERVIEW?conditionColor():ACCENT);
            label(g,section,px+6,py+4,titleWidth-9,TEXT);
        }
        maxScroll=0;
        switch(page){case OVERVIEW->overview(g);case UNIVERSE->universe(g);case CLUSTER,ORBIT->engineering(g);case RESOURCES->resources(g);case SCHEDULE->schedule(g);case DIAGNOSTICS->diagnostics(g);case ARCHIVE->archive(g);}
        if(!reduced&&now-transition<220){int alpha=(int)(42*(1-(now-transition)/220f));g.fill(x,bodyTop,layout.right(),layout.bottom(),alpha<<24|0x818fac);}
        overlay(g,now);
        Tab parameter=controls.get("observationData");if(parameter!=null)parameter.visible=false;
        if(drawerRect.h()>0)side(g,drawerRect);
        restoreResizedFocus();
        if(palette.w()>0)chrome.panel(g,palette.x(),palette.y(),palette.w(),palette.h(),true);
        chrome.panel(g,commands.x()-3,layout.dockY()-3,commands.width()+6,23,true);
        int footerRoom=commands.x()-11-pad;
        if(!full&&footerRoom>19){
            label(g,Component.literal(host.toShortString()),pad,height-15,footerRoom,MUTED);
        }
        super.render(g,mx,my,delta);
        if(overflow!=null)g.renderComponentTooltip(font,List.of(overflow),mx,my);
    }
    private int linkColor(){return switch(live.link(Util.getMillis())){case LIVE->OK;case STALE,DISCONNECTED->WARN;case CONNECTING->MUTED;};}
    private boolean sampleStale(){return live.sampled>=0 && !live.fresh(Util.getMillis());}
    private boolean blocked(){return live.link(Util.getMillis())!=TerminalTelemetry.Link.LIVE||sampleStale()||live.number("faultPos")!=null
            ||live.data.contains("formed")&&!live.data.getBoolean("formed")||switch(live.state()){case "protected","fault","local_offline"->true;default->false;};}
    private int conditionColor(){if(live.link(Util.getMillis())!=TerminalTelemetry.Link.LIVE||sampleStale())return WARN;
        return live.number("faultPos")!=null||"fault".equals(live.state())?FAIL:blocked()?WARN:status(live.state());}
    private Component conditionHeadline(){
        String kind=blocked()?"spatial.conditionCheck":switch(live.state()){
            case "initializing","confinement","extraction","dyson_sync","causal_sync","computation_sync","expansion_sync","cluster_sync"->"r6.current";
            default->"r6.plant";};
        return kind.equals("spatial.conditionCheck")?tr(kind,stateLabel()):tr("field",tr(kind),stateLabel());
    }
    private Component stateLabel(){if(!live.connected)return tr("link.disconnected");
        if(live.link(Util.getMillis())!=TerminalTelemetry.Link.LIVE)return tr("link."+key(live.link(Util.getMillis())));
        if(sampleStale())return tr("sampleStale");
        if(live.number("faultPos")!=null)return Component.translatable("gt_shanhai.chaos.orbital.state.fault");
        if(!live.data.contains("formed"))return tr("initializing");
        if(!live.data.getBoolean("formed"))return tr("unformed");
        if(live.state().isEmpty())return tr("initializing");
        return Component.translatable("gt_shanhai.chaos.orbital.state."+live.state());}
    private String metric(String k){return metric(live.number(k));}
    private String metric(Long n){return n==null?"—":reading(n.toString());}
    private String reading(String s){return live.valid(Util.getMillis())?s:tr("lastValue",s).getString();}
    private Component flag(String k){return live.data.contains(k)?Component.literal(reading(tr(live.data.getBoolean(k)?"yes":"no").getString())):tr("unmeasured");}
    private String coord(){Long n=live.number("faultPos");return n==null?"—":BlockPos.of(n).toShortString();}
    private void rows(GuiGraphics g,int y,List<Component> list){
        int x=workRect.x(), w=workRect.w(),cap=Math.max(0,(layout.bottom()-y-3)/16);
        maxScroll=Math.max(0,list.size()-cap);int start=scroll[page.ordinal()]=Math.min(scroll[page.ordinal()],maxScroll);
        for(int i=start;i<list.size()&&i-start<cap;i++){int yy=y+(i-start)*16;label(g,list.get(i),x+3,yy+3,w-4,TEXT);if(i==start)g.fill(x,yy+3,x+1,yy+10,theme.accent);}}
    private Component faultEvidence(){
        String value=live.data.getString("fault");
        if(!Objects.equals(value,cachedFaultJson)){
            cachedFaultJson=value;cachedFaultMessage=null;
            if(!value.isEmpty())try{cachedFaultMessage=Component.Serializer.fromJson(value);}catch(RuntimeException ignored){}
        }
        return cachedFaultMessage!=null?cachedFaultMessage:tr("r63.condition.fault");
    }
    private Component field(String k,String v){return tr("field",tr(k),v);}
    private void overview(GuiGraphics g){
        int x=workRect.x(),y=bodyTop,w=workRect.w();
        if(!raw){
            String key=live.operatorEvidence(Util.getMillis());
            Component evidence=key.equals("fault")?faultEvidence():tr("r63.condition."+key);
            int len=Math.min(w-2,font.width(evidence)+10),ey=layout.bottom()-14;
            if(len>10){g.fill(x,ey-2,x+len,ey+10,0xe514252b);g.fill(x,ey,x+2,ey+8,conditionColor());label(g,evidence,x+5,ey,len-7,TEXT);}
        }
        if(raw){rows(g,y,List.of(tr("field",tr("state"),stateLabel()),tr("field",tr("operational"),flag("operational")),tr("field",tr("computing"),flag("computing")),field("load",metric("load")),field("throughput",metric("throughput")),field("completed",metric("completed")),field("pending",metric("pending")),field("energy",metric("bufferEnergy")),field("branches",metric("branchesProcessed")),field("seed",metric("seed")),structure!=null&&structure.ready()?tr("spatial.archiveModel",structure.blocks()):tr("unmeasured")));return;}
        if(!previewEnabled()){label(g,tr("previewOff"),x,y,w,MUTED);return;}
        if(structure==null||!structure.ready()){label(g,tr(structure!=null&&structure.failed()?"spatial.meshFailed":"spatial.meshPending"),x,y,w,MUTED);return;}
        if(structure.selection()>=0){var p=OrbitalTerminalTopology.parts().get(structure.selection());if(projectPart(p))
            marker(g,marker,tr("field",tr("group."+p.group()),p.id()));}
        else if(viewport!=null&&viewport.hasArchiveCore()&&structure.projectCore(marker)&&placeModelMarker())
            marker(g,marker,tr("spatial.coreProjection"));

    }
    private boolean projectPart(Part p){
        return modelRect!=null&&structure!=null&&structure.project(p.offset(),marker)&&placeModelMarker();
    }
    private boolean placeModelMarker(){
        if(modelRect==null)return false;
        if(marker.x<0||marker.x>1||marker.y<0||marker.y>1)return false;
        marker.x=(modelRect.x()+modelRect.w()*marker.x)/width;marker.y=(modelRect.y()+modelRect.h()*marker.y)/height;
        return true;
    }
    private boolean inModel(double x,double y){return modelRect!=null&&modelRect.contains(x,y)&&!toast.contains(x,y)&&!overInspector(x,y);}
    private void marker(GuiGraphics g,Vector4f pt,Component name){
        int x=Math.round(pt.x*width),y=Math.round(pt.y*height);
        boolean body=page==Page.UNIVERSE&&viewport!=null;
        int r=body?Math.max(9,viewport.markerRadius(height)+5):7;
        int tw=Math.min(font.width(name)+8,workRect.w()-14),right=workRect.x()+workRect.w();
        if(tw<18)return;
        int left=workRect.x()+3,top=bodyTop+2,bottom=layout.bottom()-18;
        markerExtent=r;
        if(body&&(x-r<left||x+r>right-3||y-r<top||y+r>bottom)){
            // No arbitrarily shrunken ring, and no line across an object larger than the canvas.
            markerMode="edge";int tx=left,ty=top;g.fill(tx,ty,tx+tw+2,ty+13,0xe5152033);
            g.fill(tx,ty+2,tx+2,ty+11,theme.accent);label(g,name,tx+5,ty+3,tw-6,TEXT);return;
        }
        if(x<left||x>right-4||y<top||y>bottom)return;
        markerMode="ring";int radius=r,color=0xffb3c9e2;
        for(int quadrant=0;quadrant<4;quadrant++)for(int step=0;step<3;step++){
            double a=(quadrant*90+23+step*12)*Math.PI/180,b=a+Math.PI/15;
            line(g,x+(int)Math.round(radius*Math.cos(a)),y+(int)Math.round(radius*Math.sin(a)),x+(int)Math.round(radius*Math.cos(b)),y+(int)Math.round(radius*Math.sin(b)),color);
        }
        int tx=Math.clamp(x+radius+15,left,right-tw-2),ty=Math.clamp(y-radius-17,bodyTop+1,layout.bottom()-20);
        line(g,x+(int)(radius*.72),y-(int)(radius*.72),tx+2,ty+9,0xffa4bee0);g.fill(tx,ty,tx+tw,ty+13,0xe5152033);label(g,name,tx+4,ty+3,tw-8,TEXT);
    }
    private void universe(GuiGraphics g){
        frameX=0;frameY=0;frameW=width;frameH=height;
        if(!previewEnabled()){label(g,tr("previewOff"),workRect.x()+3,bodyTop+3,workRect.w()-6,MUTED);return;}
        if(!live.valid(Util.getMillis())||live.number("seed")==null){label(g,stateLabel(),workRect.x()+3,bodyTop+3,workRect.w()-6,WARN);return;}
        if(viewport==null||!viewport.isReady()){label(g,tr("rendererPending"),workRect.x()+3,bodyTop+3,workRect.w()-6,WARN);return;}
        var selected=target();if(selected!=null&&viewport.focusPoint(marker))marker(g,marker,tr("morph."+selected.kind()));
        var help=tr("cameraHelp");int x=workRect.x()+3,y=layout.bottom()-12,cap=Math.max(0,workRect.w()-6);
        int plate=Math.min(cap,font.width(help)+8);
        if(plate>8){g.fill(x,y-3,x+plate,y+10,0xe5152033);label(g,help,x+4,y,plate-8,TEXT);}
    }
    private OrbitalTerminalViewport.Target target(){return viewport!=null&&previewEnabled()&&live.valid(Util.getMillis())?viewport.targetInfo():null;}
    private int projectX(BlockPos pos){return mapX+mapW/2+pos.getX()*(mapW-12)/260;}
    private int projectY(BlockPos pos){int axis=layer==2?pos.getY():pos.getZ();
        return mapY+mapH/2+axis*(mapH-12)/(layer==2?160:260);}
    private int projectX(Part p){return projectX(p.offset());}private int projectY(Part p){return projectY(p.offset());}
    private boolean available(Part p){return p.field()!=null&&live.number(p.field())!=null&&(live.data.getInt(p.field())&(1<<p.bit()))!=0;}
    private void prepareParts(){
        int filterKey=(page.ordinal()*100+group)*8+layer+(page==Page.ORBIT&&isVolume()?4:0);
        if(filterKey!=cachedFilter){cachedFilter=filterKey;var all=OrbitalTerminalTopology.parts();visibleParts.clear();
        for(var p:all){
            if(page==Page.CLUSTER&&!Set.of("node","cluster","controller").contains(p.group()))continue;
            if(group!=0&&!p.group().equals(GROUPS[group]))continue;
            if(layer==1&&p.offset().getY()<0||page==Page.ORBIT&&isVolume()&&layer==2&&p.offset().getZ()<0)continue;
            visibleParts.add(p);
        }
        part=0;if(selectedId!=null)for(int i=0;i<visibleParts.size();i++)if(visibleParts.get(i).id().equals(selectedId)){part=i;break;}
        selectedId=visibleParts.isEmpty()?null:visibleParts.get(part).id();}
    }
    private void focusPart(){if(structure==null||visibleParts.isEmpty())return;var chosen=visibleParts.get(part);
        int index=OrbitalTerminalTopology.parts().indexOf(chosen);structure.select(index,true);invalidateScene();}
    private static boolean isStructurePage(Page p){return p==Page.OVERVIEW||p==Page.ORBIT;}
    private boolean isVolume(){return volume&&previewEnabled();}
    private boolean modelPage(){return previewEnabled()&&(page==Page.OVERVIEW&&!raw||page==Page.ORBIT&&volume);}
    private void engineering(GuiGraphics g){
        mapX=workRect.x();mapY=bodyTop;mapW=workRect.w();mapH=Math.max(32,(layout.bottom()-bodyTop)*(workRect.w()>=350?56:40)/100);
        var origin=OrbitalTerminalTopology.origin(host);prepareParts();
        if(page==Page.ORBIT&&isVolume()){
            mapH=0;
            if(visibleParts.isEmpty()){label(g,tr("noParts"),mapX,bodyTop+4,mapW,MUTED);return;}
            var selected=visibleParts.get(part);
            if(projectPart(selected))marker(g,marker,tr("field",tr("group."+selected.group()),selected.id()));
            label(g,tr("field",tr("position"),origin.offset(selected.offset()).toShortString()),mapX+2,layout.bottom()-12,mapW-4,MUTED);
            return;
        }
        chrome.panel(g,mapX,mapY,mapW,mapH,false);
        g.enableScissor(mapX,mapY,mapX+mapW,mapY+mapH);
        try{int midX=mapX+mapW/2,midY=mapY+mapH/2;
            for(int gr=-96;gr<=96;gr+=32){
                int gx=projectX(new BlockPos(gr,0,0)),gy=projectY(layer==2?new BlockPos(0,gr,0):new BlockPos(0,0,gr));
                if(gx>mapX&&gx<mapX+mapW)g.fill(gx,mapY+9,gx+1,mapY+mapH-7,0x264f667d);
                if(gy>mapY&&gy<mapY+mapH)g.fill(mapX+7,gy,mapX+mapW-7,gy+1,0x264f667d);
            }
            label(g,Component.literal(layer==2?"X / Y":"X / Z"),mapX+6,mapY+5,38,MUTED);
            for(int px=mapX+6;px<mapX+mapW-4;px+=9)g.fill(px,midY,px+3,midY+1,LINE);
            for(int py=mapY+4;py<mapY+mapH-4;py+=9)g.fill(midX,py,midX+1,py+3,LINE);
            boolean fresh=live.valid(Util.getMillis());int active=live.data.getInt("dysonActive");
            if(group==0 || GROUPS[group].equals("node") || GROUPS[group].equals("shell"))for(var link:OrbitalTerminalTopology.routes()){
                if(layer==1&&(link.source().getY()<0||link.target().getY()<0))continue;
                boolean powered=fresh && (active&(1<<link.bit()))!=0;
                line(g,projectX(link.source()),projectY(link.source()),projectX(link.target()),projectY(link.target()), powered?0xff71bcae:0xff4a627e);
            }
            part=visibleParts.isEmpty()?0:Math.min(part,visibleParts.size()-1);
            for(int i=0;i<visibleParts.size();i++){Part p=visibleParts.get(i);int px=projectX(p),py=projectY(p);
                int color=!live.valid(Util.getMillis())||p.field()==null||live.number(p.field())==null?MUTED:available(p)?OK:WARN;
                if(live.number("faultPos")!=null&&origin.offset(p.offset()).asLong()==live.data.getLong("faultPos"))color=FAIL;
                if(fresh&&p.bit()>=0){int work=OrbitalTerminalTopology.activeMask(p,live.data);
                    if(work>=0&&(work&(1<<p.bit()))!=0)g.renderOutline(px-3,py-3,7,7,0x956daedb);}
                if(p.group().equals("node")){line(g,px,py-3,px+3,py,color);line(g,px+3,py,px,py+3,color);
                    line(g,px,py+3,px-3,py,color);line(g,px-3,py,px,py-3,color);}
                else if(p.group().equals("controller"))g.renderOutline(px-3,py-3,7,7,color);
                else{g.fill(px-2,py-1,px+3,py+2,color);g.fill(px-1,py-2,px+2,py+3,color);}
                if(part==i){g.renderOutline(px-5,py-5,11,11,theme.accent);
                    int nx=Math.clamp(px+10,mapX+4,mapX+mapW-65),ny=Math.clamp(py-15,mapY+3,mapY+mapH-13);
                    g.fill(nx-2,ny-1,nx+62,ny+9,0xd5121d30);label(g,tr("group."+p.group()),nx,ny,62,TEXT);}

            }
            Long fault=live.number("faultPos");if(fault!=null){var f=BlockPos.of(fault).subtract(origin);
                int fx=projectX(f),fy=projectY(f);line(g,fx-3,fy-3,fx+3,fy+3,FAIL);line(g,fx+3,fy-3,fx-3,fy+3,FAIL);}
        }finally{g.disableScissor();}
        if(visibleParts.isEmpty()){label(g,tr("noParts"),mapX,mapY+mapH+5,mapW,MUTED);return;}
        var p=visibleParts.get(part);int mask=OrbitalTerminalTopology.activeMask(p,live.data);
        rows(g,mapY+mapH+3,List.of(tr("hierarchy",tr("group."+p.group()),p.module(),p.id()),field("selection",p.id()+"   "+(part+1)+"/"+visibleParts.size()),tr("role."+p.group()),
             tr("field",tr("workEvidence"),tr(!live.valid(Util.getMillis())||mask<0?"unmeasured":(mask&(1<<p.bit()))!=0?"workingSample":"idleSample")),
             field("position",origin.offset(p.offset()).toShortString()),field("module",p.module()),
             tr("field",tr("availability"),tr(!live.valid(Util.getMillis())||p.field()==null||live.number(p.field())==null?"unmeasured":available(p)?"retained":"notRetained")),
             field("matrices",Integer.toString(p.matrices())),tr("nodeLimits")));}
    private int strip(GuiGraphics g,boolean linked,String[] keys,String[] values){
        int x=workRect.x(),y=bodyTop,space=workRect.w();int step=space/keys.length;
        for(int i=0;i<keys.length;i++){int left=x+i*step,cardW=step-9;
            chrome.panel(g,left,y,cardW,29,false);g.fill(left+1,y+6,left+3,y+24,theme.accent);
            label(g,tr(keys[i]),left+5,y+3,cardW-8,MUTED);label(g,Component.literal(values[i]),left+5,y+16,cardW-8,TEXT);
            if(linked && i+1<keys.length){line(g,left+cardW+1,y+14,left+step-1,y+14,LINE);line(g,left+step-4,y+11,left+step-1,y+14,theme.accent);}
        }return y+34;}
    private String ports(String k){return live.number(k)==null?"—":reading(live.count(k));}
    private void resources(GuiGraphics g){
        var power=live.power();int y=bodyTop;
        if(layout.bottom()-y<115||workRect.w()<195){
            manual(g,y,List.of(field("axisInput",metric(power.extracted())),field("energy",metric(power.stored())),tr("energyStartup"),
                    field("dysonRouted",metric(power.routed())),field("dysonFee",metric(power.routeFee())),tr("dysonCircuit"),
                    field("pending",metric("pending")),field("branches",metric("branchesProcessed")),field("completed",metric("completed"))));return;
        }
        y=circuit(g,y,"resources","axisInput",metric(power.extracted()),"energy",metric(power.stored()),power.extracted(),postStartup());
        y=circuit(g,y,"orbit","activeRoutes",ports("dysonActive"),"dysonRouted",metric(power.routed()),power.routed(),true);
        y=circuit(g,y,"schedule","pending",metric("pending"),"branches",metric("branchesProcessed"),live.number("branchesProcessed"),true);
        rows(g,y,List.of(tr("energyStartup"),tr("dysonCircuit"),field("dysonFee",metric(power.routeFee())),
                field("routes",ports("dysonAvailable")),field("captureQueue",ports("captureQueuedMask")),field("captureWork",ports("captureWorkingMask")),
                field("completed",metric("completed")),tr("configuration"),field("capEnergy",live.numberText("perExtractor"))));}
    private boolean postStartup(){return switch(live.state()){case "stable","high","limit"->true;default->false;};}
    private int circuit(GuiGraphics g,int y,String icon,String from,String a,String to,String b,Long reported,boolean motion){
        int x=workRect.x(),w=workRect.w(),h=Math.clamp((layout.bottom()-bodyTop-34)/3,21,35);
        if(y+h>layout.bottom()-5)return y;
        int mid=x+w/2,sp=w<280?11:22;
        chrome.panel(g,x,y,w,h,false);SpatialChrome.pageIcon(g,icon,x+4,y+(h-13)/2,13,0xffb3c6e3);
        label(g,tr(from),x+20,y+3,mid-x-20-sp,MUTED);label(g,Component.literal(a),x+20,y+h-11,mid-x-20-sp,TEXT);
        label(g,tr(to),mid+sp+4,y+3,w/2-sp-11,MUTED);label(g,Component.literal(b),mid+sp+4,y+h-11,w/2-sp-11,TEXT);
        int cy=y+h/2;if(motion)g.fill(mid-sp,cy,mid+sp,cy+1,LINE);else g.fill(mid,cy-2,mid+1,cy+3,LINE);
        if(motion&&reported!=null&&reported>0&&live.valid(Util.getMillis())){
            int pos=mid;if(!reduced)pos=mid-sp+(int)(Util.getMillis()%1100)*(2*sp-2)/1100;
            g.fill(pos,cy-1,pos+2,cy+2,theme.accent);}
        return y+h+3;
    }
    private void schedule(GuiGraphics g){
        if(workRect.w()<230){
            manual(g,bodyTop,List.of(tr("field",tr("state"),stateLabel()),field("pending",metric("pending")),field("branches",metric("branchesProcessed")),
                field("completed",metric("completed")),tr("field",tr("controlReceipt"),tr("ack."+control.outcome)),field("cursor",metric("branchCursor")),
                field("branchLimit",metric("perWorker")),field("lastPaths",metric("lastPaths")),field("captureQueue",ports("captureQueuedMask")),
                field("captureWork",ports("captureWorkingMask")),tr("scheduleLimits")));return;
        }
        int y=strip(g,true,new String[]{"pending","branches","completed"},new String[]{metric("pending"),metric("branchesProcessed"),metric("completed")});rows(g,y,List.of(
         tr("field",tr("controlReceipt"),tr("ack."+control.outcome)),tr("field",tr("state"),stateLabel()),field("cursor",metric("branchCursor")),field("pending",metric("pending")),
         field("branches",metric("branchesProcessed")),field("branchLimit",metric("perWorker")),field("lastPaths",metric("lastPaths")),
         field("captureQueue",ports("captureQueuedMask")),field("captureWork",ports("captureWorkingMask")),tr("scheduleLimits")));}
    private void diagnostics(GuiGraphics g){
        long now=Util.getMillis();int x=workRect.x(),w=workRect.w(),y=bodyTop;
        var link=live.link(now);boolean measured=live.fresh(now);
        Component headline=stateLabel();
        int color=link!=TerminalTelemetry.Link.LIVE||sampleStale()?WARN:live.number("faultPos")!=null?FAIL:
                live.data.getBoolean("formed")&&measured?status(live.state()):MUTED;
        chrome.panel(g,x,y,w,24,true);SpatialChrome.pageIcon(g,"diagnostics",x+5,y+5,13,color);
        label(g,headline,x+24,y+8,w-29,color);
        var r=new ArrayList<Component>();
        if(live.number("faultPos")!=null){
            r.add(field("faultPosition",coord()));
            if(live.data.contains("fault")){
                Component fault=null;try{fault=Component.Serializer.fromJson(live.data.getString("fault"));}catch(RuntimeException ignored){}
                if(fault!=null)r.add(tr("field",tr("evidence"),fault));}
            var world=BlockPos.of(live.number("faultPos"));var relative=world.subtract(OrbitalTerminalTopology.origin(host));
            var partName=OrbitalTerminalTopology.parts().stream().filter(p->p.offset().equals(relative)).findFirst();
            partName.ifPresent(p->r.add(field("module",p.id())));
        }
        if(!live.connected||live.gap)r.add(tr("reopen"));
        else if(sampleStale())r.add(tr("sampleStale"));
        else if(live.data.contains("formed")&&!live.data.getBoolean("formed"))r.add(tr("formHelp"));
        r.add(tr("field",tr("transport"),tr("link."+key(link))));
        r.add(tr("field",tr("spatial.formation"),live.data.contains("formed")?tr(link==TerminalTelemetry.Link.LIVE?(live.data.getBoolean("formed")?"yes":"no"):"unmeasured"):tr("unmeasured")));
        r.add(field("sample",live.sampled<0?"—":live.sampled+" / "+live.serverTick));
        r.add(tr("history"));for(var it=live.events.descendingIterator();it.hasNext();)r.add(event(it.next()));
        manual(g,y+29,r);
    }
    private void archive(GuiGraphics g){
        int x=workRect.x(),w=workRect.w(),y=bodyTop;
        label(g,tr("r6.archivePlate",archiveSection+1),x+4,y+3,w-8,MUTED);
        label(g,tr("spatial.book."+archiveSection),x+4,y+17,w-8,TEXT);
        var lines=new ArrayList<Component>();
        switch(archiveSection){
            case 0->{lines.add(tr("spatial.guide.structure"));lines.add(field("origin",OrbitalTerminalTopology.origin(host).toShortString()));
                lines.add(field("anchors",Integer.toString(OrbitalTerminalTopology.parts().size())));
                lines.add(tr("spatial.guide.routes",OrbitalTerminalTopology.routes().size()));lines.add(tr("nodeLimits"));}
            case 1->{lines.add(tr("energyStartup"));lines.add(tr("flowEnergy"));lines.add(tr("dysonCircuit"));lines.add(tr("flowMatter"));lines.add(tr("scheduleLimits"));}
            case 2->{lines.add(tr("renderNote"));lines.add(tr(target()==null?"freeCamera":viewport.fromPointer()?"spatial.pointerTarget":"spatial.catalogueTarget"));lines.add(field("seed",metric("seed")));lines.add(tr("spatial.guide.camera"));lines.add(tr("nodeLimits"));}
            default->{lines.add(field("host",host.toShortString()));lines.add(field("dimension",dimension.toString()));
                lines.add(field("sequence",Long.toString(live.sequence)));lines.add(field("sample",live.sampled<0?"—":Long.toString(live.sampled)));
                lines.add(tr("sourceNote"));lines.add(tr("history"));
                for(var i=live.events.descendingIterator();i.hasNext();){var e=i.next();lines.add(event(e));}}
        }manual(g,y+32,lines);
    }
    /** Same flowing document and chapter convention as UKN; wrap instead of truncating prose. */
    private void manual(GuiGraphics g,int y,List<Component> paragraphs){
        int x=workRect.x()+4,w=workRect.w()-9,rows=Math.max(0,(layout.bottom()-y)/12);
        var lines=new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for(var para:paragraphs)lines.addAll(font.split(para,w));
        maxScroll=Math.max(0,lines.size()-rows);
        int start=scroll[page.ordinal()]=Math.min(scroll[page.ordinal()],maxScroll);
        for(int j=start;j<Math.min(lines.size(),start+rows);j++)g.drawString(font,lines.get(j),x,y+12*(j-start),TEXT,false);
    }
    private Component event(TerminalTelemetry.Event e){return tr("event",Long.toString(e.tick()),Component.translatable("gt_shanhai.chaos.orbital.state."+e.state()),e.fault()==null?"—":BlockPos.of(e.fault()).toShortString());}
    private void side(GuiGraphics g,TerminalLayout.SceneRect area){
        int w=area.w(),x=area.x(),top=area.y(),y=top-sideScroll;
        int visibleHeight=inspectH,titleHeight=23,h=36;
        boolean chart=page==Page.OVERVIEW||page==Page.ORBIT||page==Page.CLUSTER||page==Page.SCHEDULE;
        boolean selection=page==Page.OVERVIEW&&structure!=null&&structure.selection()>=0;
        boolean still=page==Page.OVERVIEW&&live.valid(Util.getMillis())&&Long.valueOf(0).equals(live.number("throughput"))&&Long.valueOf(0).equals(live.number("branchesProcessed"));
        if(page==Page.UNIVERSE){observationSide(g,area);return;}
        int cards=switch(page){case OVERVIEW->3+(selection?1:0);case UNIVERSE,RESOURCES->3;case ORBIT,CLUSTER->visibleParts.isEmpty()?1:3;default->2;};
        int preceding=titleHeight+cards*(h+4)-(still?12:0);
        // Do not paint the top half of an unusable graph. A short viewport or a small sample
        // window gets a measured count + actual reading; larger windows retain the time axis.
        int chartHeight=chart?(live.samples.size()>=4&&visibleHeight-preceding>=61?62:29):0;
        int contentHeight=preceding+chartHeight+3;
        sideLimit=Math.max(0,contentHeight-visibleHeight);
        if(sideScroll>sideLimit){sideScroll=sideLimit;y=top-sideScroll;}
        g.enableScissor(x,top,Math.min(width,x+w),Math.min(height,top+visibleHeight));
        try{
        chrome.panel(g,x,top,w,Math.min(visibleHeight,contentHeight),true);
        label(g,tr("r6.inspector."+key(page)).copy().withStyle(net.minecraft.ChatFormatting.BOLD),x+9,y+8,w-26,TEXT);
        SpatialChrome.pageIcon(g,key(page),x+w-17,y+7,10,ACCENT);
        y+=titleHeight;
        switch(page){
            case OVERVIEW->{
                if(selection){var p=OrbitalTerminalTopology.parts().get(structure.selection());
                    y=readout(g,x,y,w,h,tr("r6.selection"),tr("group."+p.group()),Component.literal(OrbitalTerminalTopology.origin(host).offset(p.offset()).toShortString()));}
                y=readout(g,x,y,w,h,tr("r6.ledger"),tr("r6.queue",metric("pending")),tr("r6.done",metric("completed")));

                y=readout(g,x,y,w,h,tr("r6.combined"),still?tr("r6.noAdvance"):tr("r6.throughput",metric("throughput")),
                        still?null:tr("r6.branches",metric("branchesProcessed")));
                y=readout(g,x,y,w,h,tr("r6.energy"),tr("r6.charge",metric("bufferEnergy")),tr("r6.input",metric("extracted")));
                history(g,x,y,w,chartHeight);
            }
            case ORBIT,CLUSTER->{
                if(!visibleParts.isEmpty()){var p=visibleParts.get(Math.min(part,visibleParts.size()-1));
                    y=readout(g,x,y,w,h,tr("selection"),tr("group."+p.group()),Component.literal(p.id()));
                    y=readout(g,x,y,w,h,tr("position"),Component.literal(OrbitalTerminalTopology.origin(host).offset(p.offset()).toShortString()),tr("role."+p.group()));
                }
                y=readout(g,x,y,w,h,tr("activeRoutes"),Component.literal(ports("dysonActive")),field("load",metric("load")));
                history(g,x,y,w,chartHeight);
            }
            case RESOURCES->{
                y=readout(g,x,y,w,h,tr("spatial.energy"),field("axisInput",metric("extracted")),field("energy",metric("bufferEnergy")));
                y=readout(g,x,y,w,h,tr("activeRoutes"),field("routes",ports("dysonAvailable")),field("dysonFee",metric("dysonSpent")));
                readout(g,x,y,w,h,tr("flowMatter"),field("captureQueue",ports("captureQueuedMask")),field("captureWork",ports("captureWorkingMask")));
            }
            case SCHEDULE->{
                y=readout(g,x,y,w,h,tr("spatial.capacity"),field("branches",metric("branchesProcessed")),field("completed",metric("completed")));
                y=readout(g,x,y,w,h,tr("controlReceipt"),tr("ack."+control.outcome),field("cursor",metric("branchCursor")));history(g,x,y,w,chartHeight);
            }
            case DIAGNOSTICS->{y=readout(g,x,y,w,h,tr("transport"),tr("link."+key(live.link(Util.getMillis()))),field("sequence",Long.toString(live.sequence)));
                readout(g,x,y,w,h,tr("faultPosition"),Component.literal(coord()),stateLabel());}
            case ARCHIVE->{y=readout(g,x,y,w,h,tr("host"),Component.literal(host.toShortString()),Component.literal(dimension.toString()));
                readout(g,x,y,w,h,tr("source"),tr("server"),field("anchors",Integer.toString(OrbitalTerminalTopology.parts().size())));}
        }
        }finally{g.disableScissor();}
    }
    private void setObservationData(boolean open){
        focusAfterResize=null;observationData=open;sideScroll=0;
        var item=controls.get("observationData");
        if(item!=null)item.setMessage(tr(open?"r63.hideParams":"r63.showParams"));
        restoreFocus(item!=null&&item.visible?item:controls.get("inspect"));
    }
    private void observationSide(GuiGraphics g,TerminalLayout.SceneRect a){
        int x=a.x(),w=a.w(),top=a.y(),limit=a.h(),textWidth=w-18;
        var t=target();Long sd=live.number("seed");boolean point=t!=null&&viewport.fromPointer(),historical=!live.valid(Util.getMillis());
        if(observationData&&(detailWidth!=textWidth||historical!=detailHistorical||point!=detailPointer||!Objects.equals(t,detailTarget)||!Objects.equals(sd,detailSeed))){
            detailWidth=textWidth;detailTarget=t;detailSeed=sd;detailPointer=point;detailHistorical=historical;
            var rows=new ArrayList<net.minecraft.util.FormattedCharSequence>();
            if(t!=null){
                rows.addAll(font.split(tr(point?"spatial.pointerTarget":"spatial.catalogueTarget"),textWidth));
                for(var c:new Component[]{Component.literal("X  "+Float.toString(t.x())),Component.literal("Y  "+Float.toString(t.y())),
                        Component.literal("Z  "+Float.toString(t.z())),tr("modelRadius",Float.toString(t.radius()))})
                    rows.addAll(font.split(c,textWidth));
            } else rows.addAll(font.split(tr("noTarget"),textWidth));
            rows.addAll(font.split(tr("seed"),textWidth));rows.addAll(font.split(sd!=null&&historical?tr("lastValue",Long.toString(sd)):Component.literal(sd==null?"—":Long.toString(sd)),textWidth));
            detailLines=List.copyOf(rows);
        }
        int buttonTop=Math.min(observationData?27:67,Math.max(1,limit-21)),headH=buttonTop+21,
                contentHeight=headH+(observationData?4+11*detailLines.size():0);
        sideLimit=Math.max(0,contentHeight-limit);sideScroll=Math.min(sideScroll,sideLimit);int y=top;
        g.enableScissor(x,top,Math.min(width,x+w),Math.min(height,top+limit));
        try{
            chrome.panel(g,x,top,w,Math.min(limit,contentHeight),true);
            if(buttonTop>=20){
                label(g,tr("r6.inspector.universe").copy().withStyle(net.minecraft.ChatFormatting.BOLD),x+9,y+7,w-25,TEXT);
                SpatialChrome.pageIcon(g,"universe",x+w-17,y+6,10,ACCENT);
            }
            if(!observationData&&buttonTop>=35)label(g,t==null?tr("noTarget"):tr("morph."+t.kind()),x+9,y+23,textWidth,TEXT);
            if(!observationData&&buttonTop>=48)label(g,tr(t!=null?"r63.locked":currentUniverse()?"freeCamera":"r63.viewUnavailable"),x+9,y+36,textWidth,t==null?MUTED:ACCENT);
            if(!observationData&&buttonTop>=62)label(g,tr(!previewEnabled()?"previewOff":low?"qualityLow":"qualityStd"),x+9,y+50,textWidth,MUTED);
            var toggle=controls.get("observationData");
            if(toggle!=null){toggle.setX(x+5);toggle.setY(y+buttonTop);toggle.setWidth(w-10);
                toggle.visible=toggle.getY()>=top&&toggle.getY()+toggle.getHeight()<=top+limit;}
            if(observationData&&limit>headH){
                int start=top+headH;g.enableScissor(x,start,Math.min(width,x+w),Math.min(height,top+limit));
                try{int row=start+2-sideScroll;for(var line:detailLines){if(row+9>start&&row<top+limit)g.drawString(font,line,x+9,row,TEXT,false);row+=11;}}
                finally{g.disableScissor();}
            }
        }finally{g.disableScissor();}
    }
    private int readout(GuiGraphics g,int x,int y,int w,int h,Component k,Component a,Component b){

        label(g,k,x+9,y+2,w-17,MUTED);
        label(g,a,x+9,y+14,w-17,TEXT);
        if(b!=null)label(g,b,x+9,y+26,w-17,0xffb8cbd0);
        return y+h+4-(b==null?12:0);
    }
    private void history(GuiGraphics g,int x,int y,int w,int h){
        int n=live.samples.size();if(h<=0)return;
        var sampleCount=tr("r6.range",n);
        g.fill(x+8,y,x+w-8,y+1,LINE);
        if(h<55||n<4){
            label(g,tr("field",tr("r6.sampler"),sampleCount.getString()),x+9,y+4,w-17,MUTED);
            Component last=n==0?tr("r6.noSamples"):tr("r6.trendNow",live.samples.getLast().load());
            if(n>0&&!live.valid(Util.getMillis()))last=tr("lastValue",last);
            label(g,last,x+9,y+16,w-17,TEXT);return;
        }
        label(g,tr("spatial.historyTitle"),x+8,y+4,w-16,MUTED);
        int count=live.samples.size();int spanMin=100,spanMax=0;for(var p:live.samples){spanMin=Math.min(spanMin,p.load());spanMax=Math.max(spanMax,p.load());}
        String range=count+"/90    "+spanMin+"–"+spanMax+"%";
        int legendX=x+w-7-font.width(range);if(legendX>=x+8+font.width(tr("spatial.historyTitle")))g.drawString(font,range,legendX,y+4,MUTED,false);
        int left=x+20,right=x+w-7,top=y+17,bottom=y+h-13;
        long first=live.samples.getFirst().tick(),last=live.samples.getLast().tick();if(last<=first||bottom<=top)return;
        g.fill(left,top,left+1,bottom+1,LINE);g.fill(left,bottom,right,bottom+1,LINE);if(top+3<bottom)g.fill(left,top,right,top+1,0x3555667b);
        label(g,Component.literal("100"),x+4,top-2,16,MUTED);label(g,Component.literal("0"),x+10,bottom-6,8,MUTED);
        int xx=-1,yy=0,nearest=Integer.MAX_VALUE;TerminalTelemetry.Sample hovered=null;
        for(var p:live.samples){int px=left+(int)Math.round((p.tick()-first)/(double)(last-first)*(right-left)),py=bottom-Math.round(Math.clamp(p.load(),0,100)*(bottom-top)/100f);
            if(xx>=0)line(g,xx,yy,px,py,theme.accent);xx=px;yy=py;g.fill(px,py,px+1,py+1,TEXT);
            if(Math.abs(pointerX-px)<nearest){nearest=Math.abs(pointerX-px);hovered=p;}}
        if(pointerX>=left&&pointerX<=right&&pointerY>=top&&pointerY<=bottom&&hovered!=null)overflow=tr("spatial.chartPoint",Long.toString(hovered.tick()),hovered.load(),count,spanMin,spanMax);
        int nowValue=live.samples.getLast().load();
        var ticks=Component.literal("t "+first+"–"+last);var lastLabel=live.valid(Util.getMillis())?Component.literal(nowValue+"%"):tr("lastValue",nowValue+"%");int reserved=font.width(lastLabel)+10;
        label(g,ticks,x+6,bottom+2,w-10-reserved,MUTED);g.drawString(font,lastLabel,x+w-reserved,bottom+2,TEXT,false);
    }
    private boolean overInspector(double x,double y){return inspectW>0&&x>=inspectX&&x<inspectX+inspectW&&y>=inspectY&&y<inspectY+inspectH;}
    public boolean mouseClicked(double x,double y,int b){
        focusAfterResize=null;
        if(toast.contains(x,y))return true;
        if(extraTools&&!palette.contains(x,y)){
            Tab more=controls.get("moreTools");
            if(more==null||!more.isMouseOver(x,y)){extraTools=false;dragging=false;rebuild("moreTools");return true;}
        }
        if(overInspector(x,y)&&!palette.contains(x,y)){
            var params=controls.get("observationData");if(params!=null&&params.visible&&params.isMouseOver(x,y))return params.mouseClicked(x,y,b);
            return true;
        }
        pointerDispatch=true;focusAfterClick=null;try{
            if(palette.contains(x,y)){for(Tab item:java.util.List.copyOf(controls.values()))if(item.secondary&&item.mouseClicked(x,y,b))return true;return true;}
            if(super.mouseClicked(x,y,b))return true;
        }
        finally{pointerDispatch=false;if(focusAfterClick!=null&&!children().contains(getFocused()))setFocused(focusAfterClick);focusAfterClick=null;}
        if(modelPage()&&inModel(x,y)&&structure!=null&&(b==0||b==1)){drag=0;dragging=true;return true;}
        if(inView(x,y)&&viewport!=null&&(b==0||b==1)){drag=0;dragging=true;return true;}
        if(mapH>0&&(page==Page.ORBIT||page==Page.CLUSTER)&&x>=mapX&&y>=mapY&&x<mapX+mapW&&y<mapY+mapH){
            double best=36;int hit=-1;for(int i=0;i<visibleParts.size();i++){var p=visibleParts.get(i);double dx=x-projectX(p),dy=y-projectY(p),d=dx*dx+dy*dy;if(d<best){hit=i;best=d;}}
            if(hit>=0){part=hit;selectedId=visibleParts.get(hit).id();scroll[page.ordinal()]=0;}return true;}return false;}
    private boolean inWork(double x,double y){return !toast.contains(x,y)&&!overInspector(x,y)&&workRect!=null&&workRect.contains(x,y);}
    private boolean currentUniverse(){return page==Page.UNIVERSE&&viewport!=null&&viewport.isCurrentObservation()&&previewEnabled()&&live.valid(Util.getMillis());}
    private boolean inView(double x,double y){return currentUniverse()&&inWork(x,y);}
    public boolean mouseDragged(double x,double y,int b,double dx,double dy){
        if(dragging&&modelPage()&&structure!=null){drag+=Math.abs(dx)+Math.abs(dy);structure.orbit(dx,dy);invalidateScene();return true;}
        if(dragging&&currentUniverse()&&(b==0||b==1)){drag+=Math.abs(dx)+Math.abs(dy);if(b==0)viewport.orbit(dx,dy);else viewport.pan(dx,dy);return true;}
        return super.mouseDragged(x,y,b,dx,dy);}
    public boolean mouseReleased(double x,double y,int b){
        boolean activeDrag=dragging;dragging=false;
        if(activeDrag&&modelPage()&&structure!=null){if(b==0&&drag<3&&inModel(x,y)){structure.pick((float)(x-modelRect.x())/modelRect.w(),(float)(y-modelRect.y())/modelRect.h(),page==Page.ORBIT?visibleParts:OrbitalTerminalTopology.parts());
            if(page==Page.ORBIT&&structure.selection()>=0){
                var hit=OrbitalTerminalTopology.parts().get(structure.selection());
                int i=visibleParts.indexOf(hit);if(i>=0){part=i;selectedId=hit.id();}
            }invalidateScene();}return true;}if(activeDrag&&b==0&&drag<3&&viewport!=null&&inView(x,y)){viewport.pick((x-frameX)/frameW,(y-frameY)/frameH);return true;}return super.mouseReleased(x,y,b);}
    public boolean mouseScrolled(double x,double y,double dy){
        if(palette.contains(x,y))return true;
        if(toast.contains(x,y))return true;
        if(overInspector(x,y)){sideScroll=Math.clamp(sideScroll-(int)Math.signum(dy)*18,0,sideLimit);return true;}
        if(modelPage()&&inModel(x,y)&&structure!=null){structure.zoom(dy);invalidateScene();return true;}
        if(inView(x,y)&&viewport!=null){viewport.zoom(dy);invalidateScene();return true;}
        if(x>=layout.content()&&x<layout.right()&&y>=bodyTop&&y<layout.bottom()){scroll[page.ordinal()]=Math.max(0,Math.min(maxScroll,scroll[page.ordinal()]-(int)Math.signum(dy)));return true;}
        return super.mouseScrolled(x,y,dy);}
    public boolean keyPressed(int k,int scan,int mods){
        if(extraTools){
            if(k==GLFW.GLFW_KEY_ESCAPE){extraTools=false;rebuild("moreTools");return true;}
            var enabled=menuItems.stream().filter(t->t.visible&&t.active).toList();
            if(enabled.isEmpty())return true;
            int at=enabled.indexOf(getFocused());
            if(k==GLFW.GLFW_KEY_ENTER||k==GLFW.GLFW_KEY_KP_ENTER||k==GLFW.GLFW_KEY_SPACE){
                enabled.get(Math.max(0,at)).onPress();return true;
            }
            int stride=palette.w()>=154&&enabled.size()>2?2:1;
            int step=switch(k){case GLFW.GLFW_KEY_TAB->(mods&GLFW.GLFW_MOD_SHIFT)!=0?-1:1;
                case GLFW.GLFW_KEY_LEFT->-1;case GLFW.GLFW_KEY_RIGHT->1;case GLFW.GLFW_KEY_UP->-stride;case GLFW.GLFW_KEY_DOWN->stride;default->0;};
            if(step!=0)restoreFocus(enabled.get(Math.floorMod(at+step,enabled.size())));
            return true;
        }
        if(page==Page.UNIVERSE&&observationData&&inspectorVisible()){
            if(k==GLFW.GLFW_KEY_ESCAPE){setObservationData(false);return true;}
            var data=controls.get("observationData");
            if(data!=null&&(data.visible&&getFocused()==data||"observationData".equals(focusAfterResize))){
                int pageStep=Math.max(11,inspectH-54);
                switch(k){
                    case GLFW.GLFW_KEY_UP -> sideScroll=Math.max(0,sideScroll-11);
                    case GLFW.GLFW_KEY_DOWN -> sideScroll=Math.min(sideLimit,sideScroll+11);
                    case GLFW.GLFW_KEY_PAGE_UP -> sideScroll=Math.max(0,sideScroll-pageStep);
                    case GLFW.GLFW_KEY_PAGE_DOWN -> sideScroll=Math.min(sideLimit,sideScroll+pageStep);
                    case GLFW.GLFW_KEY_HOME -> sideScroll=0;case GLFW.GLFW_KEY_END -> sideScroll=sideLimit;
                    case GLFW.GLFW_KEY_LEFT,GLFW.GLFW_KEY_RIGHT -> {}
                    default -> {return super.keyPressed(k,scan,mods);}
                }return true;
            }
        }
        if(full&&k==GLFW.GLFW_KEY_ESCAPE){full=false;rebuild("full");return true;}
        if(k>=GLFW.GLFW_KEY_1&&k<=GLFW.GLFW_KEY_8){select(Page.values()[k-GLFW.GLFW_KEY_1]);return true;}
        if(modelPage()&&structure!=null){switch(k){
            case GLFW.GLFW_KEY_LEFT->structure.orbit(-9,0);case GLFW.GLFW_KEY_RIGHT->structure.orbit(9,0);
            case GLFW.GLFW_KEY_UP->structure.orbit(0,-9);case GLFW.GLFW_KEY_DOWN->structure.orbit(0,9);
            case GLFW.GLFW_KEY_HOME->structure.reset();case GLFW.GLFW_KEY_EQUAL,GLFW.GLFW_KEY_KP_ADD->structure.zoom(1);
            case GLFW.GLFW_KEY_MINUS,GLFW.GLFW_KEY_KP_SUBTRACT->structure.zoom(-1);
            default->{return super.keyPressed(k,scan,mods);}
        }invalidateScene();return true;}
        if(currentUniverse()){switch(k){
            case GLFW.GLFW_KEY_LEFT->viewport.orbit(-9,0);case GLFW.GLFW_KEY_RIGHT->viewport.orbit(9,0);
            case GLFW.GLFW_KEY_UP->viewport.orbit(0,-9);case GLFW.GLFW_KEY_DOWN->viewport.orbit(0,9);
            case GLFW.GLFW_KEY_EQUAL,GLFW.GLFW_KEY_KP_ADD->viewport.zoom(1);case GLFW.GLFW_KEY_MINUS,GLFW.GLFW_KEY_KP_SUBTRACT->viewport.zoom(-1);
            case GLFW.GLFW_KEY_HOME->viewport.lock(-1);default->{return super.keyPressed(k,scan,mods);}
        }return true;}
        if(k==GLFW.GLFW_KEY_PAGE_DOWN||k==GLFW.GLFW_KEY_PAGE_UP){scroll[page.ordinal()]=Math.clamp(scroll[page.ordinal()]+(k==GLFW.GLFW_KEY_PAGE_DOWN?4:-4),0,maxScroll);return true;}
        return super.keyPressed(k,scan,mods);}
}
