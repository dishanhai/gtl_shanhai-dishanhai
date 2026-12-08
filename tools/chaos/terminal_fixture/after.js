// Captures actual Screen and input-handler state; no synthesized rows, windows or pixel buffers.
;(function(){
  var MC=Java.loadClass('net.minecraft.client.Minecraft'),Pos=Java.loadClass('net.minecraft.core.BlockPos')
  var Hand=Java.loadClass('net.minecraft.world.InteractionHand'),Hit=Java.loadClass('net.minecraft.world.phys.BlockHitResult')
  var V=Java.loadClass('net.minecraft.world.phys.Vec3'),D=Java.loadClass('net.minecraft.core.Direction'),Shot=Java.loadClass('net.minecraft.client.Screenshot')
  var pos=new Pos(5120,/*OBS_HOST_Y*/166,4096),tick=0,hit=-1000,base=0,defer=-1,step=-1
  var names=['overview','universe','cluster','orbit','resources','schedule','diagnostics','archive']
  function capture(m,name){Shot.grab(m.gameDirectory,'chaos-terminal-'+name+'.png',m.getMainRenderTarget(),function(){});console.info('[CHAOS-TERMINAL] captured '+name)}
  ClientEvents.tick(function(){
    var m=MC.getInstance();if(!m.player||!m.level)return
    tick++;if(tick>1250){m.stop();return}
    if(m.screen&&String(m.screen).indexOf('PersonnelScreen')>=0){m.screen.onClose();defer=tick;return}
    if(m.screen==null&&tick>105&&tick-defer>22&&tick-hit>45&&Math.abs(m.player.x-5120)<6&&m.level.getBlockEntity(pos)!=null){
       var r=m.gameMode.useItemOn(m.player,Hand.MAIN_HAND,new Hit(new V(5121,pos.y+.6,4096.5),D.EAST,pos,false));hit=tick;console.info('[CHAOS-TERMINAL] native action='+r+' at '+m.player.blockPosition()+' host '+m.level.getBlockState(pos));return
    }
    if(!m.screen||String(m.screen).indexOf('OrbitalTerminalScreen')<0)return
    if(!base){base=tick;console.info('[CHAOS-TERMINAL] SCALED '+m.getWindow().getGuiScale()+' '+m.screen.width+'x'+m.screen.height);console.info('[CHAOS-TERMINAL] real UI opened: '+m.screen)}
    var age=tick-base;if(age<42)return;
    var phase=Math.floor((age-42)/40),inside=(age-42)%40
    if(phase>=8){m.screen.onClose();m.stop();return}
    if(phase!==step){m.screen.keyPressed(49+phase,0,0);step=phase;}
    if(inside===5||inside===27)console.info('[CHAOS-TERMINAL] WINDOW '+names[phase]+' '+(inside===5?'start':'end')+' '+Date.now());
    if(inside===30)capture(m,names[phase])
  })
}())
