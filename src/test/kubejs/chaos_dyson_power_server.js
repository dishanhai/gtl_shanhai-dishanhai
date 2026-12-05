// Author: dishanhai
// Run only in an isolated copy of the V5 Chaos-Verification world.
;(() => {
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    const Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    const Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    const Direction = Java.loadClass('net.minecraft.core.Direction')
    const Integer = Java.loadClass('java.lang.Integer')
    const Settings = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalServerConfig')
    const Drives = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalDrives')
    const control = new Pos(4639, 135, 4099)
    const stops = ['4713 129 4090', '4695 87 4095', '4692 167 4098']
    const all = 0xffffff
    let age = 0, ready = 0, done = false, normalPower, clock

    ServerEvents.tick(event => {
        var server = event.server
        var players = server.getPlayerList().getPlayers()
        if (done || players.isEmpty()) return
        var player = players.get(0), level = server.overworld()
        var run = command => server.runCommandSilent('execute in minecraft:overworld run ' + command)
        var view = (x, y, z, yaw, pitch) => player.connection.teleport(4608.5+x, 128+y, 4096.5+z, yaw, pitch)
        function toggle() {
            player.setShiftKeyDown(true)
            var block = level.getBlockState(control)
            block.getBlock().use(block,level,control,player,Hand.MAIN_HAND,
                new Hit(Vec.atCenterOf(control),Direction.UP,control,false))
            player.setShiftKeyDown(false)
        }
        var setPower = value => Settings.ENERGY_PER_EXTRACTOR.set(Integer.valueOf(String(value)))
        function check(ok, message) {
            if (ok) return
            done = true
            if (normalPower != null) setPower(normalPower)
            for (var i=0;i<stops.length;i++) run('setblock '+stops[i]+' minecraft:air')
            throw new Error('[DYSON] '+message)
        }
        function stop(ids, block) {
            for (var i=0;i<ids.length;i++) run('setblock '+stops[ids[i]]+' minecraft:'+block)
        }
        if (++age === 20) {
            run('gamerule doDaylightCycle false')
            run('time set 6000')
            run('weather clear')
            run('gamemode spectator @a')
            view(105.5,4.88,8.5,175.9144,19.6077)
            run('forceload add 4480 3968 4736 4080')
            run('forceload add 4480 4096 4736 4224')
        }
        if (age < 140) return
        var entity = level.getBlockEntity(control)
        if (entity == null) return
        var data = entity.getUpdateTag()
        if (!data.getBoolean('formed')) return
        var state = data.getString('state')
        if (!ready) {
            ready = age
            normalPower = Settings.ENERGY_PER_EXTRACTOR.get()
            setPower(normalPower)
            check(Settings.ENERGY_PER_EXTRACTOR.get() === normalPower, 'integer config write round trip')
            clock = level.getClass().getMethod('m_46467_')
            if (state !== 'dormant' && state !== 'shutdown') toggle()
        }
        var t = age-ready
        function record(label) {
            var tick = Number(clock.invoke(level))
            var drive = Drives.read(data.getCompound('drives')).at(7).sample(tick)
            console.info('[DYSON] '+label+' tick='+tick+' state='+state
                +' available='+data.getInt('dysonAvailable')+' active='+data.getInt('dysonActive')
                +' quanta='+data.getInt('dysonDelivered')+' spent='+data.getInt('dysonSpent')
                +' extracted='+data.getInt('extracted')+' speed='+drive.getSpeed()
                +' deployment='+drive.getDeployment()+' latch='+drive.getLatchOpening())
            return drive
        }
        function powered(mask, label) {
            check(data.getInt('dysonAvailable') === mask && data.getInt('dysonActive') === mask
                && data.getInt('dysonDelivered') === 24 && data.getInt('dysonSpent') === 2
                && data.getInt('extracted') >= 8, 'expected delivered power for '+label+' got '+data)
            record(label)
        }
        function protectedSite(mask, label) {
            check(state === 'protected' && data.getBoolean('formed') && data.getInt('dysonAvailable') === mask
                && data.getInt('dysonActive') === 0 && data.getInt('dysonDelivered') === 0
                && data.getInt('dysonSpent') === 0 && data.getInt('extracted') === 6, 'expected interlock for '+label+' got '+data)
            record(label)
        }
        function parked(label) {
            var drive = record(label)
            check(data.getInt('dysonActive') === 0 && drive.getSpeed() === 0
                && drive.getDeployment() === 0 && drive.getLatchOpening() === 0, 'failed to park '+label)
        }
        if ((t & 1) === 0) {
            var tick = Number(clock.invoke(level))
            var drive = Drives.read(data.getCompound('drives')).at(7).sample(tick)
            console.info('[DYSON-SERVER-FRAME] '+[t,tick,state,data.getInt('dysonActive'),data.getInt('dysonDelivered'),
                drive.getPhase(),drive.getInnerPhase(),drive.getSpeed(),drive.getDeployment(),drive.getLatchOpening()].join(','))
        }
        switch (t) {
            case 230: parked('parked-before'); break
            case 250: toggle(); break
            case 430: powered(all, '24-links'); break
            case 445: stop([0], 'stone'); break
            case 480: powered(all & ~(1 << 8), 'redundant-sector'); break
            case 485: stop([1,2], 'stone'); break
            case 520: protectedSite(all & ~0x010101,'blocked-sector'); break
            case 640: parked('parked-after-obstruction'); break
            case 660: stop([0,1,2], 'air'); break
            case 700: powered(all,'restored-paths'); break
            case 740: view(120.5,-15.72,15,116.0754,-54.7356); break
            case 820: toggle(); break
            case 1045: parked('manual-parked'); break
            case 1060: toggle(); break
            case 1240: powered(all,'restarted'); break
            case 1270: setPower(1); break
            case 1310: protectedSite(all,'source-undervoltage'); break
            case 1430: parked('parked-under-voltage'); break
            case 1440: setPower(normalPower); break
            case 1490: powered(all,'source-restored'); break
            case 1550: toggle(); break
            case 1780:
                parked('parked-final')
                console.info('[DYSON] COMPLETE actual energy, path interlock, brake and latch')
                done = true
                view(0,110,0,0,35)
                break
        }
    })
})()
