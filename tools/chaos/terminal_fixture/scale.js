// Runs against the real controller and Screen. No synthetic screenshots or mouse coordinate transform.
;(function(){
 var MC=Java.loadClass('net.minecraft.client.Minecraft'),Pos=Java.loadClass('net.minecraft.core.BlockPos'),D=Java.loadClass('net.minecraft.core.Direction'),V=Java.loadClass('net.minecraft.world.phys.Vec3'),Hit=Java.loadClass('net.minecraft.world.phys.BlockHitResult'),Hand=Java.loadClass('net.minecraft.world.InteractionHand')
 var G=Java.loadClass('org.lwjgl.glfw.GLFW'),JInt=Java.loadClass('java.lang.Integer'),Shot=Java.loadClass('net.minecraft.client.Screenshot')
 var pos=new Pos(5120,166,4096),cases=[['baseline',1440,900,2],['gui1',960,540,1],['compact',640,480,2],['tiny',320,240,2],['min',320,240,1],['gui3',1280,800,3],['gui4',1280,960,4],['wide',1600,600,2],['large',1440,900,1],['odd',961,541,2],['dense',2560,1440,2]]
 var base=-1,t=0,last=-100,idx=0,phase=-1,due=0,done=false,all=[],entryId=null,optionResult=0,unicode=false,waitForToast=0
 function log(o){console.info('[TERMINAL-SCALE] '+JSON.stringify(o))}
 function value(s,key){var q=String(s.captureState()).split(' '),start=key+'=';for(var i=0;i<q.length;i++)if(q[i].indexOf(start)==0)return q[i].substring(start.length);return null}
 function field(s,name){var f=s.getClass().getDeclaredField(name);f.setAccessible(true);return f.get(s)}
 function btn(s,id){return field(s,'controls').get(id)}
 function rect(b){return [b.getX(),b.getY(),b.getWidth(),b.getHeight()]}
 function tap(s,b){if(!b||!b.visible||!b.active)return false;var r=rect(b),x=r[0]+r[2]/2,y=r[1]+r[3]/2;if(x<0||x>=s.width||y<0||y>=s.height)return false;var ok=s.mouseClicked(x,y,0);s.mouseReleased(x,y,0);return !!ok}
 function shot(m,k){Shot.grab(m.gameDirectory,'chaos-scale-'+k+'.png',m.getMainRenderTarget(),function(){})}
 function chk(label,ok){all.push([label,!!ok]);if(!ok)log({type:'checkFailed',name:cases[idx][0],check:label})}
 function controls(s){var out=[],c=s.children();for(var i=0;i<c.size();i++){var a=c.get(i);if(a.visible&&a.active)out.push([String(a.getMessage().getString()),rect(a)])}return out}
 function next(p,delay){phase=p;due=t+delay}
 ClientEvents.tick(function(){
  if(done)return;var m=MC.getInstance();if(!m.player||!m.level)return;t++;try{
   if(t>2400)throw Error('timed out waiting for real screen');
   var s=m.screen;
   if(s&&String(s).indexOf('PersonnelScreen')>=0){s.onClose();last=t;return}
   if(!s&&base<0&&t>100&&t-last>45&&Math.abs(m.player.x-5120)<6&&m.level.getBlockEntity(pos)!=null){m.gameMode.useItemOn(m.player,Hand.MAIN_HAND,new Hit(new V(5121,166.6,4096.5),D.EAST,pos,false));last=t;return}
   if(!s||String(s).indexOf('OrbitalTerminalScreen')<0){if(base>=0)throw Error('terminal closed during native resize');return}
   if(base<0){base=t;entryId=s;next(0,35);return}
   if(t<due)return;
   var row=cases[idx],w=m.getWindow();
   if(phase==0){
    if(row[0]=='tiny'){var T=Java.loadClass('net.minecraft.client.gui.components.toasts.SystemToast'),K=Java.loadClass('net.minecraft.client.gui.components.toasts.SystemToast$SystemToastIds'),C=Java.loadClass('net.minecraft.network.chat.Component');m.getToasts().addToast(new T(K.TUTORIAL_HINT,C.literal('原生通知'),C.literal('缩放验收')));}
    // Keep the real chooser open THROUGH the OS resize; its option remains focused, not an old widget.
    s.keyPressed(49,0,0);all=[];chk('openChooser',tap(s,btn(s,'modules'))&&value(s,'modules')=='true');
    G.glfwSetWindowSize(w.getWindow(),row[1],row[2]);next(6,9);
   }else if(phase==6){
    var opt=m.options.guiScale();opt.set(JInt.valueOf(String(Math.floor(row[3]))));m.resizeDisplay();
    optionResult=Number(opt.get());unicode=!!m.isEnforceUnicode();waitForToast=t+160;next(1,20);
   }else if(phase==1){
    var tabs=field(s,'tabs'),menu=controls(s);
    if(tabs.size()==0&&value(s,'modules')=='true'&&t<waitForToast){next(1,8);return;}
    chk('sameScreen',s==entryId);
    chk('eightPageMenuAfterResize',value(s,'modules')=='true'&&tabs.size()==8);
    chk('focusInMenu',String(value(s,'focus')).indexOf('page.')==0);
    for(var i=0;i<tabs.size();i++){var r=rect(tabs.get(i));chk('menuBounds'+i,r[0]>=0&&r[1]>=0&&r[2]>0&&r[3]>0&&r[0]+r[2]<=s.width&&r[1]+r[3]<=s.height)}
    if(row[0]=='tiny' && value(s,'toast').split(',')[2]==s.width)chk('modalDoesNotOverpaintDock',!btn(s,'action').visible);
    shot(m,row[0]+'-menu');log({type:'menu',name:row[0],requested:row.slice(1),pixel:[w.getWidth(),w.getHeight()],gui:[s.width,s.height],scale:w.getGuiScale(),optionValue:optionResult,enforcedUnicode:unicode,toast:value(s,'toast'),focus:value(s,'focus'),rects:menu});
    var routed=tabs.size()>1&&tap(s,tabs.get(1))&&value(s,'page')=='universe';chk('pointerRouteUniverse',routed);
    if(!routed)s.keyPressed(50,0,0);next(2,20);
   }else if(phase==2){
    shot(m,row[0]+'-universe');
    chk('enterFullscreen',tap(s,btn(s,'full'))&&value(s,'full')=='true');next(3,12);
   }else if(phase==3){
    shot(m,row[0]+'-full');s.keyPressed(256,0,0);chk('returnFullscreen',value(s,'full')=='false'&&value(s,'page')=='universe');
    var detail=btn(s,'inspect');if(!detail||!detail.visible)tap(s,btn(s,'moreTools'));
    chk('requestInspector',tap(s,btn(s,'inspect'))&&value(s,'inspector')=='true');next(4,16);
   }else if(phase==4){
    shot(m,row[0]+'-drawer');var drawer=value(s,'drawer');
    if(s.width==320&&s.height==240){var d=drawer.split(',').map(Number);chk('compactDetailsReplaceWorkArea',d[2]==304&&d[3]>0);}s.keyPressed(256,0,0);chk('escapeInspector',value(s,'inspector')=='false');s.keyPressed(49,0,0);next(5,18);
    log({type:'drawer',name:row[0],rect:drawer,focus:value(s,'focus')});
   }else{
    shot(m,row[0]+'-overview');
    if(s.width>=320){var cb=btn(s,'overviewFull'),right=rect(cb),primary=rect(btn(s,'action'));
     chk('primaryLeftFullscreenRight',primary[0]<s.width/5&&right[0]+right[2]>s.width*.8&&primary[1]==right[1]);
     chk('overviewFullscreen',tap(s,cb)&&value(s,'page')=='universe'&&value(s,'full')=='true');s.keyPressed(256,0,0);
     chk('returnOriginalPage',value(s,'page')=='overview'&&value(s,'full')=='false');
     if(row[0]=='baseline'){
      tap(s,btn(s,'overviewFull'));s.keyPressed(51,0,0);s.keyPressed(50,0,0);tap(s,btn(s,'full'));s.keyPressed(256,0,0);
      chk('switchPageClearsFullscreenOrigin',value(s,'page')=='universe'&&value(s,'full')=='false');s.keyPressed(49,0,0);
     }
    }
    if(row[0]=='compact'){chk('confirmActionArm',tap(s,btn(s,'action'))&&value(s,'armed')=='true');chk('cancelNoMutation',tap(s,btn(s,'cancelAction'))&&value(s,'armed')=='false');}log({type:'case',name:row[0],page:value(s,'page'),primary:rect(btn(s,'action')),camera:value(s,'camera'),checks:all});
    idx++;if(idx==cases.length){done=true;log({type:'complete',count:idx});s.onClose();m.stop()}else next(0,8);
   }
  }catch(e){done=true;log({type:'error',name:cases[idx][0],step:phase,error:String(e)});m.stop()}
 });
}())
