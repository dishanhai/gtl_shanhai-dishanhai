package com.dishanhai.gt_shanhai.client.gui.chaos;

import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalActionStyle;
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
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography;
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalTypography.Role;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import java.util.*;
import com.dishanhai.gt_shanhai.client.gui.terminal.TerminalFeedback;
import com.dishanhai.sh_better_ui.client.gui.scaled.InterruptibleAnimation;
import com.dishanhai.sh_better_ui.client.gui.scaled.Spring;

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
    private final TerminalTypography letters=new TerminalTypography();
    private final SpatialChrome chrome=new SpatialChrome();
    private OrbitalTerminalStructure structure;
    private final OrbitalTerminalStructure.View[] cameras=new OrbitalTerminalStructure.View[Page.values().length];
    private boolean previewWasEnabled=previewEnabled();
    private OrbitalTerminalViewport structureTarget;
    private TerminalLayout.SceneRect modelRect,workRect,drawerRect=TerminalToastArea.EMPTY;
    private String markerMode="none";private int markerExtent;
    private final Vector4f marker=new Vector4f();
    private final boolean[] inspectors=new boolean[Page.values().length];
    private boolean fullscreenInspector;
    private boolean raw,volume=true,isolate,observationData,overviewReturn,replaceScene;
    private String cachedFaultJson;
    private Component cachedFaultMessage;
    private OrbitalTerminalViewport.Target detailTarget;
    private Long detailSeed;
    private boolean detailPointer,detailHistorical;
    private int detailWidth=-1;
    private List<net.minecraft.util.FormattedCharSequence> detailLines=List.of();
    private int sideScroll,sideLimit;
    private final int[] inspectorScroll=new int[Page.values().length];
    private TerminalLayout.SceneRect toast=TerminalToastArea.EMPTY;
    private boolean pointerDispatch,extraTools,modulePicker;
    private TerminalLayout.CommandBand commands;
    private TerminalLayout.SceneRect palette=TerminalToastArea.EMPTY,moduleRect=TerminalToastArea.EMPTY;
    private TerminalLayout.SceneRect confirmation=TerminalToastArea.EMPTY,phaseRect=TerminalToastArea.EMPTY;
    private String primaryId;
    private net.minecraft.client.gui.components.events.GuiEventListener focusAfterClick;
    private String focusAfterResize;
    private final TerminalFeedback feedback = new TerminalFeedback();
    private final InterruptibleAnimation drawer = new InterruptibleAnimation(Spring.PANEL, 0f);
    private String evidence="unknown";
    private int severity;
    private float warningAccent;
    private int inspectX,inspectY,inspectW,inspectH,archiveSection;
    private final int[] chapterScroll=new int[4];
    private long alertAt;private Component notice;private int noticeColor;private String seenOutcome="";
    private TerminalTelemetry.Link seenLink;private Long seenFault;
    private long seed, lastRequest, opened=Util.getMillis();
    private boolean full,low,reduced,flat,stopped;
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
                s.control.receipt(p.replyTo(),p.result());long now=Util.getMillis();s.sampleEvidence(now);s.observeControl(now);}
        }
    }
    @Override public void resize(Minecraft client,int width,int height){
        dragging=false;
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
        if(theme==null){SpatialAudio.LINK.play();theme=new TerminalStyle();low=theme.low;reduced=theme.reduced;}
        sampleEvidence(Util.getMillis());
        rebuild(null);
    }
    private final class Tab extends AbstractButton {
        final Runnable action;final boolean nav;final int idx;
        Tab(int x,int y,int w,int h,Component c,Runnable r,boolean n,int index){
            super(x,y,w,h,c);action=r;nav=n;idx=index;
            if(font.width(c)>w-(n?25:12))setTooltip(Tooltip.create(c));
        }
        void row(int x,int y,int w,int h){setX(x);setY(y);setWidth(w);height=h;}
        public void onPress(){
            if(!nav&&controls.get("action")!=this&&controls.get("confirmAction")!=this)StarLifterTerminalSounds.ADJUST.play();
            if(secondary)extraTools=false;
            action.run();
            if(secondary)rebuild("moreTools");
        }
        protected void updateWidgetNarration(NarrationElementOutput n){defaultButtonNarrationText(n);}
        private SpatialChrome.Glyph glyph;private Component caption;private boolean primary,secondary,direct;
        protected void renderWidget(GuiGraphics g,int mx,int my,float dt){
            boolean selected=nav&&page.ordinal()==idx,hover=isHoveredOrFocused();
            int x=getX(),y=getY(),fg=active?TEXT:TerminalActionStyle.DISABLED.ink;
            var metrics=layout.metrics(); float zoom=height>=metrics.actionHeight()?metrics.chromeScale():1f;
            if(this==controls.get("modules")){
                if(hover||modulePicker)chrome.panel(g,x,y,width,height,true);
                if(height<metrics.units(25)){
                    SpatialChrome.pageIcon(g,"identity",x+4,y+(height-12)/2,12,theme.accent);
                    int slot=Math.min(10,height-2);
                    label(g,tr("page."+key(page)),x+20,y+(height-em(Role.BODY,slot))/2,width-23,TEXT,Role.BODY,slot);
                    pageAccent(g,x+20,y+height-2,width-23);
                    if(pointerKeyboardFocus()==this)TerminalActionStyle.focus(g,x,y,width,height,1);
                    return;
                }
                SpatialChrome.pageIcon(g,"identity",x+metrics.units(6),y+metrics.units(6),metrics.units(15),theme.accent);
                var brand=tr("r6.brand");
                int titleSlot=metrics.units(12),bodySlot=metrics.units(10);
                var group=tr("r6.group");int room=width-metrics.units(49);
                label(g,brand,x+metrics.units(28),y+metrics.units(5),room,TEXT,Role.TITLE,titleSlot);
                int off=textWidth(brand,Role.TITLE,titleSlot)+metrics.units(8);
                if(off+textWidth(group,Role.LABEL,bodySlot)<room)label(g,group,x+metrics.units(28)+off,y+metrics.units(5),room-off,MUTED,Role.LABEL,bodySlot);
                int nameY=y+metrics.units(17);
                label(g,tr("page."+key(page)),x+metrics.units(28),nameY,room,MUTED,Role.BODY,bodySlot);
                pageAccent(g,x+metrics.units(28),y+height-2,room);
                int mid=x+width-12,cy=y+height/2,sign=modulePicker?-1:1;
                line(g,mid-3,cy-sign,mid,cy+2*sign,theme.accent);line(g,mid,cy+2*sign,mid+3,cy-sign,theme.accent);
            }else if(nav){
                if(selected||hover)g.fill(x,y,x+width,y+height,selected?SELECT:HOVER);
                if(selected)g.fill(x,y+5,x+1,y+height-5,theme.accent);
                boolean text=width>=metrics.units(43);int sz=metrics.units(12),dx=text?metrics.units(6):(width-sz)/2;
                SpatialChrome.pageIcon(g,key(Page.values()[idx]),x+dx,y+(height-sz)/2,sz,selected?theme.accent:MUTED);
                if(text){
                    int slot=metrics.units(11);
                    var name=textWidth(getMessage(),Role.ACTION,slot)<=width-metrics.units(25)?getMessage():tr("r6.nav."+key(Page.values()[idx]));
                    label(g,name,x+metrics.units(23),y+(height-em(Role.ACTION,slot))/2,width-metrics.units(25),selected?TEXT:MUTED,Role.ACTION,slot);
                }
            }else{
                var icon=glyph;
                if(primary){
                    boolean waiting=this==controls.get("action")&&control.pending();
                    var paint=waiting?TerminalActionStyle.PENDING:
                            TerminalActionStyle.action(active,this==controls.get("confirmAction"),hover,false);
                    paint.paint(g,x,y,width,height,4);
                    fg=paint.ink;
                    if(waiting)icon=SpatialChrome.Glyph.WAIT;
                }else if(direct||hover||secondary){
                    g.fill(x,y,x+width,y+height,hover?HOVER:SELECT);fg=active?(direct||hover?TEXT:MUTED):fg;
                }else if(active)fg=MUTED;
                int sz=Math.round(11*zoom);
                if(icon!=null&&width<Math.round(39*zoom)){
                    SpatialChrome.toolIcon(g,icon,x+(width-sz)/2,y+(height-sz)/2,sz,fg);
                }else{
                    int dx=Math.round(6*zoom);
                    if(icon!=null){SpatialChrome.toolIcon(g,icon,x+dx,y+(height-sz)/2,sz,fg);dx=Math.round(22*zoom);}
                    var text=caption!=null?caption:getMessage();
                    Role role=primary?Role.ACTION:Role.BODY;
                    int slot=Math.round((primary?12:10)*zoom);
                    label(g,text,x+dx,y+(height-em(role,slot))/2,width-dx-4,fg,role,slot);
                }
            }
            if(this==controls.get("inspect")){
                float amount=drawer.sample(Util.getMillis(),reduced);
                int length=Math.round(Math.max(0,width-6)*amount);
                if(length>0)g.fill(x+3,y+height-2,x+3+length,y+height-1,LINE);
            }
            if(pointerKeyboardFocus()==this)TerminalActionStyle.focus(g,x,y,width,height,primary?4:1);
        }
    }
    private void pageAccent(GuiGraphics g,int x,int y,int room){
        float accent=feedback.pageAccent(Util.getMillis(),reduced);
        if(accent>0f&&room>0)g.fill(x,y,x+Math.min(room,layout.metrics().units(28)),y+1,
                Math.round(accent*128f)<<24 | (ACCENT&0xffffff));
    }
    private net.minecraft.client.gui.components.events.GuiEventListener pointerKeyboardFocus(){
        return minecraft!=null&&minecraft.getLastInputType().isKeyboard()?getFocused():null;
    }
    private Tab button(String id,int x,int y,int w,Component text,Runnable run){
        var b=addRenderableWidget(new Tab(x,y,Math.max(1,w),id.equals("observationData")?18:layout.metrics().actionHeight(),text,run,false,-1));controls.put(id,b);return b;
    }
    private Tab actionButton(String id,Component text,Runnable run){return button(id,0,0,1,text,run);}
    private void rebuild(String focus){
        clearWidgets();tabs.clear();controls.clear();menuItems.clear();layout=TerminalLayout.of(width,height,full,toast);
        chrome.dirty();
        moduleRect=modulePicker?layout.modulePicker(toast,page==Page.OVERVIEW):TerminalToastArea.EMPTY;
        confirmation=TerminalToastArea.EMPTY;
        if(!full){
            var metrics=layout.metrics();int titleSlot=metrics.units(12),bodySlot=metrics.units(10);
            int textWidth=Math.max(textWidth(tr("r6.brand"),Role.TITLE,titleSlot)+metrics.units(8)+textWidth(tr("r6.group"),Role.LABEL,bodySlot),
                    textWidth(tr("page."+key(page)),Role.BODY,bodySlot));
            var trigger=layout.moduleTrigger(textWidth+metrics.units(51),toast);
            var choose=addRenderableWidget(new Tab(trigger.x(),trigger.y(),trigger.w(),trigger.h(),tr("r7.modules"),this::toggleModules,false,-1));
            choose.visible=trigger.h()>0;
            controls.put("modules",choose);choose.setTooltip(Tooltip.create(tr("r7.choosePage",tr("page."+key(page)))));
            if(moduleRect.w()>0)for(Page p:Page.values()){
                int i=p.ordinal();var slot=layout.moduleSlot(moduleRect,i);
                var t=addRenderableWidget(new Tab(slot.x(),slot.y(),slot.w(),slot.h(),tr("page."+key(p)),()->select(p),true,i));tabs.add(t);
            }
        }
        switch(page){
            case OVERVIEW->{
                actionButton("action",machineButtonLabel(),this::changeMachine);
                actionButton("observe",tr("r7.observe"),()->select(Page.UNIVERSE));
                actionButton("overviewFull",tr("fullscreen"),()->{select(Page.UNIVERSE);overviewReturn=true;toggleFull();});
                actionButton("diagnosticDetail",tr("spatial.conditionsAction"),()->select(Page.DIAGNOSTICS));
                actionButton("resetModel",tr("spatial.fit"),()->{if(structure!=null){structure.reset();invalidateScene();}});
                actionButton("partFocus",tr("nextPart"),()->{if(structure!=null)nextStructure();});
                actionButton("raw",tr(raw?"spatial.closeData":"spatial.raw"),()->{raw=!raw;rebuild("raw");});
            }
            case UNIVERSE->{
                var moreData=actionButton("observationData",tr(observationData?"r63.hideParams":"r63.showParams"),()->setObservationData(!observationData));
                moreData.visible=false;
                actionButton("resetCamera",tr("spatial.fit"),()->{if(viewport!=null){viewport.reset();invalidateScene();}});
                actionButton("full",tr(full?"restore":"fullscreen"),this::toggleFull);
                actionButton("core",tr("lockCore"),()->{if(viewport!=null){viewport.lock(-1);SpatialAudio.SAMPLE.play();}});
                actionButton("object",tr("nextObject"),()->{if(viewport!=null&&viewport.count()>0)viewport.lock(Math.floorMod(viewport.selection()+1,viewport.count()));});
                actionButton("quality",tr(low?"qualityLow":"qualityStd"),()->{low=!low;rebuild("quality");});
            }
            case CLUSTER,ORBIT->{
                if(page==Page.ORBIT){
                    actionButton("geometry",tr(isVolume()?"spatial.map":"spatial.volume"),()->{volume=!volume;dragging=false;rebuild("geometry");invalidateScene();});
                    var iso=actionButton("isolate",tr(isolate?"spatial.allParts":"spatial.isolate"),()->{isolate=!isolate;rebuild("isolate");invalidateScene();});iso.active=isVolume();controls.get("geometry").active=previewEnabled();
                }
                actionButton("filter",tr("filter",tr("group."+GROUPS[group])),()->{do {group=(group+1)%GROUPS.length;} while(page==Page.CLUSTER && !(group==0||group==1||group==4||group==5));part=0;selectedId=null;scroll[page.ordinal()]=0;rebuild("filter");});
                actionButton("layer",tr("slice."+layer),()->{layer=(layer+1)%3;part=0;selectedId=null;if(page==Page.ORBIT&&isVolume()&&structure!=null)structure.sectionView(layer);rebuild("layer");invalidateScene();});
                actionButton("object",tr("nextPart"),()->{if(!visibleParts.isEmpty()){part=(part+1)%visibleParts.size();selectedId=visibleParts.get(part).id();scroll[page.ordinal()]=0;if(isVolume()&&page==Page.ORBIT)focusPart();}});
            }
            case RESOURCES->actionButton("supplyConditions",tr("r6.supplyConditions"),()->select(Page.DIAGNOSTICS));
            case SCHEDULE->actionButton("action",machineButtonLabel(),this::changeMachine);
            case DIAGNOSTICS->{
                actionButton("refresh",tr("refresh"),()->{request(OrbitalTerminalPacket.Action.REFRESH);lastRequest=Util.getMillis();});
                actionButton("locateFault",tr("r7.locate"),this::locateFault);
            }
            case ARCHIVE->{
                actionButton("chapter",tr("spatial.chapter",archiveSection+1),()->{
                    chapterScroll[archiveSection]=scroll[page.ordinal()];archiveSection=(archiveSection+1)%4;
                    scroll[page.ordinal()]=chapterScroll[archiveSection];rebuild("chapter");
                });
                actionButton("motion",tr(reduced?"motionOff":"motionOn"),()->{reduced=!reduced;rebuild("motion");});
                actionButton("sample",tr("cadence",interval),()->{interval=TerminalTelemetry.nextInterval(interval);rebuild("sample");});
                boolean opticsLocked = low || theme.highContrast;
                var material = tr(flat || opticsLocked ? "materialFlat" : "materialLayer");
                if (opticsLocked) material = material.copy().append(" · ").append(low ? tr("qualityLow")
                        : Component.translatable("gt_shanhai.star_lifter.terminal.workbench.settings.effect.high_contrast"));
                actionButton("material",material,()->{flat=!flat;rebuild("material");}).active=!opticsLocked;
                actionButton("quality",tr(low?"qualityLow":"qualityStd"),()->{low=!low;rebuild("quality");});
            }
        }
        if(!previewEnabled()){
            for(String id:new String[]{"core","object","resetCamera","resetModel","partFocus"})
                if((page==Page.UNIVERSE||page==Page.OVERVIEW)&&controls.containsKey(id))controls.get(id).active=false;
        }
        primaryId=switch(page){case OVERVIEW,SCHEDULE->"action";case UNIVERSE->"full";case CLUSTER->"filter";case ORBIT->"geometry";
            case RESOURCES->"supplyConditions";case DIAGNOSTICS->"refresh";case ARCHIVE->"chapter";};
        Tab main=controls.get(primaryId),direct=controls.get(page==Page.DIAGNOSTICS?"locateFault":"overviewFull");
        if(direct!=null&&page==Page.DIAGNOSTICS){
            direct.active=faultPart()!=null&&previewEnabled();
            direct.visible=direct.active;
        }
        var tools=new ArrayList<>(List.of(switch(page){
            case OVERVIEW->new String[]{"observe","diagnosticDetail","resetModel","partFocus","raw"};
            case UNIVERSE->new String[]{"core","object","resetCamera","quality"};
            case ORBIT->new String[]{"filter","layer","object","isolate"};case CLUSTER->new String[]{"layer","object"};
            case ARCHIVE->new String[]{"material","quality","sample","motion"};default->new String[0];}));
        Component detail=tr(inspectorVisible()?"r6.closeDetails":"r6.openDetails");
        int mainSlot=layout.metrics().units(12),bodySlot=layout.metrics().units(10);
        int mainLength=primaryId.equals("action")?Math.max(textWidth(tr("control.waiting"),Role.ACTION,mainSlot),Math.max(textWidth(tr("start"),Role.ACTION,mainSlot),textWidth(tr("stop"),Role.ACTION,mainSlot))):textWidth(main.getMessage(),Role.ACTION,mainSlot);
        int directLength=direct!=null&&direct.visible?textWidth(direct.getMessage(),Role.BODY,bodySlot):0;
        int toolsWidth=tools.isEmpty()&&directLength==0?-1:textWidth(tr("r6.tools"),Role.BODY,bodySlot);
        commands=layout.commands(mainLength,directLength,toolsWidth,textWidth(detail,Role.BODY,bodySlot),toast);
        if(directLength>0&&commands.direct()==0)tools.addFirst(page==Page.DIAGNOSTICS?"locateFault":"overviewFull");
        // A diagnostic shortcut uses the slot directly when present, without showing an empty tools menu.
        if(tools.isEmpty()&&commands.more()>0)commands=layout.commands(mainLength,directLength,-1,textWidth(detail,Role.BODY,bodySlot),toast);
        int bx=commands.x(),dy=layout.dockY();
        int targetH=layout.metrics().dockActionHeight();
        main.row(bx,dy,commands.primary(),targetH);main.primary=true;
        main.glyph=switch(page){case OVERVIEW,SCHEDULE->live.data.getBoolean("enabled")?SpatialChrome.Glyph.STOP:SpatialChrome.Glyph.START;
            case RESOURCES->SpatialChrome.Glyph.CONDITIONS;case UNIVERSE->full?SpatialChrome.Glyph.EXIT:SpatialChrome.Glyph.FULL;
            case CLUSTER->SpatialChrome.Glyph.FILTER;case ORBIT->SpatialChrome.Glyph.MODEL;case DIAGNOSTICS->SpatialChrome.Glyph.REFRESH;
            case ARCHIVE->SpatialChrome.Glyph.MANUAL;};
        int detailX=bx+commands.primary()+layout.metrics().gap();
        bx=detailX+commands.detail()+layout.metrics().gap();
        if(directLength>0){
            direct.glyph=page==Page.DIAGNOSTICS?SpatialChrome.Glyph.CONDITIONS:SpatialChrome.Glyph.FULL;
            if(commands.direct()>0){direct.row(commands.x()+commands.width()-commands.direct(),dy,commands.direct(),targetH);direct.direct=true;
                if(page==Page.OVERVIEW&&layout.metrics().compact())direct.caption=Component.translatable("options.fullscreen");}
        }
        if(!tools.isEmpty()){Tab more=button("moreTools",bx,dy,commands.more(),tr(extraTools?"spatial.hideTools":"spatial.moreTools"),()->{modulePicker=false;extraTools=!extraTools;rebuild(extraTools?"firstTool":"moreTools");});
            more.row(bx,dy,commands.more(),targetH);more.glyph=SpatialChrome.Glyph.TOOLS;more.caption=tr("r6.tools");more.setTooltip(Tooltip.create(more.getMessage()));bx+=commands.more()+4;}
        else extraTools=false;
        Tab inspect=button("inspect",detailX,dy,commands.detail(),tr("spatial.inspector"),this::toggleInspector);
        inspect.row(detailX,dy,commands.detail(),targetH);
        inspect.glyph=SpatialChrome.Glyph.DETAILS;inspect.caption=detail;inspect.direct=inspectorVisible();
        inspect.setTooltip(Tooltip.create(tr(inspectorVisible()?"r6.closeDetails":"r6.openDetails")));
        if(inspectorVisible()){
            actionButton("drawerClose",tr("r6.closeDetails"),this::toggleInspector).visible=false;
            actionButton("drawerPrev",Component.translatable("spectatorMenu.previous_page"),()->scrollInspector(-1)).visible=false;
            actionButton("drawerNext",Component.translatable("spectatorMenu.next_page"),()->scrollInspector(1)).visible=false;
        }
        palette=extraTools?layout.palette(tools.size(),toast,commands):TerminalToastArea.EMPTY;
        int cols=layout.paletteColumns(palette.w());int bw=(palette.w()-8-3*(cols-1))/cols;
        for(int k=0;k<tools.size();k++){
            Tab item=controls.get(tools.get(k));item.visible=extraTools;item.secondary=true;menuItems.add(item);
            if(!extraTools)continue;
            item.setX(palette.x()+4+k%cols*(bw+3));item.setY(palette.y()+4+k/cols*(layout.metrics().actionHeight()+1));item.setWidth(bw);
            item.setTooltip(Tooltip.create(item.getMessage()));}
        if (primaryId.equals("action")) {
            main.active = allowed(Util.getMillis()) && !control.pending() && !control.armed();
            if (control.armed()) {
                var submit = tr(control.confirmingStop() ? "control.confirmStop" : "control.confirmStart");
                var cancel = tr("control.cancel");
                int submitWidth = layout.metrics().units(font.width(submit) + 30), cancelWidth = layout.metrics().units(font.width(cancel) + 20);
                confirmation = layout.confirmation(commands, Math.max(layout.metrics().units(224), submitWidth + cancelWidth + 23), toast);
                int x = confirmation.x() + 8, y = confirmation.y() + confirmation.h() - layout.metrics().actionHeight() - 5;
                int room = confirmation.w() - 21;
                submitWidth = Math.min(submitWidth, Math.max(1, room - cancelWidth));
                cancelWidth = Math.min(cancelWidth, Math.max(1, room - submitWidth));
                button("cancelAction", x, y, cancelWidth, cancel, this::cancelMachine).direct = true;
                var confirm = button("confirmAction", x + cancelWidth + 5, y, submitWidth, submit, this::confirmMachine);
                confirm.primary = true;
                confirm.glyph = main.glyph;
            }
        }
        // When a full-width toast leaves only a strip, this is a modal page chooser, not two overpainted toolbars.
        if(moduleRect.w()>0)for(Tab control:controls.values()){
            if(moduleRect.intersects(control.getX(),control.getY(),control.getWidth(),control.getHeight()))control.visible=false;
        }
        bodyTop=layout.top();frameH=mapH=0;
        if("firstModule".equals(focus)&&!tabs.isEmpty())restoreFocus(tabs.get(page.ordinal()));
        else if("firstTool".equals(focus))restoreFocus(menuItems.stream().filter(t->t.active).findFirst().orElse(controls.get("moreTools")));
        else if(focus!=null){
            if(focus.startsWith("page.")&&!tabs.isEmpty())restoreFocus(tabs.get(page.ordinal()));
            else if(controls.containsKey(focus))restoreFocus(controls.get(focus));
        }
    }
    private void restoreFocus(net.minecraft.client.gui.components.events.GuiEventListener target){setFocused(target);if(pointerDispatch)focusAfterClick=target;}
    private boolean inspectorVisible(){return full?fullscreenInspector:inspectors[page.ordinal()];}
    private void toggleModules(){
        dragging=false;extraTools=false;modulePicker=!modulePicker;
        rebuild(modulePicker?"firstModule":"modules");
    }
    private void toggleFull(){
        if(!full)inspectorScroll[page.ordinal()]=sideScroll;
        dragging=false;extraTools=false;modulePicker=false;fullscreenInspector=false;
        sideScroll=full?inspectorScroll[page.ordinal()]:0;full=!full;drawer.snapTo(inspectorVisible()?1f:0f);
        if(!full&&overviewReturn){overviewReturn=false;select(Page.OVERVIEW);rebuild("overviewFull");}else rebuild("full");
    }
    private Component machineButtonLabel(){return tr(control.pending()?"control.waiting":live.data.getBoolean("enabled")?"stop":"start");}
    private void toggleInspector(){
        boolean visible=!inspectorVisible();
        if(full)fullscreenInspector=visible;else inspectors[page.ordinal()]=visible;
        TerminalFeedback.drawer(drawer,visible,Util.getMillis(),reduced);
        dragging=false;rebuild("inspect");
    }
    private void select(Page p){if(page==p){if(modulePicker)toggleModules();return;}StarLifterTerminalSounds.NAVIGATE.play();dragging=false;groupByPage[page.ordinal()]=group;layerByPage[page.ordinal()]=layer;selectionByPage[page.ordinal()]=selectedId;
        if(structure!=null&&isStructurePage(page))cameras[page.ordinal()]=structure.view();
        if(!full)inspectorScroll[page.ordinal()]=sideScroll;
        page=p;overviewReturn=false;focusAfterResize=null;modulePicker=false;extraTools=false;sideScroll=inspectorScroll[p.ordinal()];sideLimit=0;if(structure!=null&&isStructurePage(p))structure.view(cameras[p.ordinal()]);group=groupByPage[p.ordinal()];layer=layerByPage[p.ordinal()];selectedId=selectionByPage[p.ordinal()];part=0;cachedFilter=Integer.MIN_VALUE;full=false;drawer.snapTo(inspectorVisible()?1f:0f);control.disarm();feedback.pageChanged(Util.getMillis(),reduced);rebuild(null); restoreFocus(controls.get("modules"));}
    private static String key(Enum<?> e){return e.name().toLowerCase(Locale.ROOT);}
    private void request(OrbitalTerminalPacket.Action a){ShanhaiNetwork.CHANNEL.sendToServer(new OrbitalTerminalPacket.Request(session,a));}
    private boolean allowed(long now){return live.valid(now) && live.number("controlRevision")!=null && live.data.contains("enabled");}
    private void observeControl(long now){control.observe(allowed(now),live.data.getBoolean("enabled"),live.data.getLong("controlRevision"));}
    private void changeMachine(){
        long now=Util.getMillis();if(!allowed(now)||control.pending()||control.armed())return;
        control.arm(live.data.getBoolean("enabled"),live.data.getLong("controlRevision"));
        rebuild("cancelAction");
    }
    private void cancelMachine(){
        control.disarm();
        rebuild("action");
    }
    private void confirmMachine(){
        long now=Util.getMillis();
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
        long now=Util.getMillis();sampleEvidence(now);observeControl(now);control.tick(now);observeNotice(now);
        if (!control.armed() && controls.containsKey("confirmAction")) rebuild("action");
        if(live.connected && now-lastRequest>=interval*50L){lastRequest=now;request(OrbitalTerminalPacket.Action.REFRESH);}
        Tab b=controls.get("action");
        if(b!=null){b.glyph=live.data.getBoolean("enabled")?SpatialChrome.Glyph.STOP:SpatialChrome.Glyph.START;
            b.active=allowed(now)&&!control.pending()&&!control.armed();
            var label=machineButtonLabel();
            if(!label.equals(b.caption)){
                b.caption=label;b.setMessage(label);
                b.setTooltip(Tooltip.create(control.pending()?tr("ack.pending"):label));
            }}
        Tab locate=controls.get("locateFault");
        if(locate!=null&&((faultPart()!=null&&previewEnabled())!=locate.active))rebuild(currentFocus());
        }}
    private void sampleEvidence(long now){
        evidence=live.operatorEvidence(now);
        severity=TerminalStyle.evidenceSeverity(evidence);
    }
    private void observeNotice(long now){
        var link=live.link(now);var fault=live.number("faultPos");
        if(seenLink!=null&&seenLink!=link)showNotice(tr("link."+key(link)),link==TerminalTelemetry.Link.LIVE?OK:WARN,now);
        seenLink=link;
        if(fault!=null&&!Objects.equals(seenFault,fault)){showNotice(tr("field",tr("faultPosition"),coord()),FAIL,now);SpatialAudio.FAULT.play();}
        seenFault=fault;
        String receipt=control.receiptKey();
        if(!seenOutcome.equals(receipt)){seenOutcome=receipt;
            if(!control.outcome.isEmpty()&&!control.outcome.equals("pending")){
                boolean applied=control.outcome.equals("applied");
                showNotice(tr(receipt),applied?OK:WARN,now);
                (applied?StarLifterTerminalSounds.SUCCESS:StarLifterTerminalSounds.REJECT).play();
            }
        }
    }
    private void showNotice(Component value,int color,long now){notice=value;noticeColor=color;alertAt=now;}
    private void overlay(GuiGraphics g,long now){
        if(notice==null||now-alertAt>=3400||page==Page.SCHEDULE)return;
        int w=Math.min(workRect.w(),218),x=workRect.x();
        if(w<=22)return;
        var rows=letters.wrap(font,notice,w-16);
        int count=Math.min(rows.size(),3),h=count*11+10,y=layout.bottom()-h-3;
        chrome.panel(g,x,y,w,h,true);g.fill(x+3,y+5,x+5,y+h-5,noticeColor);
        for(int i=0;i<count;i++)letters.row(g,font,rows.get(i),x+10,y+6+i*11,TEXT);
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
            +" gui="+width+"x"+height+" full="+full+" low="+low+" reduced="+reduced+" flat="+flat+" glass="+chrome.materialState()
            +" toast="+toast.x()+","+toast.y()+","+toast.w()+","+toast.h()+" inspector="+inspectorVisible()+" focus="+currentFocus()+" drawer="+inspectX+","+inspectY+","+inspectW+","+inspectH
            +" projectedBody="+(page==Page.UNIVERSE&&viewport!=null&&viewport.focusPoint(marker)?Math.round(width*marker.x)+","+Math.round(height*marker.y):"-")
            +" sentControls="+control.sequence()+" controlRevision="+live.numberText("controlRevision")+" receipt="+control.receiptKey()+" marker="+markerMode+","+markerExtent+" work="+bounds(workRect)+" scene="+(modelRect==null?"-":modelRect.x()+","+modelRect.y()+","+modelRect.w()+","+modelRect.h())
            +" layer="+layer+" isolate="+isolate+" volume="+volume+" selection="+(selectedId==null?"-":selectedId)
            +" moduleRect="+bounds(moduleRect)+" phaseRect="+bounds(phaseRect)+" confirmation="+bounds(confirmation)+" armed="+control.armed()
            +" modules="+modulePicker+" menuRect="+bounds(palette)+" menuNavEdge="+(layout.content()-layout.pad())+" primary="+primaryId+" commandY="+commandsY()+" dockY="+layout.dockY()+" navCount="+tabs.size()+" menu="+extraTools+" visibleTools="+controls.values().stream().filter(t->t.secondary&&t.visible).count()
            +" navPath="+SpatialChrome.navPath()+" navIcon="+captureNavIcon()+" advanced="+observationData+" dataScroll="+sideScroll+","+sideLimit+" dataRows="+(observationData?detailLines.size():0)+" evidence="+live.operatorEvidence(Util.getMillis())+" targetVia="+(target()==null?"free":viewport.fromPointer()?"pointer":"catalogue")+" solidHit="+(structure==null?"-":structure.hitOwner())+" previewAllocated="+(structureTarget!=null||viewport!=null||structure!=null)+" previewEnabled="+previewEnabled()+" camera="+(modelPage()&&structure!=null?structure.cameraState():page==Page.UNIVERSE&&viewport!=null?viewport.cameraState():"-");
    }
    private String captureNavIcon(){
        var opener=controls.get("modules");
        if(opener==null)return "-";
        int offset=layout.metrics().units(6);
        return (opener.getX()+offset)+","+(opener.getY()+offset)+","+layout.metrics().units(15);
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
    public void removed(){feedback.close();drawer.close();chrome.close();releasePreviews();if(!stopped){stopped=true;if(minecraft!=null&&minecraft.getConnection()!=null)request(OrbitalTerminalPacket.Action.CLOSE);}super.removed();}
    private int em(Role role, int slot) { return role.em(width, height, slot); }
    private int textWidth(Component value, Role role, int slot) { return letters.width(font, value, em(role, slot), role); }

    private void label(GuiGraphics g,Component t,int x,int y,int w,int color) {
        label(g,t,x,y,w,color,Role.BODY,10);
    }

    private void label(GuiGraphics g, Component t, int x, int y, int w, int color, Role role, int slot) {
        if (letters.draw(g,font,t,x,y,w,em(role,slot),color,role)
                && pointerX>=x && pointerX<x+w && pointerY>=y-2 && pointerY<y+slot+1) overflow=t;
    }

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
        if(!toast.equals(current)){toast=current;rebuild(currentFocus());}
        overflow=null;pointerX=mx;pointerY=my;
        long now=Util.getMillis();boolean show=inspectorVisible();
        // Layout, underlying capture size and hit targets switch once; animate only local chrome.
        drawerRect=show?layout.inspector(layout.metrics().drawerWidth(),layout.bottom()-bodyTop,bodyTop,toast):TerminalToastArea.EMPTY;
        warningAccent=feedback.warningAccent(severity,now,reduced||low);
        inspectX=drawerRect.x();inspectY=drawerRect.y();inspectW=drawerRect.w();inspectH=drawerRect.h();
        replaceScene=layout.metrics().compact()&&show&&drawerRect.h()>0;
        workRect=layout.workspace(bodyTop,drawerRect,toast);markerMode="none";markerExtent=0;phaseRect=TerminalToastArea.EMPTY;
        chrome.scene(g,width,height,mx,my,now-opened,low,flat,theme.highContrast,reduced,()->{if(!replaceScene)backdrop(g,now);});
        if(!full)header(g,now);
        maxScroll=0;
        if(!replaceScene)switch(page){case OVERVIEW->overview(g);case UNIVERSE->universe(g);case CLUSTER,ORBIT->engineering(g);case RESOURCES->resources(g);case SCHEDULE->schedule(g);case DIAGNOSTICS->diagnostics(g);case ARCHIVE->archive(g);}
        Tab parameter=controls.get("observationData");if(parameter!=null)parameter.visible=false;
        if(drawerRect.h()>0){
            drawDrawer(g,drawerRect);
            int edge=Math.round(90f*(1f-drawer.sample(now,reduced)));
            if(edge>0 && drawerRect.h()>8)g.fill(drawerRect.x()+1,drawerRect.y()+4,drawerRect.x()+2,
                    drawerRect.y()+Math.min(34,drawerRect.h()-3),edge<<24 | (ACCENT&0xffffff));
        }
        overlay(g,now);
        if(palette.w()>0)chrome.panel(g,palette.x(),palette.y(),palette.w(),palette.h(),true);
        if(moduleRect.w()>0)chrome.panel(g,moduleRect.x(),moduleRect.y(),moduleRect.w(),moduleRect.h(),true);
        dockPlate(g,primaryId);dockPlate(g,"inspect");dockPlate(g,"moreTools");dockPlate(g,page==Page.OVERVIEW?"overviewFull":"locateFault");
        if (control.armed() && confirmation.w() > 0) {
            var a = confirmation;
            chrome.panel(g, a.x(), a.y(), a.w(), a.h(), true);
            var hint = tr(control.confirmingStop() ? "control.stopHint" : "control.startHint");
            var lines = letters.wrap(font,hint, Math.max(1, a.w() - 16));
            for (int i = 0; i < Math.min(lines.size(), 2); i++) {
                letters.row(g,font,lines.get(i), a.x() + 8, a.y() + 6 + i * 10, TEXT);
            }
        }
        restoreResizedFocus();
        super.render(g,mx,my,delta);
        if(overflow!=null&&!toast.contains(mx,my))g.renderComponentTooltip(font,List.of(overflow),mx,my);
    }
    private void header(GuiGraphics g,long now){
        int y=layout.pad()+6,edge=layout.headRight();
        var launcher=controls.get("modules");
        var link=severity>0?stateLabel():tr("r6.link."+key(live.link(now)));
        int ink=severity==2?FAIL:severity==1?WARN:linkColor();
        int w=font.width(link)+10,x=edge-w;
        if(x>launcher.getX()+launcher.getWidth()+10){
            g.fill(x,y+3,x+3,y+6,ink);
            if(warningAccent>0f)g.fill(x-1,y+7,x+4,y+8,Math.round(185*warningAccent)<<24 | (ink&0xffffff));
            label(g,link,x+7,y,w-7,ink);
        }
    }
    private int linkColor(){return switch(live.link(Util.getMillis())){case LIVE->OK;case STALE,DISCONNECTED->WARN;case CONNECTING->MUTED;};}
    private boolean sampleStale(){return live.sampled>=0 && !live.fresh(Util.getMillis());}
    private int conditionColor(){return evidenceColor(evidence,live.state());}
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
        for(int i=start;i<list.size()&&i-start<cap;i++){int yy=y+(i-start)*16;label(g,list.get(i),x+3,yy+3,w-4,TEXT,Role.BODY,13);if(i==start)g.fill(x,yy+3,x+1,yy+10,theme.accent);}}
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
        if(raw){manual(g,y,List.of(tr("field",tr("state"),stateLabel()),tr("field",tr("operational"),flag("operational")),tr("field",tr("computing"),flag("computing")),field("load",metric("load")),field("throughput",metric("throughput")),field("completed",metric("completed")),field("pending",metric("pending")),field("energy",metric("bufferEnergy")),field("branches",metric("branchesProcessed")),field("seed",metric("seed")),structure!=null&&structure.ready()?tr("spatial.archiveModel",structure.blocks()):tr("unmeasured")));return;}
        Component state = stateLabel();
        int sw = Math.min(w, Math.clamp(textWidth(state,Role.TITLE,16) + 24, 144, 242));
        int inner = Math.max(1, sw - 20);
        var explanation = evidence.equals("none") ? List.<net.minecraft.util.FormattedCharSequence>of()
                : letters.wrap(font,tr("r63.condition."+evidence), inner);
        int lines = Math.min(2, explanation.size()), tone=evidenceColor(evidence,live.state());
        phaseRect = new TerminalLayout.SceneRect(x, y, sw, 34 + lines * 10);
        chrome.panel(g, x, y, sw, phaseRect.h(), false);
        label(g, tr("state"), x + 10, y + 5, inner, MUTED, Role.LABEL, 10);
        label(g, state, x + 10, y + 16, inner, tone, Role.TITLE, 16);
        for (int i = 0; i < lines; i++) {
            letters.row(g,font,explanation.get(i), x + 10, y + 33 + i * 10, tone==FAIL||tone==WARN?tone:MUTED);
        }
        if(layout.bottom()-bodyTop>=112){
            int ly=layout.bottom()-37;
            if(w>=190)metricBand(g,ly,new String[]{"pending","completed"},
                    new String[]{metric("pending"),metric("completed")});
            else metricBand(g,ly,new String[]{"pending"},new String[]{metric("pending")});
        }
        if(!previewEnabled()){label(g,tr("previewOff"),x+4,y+phaseRect.h()+5,w-8,MUTED);return;}
        if(structure==null||!structure.ready()){label(g,tr(structure!=null&&structure.failed()?"spatial.meshFailed":"spatial.meshPending"),x+4,y+phaseRect.h()+5,w-8,MUTED);return;}
        if(structure.selection()>=0){var part=OrbitalTerminalTopology.parts().get(structure.selection());if(projectPart(part))
            marker(g,marker,tr("field",tr("group."+part.group()),part.id()));}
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
    private boolean inModel(double x,double y){return !replaceScene&&modelRect!=null&&modelRect.contains(x,y)&&!toast.contains(x,y)&&!overInspector(x,y);}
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
            markerMode="edge";int tx=left,ty=top;chrome.panel(g,tx,ty,tw+2,13,true);
            g.fill(tx,ty+2,tx+2,ty+11,theme.accent);label(g,name,tx+5,ty+3,tw-6,TEXT);return;
        }
        if(x<left||x>right-4||y<top||y>bottom)return;
        markerMode="ring";int radius=r,color=theme.accent;
        for(int quadrant=0;quadrant<4;quadrant++)for(int step=0;step<3;step++){
            double a=(quadrant*90+23+step*12)*Math.PI/180,b=a+Math.PI/15;
            line(g,x+(int)Math.round(radius*Math.cos(a)),y+(int)Math.round(radius*Math.sin(a)),x+(int)Math.round(radius*Math.cos(b)),y+(int)Math.round(radius*Math.sin(b)),color);
        }
        int tx=Math.clamp(x+radius+15,left,right-tw-2),ty=Math.clamp(y-radius-17,bodyTop+1,layout.bottom()-20);
        line(g,x+(int)(radius*.72),y-(int)(radius*.72),tx+2,ty+9,0xc8d8d8dc);
        chrome.panel(g,tx,ty,tw,13,true);label(g,name,tx+4,ty+3,tw-8,TEXT);
    }
    private void universe(GuiGraphics g){
        frameX=0;frameY=0;frameW=width;frameH=height;
        if(!previewEnabled()){label(g,tr("previewOff"),workRect.x()+3,bodyTop+3,workRect.w()-6,MUTED);return;}
        if(!live.valid(Util.getMillis())||live.number("seed")==null){label(g,stateLabel(),workRect.x()+3,bodyTop+3,workRect.w()-6,WARN);return;}
        if(viewport==null||!viewport.isReady()){label(g,tr("rendererPending"),workRect.x()+3,bodyTop+3,workRect.w()-6,WARN);return;}
        var selected=target();if(selected!=null&&viewport.focusPoint(marker))marker(g,marker,tr("morph."+selected.kind()));
        if(!full){
            var help=tr("cameraHelp");int x=workRect.x()+3,y=layout.bottom()-11;
            if(font.width(help)<workRect.w()/2)label(g,help,x,y,workRect.w()-6,MUTED);
        }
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
                line(g,projectX(link.source()),projectY(link.source()),projectX(link.target()),projectY(link.target()), powered?0xff9eb3cb:0xff4a627e);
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
    private int metricBand(GuiGraphics g,int y,String[] keys,String[] values){
        int w=Math.min(page==Page.OVERVIEW?253:505,workRect.w()),x=workRect.x(),step=w/keys.length;
        chrome.panel(g,x,y,w,34,false);
        for(int i=0;i<keys.length;i++){
            int l=x+i*step;
            label(g,tr(keys[i]),l+8,y+5,step-16,MUTED,Role.LABEL,11);
            label(g,Component.literal(values[i]),l+8,y+17,step-16,TEXT,Role.FIGURE,16);
        }
        return y+44;
    }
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
        chrome.panel(g,x,y,w,h,false);SpatialChrome.pageIcon(g,icon,x+4,y+(h-13)/2,13,theme.accent);
        label(g,tr(from),x+20,y+3,mid-x-20-sp,MUTED);label(g,Component.literal(a),x+20,y+h-11,mid-x-20-sp,TEXT);
        label(g,tr(to),mid+sp+4,y+3,w/2-sp-11,MUTED);label(g,Component.literal(b),mid+sp+4,y+h-11,w/2-sp-11,TEXT);
        int cy=y+h/2;if(motion)g.fill(mid-sp,cy,mid+sp,cy+1,LINE);else g.fill(mid,cy-2,mid+1,cy+3,LINE);
        if(motion&&reported!=null&&reported>0&&live.valid(Util.getMillis())){
            int pos=mid;if(!reduced)pos=mid-sp+(int)(Util.getMillis()%1100)*(2*sp-2)/1100;
            g.fill(pos,cy-1,pos+2,cy+2,theme.accent);}
        return y+h+3;
    }
    private void schedule(GuiGraphics g){
        int y=metricBand(g,bodyTop,new String[]{"pending","branches","completed"},
                new String[]{metric("pending"),metric("branchesProcessed"),metric("completed")});
        var receipt=tr(control.receiptKey());
        manual(g,y,List.of(tr("field",tr("controlReceipt"),receipt.copy().withStyle(st->st.withColor(control.outcome.equals("applied")?TEXT:control.outcome.equals("denied")?WARN:MUTED))),
                tr("field",tr("state"),stateLabel()),field("cursor",metric("branchCursor")),
                field("branchLimit",metric("perWorker")),field("lastPaths",metric("lastPaths")),
                field("captureQueue",ports("captureQueuedMask")),field("captureWork",ports("captureWorkingMask")),tr("scheduleLimits")));
    }
    private Part faultPart(){
        Long position=live.number("faultPos");if(position==null||!live.valid(Util.getMillis()))return null;
        var relative=BlockPos.of(position).subtract(OrbitalTerminalTopology.origin(host));
        for(var item:OrbitalTerminalTopology.parts())if(item.offset().equals(relative))return item;
        return null;
    }
    private void locateFault(){
        var fault=faultPart();if(fault==null||!previewEnabled())return;
        select(Page.ORBIT);volume=true;isolate=false;group=0;layer=0;selectedId=fault.id();cachedFilter=Integer.MIN_VALUE;
        prepareParts();
        if(structure!=null)focusPart();
        rebuild("geometry");invalidateScene();
    }
    private void diagnostics(GuiGraphics g){
        int x=workRect.x(),w=Math.min(272,workRect.w()),y=bodyTop;
        int color=conditionColor();
        chrome.panel(g,x,y,w,44,true);
        SpatialChrome.pageIcon(g,"diagnostics",x+w-25,y+9,13,color);
        label(g,tr("r7.finding"),x+10,y+7,w-39,MUTED);
        label(g,stateLabel(),x+10,y+21,w-20,color,Role.ALERT,16);
        var data=new ArrayList<Component>();
        if(live.number("faultPos")!=null){
            data.add(field("faultPosition",coord()));
            data.add(faultEvidence());
            var related=faultPart();if(related!=null)data.add(field("module",related.id()));
        }else{
            if(!evidence.equals("link")&&!evidence.equals("stale"))data.add(tr("r63.condition."+evidence));
        }
        if(!live.connected||live.gap)data.add(tr("reopen"));
        else if(sampleStale())data.add(tr("sampleStale"));
        else if(live.data.contains("formed")&&!live.data.getBoolean("formed"))data.add(tr("formHelp"));
        data.add(Component.empty());
        data.add(tr("history").copy().withStyle(net.minecraft.ChatFormatting.BOLD));
        for(var it=live.events.descendingIterator();it.hasNext();){
            var e = it.next();
            var state = Component.translatable("gt_shanhai.chaos.orbital.state."+e.state());
            state.append("   ").append(muted(tr("eventTick", Long.toString(e.tick()))));
            if (e.fault()!=null) state.append("   ").append(muted(Component.literal(BlockPos.of(e.fault()).toShortString())));
            data.add(state);
        }
        manual(g,y+54,data);
    }
    private void archive(GuiGraphics g){
        int x=workRect.x(),w=workRect.w(),y=bodyTop;
        label(g,tr("r6.archivePlate",archiveSection+1),x+4,y+3,w-8,MUTED);
        label(g,tr("spatial.book."+archiveSection),x+4,y+17,w-8,TEXT,Role.TITLE,16);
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
        int x=workRect.x()+4,w=Math.max(1,Math.min(508,workRect.w()-9)),rows=Math.max(0,(layout.bottom()-y)/13);
        var lines=new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for(var para:paragraphs){if(para.getString().isEmpty())lines.add(net.minecraft.util.FormattedCharSequence.EMPTY);else lines.addAll(letters.wrap(font,para,w));}
        maxScroll=Math.max(0,lines.size()-rows);
        int start=scroll[page.ordinal()]=Math.min(scroll[page.ordinal()],maxScroll);
        for(int j=start;j<Math.min(lines.size(),start+rows);j++)letters.row(g,font,lines.get(j),x,y+13*(j-start),TEXT);
        if(maxScroll>0&&rows>0){
            int track=rows*13,thumb=Math.max(8,track*rows/lines.size()),pos=y+(track-thumb)*start/maxScroll;
            g.fill(x+w+1,y,x+w+2,y+track,LINE);g.fill(x+w+1,pos,x+w+3,pos+thumb,MUTED);
        }
    }
    private Component event(TerminalTelemetry.Event e){
        var state=Component.translatable("gt_shanhai.chaos.orbital.state."+e.state());
        return e.fault()==null?tr("r7.event",Long.toString(e.tick()),state):tr("event",Long.toString(e.tick()),state,BlockPos.of(e.fault()).toShortString());
    }
    private void dockPlate(GuiGraphics g,String id){
        var b=controls.get(id);if(b!=null&&b.visible&&!b.secondary)chrome.panel(g,b.getX()-1,b.getY()-1,b.getWidth()+2,b.getHeight()+2,false);
    }
    private void scrollInspector(int direction){
        sideScroll=Math.clamp(sideScroll+direction*Math.max(12,inspectH-48),0,sideLimit);
    }
    private void drawDrawer(GuiGraphics g,TerminalLayout.SceneRect r){
        int footer=r.h()>=106?25:0;
        chrome.panel(g,r.x(),r.y(),r.w(),r.h(),true);
        side(g,new TerminalLayout.SceneRect(r.x(),r.y(),r.w(),r.h()-footer));
        inspectH=r.h();
        var close=controls.get("drawerClose");
        if(close!=null){close.row(r.x()+r.w()-25,r.y()+2,23,18);close.caption=Component.literal("×");close.visible=true;}
        var prev=controls.get("drawerPrev");var next=controls.get("drawerNext");
        if(prev!=null&&next!=null){
            prev.visible=next.visible=footer>0&&sideLimit>0;
            if(prev.visible){int w=(r.w()-18)/2,y=r.y()+r.h()-23;
                prev.row(r.x()+6,y,w,19);next.row(r.x()+12+w,y,w,19);
                prev.active=sideScroll>0;next.active=sideScroll<sideLimit;
            }
        }
    }
    private void side(GuiGraphics g,TerminalLayout.SceneRect area){
        if(page==Page.UNIVERSE){observationSide(g,area);return;}
        int x=area.x(),y=area.y(),w=area.w(),h=area.h(),heading=25;
        var values=new ArrayList<Component>();
        switch(page){
            case OVERVIEW->{
                if(structure!=null&&structure.selection()>=0){
                    var chosen=OrbitalTerminalTopology.parts().get(structure.selection());
                    values.add(tr("field",tr("group."+chosen.group()),chosen.id()));
                    values.add(field("position",OrbitalTerminalTopology.origin(host).offset(chosen.offset()).toShortString()));
                }
                values.add(field("throughput",metric("throughput")));values.add(field("branches",metric("branchesProcessed")));
                values.add(field("axisInput",metric("extracted")));
                values.add(tr("r7.readiness",flag("formed"),flag("enabled")));
                values.add(field("energy",metric("bufferEnergy")));
                if(workRect.w()<190||layout.bottom()-bodyTop<112){
                    values.add(field("completed",metric("completed")));
                    if(layout.bottom()-bodyTop<112)values.add(field("pending",metric("pending")));
                }
            }
            case ORBIT,CLUSTER->{
                if(!visibleParts.isEmpty()){
                    var chosen=visibleParts.get(Math.min(part,visibleParts.size()-1));
                    values.add(tr("field",tr("group."+chosen.group()),chosen.id()));
                    if(page==Page.ORBIT&&isVolume())values.add(tr("role."+chosen.group()));
                }
                values.add(field("activeRoutes",ports("dysonActive")));
                values.add(field("load",metric("load")));
            }
            case RESOURCES->{
                values.add(field("routes",ports("dysonAvailable")));values.add(field("dysonFee",metric("dysonSpent")));
                values.add(tr("configuration"));values.add(field("capEnergy",live.numberText("perExtractor")));
            }
            case SCHEDULE->{values.add(field("load",metric("load")));values.add(field("throughput",metric("throughput")));}
            case DIAGNOSTICS->{
                values.add(tr("field",tr("spatial.formation"),flag("formed")));
                values.add(field("sequence",Long.toString(live.sequence)));
                values.add(evidenceValue("sample", live.sampled<0?"—":Long.toString(live.sampled)));
                values.add(evidenceValue("serverTick", live.serverTick<0?"—":Long.toString(live.serverTick)));
                values.add(tr("sourceNote"));
            }
            case ARCHIVE->{
                values.add(field("host",host.toShortString()));values.add(field("dimension",dimension.toString()));
                values.add(tr("field",tr("source"),tr("server")));
            }
            case UNIVERSE->throw new IllegalStateException();
        }
        var lines=new ArrayList<net.minecraft.util.FormattedCharSequence>();
        for(var value:values)lines.addAll(letters.wrap(font,value,w-20));
        boolean chart=page==Page.OVERVIEW||page==Page.ORBIT||page==Page.CLUSTER||page==Page.SCHEDULE;
        int preceding=heading+lines.size()*13+5,graph=chart?(live.samples.size()>=4?62:29):0,
                actual=Math.min(h,preceding+graph+5);
        inspectH=actual;sideLimit=Math.max(0,preceding+graph+5-actual);sideScroll=Math.min(sideScroll,sideLimit);
        chrome.panel(g,x,y,w,actual,true);
        label(g,tr("r6.inspector."+key(page)).copy().withStyle(net.minecraft.ChatFormatting.BOLD),x+9,y+8,w-25,TEXT);
        if(!inspectorVisible())SpatialChrome.pageIcon(g,key(page),x+w-17,y+7,10,theme.accent);
        g.enableScissor(x,y+heading,Math.min(width,x+w),y+actual);
        try{
            int lineY=y+heading-sideScroll;
            for(var line:lines){if(lineY+9>=y+heading&&lineY<y+actual)letters.row(g,font,line,x+9,lineY,TEXT);lineY+=13;}
            if(chart)history(g,x,y+preceding-sideScroll,w,graph);
        }finally{g.disableScissor();}
    }
    private void setObservationData(boolean open){
        focusAfterResize=null;observationData=open;sideScroll=0;
        var item=controls.get("observationData");
        if(item!=null)item.setMessage(tr(open?"r63.hideParams":"r63.showParams"));
        restoreFocus(item!=null&&item.visible?item:controls.get("inspect"));
    }
    private static Component muted(Component text) {
        return text.copy().withStyle(style -> style.withColor(MUTED & 0xffffff));
    }
    private Component evidenceValue(String name, String value) {
        return tr("field", muted(tr(name)), value);
    }
    private void observationSide(GuiGraphics g,TerminalLayout.SceneRect a){
        int x=a.x(),w=a.w(),top=a.y(),limit=a.h(),textWidth=w-18;
        var t=target();Long sd=live.number("seed");boolean point=t!=null&&viewport.fromPointer(),historical=!live.valid(Util.getMillis());
        if(observationData&&(detailWidth!=textWidth||historical!=detailHistorical||point!=detailPointer||!Objects.equals(t,detailTarget)||!Objects.equals(sd,detailSeed))){
            detailWidth=textWidth;detailTarget=t;detailSeed=sd;detailPointer=point;detailHistorical=historical;
            var rows=new ArrayList<net.minecraft.util.FormattedCharSequence>();
            if(t!=null){
                rows.addAll(letters.wrap(font,muted(tr(point?"spatial.pointerTarget":"spatial.catalogueTarget")),textWidth));
                rows.addAll(letters.wrap(font,muted(tr("r6.position")),textWidth));
                for(var c:new Component[]{axis("X",t.x()),axis("Y",t.y()),axis("Z",t.z()),tr("modelRadius",Float.toString(t.radius()))})
                    rows.addAll(letters.wrap(font,c,textWidth));
            } else rows.addAll(letters.wrap(font,tr("noTarget"),textWidth));
            rows.addAll(letters.wrap(font,muted(tr("seed")),textWidth));rows.addAll(letters.wrap(font,sd!=null&&historical?tr("lastValue",Long.toString(sd)):Component.literal(sd==null?"—":Long.toString(sd)),textWidth));
            detailLines=List.copyOf(rows);
        }
        int buttonTop=Math.min(observationData?27:53,Math.max(1,limit-21)),headH=buttonTop+21,
                contentHeight=headH+(observationData?4+11*detailLines.size():0);
        sideLimit=Math.max(0,contentHeight-limit);sideScroll=Math.min(sideScroll,sideLimit);int y=top;
        g.enableScissor(x,top,Math.min(width,x+w),Math.min(height,top+limit));
        try{
            chrome.panel(g,x,top,w,Math.min(limit,contentHeight),true);
            if(buttonTop>=20){
                label(g,tr("r6.inspector.universe").copy().withStyle(net.minecraft.ChatFormatting.BOLD),x+9,y+7,w-25,TEXT);
                if(!inspectorVisible())SpatialChrome.pageIcon(g,"universe",x+w-17,y+6,10,ACCENT);
            }
            if(!observationData&&buttonTop>=35)label(g,t==null?tr("noTarget"):tr("morph."+t.kind()),x+9,y+23,textWidth,TEXT);
            if(!observationData&&buttonTop>=48)label(g,tr(t!=null?"r63.locked":currentUniverse()?"freeCamera":"r63.viewUnavailable"),x+9,y+36,textWidth,t==null?MUTED:ACCENT);
            var toggle=controls.get("observationData");
            if(toggle!=null){toggle.setX(x+5);toggle.setY(y+buttonTop);toggle.setWidth(w-10);
                toggle.visible=toggle.getY()>=top&&toggle.getY()+toggle.getHeight()<=top+limit;}
            if(observationData&&limit>headH){
                int start=top+headH;g.enableScissor(x,start,Math.min(width,x+w),Math.min(height,top+limit));
                try{int row=start+2-sideScroll;for(var line:detailLines){if(row+9>start&&row<top+limit)letters.row(g,font,line,x+9,row,TEXT);row+=11;}}
                finally{g.disableScissor();}
            }
        }finally{g.disableScissor();}
    }
    private static Component axis(String name, float value) {
        return Component.empty().append(muted(Component.literal(name + "   "))).append(Float.toString(value));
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
        if (control.armed()) {
            if (controls.get("cancelAction").mouseClicked(x,y,b)) return true;
            if (controls.get("confirmAction").mouseClicked(x,y,b)) return true;
            if (b==0 && !confirmation.contains(x,y)) cancelMachine();
            return true;
        }
        if(modulePicker){
            for(var item:List.copyOf(tabs))if(item.mouseClicked(x,y,b))return true;
            toggleModules();return true;
        }
        if(extraTools&&!palette.contains(x,y)){
            Tab more=controls.get("moreTools");
            if(more==null||!more.isMouseOver(x,y)){extraTools=false;dragging=false;rebuild("moreTools");return true;}
        }
        if(overInspector(x,y)&&!palette.contains(x,y)){
            var close=controls.get("drawerClose");var prev=controls.get("drawerPrev");var next=controls.get("drawerNext");
            if(close!=null&&close.visible&&close.mouseClicked(x,y,b)||prev!=null&&prev.visible&&prev.mouseClicked(x,y,b)||next!=null&&next.visible&&next.mouseClicked(x,y,b))return true;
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
        if(!replaceScene&&mapH>0&&(page==Page.ORBIT||page==Page.CLUSTER)&&x>=mapX&&y>=mapY&&x<mapX+mapW&&y<mapY+mapH){
            double best=36;int hit=-1;for(int i=0;i<visibleParts.size();i++){var p=visibleParts.get(i);double dx=x-projectX(p),dy=y-projectY(p),d=dx*dx+dy*dy;if(d<best){hit=i;best=d;}}
            if(hit>=0){part=hit;selectedId=visibleParts.get(hit).id();scroll[page.ordinal()]=0;}return true;}return false;}
    private boolean inWork(double x,double y){return !toast.contains(x,y)&&!overInspector(x,y)&&workRect!=null&&workRect.contains(x,y);}
    private boolean currentUniverse(){return page==Page.UNIVERSE&&viewport!=null&&viewport.isCurrentObservation()&&previewEnabled()&&live.valid(Util.getMillis());}
    private boolean inView(double x,double y){return !replaceScene&&currentUniverse()&&inWork(x,y);}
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
        if(palette.contains(x,y)||modulePicker||control.armed())return true;
        if(toast.contains(x,y))return true;
        if(overInspector(x,y)){sideScroll=Math.clamp(sideScroll-(int)Math.signum(dy)*18,0,sideLimit);return true;}
        if(modelPage()&&inModel(x,y)&&structure!=null){structure.zoom(dy);invalidateScene();return true;}
        if(inView(x,y)&&viewport!=null){viewport.zoom(dy);invalidateScene();return true;}
        if(x>=layout.content()&&x<layout.right()&&y>=bodyTop&&y<layout.bottom()){scroll[page.ordinal()]=Math.max(0,Math.min(maxScroll,scroll[page.ordinal()]-(int)Math.signum(dy)));return true;}
        return super.mouseScrolled(x,y,dy);}
    public boolean keyPressed(int k,int scan,int mods){
        if (control.armed()) {
            var cancel = controls.get("cancelAction");
            var confirm = controls.get("confirmAction");
            switch (k) {
                case GLFW.GLFW_KEY_ESCAPE -> cancelMachine();
                case GLFW.GLFW_KEY_TAB, GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_RIGHT -> restoreFocus(getFocused()==confirm?cancel:confirm);
                case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER, GLFW.GLFW_KEY_SPACE -> (getFocused()==confirm?confirm:cancel).onPress();
                default -> { }
            }
            return true;
        }
        if(modulePicker){
            if(k==GLFW.GLFW_KEY_ESCAPE){toggleModules();return true;}
            if(k>=GLFW.GLFW_KEY_1&&k<=GLFW.GLFW_KEY_8){select(Page.values()[k-GLFW.GLFW_KEY_1]);return true;}
            if(tabs.isEmpty())return true; // The native toast temporarily covers the whole menu.
            int columns=layout.moduleColumns(moduleRect),at=Math.max(0,tabs.indexOf(getFocused()));
            if(k==GLFW.GLFW_KEY_ENTER||k==GLFW.GLFW_KEY_KP_ENTER||k==GLFW.GLFW_KEY_SPACE){tabs.get(at).onPress();return true;}
            int step=switch(k){case GLFW.GLFW_KEY_TAB->(mods&GLFW.GLFW_MOD_SHIFT)!=0?-1:1;
                case GLFW.GLFW_KEY_LEFT->-1;case GLFW.GLFW_KEY_RIGHT->1;case GLFW.GLFW_KEY_UP->-columns;case GLFW.GLFW_KEY_DOWN->columns;default->0;};
            if(step!=0)restoreFocus(tabs.get(Math.floorMod(at+step,tabs.size())));
            return true;
        }
        if(extraTools){
            if(k==GLFW.GLFW_KEY_ESCAPE){extraTools=false;rebuild("moreTools");return true;}
            var enabled=menuItems.stream().filter(t->t.visible&&t.active).toList();
            if(enabled.isEmpty())return true;
            int at=enabled.indexOf(getFocused());
            if(k==GLFW.GLFW_KEY_ENTER||k==GLFW.GLFW_KEY_KP_ENTER||k==GLFW.GLFW_KEY_SPACE){
                enabled.get(Math.max(0,at)).onPress();return true;
            }
            int stride=layout.paletteColumns(palette.w());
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
        if(inspectorVisible()&&inspectH>0&&getFocused()==controls.get("inspect")){
            int step=switch(k){case GLFW.GLFW_KEY_UP->-13;case GLFW.GLFW_KEY_DOWN->13;
                case GLFW.GLFW_KEY_PAGE_UP->-Math.max(13,inspectH-27);case GLFW.GLFW_KEY_PAGE_DOWN->Math.max(13,inspectH-27);default->0;};
            if(step!=0){sideScroll=Math.clamp(sideScroll+step,0,sideLimit);return true;}
        }
        if(k==GLFW.GLFW_KEY_ESCAPE){
            if(inspectorVisible()){toggleInspector();return true;}
            if(full){toggleFull();return true;}
        }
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
