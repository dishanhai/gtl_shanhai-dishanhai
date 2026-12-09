// Test-only: gameplay controls, native input, accepted server delta, then unformed controller in the copied world.
;(function(){
 var MC=Java.loadClass('net.minecraft.client.Minecraft'), Pos=Java.loadClass('net.minecraft.core.BlockPos'), Hand=Java.loadClass('net.minecraft.world.InteractionHand')
 var V=Java.loadClass('net.minecraft.world.phys.Vec3'),D=Java.loadClass('net.minecraft.core.Direction'),Hit=Java.loadClass('net.minecraft.world.phys.BlockHitResult')
 var Shot=Java.loadClass('net.minecraft.client.Screenshot'),pos=new Pos(5120,166,4096),t=0,last=-999,defer=-100,base=-1,bad=0,badBase=-1,oldAction=''
 var spatial=/*SPATIAL*/false,workspace=/*WORKSPACE*/false,states=/*SPATIAL_STATES*/false,haveRun=false,haveOff=false,haveIdle=false;
 var names=['overview','universe','cluster','orbit','resources','schedule','diagnostics','archive']
 function log(s){console.info('[CHAOS-TERMINAL] '+s)}
 function cap(m,n){Shot.grab(m.gameDirectory,'chaos-terminal-'+n+'.png',m.getMainRenderTarget(),function(){});log('captured '+n);if(m.screen&&String(m.screen).indexOf('OrbitalTerminalScreen')>=0){log('FRAME '+n+' '+m.screen.captureState());if(spatial&&(names.indexOf(n)>=0||n=='fullscreen-target'||n=='overview-selected'||n=='unformed-diagnostics'||n=='glass-before'||n=='glass-after'||n.indexOf('state-')==0||n.indexOf('size-')==0||n.indexOf('drawer-')==0||n.indexOf('quality-off')==0||n.indexOf('point-')==0||n=='observation-params'||n.indexOf('menu-')==0||n.indexOf('toast-')==0)){try{offscreen(m,n)}catch(e){log('FBO ERROR '+n+' '+e)}}}}
 // Separate FBO and independent GUI projection, never a crop of the window. Test fixture only.
 function offscreen(m,n){
   var R=Java.loadClass('com.mojang.blaze3d.systems.RenderSystem'),GL=Java.loadClass('org.lwjgl.opengl.GL11'),GL30=Java.loadClass('org.lwjgl.opengl.GL30'),B=Java.loadClass('org.lwjgl.BufferUtils')
   var FBO=Java.loadClass('com.mojang.blaze3d.pipeline.TextureTarget'),Mat=Java.loadClass('org.joml.Matrix4f'),Sort=Java.loadClass('com.mojang.blaze3d.vertex.VertexSorting')
   var G=Java.loadClass('net.minecraft.client.gui.GuiGraphics'),F=Java.loadClass('net.minecraftforge.client.ForgeHooksClient'),win=m.getWindow()
   var read=GL.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING),draw=GL.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING),vp=B.createIntBuffer(4),color=B.createFloatBuffer(4)
   GL.glGetIntegerv(GL.GL_VIEWPORT,vp);GL.glGetFloatv(GL.GL_COLOR_CLEAR_VALUE,color)
   var oldProjection=new Mat(R.getProjectionMatrix()),oldSort=R.getVertexSorting(),model=R.getModelViewStack(),oldDepth=GL.glIsEnabled(GL.GL_DEPTH_TEST),depthWrite=GL.glGetBoolean(GL.GL_DEPTH_WRITEMASK),oldClearDepth=GL.glGetDouble(GL.GL_DEPTH_CLEAR_VALUE),tex=GL.glGetInteger(0x84e0),bound=GL.glGetInteger(GL.GL_TEXTURE_BINDING_2D),target=null
   var w=win.getWidth(),h=win.getHeight(),scale=win.getGuiScale(),far=F.getGuiFarPlane(),g=new G(m,m.renderBuffers().bufferSource());g.flush();model.pushPose()
   try{
     target=new FBO(w,h,true,MC.ON_OSX);target.setClearColor(0,0,0,1);target.clear(MC.ON_OSX);target.bindWrite(true)
     R.setProjectionMatrix(new Mat().setOrtho(0,w/scale,h/scale,0,1000,far),Sort.ORTHOGRAPHIC_Z)
     model.setIdentity();model.translate(0,0,1000-far);R.applyModelViewMatrix();if(n=='icon-state')glyphGuard(m,g);else m.screen.render(g,-999,-999,0);g.flush()
     Shot.grab(m.gameDirectory,'chaos-terminal-offscreen-'+n+'.png',target,function(){});log('FBO '+n+' '+w+'x'+h+' source=OrbitalTerminalScreen')
   }finally{
     if(target!=null)target.destroyBuffers()
     model.popPose();R.applyModelViewMatrix();R.setProjectionMatrix(oldProjection,oldSort)
     GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER,read);GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER,draw);R.viewport(vp.get(0),vp.get(1),vp.get(2),vp.get(3))
     GL.glClearColor(color.get(0),color.get(1),color.get(2),color.get(3));GL.glClearDepth(oldClearDepth);R.activeTexture(tex);R.bindTexture(bound)
     if(oldDepth)R.enableDepthTest();else R.disableDepthTest();R.depthMask(depthWrite)
   }
 }
 function action(scr,needle,click,expanded){
    if(!needle)return '';var children=scr.children(),hidden=false,m=null;
    for(var i=0;i<children.size();++i){var b=children.get(i),label=String(b.getMessage().getString());
       if(label.indexOf(needle)>=0){if(b.visible===false){hidden=true;continue}
          if(click){var x=b.getX()+b.getWidth()/2,y=b.getY()+b.getHeight()/2;var ok=scr.mouseClicked(x,y,0);scr.mouseReleased(x,y,0);log('native click '+label+' '+ok)}
          return label}}
    if(hidden&&click&&!expanded&&action(scr,'更多工具',true,true))return action(scr,needle,click,true);
    return '';
 }
 function confirm(scr,click){return action(scr,'确认启动',click)||action(scr,'确认停止',click);}
 function panBackground(scr,px,py){
    var p=val(scr,'projectedBody').split(',').map(Number),work=val(scr,'work').split(',').map(Number);
    if(p.length!=2||work.length!=4)return false;
    var x=work[0]+work[2]*.5,y=work[1]+work[3]*.6;
    var scale=scr.height*.0022/(2*Math.tan(28*Math.PI/180));
    var dx=(px-p[0])/scale,dy=(py-p[1])/scale;
    if(!scr.mouseClicked(x,y,1))return false;
    var moved=scr.mouseDragged(x+dx,y+dy,1,dx,dy);
    scr.mouseReleased(x+dx,y+dy,1);
    return moved;
 }
 var probeView=null,glok=0,probeRetry=0,oldQuality=null,orbitSaved=null,overviewSaved=null,cancelRevision=null,cancelSent=null
 function val(scr,key){var v=String(scr.captureState()).match(new RegExp('(?:^| )'+key+'=([^ ]+)'));return v?v[1]:'-'}
 function requireScene(b,n){log('SPATIAL-CHECK '+(b?'PASS ':'FAIL ')+n)}
 function drawer(m,scr,n){
   var prev=val(scr,'camera'),orig=val(scr,'inspector')=='true'
   if(!orig)action(scr,'上下文遥测',true)
   // A separate captureState read after the next real draw supplies the true slide/focus bounds.
   return {view:prev,wasOpen:orig,n:n}
 }
 var activeDrawer=null
 function inspectDrag(m,scr,stage){
    var rect=val(scr,'drawer').split(',').map(Number),x=rect[0]+10,y=rect[1]+12,was=val(scr,'camera');
    var engaged=scr.mouseClicked(x,y,0);scr.mouseDragged(x+15,y+5,0,15,5);scr.mouseReleased(x+15,y+5,0);scr.mouseScrolled(x,y,-1)
    requireScene(rect[2]>0&&engaged&&val(scr,'camera')==was&&val(scr,'inspector')=='true',stage+'-drawer-consumes-wheel-drag camera='+was+' rect='+rect.join(','));
    cap(m,'drawer-'+stage)
 }
 function accessibleAction(m,scr,stage){
    scr.keyPressed(54,0,0);
    var wasOpen=val(scr,'inspector')=='true';
    if(!wasOpen)action(scr,'上下文遥测',true);
    var ctl=action(scr,'启动演算',false)||action(scr,'停止演算',false);
    if(ctl)action(scr,ctl,true)
    requireScene(ctl!=''&&confirm(scr,false)!=''&&val(scr,'inspector')=='true',stage+'-primary-action-reachable');
    scr.keyPressed(256,0,0);
    if(!wasOpen)action(scr,'上下文遥测',true);
    scr.keyPressed(49,0,0); // Navigating clears the armed flag; no control request is submitted by this check.
 }
 function closeRestore(scr,stage){
    action(scr,'上下文遥测',true);
    requireScene(val(scr,'inspector')=='false'&&val(scr,'focus')!='-',stage+'-close-focus-'+val(scr,'focus'));
    if(activeDrawer&&activeDrawer.wasOpen)action(scr,'上下文遥测',true);
    activeDrawer=null
 }
 function configQuality(off){
    var cfg=Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig'),Q=Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig$Quality');
    try{var property=cfg.SPEC.getValues().valueMap().get('quality');if(off){oldQuality=cfg.quality();property.set(Q.OFF)}else if(oldQuality!=null)property.set(oldQuality);
        log('SPATIAL actual quality '+cfg.quality())}catch(e){log('SPATIAL-CHECK FAIL config-on-off '+e)}
 }

 function pointerWitness(m,scr,type){
    try{var data=String(scr.capturePickPoint(type)).split('|'),before=val(scr,'camera');
        if(data.length<4){requireScene(false,'pointer-'+type+'-no-visible-probe');return}
        var x=Number(data[0]),y=Number(data[1]);scr.mouseClicked(x,y,0);scr.mouseReleased(x,y,0);
        var after=val(scr,'camera'),id=Number(after.split(',')[3]);
        var pass=type=='structure'?data.length==6&&data[2]!=data[3]&&val(scr,'solidHit').split(':')[0]==data[2]&&Math.abs(Number(data[4])-Number(data[5]))<.00001&&id>=0:
                 type=='visible'?id==Number(data[2])&&val(scr,'targetVia')=='pointer':after==before&&Number(data[3])==-2;
        requireScene(pass,'pointer-'+type+' xy='+x+','+y+' actual='+after+' witness='+data.join('|'));
    }catch(e){requireScene(false,'pointer-'+type+' '+e)}
 }
 function toastBurst(m,n){
   var T=Java.loadClass('net.minecraft.client.gui.components.toasts.SystemToast'),
       K=Java.loadClass('net.minecraft.client.gui.components.toasts.SystemToast$SystemToastIds'),
       C=Java.loadClass('net.minecraft.network.chat.Component');
   for(var j=0;j<n;++j)m.getToasts().addToast(new T(K.TUTORIAL_HINT,C.literal('工程验收 '+(j+1)),C.literal('原版通知避让测试')));
 }
 var checkedFiveScene=false,recoveredDrawer=false,extraObservationDrawer=false,fullOrigDrawer=false,resizeOrigin=0,resizeFocus=false;
 function checkToast(m,scr,n){
    var a=val(scr,'toast').split(',').map(Number),d=val(scr,'drawer').split(',').map(Number),button=null,c=scr.children();
    for(var i=0;i<c.size();i++){var item=c.get(i),label=String(item.getMessage().getString());if(/启动演算|停止演算/.test(label)){button=item;break}}
    if(!button){requireScene(false,'native-toast-'+n+'-missing-action');return}
    var safe=a[3]>=32*n&&button.visible!==false&&(button.getX()+button.getWidth()<=a[0]||button.getY()>=a[3])&&(n==5?d[2]==0&&val(scr,'inspector')=='true':d[2]>0&&(d[0]+d[2]<=a[0]||d[1]>=a[3]));
    var w=val(scr,'work').split(',').map(Number);safe=safe&&w[0]>=0&&(w[1]>=a[3]||w[0]+w[2]<=a[0])&&(d[2]==0||w[0]+w[2]<=d[0]);
    requireScene(safe,'native-toast-'+n+'-clear action='+button.getX()+','+button.getY()+','+button.getWidth()+' panel='+d.join(',')+' toast='+a.join(','));
    cap(m,'toast-'+n+'-narrow');if(n==5){var x=button.getX()+button.getWidth()/2,y=button.getY()+button.getHeight()/2;
        scr.mouseClicked(x,y,0);scr.mouseReleased(x,y,0);
        requireScene(!!confirm(scr,false),'native-five-toast-primary-arms');scr.keyPressed(256,0,0);}
 }
 function detailKeys(m,scr,label,full,needScroll){
    var before=val(scr,'camera'),opened=val(scr,'advanced')=='true'&&val(scr,'focus')=='observationData';
    scr.keyPressed(262,0,0);scr.keyPressed(264,0,0);scr.keyPressed(267,0,0);scr.keyPressed(269,0,0);
    var end=val(scr,'dataScroll').split(',').map(Number),visible=!!action(scr,'收起观测参数',false);
    scr.keyPressed(266,0,0);scr.keyPressed(268,0,0);
    var isTop=val(scr,'dataScroll').split(',')[0]=='0';scr.keyPressed(256,0,0);
    requireScene(opened&&visible&&isTop&&end[0]==end[1]&&(!needScroll||end[1]>0)&&val(scr,'advanced')=='false'&&val(scr,'full')==String(full)
       &&m.screen!=null&&String(m.screen).indexOf('OrbitalTerminalScreen')>=0&&val(scr,'focus')=='observationData'&&val(scr,'camera')==before,
       'r631-params-'+label+'-keys-esc maxScroll='+end[1]);
 }
 // Seed genuine non-default callers INSIDE the normal independent GUI FBO, then invoke
 // the complete rendered widget layer (not OrbitalTerminalViewport or an empty batch).
 function glyphGuard(m,g){
    var R=Java.loadClass('com.mojang.blaze3d.systems.RenderSystem'),GL=Java.loadClass('org.lwjgl.opengl.GL11'),
        PM=Java.loadClass('com.mojang.blaze3d.shaders.ProgramManager'),GR=Java.loadClass('net.minecraft.client.renderer.GameRenderer');
    function snap(){var active=GL.glGetInteger(0x84e0);R.activeTexture(0x84c0);var t0=GL.glGetInteger(0x8069);
        R.activeTexture(0x84c1);var t1=GL.glGetInteger(0x8069);
        R.activeTexture(0x84c2);var t2=GL.glGetInteger(0x8069);R.activeTexture(active);
        return [active,t0,t1,R.getShaderTexture(0),R.getShaderTexture(1),GL.glIsEnabled(0x0be2),GL.glGetInteger(0x80c9),
         GL.glGetInteger(0x80c8),GL.glGetInteger(0x80cb),GL.glGetInteger(0x80ca),GL.glIsEnabled(0x0b71),
         GL.glGetBoolean(0x0b72),GL.glGetInteger(0x0b74),GL.glIsEnabled(0x0b44),GL.glGetInteger(0x8b8d),t2,
         GL.glGetInteger(0x8caa),GL.glGetInteger(0x8ca6)];}
    // Rhino otherwise prefers the ResourceLocation / enum overload for JS Numbers.
    // Resolve these exact signatures for both seeding and cleanup.
    function shaderTexture(slot,id){R['setShaderTexture(int,int)'](slot,id);}
    function blend(a,b,c,d){R['blendFuncSeparate(int,int,int,int)'](a,b,c,d);}
    function restore(v){
        blend(v[6],v[7],v[8],v[9]);if(v[5])R.enableBlend();else R.disableBlend();
        if(v[10])R.enableDepthTest();else R.disableDepthTest();R.depthMask(v[11]);R.depthFunc(v[12]);
        if(v[13])R.enableCull();else R.disableCull();shaderTexture(0,v[3]);shaderTexture(1,v[4]);
        R.activeTexture(0x84c0);R.bindTexture(v[1]);R.activeTexture(0x84c1);R.bindTexture(v[2]);
        R.activeTexture(0x84c2);R.bindTexture(v[15]);
        R.activeTexture(v[0]);PM.glUseProgram(v[14]);
    }
    function alloc(unit,id){
        R.activeTexture(unit);R.bindTexture(id);
        GL.glTexParameteri(0xde1,0x2800,0x2600);GL.glTexParameteri(0xde1,0x2801,0x2600);
        GL['glTexImage2D(int,int,int,int,int,int,int,int,long)'](0xde1,0,0x8058,1,1,0,0x1908,0x1401,0);
    }
    var old=snap(),a=GL.glGenTextures(),b=GL.glGenTextures(),entry=[],out=[],scope=false,seed=false,restored=false;
    try{
        alloc(0x84c0,a);alloc(0x84c1,b);alloc(0x84c2,a);
        // Deliberately differ: restoring the managed samplers is not restoring raw bindings.
        shaderTexture(0,b);shaderTexture(1,a);
        // Oculus TextureTracker.onSetShaderTexture also binds its slot-0 name to
        // physical unit 0. Seed raw units last, after the names have real images.
        R.activeTexture(0x84c0);R.bindTexture(a);R.activeTexture(0x84c1);R.bindTexture(b);
        R.enableBlend();blend(1,0,0,1);R.enableDepthTest();R.depthMask(false);R.depthFunc(513);R.disableCull();
        var program=GR.getPositionTexShader().getId();PM.glUseProgram(program);
        entry=snap();var managed=R.getShader();
        seed=GL.glIsTexture(a)&&GL.glIsTexture(b)&&a!=b&&
             entry.join(',')==[0x84c1,a,b,b,a,true,1,0,0,1,true,false,513,false,program,a,old[16],old[17]].join(',');
        m.screen.render(g,-999,-999,0);out=snap();
        scope=entry.join(',')==out.join(',')&&managed==R.getShader()&&val(m.screen,'navPath')=='coverage';
    }finally{
        try{restore(old);restored=snap().join(',')==old.join(',');}
        finally{GL.glDeleteTextures(a);GL.glDeleteTextures(b);}
    }
    requireScene(seed&&scope&&restored,'r631-real-svg-scope-restores seed='+seed+' restored='+restored+
        ' entry='+entry.join(',')+' exit='+out.join(','));
 }
 function glProbe(m){
   var R=Java.loadClass('com.mojang.blaze3d.systems.RenderSystem'), GL=Java.loadClass('org.lwjgl.opengl.GL11'), GL13=Java.loadClass('org.lwjgl.opengl.GL13')
   var Vp=Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalTerminalViewport'),G=Java.loadClass('net.minecraft.client.gui.GuiGraphics')
   if(!probeView)probeView=new Vp(762439)
   var ga=new G(m,m.renderBuffers().bufferSource());ga.flush()
   var prev=GL.glGetInteger(GL13.GL_ACTIVE_TEXTURE),dep=GL.glGetDouble(GL.GL_DEPTH_CLEAR_VALUE)
   R.activeTexture(GL13.GL_TEXTURE0);var old0=GL.glGetInteger(GL.GL_TEXTURE_BINDING_2D),a=GL.glGenTextures();R.bindTexture(a)
   R.activeTexture(GL13.GL_TEXTURE1);var old1=GL.glGetInteger(GL.GL_TEXTURE_BINDING_2D),b=GL.glGenTextures();R.bindTexture(b)
   GL.glClearDepth(.375)
   try{
     var size=glok==0?122:173;probeView.draw(ga,3,3,size,77,12,.9,.5,1,false,false)
     var unit=GL.glGetInteger(GL13.GL_ACTIVE_TEXTURE),d=GL.glGetDouble(GL.GL_DEPTH_CLEAR_VALUE),bind1=GL.glGetInteger(GL.GL_TEXTURE_BINDING_2D)
     R.activeTexture(GL13.GL_TEXTURE0);var bind0=GL.glGetInteger(GL.GL_TEXTURE_BINDING_2D)
     var pass=unit==GL13.GL_TEXTURE1&&Math.abs(d-.375)<.00001&&bind0==a&&bind1==b
     if(!pass)log('GL-PROBE FAIL active='+unit+' depth='+d+' textures='+bind0+'/'+a+','+bind1+'/'+b)
     if(pass&&probeView.isReady()){log('GL-PROBE PASS depth='+d+' active=1 textures=preserved size='+size);++glok}
   }finally{
     R.activeTexture(GL13.GL_TEXTURE0);R.bindTexture(old0);R.activeTexture(GL13.GL_TEXTURE1);R.bindTexture(old1);R.activeTexture(prev)
     GL.glClearDepth(dep);GL.glDeleteTextures(a);GL.glDeleteTextures(b)
   }
   if(glok>=2){probeView.close();probeView=null}
 }
 function use(m){var r=m.gameMode.useItemOn(m.player,Hand.MAIN_HAND,new Hit(new V(pos.x+1,pos.y+.6,pos.z+.5),D.EAST,pos,false));last=t;log('use '+r+' '+pos)}
 ClientEvents.tick(function(){
   var m=MC.getInstance();if(!m.player||!m.level)return;if(++t>(states?2400:1800)){log('timeout');m.stop();return}
   if(spatial&&base>=0&&!bad&&!m.screen){var worldAge=t-base-(15+8*32);
       if(worldAge==362||worldAge==391)log('WINDOW closedworld '+(worldAge==362?'start':'end')+' '+Date.now());}
   if(m.screen&&String(m.screen).indexOf('PersonnelScreen')>=0){m.screen.onClose();defer=t;return}
   if(m.screen==null&&t>100&&t-defer>24&&t-last>47&&Math.abs(m.player.x-5120)<5&&m.level.getBlockEntity(pos)!=null){use(m);return}
   if(!m.screen||String(m.screen).indexOf('OrbitalTerminalScreen')<0)return;
   var scr=m.screen
   if(bad){if(badBase<0){badBase=t;scr.keyPressed(55,0,0);log('opened unformed host')};var q=t-badBase;if(q==30)cap(m,'unformed-diagnostics');if(q==45){scr.keyPressed(54,0,0);log('unformed action '+action(scr,'启动',false))};if(q==50)cap(m,'unformed-schedule');if(q==54){scr.onClose();m.stop()};return;}
   if(base<0){base=t;console.info('[CHAOS-TERMINAL] SCALED '+m.getWindow().getGuiScale()+' '+m.screen.width+'x'+m.screen.height);log('real UI opened: '+scr)}
   var age=t-base;
   if(states&&age<=14&&age%2==0){var key='boot-'+age;try{offscreen(m,key);log('MOTION '+key+' '+Date.now())}catch(e){log('FBO ERROR '+key+' '+e)}}
   if(spatial&&age==3)cap(m,"startup");if(age<15)return
   var phase=Math.floor((age-15)/32),inPhase=(age-15)%32
   if(phase<8){if(inPhase==0)scr.keyPressed(49+phase,0,0);if(inPhase==3||inPhase==21)log('WINDOW '+names[phase]+' '+(inPhase==3?'start':'end')+' '+Date.now());if(inPhase==22)cap(m,names[phase]);return}
   var f=age-(15+8*32)
   if(f==0)scr.keyPressed(50,0,0)
   if(f==3)action(scr,'全屏观测',true)
   if(f==9){var x=scr.width*.50,y=scr.height*.55;scr.mouseClicked(x,y,0);scr.mouseDragged(x+19,y+9,0,19,9);scr.mouseReleased(x+19,y+9,0);scr.mouseScrolled(x,y,1);action(scr,'下一天体',true)}
   if(f==18)cap(m,'fullscreen-target')
   if(f==25)scr.keyPressed(256,0,0)
   if(f==34)scr.keyPressed(54,0,0)
   if(f==39){oldAction=action(scr,'停止演算',true)||action(scr,'启动演算',true);log('original command '+oldAction)}
   if(f==42)confirm(scr,true)
   if(f==68){var other=action(scr,oldAction=='停止演算'?'启动演算':'停止演算',false);log('server-refreshed opposite command '+other);cap(m,'server-response');if(other)action(scr,other,true)}
   if(f==72)confirm(scr,true)
   if(f==95){log('restored command '+action(scr,oldAction,false));m.player.connection.sendCommand('item replace entity @s weapon.mainhand with minecraft:stone')}
   if(f==111)action(scr,oldAction,true)
   if(f==115)confirm(scr,true)
   if(f==132){cap(m,'denied-control');m.player.connection.sendCommand('item replace entity @s weapon.mainhand with minecraft:air')}
   if(f==140)scr.keyPressed(52,0,0)
   if(f==143)action(scr,'下一部件',true)
   if(f==149)cap(m,'orbit-selected')
   if(f==151)scr.keyPressed(49,0,0)
   if(f==154)scr.keyPressed(52,0,0)
   if(f==160)cap(m,'orbit-returned')
   if(f==165||f==280){scr.onClose();last=t;log('world-only close '+f);return}
   if(f==219||f==335){scr.keyPressed(50,0,0);log('reopened terminal at original host '+f)}
   if(f>=220&&f<275&&f%3==0&&glok<2&&probeRetry++<14){try{glProbe(m)}catch(e){log('GL-PROBE ERROR '+e);probeRetry=99}}
   if(f==275&&probeView){probeView.close();probeView=null}
   if(f==353){scr.onClose();last=t;log('world-only final close');return}
   if(f==410)scr.keyPressed(50,0,0)
   if(f==430||f==670)log('WINDOW steady '+(f==430?'start':'end')+' '+Date.now())
   if(workspace){
     if(f==68)requireScene(val(scr,'receipt')==(oldAction=='停止演算'?'ack.stop_applied':'ack.start_applied'),'workspace-opposite-receipt');
     if(f==95)requireScene(val(scr,'receipt')==(oldAction=='停止演算'?'ack.start_applied':'ack.stop_applied'),'workspace-restored-receipt');
     if(f==132)requireScene(val(scr,'receipt')=='ack.denied','workspace-auth-denial');
     if(f==505){
        requireScene(val(scr,'page')=='universe'&&val(scr,'inspector')=='false','workspace-observation-closed-default');
        action(scr,'上下文遥测',true);
     }
     if(f==517){inspectDrag(m,scr,'studio');action(scr,'展开观测参数',true);}
     if(f==525){
        requireScene(val(scr,'advanced')=='true'&&val(scr,'focus')=='observationData','workspace-observation-details-focus');
        requireScene(val(scr,'glass')=='sampled','workspace-sampled-material');
        cap(m,'workspace-details');scr.keyPressed(256,0,0);
        requireScene(val(scr,'advanced')=='false'&&val(scr,'inspector')=='true','workspace-escape-only-parameters');
        scr.keyPressed(256,0,0);requireScene(val(scr,'inspector')=='false'&&val(scr,'focus')=='inspect','workspace-escape-returns-focus');
     }
     if(f==530){
        action(scr,'页面',true);
        requireScene(val(scr,'modules')=='true'&&val(scr,'navCount')=='8'&&val(scr,'focus')=='page.universe','workspace-temporary-module-picker');
        action(scr,'运行总览',true);
        requireScene(val(scr,'modules')=='false'&&val(scr,'page')=='overview'&&val(scr,'primary')=='action'&&!!action(scr,'全屏观测',false)&&!action(scr,'观测宇宙',false),'workspace-overview-direct-controls');
        action(scr,'停止演算',true)||action(scr,'启动演算',true);
        m.setLastInputType(Java.loadClass('net.minecraft.client.InputType').KEYBOARD_TAB);
     }
     if(f==535){
        requireScene(confirm(scr,false)==(oldAction=='停止演算'?'确认停止':'确认启动')&&val(scr,'focus')=='cancelAction','workspace-keyboard-visible-arm');
        var receipt=val(scr,'receipt');cancelRevision=val(scr,'controlRevision');cancelSent=val(scr,'sentControls');
        scr.keyPressed(258,0,0);
        requireScene(val(scr,'focus')=='confirmAction','workspace-confirm-reachable-by-tab');
        cap(m,'workspace-primary-confirmation');action(scr,'取消',true);
        requireScene(val(scr,'armed')=='false'&&val(scr,'receipt')==receipt&&val(scr,'focus')=='action','workspace-explicit-cancel');
     }
     if(f==538){
        requireScene(cancelSent!='-'&&cancelRevision!='-'&&cancelSent==val(scr,'sentControls')&&cancelRevision==val(scr,'controlRevision'),'workspace-cancel-did-not-send-or-change-revision');
        action(scr,'全屏观测',true);
        requireScene(val(scr,'page')=='universe'&&val(scr,'full')=='true','workspace-observation-direct-click');
     }
     if(f==543){
        requireScene(val(scr,'full')=='true'&&val(scr,'navCount')=='0'&&val(scr,'inspector')=='false','workspace-actual-fullscreen');
        scr.keyPressed(256,0,0);
        requireScene(val(scr,'full')=='false'&&val(scr,'page')=='overview'&&val(scr,'navCount')=='0'&&val(scr,'focus')=='overviewFull','workspace-fullscreen-return-focus');
        action(scr,'更多工具',true);action(scr,'观测宇宙',true);
        requireScene(val(scr,'page')=='universe'&&val(scr,'full')=='false'&&val(scr,'menu')=='false','workspace-menu-opens-normal-observation');
     }
     if(f==548){
        action(scr,'页面',true);scr.keyPressed(256,0,0);
        requireScene(val(scr,'modules')=='false'&&val(scr,'focus')=='modules'&&val(scr,'page')=='universe','workspace-escape-only-module-picker');
     }
     if(f==558)toastBurst(m,5);
     if(f==575){
        var at=val(scr,'toast').split(',').map(Number),orig=val(scr,'camera');
        var safe=at[3]>=160&&scr.mouseClicked(at[0]+3,12,0)&&scr.mouseScrolled(at[0]+3,12,-2)&&val(scr,'camera')==orig;
        requireScene(safe,'workspace-five-native-toasts-honor-input');cap(m,'workspace-native-toast');
     }
     if(f==578)action(scr,'页面',true);
     if(f==584){
        requireScene(val(scr,'navCount')=='8'&&val(scr,'modules')=='true','workspace-modules-native-draw');
        cap(m,'workspace-module-picker');scr.keyPressed(256,0,0);
     }
     if(f==587){scr.keyPressed(49,0,0);action(scr,'页面',true);}
     if(f==589){
        var phase=val(scr,'phaseRect').split(',').map(Number),menu=val(scr,'moduleRect').split(',').map(Number);
        requireScene(phase[3]>0&&menu[3]>0&&phase[1]+phase[3]<=menu[1],'workspace-phase-visible-with-menu');
        cap(m,'workspace-overview-menu');scr.keyPressed(256,0,0);scr.keyPressed(55,0,0);
     }
     if(f==593)action(scr,'上下文遥测',true);
     if(f==600){cap(m,'workspace-diagnostic-evidence');scr.keyPressed(256,0,0);}
     if(f==604)scr.keyPressed(50,0,0);
     if(f==610)action(scr,'复位视角',true);
     if(f==615)requireScene(panBackground(scr,scr.width*.76,scr.height*.61),'workspace-glass-dark-pan');
     if(f==619){cap(m,'workspace-glass-dark-scene');action(scr,'页面',true);}
     if(f==623){
        requireScene(val(scr,'modules')=='true'&&val(scr,'glass')=='sampled','workspace-glass-dark-open');
        cap(m,'workspace-glass-dark');scr.keyPressed(256,0,0);
     }
     if(f==626)scr.keyPressed(49,0,0);
     if(f==632)requireScene(val(scr,'page')=='overview'&&val(scr,'scene')!='-'&&val(scr,'camera')!='-','workspace-glass-bright-model');
     if(f==637){cap(m,'workspace-glass-bright-scene');action(scr,'页面',true);}
     if(f==641){
        requireScene(val(scr,'modules')=='true'&&val(scr,'glass')=='sampled','workspace-glass-bright-open');
        cap(m,'workspace-glass-bright');scr.keyPressed(256,0,0);
     }
     if(f==647){scr.keyPressed(50,0,0);scr.keyPressed(268,0,0);}
   }
   if(spatial){
     if(f==235){fullOrigDrawer=val(scr,'inspector')=='true';action(scr,'全屏观测',true);}
     if(f==237&&val(scr,'inspector')!='true')action(scr,'上下文遥测',true);
     if(f==246)action(scr,'展开观测参数',true);
     if(f==250)detailKeys(m,scr,'fullscreen',true,false);
     if(f==252){scr.keyPressed(256,0,0);if((val(scr,'inspector')=='true')!=fullOrigDrawer)action(scr,'上下文遥测',true);}
     if(f==133)scr.keyPressed(50,0,0);if(f==135)pointerWitness(m,scr,'culled');
     if(f==137)pointerWitness(m,scr,'visible');
     if(f==139)cap(m,'point-visible');
     if(f==411){action(scr,'复位视角',true);extraObservationDrawer=val(scr,'inspector')!='true';if(extraObservationDrawer)action(scr,'上下文遥测',true);}
     if(f==429){action(scr,'展开观测参数',true);detailKeys(m,scr,'default',false,false);
        if(extraObservationDrawer)action(scr,'上下文遥测',true);}
     if(f==425){
        var compact=val(scr,'advanced')=='false'&&val(scr,'dataRows')=='0',hit=action(scr,'展开观测参数',true);
        requireScene(compact&&!!hit&&val(scr,'advanced')=='true'&&val(scr,'focus')=='observationData','r63-native-observation-data-open');
     }
     if(f==427){cap(m,'observation-params');requireScene(Number(val(scr,'dataRows'))>=7,'r63-observation-actual-data-rows');}
     if(f==428){
        scr.keyPressed(257,0,0);requireScene(val(scr,'advanced')=='false'&&val(scr,'dataRows')=='0'&&val(scr,'focus')=='observationData','r63-native-keyboard-fold-data');
     }
     if(f==414){requireScene(val(scr,'marker').split(',')[0]=='ring','default-white-hole-outer-ring '+val(scr,'marker'));cap(m,'point-core-default')}
     if(f==416){var ar=val(scr,'work').split(',').map(Number);scr.mouseScrolled(ar[0]+ar[2]/2,ar[1]+ar[3]/2,17)}
     if(f==422){requireScene(val(scr,'marker').split(',')[0]=='edge','near-white-hole-edge-label '+val(scr,'marker'));cap(m,'point-core-near')}
     if(f==424)action(scr,'复位视角',true);
     if(f==676&&!val(scr,'previewEnabled').includes('false'))log('OFF awaiting new real config value '+val(scr,'previewEnabled'));
     if(f==673){scr.keyPressed(49,0,0);configQuality(true)}
     if(f==684||f==696){if(f==696)scr.keyPressed(52,0,0);cap(m,'quality-off-'+(f==684?'overview':'orbit'));
         requireScene(val(scr,'previewEnabled')=='false'&&val(scr,'previewAllocated')=='false','OFF-'+val(scr,'page')+'-no-private-FBO')}
     if(f==701)configQuality(false);
     if(f==712){scr.keyPressed(49,0,0);activeDrawer=drawer(m,scr,'primary')}
     if(f==718)inspectDrag(m,scr,'primary')
     if(f==720)accessibleAction(m,scr,'primary')
     if(f==723)closeRestore(scr,'primary')
     if(f==730)scr.keyPressed(49,0,0)
     if(f==731){
        requireScene(val(scr,'primary')=='action'&&val(scr,'commandY')==val(scr,'dockY')&&val(scr,'navCount')=='0'&&val(scr,'visibleTools')=='0','r6-single-primary-no-duplicate-navigation');
        action(scr,'更多工具',true);
        requireScene(val(scr,'menu')=='true'&&val(scr,'visibleTools')=='5'&&val(scr,'focus')=='observe','r6-real-utility-menu-open');
        var beforeKey=val(scr,'camera');scr.keyPressed(258,0,0);var tabbed=val(scr,'focus')=='diagnosticDetail';
        scr.keyPressed(263,0,0);var arrow=val(scr,'focus')=='observe';scr.keyPressed(256,0,0);
        requireScene(tabbed&&arrow&&val(scr,'focus')=='moreTools'&&val(scr,'menu')=='false'&&beforeKey==val(scr,'camera'),'r6-keyboard-trapped-escape-restores');
        action(scr,'更多工具',true);
     }
     if(f==732)cap(m,'menu-overview');
     if(f==733){
        scr.keyPressed(258,0,0);scr.keyPressed(258,0,0);
        requireScene(val(scr,'focus')=='resetModel','r6-reset-tool-focused');scr.keyPressed(257,0,0);
        requireScene(val(scr,'menu')=='false'&&val(scr,'visibleTools')=='0'&&val(scr,'focus')=='moreTools','r6-native-tool-invoked-and-focus-restored');
     }
     if(f==736){action(scr,'更多工具',true);action(scr,'复位视角',true);requireScene(val(scr,'menu')=='false'&&val(scr,'focus')=='moreTools','r6-native-mouse-utility');}
     if(f==738){try{offscreen(m,'icon-state')}catch(e){requireScene(false,'r631-real-svg-scope-restores '+e)}}
     if(f==743)pointerWitness(m,scr,'structure');if(f==746)cap(m,'point-structure');if(f==748)cap(m,'overview-fit')
     if(f==750)action(scr,'下一部件',true)
     if(f==765){cap(m,'overview-selected');overviewSaved=val(scr,'camera')}
     if(f==767)scr.keyPressed(52,0,0)
     if(f==770)action(scr,'隔离部件',true)
     if(f==783)cap(m,'orbital-isolated')
     if(f==785)action(scr,'俯视 / 全层',true)
     if(f==800){cap(m,'orbital-cut');orbitSaved=val(scr,'camera')}
     if(f==801)scr.keyPressed(49,0,0)
     if(f==802){requireScene(val(scr,'camera')==overviewSaved,'overview-camera-stable-across-orbit');scr.keyPressed(52,0,0)}
     if(f==803)requireScene(val(scr,'camera')==orbitSaved,'orbit-camera-stable-across-overview')
     if(f==804)action(scr,'锚点图',true)
     if(f==817)cap(m,'orbital-anchor-map')
     if(f==820)scr.keyPressed(56,0,0)
     if(f==822)action(scr,'切换章节',true)
     if(f==831)cap(m,'field-manual')
     if(f==835)scr.keyPressed(49,0,0)
     if(f==838)action(scr,'复位视角',true)
     if(f==847){requireScene(val(scr,'glass')=='sampled','workspace-glass-before');cap(m,'glass-before');}
     if(f==849)scr.keyPressed(56,0,0)
     if(f==852)action(scr,'材质',true)
     if(f==855)scr.keyPressed(49,0,0)
     if(f==867){requireScene(val(scr,'glass')=='flat','workspace-glass-flat-labeled');cap(m,'glass-after');}
   }
   if(states){
     if(f>=1203&&f<=1219){if(f==1203)scr.keyPressed(50,0,0);if(f==1213)scr.keyPressed(49,0,0);
        if(f%2==1){var movie='nav-'+f;try{offscreen(m,movie);log('MOTION '+movie+' '+Date.now())}catch(e){log('FBO ERROR '+movie+' '+e)}}}
     if(f==870)scr.keyPressed(49,0,0)
     if(f==872||f==895||f==916||f==942||f==968)m.player.sendData('gtsh_terminal_case',{'case':'feed'})
     var state=String(scr.captureState())
     if(f>=870&&f<980&&!haveRun&&state.indexOf('computing=true')>=0){cap(m,'state-computing');haveRun=true}
     if(f==980)m.player.sendData('gtsh_terminal_case',{'case':'power-limit'})
     if(f>=990&&f<1100&&!haveOff&&state.indexOf('state=protected')>=0&&state.indexOf('energized=false')>=0){cap(m,'state-power-limited');haveOff=true}
     if(f==1100){m.player.sendData('gtsh_terminal_case',{'case':'restore'});scr.keyPressed(54,0,0)}
     if(f==1104)action(scr,'停止演算',true)
     if(f==1108)confirm(scr,true)
     if(f==1150)scr.keyPressed(49,0,0)
     if(f>=1151&&f<1300&&!haveIdle&&state.indexOf('state=dormant')>=0){cap(m,'state-standby');haveIdle=true}
     if(f==1220||f==1252||f==1284||f==1316){
       var sizes=[[1920,1080],[1280,720],[960,720],[800,600]],dim=sizes[(f-1220)/32]
       Java.loadClass('org.lwjgl.glfw.GLFW').glfwSetWindowSize(m.getWindow().getWindow(),dim[0],dim[1])
     }
     if(f==1308){scr.keyPressed(50,0,0);if(val(scr,'inspector')!='true')action(scr,'上下文遥测',true);}
     if(f==1314){action(scr,'展开观测参数',true);resizeOrigin=m.getWindow().getWidth();resizeFocus=val(scr,'focus')=='observationData';}
     if(f==1320){
       requireScene(resizeFocus&&resizeOrigin==960&&m.getWindow().getWidth()==800&&val(scr,'advanced')=='true'&&val(scr,'focus')=='observationData','r632-params-focus-through-real-window-change');
       detailKeys(m,scr,'resize',false,false);scr.keyPressed(49,0,0);
     }
     if(f==1289||f==1321)activeDrawer=drawer(m,scr,f==1289?'960':'800')
     if(f==1295||f==1327)inspectDrag(m,scr,f==1295?'960':'800')
     if(f==1297||f==1329)accessibleAction(m,scr,f==1297?'960':'800')
     if(f==1300||f==1332)closeRestore(scr,f==1300?'960':'800')
     if(f==1243||f==1275||f==1307||f==1339)cap(m,'size-'+m.getWindow().getWidth()+'x'+m.getWindow().getHeight())
   }
   if(states&&f>=1341){
      if(f==1341)Java.loadClass('org.lwjgl.glfw.GLFW').glfwSetWindowSize(m.getWindow().getWindow(),640,480)
      if(f==1348){scr.keyPressed(54,0,0);if(val(scr,'inspector')!='true')action(scr,'上下文遥测',true);}
      if(f==1359)cap(m,'toast-none-narrow');
      if(f==1365)toastBurst(m,2);if(f==1377)checkToast(m,scr,2);
      if(f==1379)toastBurst(m,1);if(f==1390)checkToast(m,scr,3);
      if(f==1392)toastBurst(m,2);if(f==1403)checkToast(m,scr,5);
      if(f==1405&&val(scr,'page')=='overview'&&val(scr,'inspector')!='true')action(scr,'上下文遥测',true);
      if(f>=1407&&f<1421&&!checkedFiveScene&&val(scr,'page')=='overview'){
          var ts=val(scr,'toast').split(',').map(Number),v=val(scr,'scene').split(',').map(Number),panel=val(scr,'drawer').split(',').map(Number);
          if(ts[3]>=160&&v.length==4){requireScene(v[2]>=100&&v[3]>=60&&v[0]>=0&&v[0]+v[2]<=ts[0]&&panel[2]==0,'five-toast-model-and-nav-clear '+v.join(','));
              cap(m,'toast-5-narrow-overview');checkedFiveScene=true}
      }
      if(f==1408)action(scr,'更多工具',true);
      if(f==1409){var mbox=val(scr,'menuRect').split(',').map(Number),a=val(scr,'toast').split(',').map(Number),nav=Number(val(scr,'menuNavEdge'));
          requireScene(val(scr,'menu')=='true'&&a[3]==160&&mbox[0]>=nav&&(mbox[1]>=a[3]||mbox[0]+mbox[2]<=a[0]),'r6-five-toast-popup-rail-clear');
          cap(m,'menu-five-toast');scr.keyPressed(256,0,0);}
      if(f==1412)scr.keyPressed(50,0,0);
      if(f==1414){action(scr,'全屏观测',true);scr.keyPressed(268,0,0);}
      if(f==1418){var p=val(scr,'projectedBody').split(',').map(Number),a=val(scr,'toast').split(',').map(Number);
          var radius=Number(val(scr,'marker').split(',')[1]),work=val(scr,'work').split(',').map(Number);
          requireScene(val(scr,'full')=='true'&&a[3]==160&&p.length==2&&radius>0&&p[0]-radius>=work[0]
            &&p[0]+radius<a[0]&&Math.abs(p[0]-(work[0]+work[2]/2))<=2,'native-full-five-toast-core-and-rim-clear body='+p+' r='+radius+' toast='+a);
          cap(m,'toast-5-full-universe');}
      if(f==1420)scr.keyPressed(49,0,0);
      if(f==1595){requireScene(recoveredDrawer,'r632-first-toast-lifecycle-finished');if(recoveredDrawer)toastBurst(m,4);}
      if(f==1615){scr.keyPressed(50,0,0);if(val(scr,'inspector')!='true')action(scr,'上下文遥测',true);}
      if(f==1625)action(scr,'展开观测参数',true);
      if(f==1629){var stack=val(scr,'toast').split(',').map(Number);
          requireScene(stack[3]==128,'r632-four-toasts-constrain-data');
          detailKeys(m,scr,'compact',false,true);}
      if(f==1631)scr.keyPressed(49,0,0);
      if(f>1420&&f<1648&&!recoveredDrawer&&val(scr,'toast').split(',')[3]=='0'){
          var rect=val(scr,'drawer').split(',').map(Number);if(rect[2]>0&&val(scr,'inspector')=='true'){
              recoveredDrawer=true;cap(m,'toast-expired-drawer-restored');requireScene(true,'native-toast-expiry-restores-drawer '+rect.join(','));
          }
      }
      if(f==1648){requireScene(checkedFiveScene&&recoveredDrawer,'native-five-toast-complete-lifecycle');}
   }
   if(f==(states?1650:spatial?878:672)){scr.onClose();bad=1;pos=new Pos(5120,230,4096);last=t;
     m.player.connection.sendCommand('setblock 5120 230 4096 gt_shanhai:chaos_controller')
     m.player.connection.sendCommand('setblock 5122 229 4096 minecraft:stone')
     m.player.connection.sendCommand('tp @s 5122.5 230 4096.5 90 20')}
 })
}())
