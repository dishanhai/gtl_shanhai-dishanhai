// Only installed in a disposable copy of OrbitalAccess by terminal_ui_forge.py.
;(function () {
  var tick=0, states=/*SPATIAL_STATES*/false
  var Pos=Java.loadClass('net.minecraft.core.BlockPos'),Vec=Java.loadClass('net.minecraft.world.phys.Vec3')
  var Hit=Java.loadClass('net.minecraft.world.phys.BlockHitResult'),Hand=Java.loadClass('net.minecraft.world.InteractionHand'),D=Java.loadClass('net.minecraft.core.Direction')
  var Integer=Java.loadClass('java.lang.Integer'),cfg=Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalServerConfig'),control=new Pos(5120,166,4096),port=new Pos(5246,117,4096),oldBudget=null
  function useNative(level,p,player){var b=level.getBlockState(p);b.getBlock().use(b,level,p,player,Hand.MAIN_HAND,new Hit(Vec.atCenterOf(p),D.UP,p,false))}
  if(states)NetworkEvents.dataReceived('gtsh_terminal_case',e=>{
    var cmd=String(e.data.getString('case')),player=e.player,level=player.serverLevel()
    // Work exclusively in the isolated fixture. No mutation of the personal world or main config.
    if(cmd=='feed'){
      var server=player.server
      server.runCommandSilent('gamemode survival @a');server.runCommandSilent('item replace entity @a weapon.mainhand with minecraft:amethyst_shard 64')
      var before=player.getMainHandItem().getCount()
      for(var i=0;i<before&&!player.getMainHandItem().isEmpty();i++)useNative(level,port,player)
      var accepted=before-player.getMainHandItem().getCount()
      server.runCommandSilent('item replace entity @a weapon.mainhand with minecraft:air');server.runCommandSilent('gamemode creative @a')
      console.info('[CHAOS-TERMINAL] CASE feed accepted='+accepted)
    }else if(cmd=='power-limit'){
      oldBudget=String(cfg.ENERGY_PER_EXTRACTOR.get());cfg.ENERGY_PER_EXTRACTOR.set(Integer.valueOf('1'))
      console.info('[CHAOS-TERMINAL] CASE real configured internal per-extractor budget=1 prior='+oldBudget)
    }else if(cmd=='restore'&&oldBudget!=null){cfg.ENERGY_PER_EXTRACTOR.set(Integer.valueOf(oldBudget));oldBudget=null;console.info('[CHAOS-TERMINAL] CASE restored isolated power capability')}
  })
  ServerEvents.tick(function(e){
    if(e.server.players.size()===0) return
    if(++tick===20){
      e.server.runCommandSilent('gamemode creative @a')
      e.server.runCommandSilent('item replace entity @a weapon.mainhand with minecraft:air')
      if(/*OBS_UNFORMED*/false){e.server.runCommandSilent('setblock 5120 230 4096 gt_shanhai:chaos_controller');e.server.runCommandSilent('setblock 5122 229 4096 minecraft:stone');e.server.runCommandSilent('tp @a 5122.5 230 4096.5 90 20')}
      else e.server.runCommandSilent('tp @a 5122.5 166 4096.5 90 20')
    }
  })
}())
