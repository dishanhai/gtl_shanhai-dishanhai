// Exercises the production controller; "later" uses the normal onboarding defer path of the disposable QA user.
;(function(){
  var MC=Java.loadClass('net.minecraft.client.Minecraft'),Pos=Java.loadClass('net.minecraft.core.BlockPos')
  var Hand=Java.loadClass('net.minecraft.world.InteractionHand'),Hit=Java.loadClass('net.minecraft.world.phys.BlockHitResult')
  var V=Java.loadClass('net.minecraft.world.phys.Vec3'),D=Java.loadClass('net.minecraft.core.Direction'),Shot=Java.loadClass('net.minecraft.client.Screenshot')
  var pos=new Pos(5120,/*OBS_HOST_Y*/166,4096),tick=0,hit=-1,defer=-1
  ClientEvents.tick(function(){
    var m=MC.getInstance();if(!m.player||!m.level)return
    tick++;if(tick>800){m.stop();return}
    if(m.screen&&String(m.screen).indexOf('PersonnelScreen')>=0){
      m.screen.onClose();defer=tick;hit=-1;console.info('[CHAOS-TERMINAL] onboarding: later');return
    }
    if(m.screen==null&&hit<0&&tick>100&&tick-defer>22&&Math.abs(m.player.x-5120)<6&&m.level.getBlockEntity(pos)!=null){
      var r=m.gameMode.useItemOn(m.player,Hand.MAIN_HAND,new Hit(new V(5121,pos.y+.6,4096.5),D.EAST,pos,false));hit=tick
      console.info('[CHAOS-TERMINAL] native right-click result='+r)
    }
    if(hit>=0&&m.screen==null&&(tick===hit+5||tick===hit+27))console.info('[CHAOS-TERMINAL] WINDOW before '+(tick===hit+5?'start':'end')+' '+Date.now());
    if(hit>=0&&tick===hit+30&&m.screen==null){console.info('[CHAOS-TERMINAL] baseline: no custom screen after controller use');Shot.grab(m.gameDirectory,'chaos-terminal-before.png',m.getMainRenderTarget(),function(){})}
    if(hit>=0&&tick>hit+40)m.stop()
  })
}())
