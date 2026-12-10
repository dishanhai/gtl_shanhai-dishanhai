// Run only in the isolated OrbitalAccess fixture copied by orbital_engineering_forge.py.
;(() => {
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    const Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    const Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    const Direction = Java.loadClass('net.minecraft.core.Direction')
    const CompoundTag = Java.loadClass('net.minecraft.nbt.CompoundTag')
    const MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
    const NativeFormation = Java.loadClass('com.gregtechceu.gtceu.api.pattern.MultiblockWorldSavedData')
    const ControllerMachine = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerMachine')
    const prefix = '[CHAOS-ENGINEERING] '
    const origin = new Pos(5120, 128, 4096)
    const control = origin.offset(0, 38, 0)
    const capture = origin.offset(126, -11, 0)
    const front = [15, 11, 28, 151.821, 21.668]
    const foreground = [14, 3, 32, 156.371, 7]
    // Four branches per sample and 64 branches per operating tick need at least 16 queued samples.
    const refillAt = 24
    const routeOptions = /* orbital_engineering_forge.py inserts route options here */ {}
    const secondary = {control: origin.offset(288,38,0), port: origin.offset(414,-11,0),
        started: 0, seed: '', before: 0, accepted: 0, lastFeed: -20, parked: false, unloaded: false,
        beforeUnload: 0, resumed: false, reading: null}
    let depthShape = '', depthCells = []

    function placeDepthFixture(command, shape) {
        if (!shape || shape === depthShape) return
        for (const cell of depthCells) {
            command('execute if block ' + cell.pos + ' ' + cell.id + ' run setblock ' + cell.pos + ' minecraft:air')
        }
        depthCells = []
        function place(x, y, z, state) {
            let pos = x + ' ' + y + ' ' + z
            if (command('execute if block ' + pos + ' minecraft:air run setblock ' + pos + ' ' + state) === 1)
                depthCells.push({pos: pos, id: state.split('[')[0]})
        }
        if (shape === 'beam') {
            for (let x = 5129; x <= 5136; x++) place(x, 138, 4119, 'minecraft:cyan_concrete')
        } else if (shape === 'wall') {
            for (let x = 5131; x <= 5135; x++) for (let y = 136; y <= 140; y++)
                place(x, y, 4119, 'minecraft:magenta_concrete')
        } else if (shape === 'stairs') {
            for (let x = 5132; x <= 5134; x++) for (let i = 0; i < 3; i++)
                place(x, 136 + i, 4120 - i, 'minecraft:purpur_stairs[facing=north,half=bottom,shape=straight]')
        } else if (shape !== 'clear') throw new Error('Unknown depth fixture ' + shape)
        if (shape !== 'clear') assert(depthCells.length > 0, 'No actual blocks placed for ' + shape)
        depthShape = shape
        console.info(prefix + 'DEPTH_FIXTURE ' + JSON.stringify({shape: shape, cells: depthCells}))
    }
    const compositionScenes = routeOptions.compositionScenes || routeOptions.orbitScenes || routeOptions.compatibilityScenes
    const absoluteScenes = compositionScenes || routeOptions.dysonScenes
    const scenes = routeOptions.crossingOnly || routeOptions.mechanicalOnly || routeOptions.lifecycleOnly
        || routeOptions.flowOnly || routeOptions.restartOnly || routeOptions.performanceViews
        ? [] : absoluteScenes || (routeOptions.foregroundOnly ? [
        ['foreground-reference', 6000, foreground], ['foreground-block', 6000, foreground]
    ] : routeOptions.reloadOnly ? [
        ['reload-before', 6000, front], ['reload-after', 6000, front]
    ] : [
        ['front-day', 6000, front],
        ['front-night', 18000, front],
        ['interior', 6000, [7, 3, 5, 125.538, 28.239]],
        ['far', 6000, [152, 98, 152, 135, 24.865]],
        ['controller', 6000, [2.5, 38, 0, 90, 23]],
        ['ring', 6000, [67, 35, 36, 111, 40]],
        ['dyson', 6000, [105.5, 4.88, 8.5, 175.9144, 19.6077]],
        ['dyson-shell', 6000, [120.5, -15.72, 15, 116.0754, -54.7356]]
    ])
    let age = 0, enteredAt = 0, readyAt = 0, startedAt = 0
    let recordedFormation = false, startedRoute = false, stopped = false
    let firstCompleted = 0, totalAccepted = 0, state = '', view = null, index = 0
    let lastFedAt = -20, reloadRequestedAt = 0, reloadCompleted = false
    let rawTickTimes = null
    const crossing = {warmup: 0, begin: 0, index: 0, pendingAt: 0, samples: []}
    const mechanical = {warmup: 0, begin: 0, index: 0, pendingAt: 0, nextFrameAt: 0,
        firstServer: null, lastServer: null, firstClient: null, lastClient: null, samples: []}
    const lifecycle = {warmup: 0, begin: 0, index: 0, pendingAt: 0, samples: [], draining: false,
        stopping: false, started: false, fed: false, completedBeforeFeed: 0, parkedAt: 0}
    const restart = {warmup: 0, begin: 0, index: 0, pendingAt: 0, nextFrameAt: 0, samples: [],
        interval: 'before', lockTick: null, lockConfirmed: false, lockedCompleted: 0, resumedAt: 0, check: ''}
    const flow = {warmup: 0, begin: 0, index: 0, pendingAt: 0, nextFrameAt: 0, samples: [],
        firstServer: null, lastServer: null, firstClient: null, lastClient: null, firstCompleted: 0, lastCompleted: 0}
    const orbit = {warmup: 0, begin: 0, index: 0, pendingAt: 0, nextFrameAt: 0, samples: [], completedBefore: 0, finished: false}
    const performance = {warmup: 0, begin: 0, index: 0, configuredIndex: 0, nextAt: 0,
        firstCompleted: 0, loadedSamples: 0, minPending: 0, mspt: []}
    let motionClock, OrbitalDrives

    function record(label, fields) {
        console.info(prefix + label + ' ' + JSON.stringify(fields))
    }

    function assert(condition, message) {
        if (!condition) throw new Error(message)
    }

    function use(level, position, player) {
        var block = level.getBlockState(position)
        block.getBlock().use(block, level, position, player, Hand.MAIN_HAND,
            new Hit(Vec.atCenterOf(position), Direction.UP, position, false))
    }

    function toggleController(level, player, position) {
        player.setShiftKeyDown(true)
        try {
            use(level, position || control, player)
        } finally {
            player.setShiftKeyDown(false)
        }
    }

    function feed(level, player, command, missing, port) {
        if (missing <= 0) return
        var position = port || capture
        command('gamemode survival @a')
        command('item replace entity @a weapon.mainhand with minecraft:amethyst_shard ' + missing)
        for (var i = 0; i < missing && !player.getMainHandItem().isEmpty(); i++) use(level, position, player)
        var accepted = missing - player.getMainHandItem().getCount()
        command('item replace entity @a weapon.mainhand with minecraft:air')
        command('gamemode spectator @a')
        assert(accepted === missing, 'real port accepted ' + accepted + ' of ' + missing + ' feedstock')
        if (port) {
            secondary.accepted += accepted
            secondary.lastFeed = age
            return
        }
        totalAccepted += accepted
        lastFedAt = age
        record('FEED', {port: [5246, 117, 4096], accepted: accepted, total: totalAccepted})
    }

    function forceSecondary(command, active) {
        var action = active ? 'add ' : 'remove '
        command('forceload ' + action + '5280 3968 5536 4080')
        command('forceload ' + action + '5280 4096 5536 4224')
    }

    function operateSecondary(level, player, command, first, now) {
        var s = secondary
        if (!s.started) {
            forceSecondary(command,true)
            assert(command('shanhai chaos build orbital_legacy 5408 128 4096') === 1, 'second orbital construction request failed')
            s.started = now
            record('SECOND_BUILD', {origin:[5408,128,4096]})
        }
        if (first.pending <= refillAt && age-lastFedAt>=20) feed(level,player,command,64-first.pending)
        // getChunkNow does not request a ticket or reload the chunk under observation.
        var loaded = level.getChunkSource().getChunkNow(338,256) != null
        if (s.parked) {
            if (!loaded && !s.unloaded) {
                s.unloaded = true
                record('SECOND_UNLOADED', {seed:s.seed, completed:s.beforeUnload})
            }
            return true
        }
        if (!loaded) return false
        var block=level.getBlockEntity(s.control), machine=MetaMachine.getMachine(level,s.control)
        if (block == null || !(machine instanceof ControllerMachine) || !machine.isFormed()) {
            assert(now-s.started<300000 || s.unloaded, 'second controller did not form')
            return false
        }
        var tag=block.getUpdateTag(), sample=telemetry(tag,Number(level.getDayTime()))
        if (!sample.formed) return false
        if (!s.seed) {
            assert(NativeFormation.getOrCreate(level).mapping.containsKey(s.control), 'second native mapping missing')
            assert(sample.seed !== first.seed, 'distinct physical origins have the same seed')
            s.seed=sample.seed
            s.before=sample.completed
            record('SECOND_FORMED', {origin:[5408,128,4096], gt:true, native_mapping:true, telemetry:sample})
            if (sample.state==='dormant' || sample.state==='shutdown') toggleController(level,player,s.control)
        }
        assert(sample.seed===s.seed, 'second seed changed after chunk reload')
        if (sample.pending<=refillAt && age-s.lastFeed>=20) feed(level,player,command,64-sample.pending,s.port)
        s.reading=sample
        var live=sample.computing && sample.energized && sample.load===100 && sample.completed>s.before
        if (s.unloaded && live && sample.completed>s.beforeUnload && !s.resumed) {
            s.resumed=true
            record('SECOND_RESUMED', {seed:s.seed,completed:sample.completed,accepted:s.accepted})
        }
        return live
    }

    function telemetry(tag, dayTime) {
        return {
            seed: String(tag.get('seed')).replace(/L$/, ''),
            time: dayTime, state: String(tag.getString('state')), formed: tag.getBoolean('formed'),
            computing: tag.getBoolean('computing'), energized: tag.getBoolean('energized'),
            stage: tag.getInt('stage'), load: tag.getInt('load'), pending: tag.getInt('pending'),
            completed: Number(tag.getLong('completed')), throughput: tag.getInt('throughput'), last_paths: tag.getInt('lastPaths'),
            extractor_mask: tag.getInt('extractorMask'), shell_mask: tag.getInt('shellMask'),
            ring_mask: tag.getInt('ringMask'), capture_working_mask: tag.getInt('captureWorkingMask'),
            dyson_available: tag.getInt('dysonAvailable'), dyson_active: tag.getInt('dysonActive'),
            dyson_delivered: tag.getInt('dysonDelivered'), dyson_spent: tag.getInt('dysonSpent')
        }
    }

    function send(player, kind, name, fields) {
        var packet = new CompoundTag()
        packet.putString('kind', kind)
        packet.putString('name', name)
        if (fields) packet.putString('receipt', JSON.stringify(fields))
        player.sendData('chaos_engineering_capture', packet)
    }

    function sampleStats(samples) {
        samples.sort((a, b) => a - b)
        var percentile = fraction => samples[Math.ceil(samples.length * fraction) - 1]
        return {samples: samples.length, p50_ms: percentile(.5), p95_ms: percentile(.95), p99_ms: percentile(.99)}
    }

    function tickTime(server) {
        return rawTickTimes ? Number(rawTickTimes[server.getTickCount() % rawTickTimes.length]) / 1000000
            : Number(server.getAverageTickTime())
    }

    function gameTick(level) {
        if (!motionClock) motionClock = level.getClass().getMethod('m_46467_')
        return Number(motionClock.invoke(level))
    }

    function teleportRelative(player, pose) {
        player.connection.teleport(5120.5 + pose[0], 128 + pose[1], 4096.5 + pose[2], pose[3], pose[4])
    }

    function computationDrive(level, tag) {
        if (!OrbitalDrives) OrbitalDrives = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalDrives')
        var tick = gameTick(level)
        var drive = OrbitalDrives.read(tag.getCompound('drives')).at(6).sample(tick)
        var phase = Number(drive.getPhase())
        var result = {game_tick: tick, phase_turns: phase, rotor_turns: phase * 1.05,
            rpm: Number(drive.getSpeed()), state: String(drive.getState())}
        if (routeOptions.lifecycleOnly || routeOptions.restartOnly) {
            result.inner_rpm = Number(drive.getInnerSpeed())
            result.latch = Number(drive.getLatchOpening())
        }
        return result
    }

    function complete(player, receipt, now) {
        assert(receipt.completed > firstCompleted, 'orbital work did not produce a completion receipt')
        record('COMPLETE', {accepted: totalAccepted, completed_before: firstCompleted,
            completed_after: receipt.completed, seconds: (now - startedAt) / 1000})
        send(player, 'complete', '')
        stopped = true
    }

    function crossingPose(player, index) {
        var pathIndex = index <= 120 ? index : 240 - index
        var z = 4096.5 + 32 - pathIndex * 0.235
        var x = 5120.5 + (z - 4096.5) * 0.39
        player.connection.teleport(x, 132, z, 158.694, 7)
        return {index: index, path_index: pathIndex, expected_eye: [x, 133.62, z], yaw: 158.694, pitch: 7}
    }

    function tickCrossing(server, level, player, command, receipt, now) {
        assert(receipt.state === 'limit' && receipt.load === 100 && receipt.capture_working_mask !== 0,
            'orbital crossing lost its real limit-load receipt')
        if (crossing.warmup === 0) {
            command('time set 6000')
            crossingPose(player, 0)
            send(player, 'pose', 'crossing')
            crossing.warmup = now
            return
        }
        if (now - crossing.warmup < 4500) return
        if (crossing.begin === 0) {
            feed(level, player, command, 64 - receipt.pending)
            send(player, 'begin', 'crossing')
            crossing.begin = now
        }
        crossing.samples.push(tickTime(server))
        if (crossing.pendingAt !== 0) {
            assert(now - crossing.pendingAt < 20000, 'no framebuffer receipt for crossing frame ' + crossing.index)
            return
        }
        if (crossing.index === 241) {
            record('WINDOW', {name: 'crossing', seconds: (now - crossing.begin) / 1000,
                timing: rawTickTimes ? 'MinecraftServer.tickTimes' : 'MinecraftServer.getAverageTickTime',
                mspt: sampleStats(crossing.samples), telemetry: receipt})
            send(player, 'crossing-end', 'crossing')
            complete(player, receipt, now)
            return
        }
        if (receipt.pending <= refillAt && age - lastFedAt >= 20) feed(level, player, command, 64 - receipt.pending)
        var pose = crossingPose(player, crossing.index)
        pose.telemetry = receipt
        crossing.pendingAt = now
        send(player, 'crossing-pose', 'crossing', pose)
    }

    function tickMechanical(server, level, player, command, tag, receipt, now) {
        assert(receipt.state === 'limit' && receipt.load === 100 && (receipt.ring_mask & 2) !== 0,
            'computation ring lost its certified limit-load receipt')
        var camera = routeOptions.mechanicalCamera
        if (mechanical.warmup === 0) {
            command('time set 6000')
            var eye = camera.eye
            player.connection.teleport(eye[0], eye[1] - 1.62, eye[2], camera.yaw, camera.pitch)
            send(player, 'pose', 'mechanical')
            mechanical.warmup = now
            return
        }
        if (now - mechanical.warmup < 4500) return
        if (mechanical.begin !== 0) {
            mechanical.samples.push(tickTime(server))
            assert(now - mechanical.begin < 180000, 'computation rotor did not record a complete turn')
        }
        if (mechanical.pendingAt !== 0) {
            assert(now - mechanical.pendingAt < 20000, 'no framebuffer receipt for mechanical frame ' + mechanical.index)
            return
        }
        if (mechanical.firstClient !== null && mechanical.lastServer - mechanical.firstServer >= 1
                && mechanical.lastClient - mechanical.firstClient >= 1) {
            record('WINDOW', {name: 'mechanical', seconds: (now - mechanical.begin) / 1000,
                timing: rawTickTimes ? 'MinecraftServer.tickTimes' : 'MinecraftServer.getAverageTickTime',
                mspt: sampleStats(mechanical.samples), telemetry: receipt})
            send(player, 'sequence-end', 'mechanical')
            complete(player, receipt, now)
            return
        }
        if (now < mechanical.nextFrameAt) return
        var drive = computationDrive(level, tag)
        var cruising = isFinite(drive.phase_turns) && Math.abs(drive.rpm - 1.35) < 0.02 && drive.state === 'HIGH_LOAD'
        if (mechanical.begin === 0) {
            if (!cruising) {
                assert(now - mechanical.warmup < 60000, 'computation drive did not reach its limit-load cruising speed')
                return
            }
            feed(level, player, command, 64 - receipt.pending)
            send(player, 'begin', 'mechanical')
            mechanical.begin = now
        } else {
            assert(cruising, 'computation drive departed from its limit-load cruising speed')
            if (receipt.pending <= refillAt && age - lastFedAt >= 20) feed(level, player, command, 64 - receipt.pending)
        }
        if (mechanical.firstServer === null) mechanical.firstServer = drive.rotor_turns
        mechanical.lastServer = drive.rotor_turns
        mechanical.pendingAt = now
        mechanical.nextFrameAt = now + 500
        send(player, 'mechanical-pose', 'mechanical', {
            index: mechanical.index, expected_eye: camera.eye, yaw: camera.yaw, pitch: camera.pitch,
            telemetry: receipt, server_drive: drive
        })
    }

    function tickLifecycle(server, level, player, command, tag, receipt, now) {
        var camera = routeOptions.mechanicalCamera
        if (lifecycle.warmup === 0) {
            command('time set 6000')
            command('item replace entity @a weapon.mainhand with minecraft:air')
            player.connection.teleport(camera.eye[0], camera.eye[1] - 1.62, camera.eye[2], camera.yaw, camera.pitch)
            send(player, 'pose', 'lifecycle', {energy_fields: false})
            lifecycle.warmup = now
            startedAt = now
            return
        }
        if (now - lifecycle.warmup < 4500) return
        if (lifecycle.begin === 0) {
            lifecycle.begin = now
            send(player, 'begin', 'lifecycle')
        }
        lifecycle.samples.push(tickTime(server))
        assert(now - lifecycle.begin < 180000, 'lifecycle route did not reach the requested stage')
        if (lifecycle.pendingAt !== 0) {
            assert(now - lifecycle.pendingAt < 20000, 'no synchronized framebuffer for lifecycle stage ' + lifecycle.index)
            return
        }
        if (lifecycle.index === 3) {
            record('WINDOW', {name: 'lifecycle', seconds: (now - lifecycle.begin) / 1000,
                timing: rawTickTimes ? 'MinecraftServer.tickTimes' : 'MinecraftServer.getAverageTickTime',
                mspt: sampleStats(lifecycle.samples), telemetry: receipt})
            send(player, 'sequence-end', 'lifecycle')
            complete(player, receipt, now)
            return
        }

        var drive = computationDrive(level, tag)
        var label
        if (lifecycle.index === 0) {
            if (receipt.pending > 0) {
                if (receipt.state === 'dormant' && !lifecycle.draining) {
                    lifecycle.draining = true
                    toggleController(level, player)
                }
                return
            }
            if (receipt.state !== 'dormant' && receipt.state !== 'shutdown' && !lifecycle.stopping) {
                lifecycle.stopping = true
                toggleController(level, player)
                return
            }
            if (receipt.state !== 'dormant' || drive.rpm !== 0 || drive.inner_rpm !== 0 || drive.latch !== 0
                    || (drive.state !== 'LOCKED' && drive.state !== 'PARKED')) return
            if (lifecycle.parkedAt === 0) lifecycle.parkedAt = now
            if (now - lifecycle.parkedAt < 1000) return
            label = 'idle'
        } else if (lifecycle.index === 1) {
            if (!lifecycle.started) {
                assert(receipt.state === 'dormant' && receipt.pending === 0, 'lifecycle needs a parked empty queue')
                lifecycle.completedBeforeFeed = receipt.completed
                lifecycle.started = true
                toggleController(level, player)
                return
            }
            if (receipt.computing || receipt.pending !== 0 || !receipt.energized || receipt.stage < 6
                    || receipt.dyson_active !== 0xffffff || !(drive.rpm > 0 && drive.rpm < 1)
                    || ['STARTING', 'ACCELERATING', 'SYNCHRONIZING'].indexOf(drive.state) < 0) return
            label = 'accelerating'
        } else {
            if (!lifecycle.fed) {
                assert(receipt.pending === 0, 'lifecycle encountered a sample before the real capture step')
                lifecycle.fed = true
                feed(level, player, command, 64)
                return
            }
            if (receipt.state !== 'limit' || receipt.load !== 100 || receipt.pending <= 0
                    || receipt.completed <= lifecycle.completedBeforeFeed || !(drive.rpm > 0)) return
            label = 'computing'
        }
        lifecycle.pendingAt = now
        send(player, 'lifecycle-pose', 'lifecycle', {
            index: lifecycle.index, label: label, expected_eye: camera.eye, yaw: camera.yaw, pitch: camera.pitch,
            telemetry: receipt, server_drive: drive
        })
    }

    function tickRestart(server, level, player, command, tag, receipt, now) {
        var camera = routeOptions.mechanicalCamera
        if (restart.warmup === 0) {
            command('time set 6000')
            player.connection.teleport(camera.eye[0], camera.eye[1] - 1.62, camera.eye[2], camera.yaw, camera.pitch)
            send(player, 'pose', 'restart', {energy_fields: false})
            restart.warmup = now
            return
        }
        assert(now - restart.warmup < 180000, 'restart sequence did not reach running, locked and resumed receipts')
        var drive = computationDrive(level, tag)
        var operating = receipt.state === 'limit' && receipt.load === 100 && receipt.computing && receipt.energized
        var cruising = operating && drive.state === 'HIGH_LOAD' && Math.abs(drive.rpm - 1.35) < 0.02
        var locked = receipt.state === 'dormant' && !receipt.computing && !receipt.energized
            && drive.state === 'LOCKED' && drive.rpm === 0 && drive.inner_rpm === 0 && drive.latch === 0
        var requestStop = restart.interval === 'before' && cruising && restart.index >= 5 && restart.pendingAt === 0
        if (!requestStop && restart.interval !== 'stopping' && receipt.computing
                && receipt.pending <= refillAt && age - lastFedAt >= 20) {
            feed(level, player, command, 64 - receipt.pending)
        }
        if (now - restart.warmup < 4500) return
        if (restart.begin === 0) {
            if (!cruising) return
            restart.begin = now
            send(player, 'begin', 'restart')
        }
        restart.samples.push(tickTime(server))
        if (restart.pendingAt !== 0) {
            assert(now - restart.pendingAt < 20000, 'no framebuffer receipt for restart frame ' + restart.index)
            return
        }
        if (restart.resumedAt !== 0 && now - restart.resumedAt >= 1000) {
            record('WINDOW', {name: 'restart', seconds: (now - restart.begin) / 1000,
                timing: rawTickTimes ? 'MinecraftServer.tickTimes' : 'MinecraftServer.getAverageTickTime',
                mspt: sampleStats(restart.samples), telemetry: receipt})
            send(player, 'sequence-end', 'restart')
            complete(player, receipt, now)
            return
        }
        if (requestStop) {
            feed(level, player, command, 64 - receipt.pending)
            toggleController(level, player)
            record('RESTART_ACTION', {action: 'stop', game_tick: drive.game_tick, completed: receipt.completed})
            restart.interval = 'stopping'
            restart.nextFrameAt = 0
            return
        }
        if (restart.interval === 'stopping' && locked) {
            if (restart.lockTick === null) restart.lockTick = drive.game_tick
            if (restart.lockConfirmed && drive.game_tick - restart.lockTick >= 20) {
                assert(receipt.pending > 0, 'restart did not preserve the actual queued samples through shutdown')
                restart.lockedCompleted = receipt.completed
                toggleController(level, player)
                record('RESTART_ACTION', {action: 'start', game_tick: drive.game_tick, completed: receipt.completed})
                restart.interval = 'restarting'
                restart.nextFrameAt = 0
                return
            }
        }
        if (now < restart.nextFrameAt) return
        restart.check = restart.interval === 'stopping' && locked ? 'locked'
            : restart.interval === 'restarting' && operating && receipt.completed > restart.lockedCompleted ? 'resumed' : ''
        restart.pendingAt = now
        restart.nextFrameAt = now + 250
        send(player, 'restart-pose', 'restart', {
            index: restart.index, interval: restart.interval, check: restart.check,
            expected_eye: camera.eye, yaw: camera.yaw, pitch: camera.pitch, telemetry: receipt, server_drive: drive
        })
    }

    function tickFlow(server, level, player, command, receipt, now) {
        assert(receipt.state === 'limit' && receipt.load === 100 && (receipt.capture_working_mask & 1) !== 0
                && (receipt.ring_mask & 2) !== 0, 'flow route lost its real capture and computation workload')
        var camera = routeOptions.flowCamera
        if (flow.warmup === 0) {
            command('time set 6000')
            player.connection.teleport(camera.eye[0], camera.eye[1] - 1.62, camera.eye[2], camera.yaw, camera.pitch)
            send(player, 'pose', 'flow', camera)
            flow.warmup = now
            return
        }
        if (now - flow.warmup < 4500) return
        if (flow.begin === 0) {
            feed(level, player, command, 64 - receipt.pending)
            send(player, 'begin', 'flow')
            flow.begin = now
        }
        flow.samples.push(tickTime(server))
        assert(now - flow.begin < 180000, 'flow route did not capture 480 continuous game ticks')
        if (flow.pendingAt !== 0) {
            assert(now - flow.pendingAt < 20000, 'no framebuffer receipt for flow frame ' + flow.index)
            return
        }
        if (flow.firstClient !== null && flow.lastServer - flow.firstServer >= 480 && flow.lastClient - flow.firstClient >= 480) {
            assert(flow.lastCompleted > flow.firstCompleted, 'flow frames did not record a new computation receipt')
            record('WINDOW', {name: 'flow', seconds: (now - flow.begin) / 1000,
                timing: rawTickTimes ? 'MinecraftServer.tickTimes' : 'MinecraftServer.getAverageTickTime',
                mspt: sampleStats(flow.samples), telemetry: receipt})
            send(player, 'sequence-end', 'flow')
            complete(player, receipt, now)
            return
        }
        if (now < flow.nextFrameAt) return
        if (receipt.pending <= refillAt && age - lastFedAt >= 20) feed(level, player, command, 64 - receipt.pending)
        var tick = gameTick(level)
        if (flow.firstServer === null) {
            flow.firstServer = tick
            flow.firstCompleted = receipt.completed
        }
        flow.lastServer = tick
        flow.lastCompleted = receipt.completed
        flow.nextFrameAt = now + 250
        flow.pendingAt = now
        send(player, 'flow-pose', 'flow', {
            index: flow.index, expected_eye: camera.eye, yaw: camera.yaw, pitch: camera.pitch,
            telemetry: receipt, server_game_tick: tick
        })
    }

    function orbitPose(player, index) {
        var pose = routeOptions.orbitPath[index]
        assert(pose && pose.eye.every(value => isFinite(value)) && isFinite(pose.yaw) && isFinite(pose.pitch),
            'invalid orbit waypoint ' + index)
        player.connection.teleport(pose.eye[0], pose.eye[1] - 1.62, pose.eye[2], pose.yaw, pose.pitch)
        return {index: index, expected_eye: pose.eye, yaw: pose.yaw, pitch: pose.pitch}
    }

    function tickOrbit(server, level, player, command, receipt, now) {
        var enhanced = routeOptions.orbitHdr === true
        var compatibility = routeOptions.orbitCompatibility
        if (orbit.warmup === 0) {
            command('time set 6000')
            orbitPose(player, 0)
            send(player, 'pose', 'orbit', {energy_fields: true, enhanced: enhanced})
            orbit.warmup = now
            return
        }
        var full = receipt.state === 'limit' && receipt.load === 100 && receipt.energized && receipt.computing
            && receipt.capture_working_mask !== 0 && receipt.dyson_active === 0xffffff
        if (receipt.pending <= refillAt && age - lastFedAt >= 20) feed(level, player, command, 64 - receipt.pending)
        if (orbit.begin === 0) {
            assert(now - orbit.warmup < 90000, 'orbit camera or full-load warmup did not complete')
            if (now - orbit.warmup < 6500 || !full) return
            orbit.begin = now
            orbit.completedBefore = receipt.completed
            send(player, 'begin', 'orbit', compatibility ? {compatibility: compatibility} : null)
        }
        assert(full, 'orbit lost its actual limit/100 workload')
        orbit.samples.push(tickTime(server))
        if (orbit.pendingAt !== 0) {
            assert(now - orbit.pendingAt < 20000, 'no framebuffer receipt for orbit frame ' + orbit.index)
            return
        }
        if (orbit.index === routeOptions.orbitPath.length) {
            assert(receipt.completed > orbit.completedBefore, 'orbit did not record new computation work')
            record('WINDOW', {name: 'orbit', seconds: (now - orbit.begin) / 1000,
                timing: rawTickTimes ? 'MinecraftServer.tickTimes' : 'MinecraftServer.getAverageTickTime',
                mspt: sampleStats(orbit.samples), telemetry: receipt, completed_before: orbit.completedBefore,
                expected_compatibility: compatibility})
            send(player, 'sequence-end', 'orbit')
            orbit.finished = true
            if (!routeOptions.orbitScenes) complete(player, receipt, now)
            return
        }
        if (now < orbit.nextFrameAt) return
        var pose = orbitPose(player, orbit.index)
        pose.server_game_tick = gameTick(level)
        receipt.expected_orbit = true
        receipt.expected_orbit_hdr = enhanced
        if (compatibility) receipt.expected_compatibility = compatibility
        pose.telemetry = receipt
        orbit.pendingAt = now
        orbit.nextFrameAt = now + 175
        send(player, 'orbit-pose', 'orbit', pose)
    }

    function tickPerformance(server, level, player, command, receipt, now) {
        var views = routeOptions.performanceViews
        var name = views[performance.index]
        var quality = routeOptions.performanceQuality ? routeOptions.performanceQuality[name] : null
        var frameCap = routeOptions.performanceCaps ? routeOptions.performanceCaps[name] : null
        if (performance.warmup === 0) {
            command('time set 6000')
            teleportRelative(player, front)
            send(player, 'pose', name, {energy_fields: true, quality: quality})
            performance.warmup = now
            performance.nextAt = now + 15000
            return
        }
        var limit = receipt.state === 'limit' && receipt.load === 100 && receipt.computing && receipt.energized
            && receipt.capture_working_mask !== 0 && receipt.dyson_active === 0xffffff
        if (receipt.pending <= refillAt && age - lastFedAt >= 20) feed(level, player, command, 64 - receipt.pending)
        if (performance.begin !== 0 || performance.index > 0) {
            assert(limit, 'performance windows lost actual limit/100 operation at ' + views[performance.index])
        }
        if (now < performance.nextAt) return
        if (performance.index === views.length) {
            complete(player, receipt, now)
            return
        }
        if (performance.begin === 0) {
            if (!limit) {
                assert(now - performance.warmup < 90000, 'performance warmup could not reach full load')
                return
            }
            if (quality && performance.configuredIndex !== performance.index) {
                send(player, 'pose', name, {energy_fields: true, quality: quality})
                performance.configuredIndex = performance.index
                performance.nextAt = now + 5000
                return
            }
            performance.begin = now
            performance.firstCompleted = receipt.completed
            performance.loadedSamples = 0
            performance.minPending = receipt.pending
            performance.mspt = []
            var mode = frameCap ? {quality: 'ADAPTIVE', frame_cap: frameCap} : quality ? {quality: quality} : null
            send(player, 'begin', name, mode)
            return
        }
        performance.loadedSamples++
        performance.minPending = Math.min(performance.minPending, receipt.pending)
        if (rawTickTimes) performance.mspt.push(tickTime(server))
        var seconds = (now - performance.begin) / 1000
        if (seconds < routeOptions.longSeconds + 1.5) return
        assert(receipt.completed > performance.firstCompleted, 'no fresh work completed in ' + name)
        var stats = {name: name, seconds: seconds, telemetry: receipt, loaded_samples: performance.loadedSamples,
            min_pending: performance.minPending, completed_before: performance.firstCompleted}
        if (rawTickTimes) {
            stats.timing = 'MinecraftServer.tickTimes'
            stats.mspt = sampleStats(performance.mspt)
        }
        record('WINDOW', stats)
        receipt.expected_performance = true
        if (quality) receipt.expected_quality = quality
        if (frameCap) receipt.expected_frame_cap = frameCap
        send(player, 'capture', name, receipt)
        performance.index++
        performance.begin = 0
        performance.nextAt = now + 2000
    }

    NetworkEvents.dataReceived('chaos_engineering_crossing', event => {
        if (!routeOptions.crossingOnly || crossing.pendingAt === 0 || event.data.getInt('index') !== crossing.index) return
        crossing.index++
        crossing.pendingAt = 0
    })

    NetworkEvents.dataReceived('chaos_engineering_mechanical', event => {
        if (!routeOptions.mechanicalOnly || mechanical.pendingAt === 0 || event.data.getInt('index') !== mechanical.index) return
        var phase = event.data.getDouble('rotor_turns')
        if (!event.data.contains('rotor_turns') || !isFinite(phase)) return
        if (mechanical.firstClient === null) mechanical.firstClient = phase
        mechanical.lastClient = phase
        mechanical.index++
        mechanical.pendingAt = 0
    })

    NetworkEvents.dataReceived('chaos_engineering_lifecycle', event => {
        if (!routeOptions.lifecycleOnly || lifecycle.pendingAt === 0 || event.data.getInt('index') !== lifecycle.index) return
        lifecycle.index++
        lifecycle.pendingAt = 0
    })

    NetworkEvents.dataReceived('chaos_engineering_restart', event => {
        if (!routeOptions.restartOnly || restart.pendingAt === 0 || event.data.getInt('index') !== restart.index) return
        var milestone = String(event.data.getString('milestone'))
        if (milestone === restart.check) {
            if (milestone === 'locked') restart.lockConfirmed = true
            if (milestone === 'resumed' && restart.resumedAt === 0) restart.resumedAt = Date.now()
        }
        restart.index++
        restart.pendingAt = 0
    })

    NetworkEvents.dataReceived('chaos_engineering_flow', event => {
        if (!routeOptions.flowOnly || flow.pendingAt === 0 || event.data.getInt('index') !== flow.index
                || !event.data.contains('game_tick')) return
        var tick = Number(event.data.getLong('game_tick'))
        if (flow.firstClient === null) flow.firstClient = tick
        flow.lastClient = tick
        flow.index++
        flow.pendingAt = 0
    })

    NetworkEvents.dataReceived('chaos_engineering_orbit', event => {
        if (!routeOptions.orbitPath || orbit.pendingAt === 0 || event.data.getInt('index') !== orbit.index) return
        orbit.index++
        orbit.pendingAt = 0
    })

    NetworkEvents.dataReceived('chaos_engineering_reload', event => {
        if (!routeOptions.reloadOnly || reloadRequestedAt === 0 || reloadCompleted) return
        reloadCompleted = true
        record('RELOADED', {seconds: event.data.getDouble('seconds')})
    })

    ServerEvents.tick(event => {
        var server = event.server
        var players = server.getPlayerList().getPlayers()
        if (stopped || players.isEmpty()) return
        var player = players.get(0)
        var level = server.overworld()
        var command = raw => server.runCommandSilent('execute in minecraft:overworld run ' + raw)
        var now = Date.now()
        if (++age === 1) enteredAt = now
        try {
            if (age === 15) {
                command('gamerule doDaylightCycle false')
                command('weather clear')
                command('forceload add 4992 3968 5248 4080')
                command('forceload add 4992 4096 5248 4224')
                command('gamemode spectator @a')
                player.connection.teleport(5123, 168, 4096.5, 90, 23)
            }
            if (age < 60) return
            var controller = level.getBlockEntity(control)
            var machine = MetaMachine.getMachine(level, control)
            var tag = controller == null ? null : controller.getUpdateTag()
            if (!(machine instanceof ControllerMachine) || !machine.isFormed() || tag == null || !tag.getBoolean('formed')) {
                assert(!recordedFormation && now - enteredAt < 170000,
                    'native GT formation missing, controller=' + controller + ' telemetry=' + tag)
                return
            }
            var dayTime = Number(level.getDayTime())
            var receipt = telemetry(tag, dayTime)
            if (!recordedFormation) {
                assert(NativeFormation.getOrCreate(level).mapping.containsKey(control), 'missing native GT mapping')
                try {
                    rawTickTimes = server.tickTimes
                } catch (ignored) {
                    rawTickTimes = null
                }
                recordedFormation = true
                readyAt = now
                firstCompleted = receipt.completed
                record('FORMED', {controller: [5120, 166, 4096], gt: true, native_mapping: true, telemetry: receipt})
                if (!routeOptions.lifecycleOnly) {
                    feed(level, player, command, 64 - receipt.pending)
                    if (receipt.state === 'dormant' || receipt.state === 'shutdown') toggleController(level, player)
                }
            }
            if (state !== receipt.state) {
                state = receipt.state
                record('STATE', receipt)
            }
            if (routeOptions.lifecycleOnly) {
                tickLifecycle(server, level, player, command, tag, receipt, now)
                return
            }
            if (!startedRoute) {
                if (routeOptions.celestialStress && !operateSecondary(level,player,command,receipt,now)) return
                if (!receipt.computing || !receipt.energized || receipt.completed <= firstCompleted) {
                    assert(now - readyAt < 100000, 'no actual operating computation receipt, telemetry=' + tag)
                    return
                }
                assert(totalAccepted > 0 && receipt.capture_working_mask !== 0 && receipt.dyson_active !== 0,
                    'no real capture or Dyson supply receipt')
                startedRoute = true
                startedAt = now
            } else if (routeOptions.celestialStress && !operateSecondary(level,player,command,receipt,now)) return
            if (routeOptions.restartOnly) {
                tickRestart(server, level, player, command, tag, receipt, now)
                return
            }
            if (routeOptions.performanceViews) {
                tickPerformance(server, level, player, command, receipt, now)
                return
            }
            if (routeOptions.orbitPath && !orbit.finished) {
                tickOrbit(server, level, player, command, receipt, now)
                return
            }
            assert(receipt.computing && receipt.energized, 'orbital operation stopped during route')
            if (routeOptions.dysonOnly) {
                assert(receipt.state === 'limit' && receipt.load === 100
                        && receipt.dyson_available === 0xffffff && receipt.dyson_active === 0xffffff
                        && receipt.dyson_delivered === 24,
                    'Dyson fixture lost full network supply: available=' + receipt.dyson_available
                    + ' active=' + receipt.dyson_active + ' delivered=' + receipt.dyson_delivered)
            }
            if (routeOptions.crossingOnly) {
                tickCrossing(server, level, player, command, receipt, now)
                return
            }
            if (routeOptions.mechanicalOnly) {
                tickMechanical(server, level, player, command, tag, receipt, now)
                return
            }
            if (routeOptions.flowOnly) {
                tickFlow(server, level, player, command, receipt, now)
                return
            }

            if (view == null) {
                if (index >= scenes.length) {
                    if (depthShape) placeDepthFixture(command, 'clear')
                    complete(player, receipt, now)
                    return
                }
                var scene = scenes[index]
                if (routeOptions.celestialStress && scene[0]==='celestial-unload') {
                    secondary.beforeUnload=secondary.reading.completed
                    secondary.parked=true
                    forceSecondary(command,false)
                }
                if (routeOptions.celestialStress && scene[0]==='celestial-return') {
                    assert(secondary.unloaded,'server chunk did not unload')
                    secondary.parked=false
                    forceSecondary(command,true)
                }
                if (index > 0) feed(level, player, command, 64 - receipt.pending)
                command('time set ' + scene[1])
                if (scene[0] === 'foreground-block') {
                    var block = '{Tags:["gtsh_chaos_engineering_foreground"],block_state:{Name:"minecraft:iron_block"},'
                        + 'transformation:{translation:[0.0f,0.0f,0.0f],left_rotation:[0.0f,0.0f,0.0f,1.0f],'
                        + 'right_rotation:[0.0f,0.0f,0.0f,1.0f],scale:[3.0f,14.0f,3.0f]}}'
                    assert(command('summon minecraft:block_display 5128.5 126 4122.5 ' + block) === 1,
                        'foreground test geometry was not placed')
                }
                var p = scene[2]
                if (absoluteScenes && p.occluder) placeDepthFixture(command, p.occluder)
                if (absoluteScenes) {
                    player.connection.teleport(p.eye[0], p.eye[1] - 1.62, p.eye[2], p.yaw, p.pitch)
                    send(player, 'pose', scene[0], p)
                } else {
                    teleportRelative(player, p)
                    send(player, 'pose', scene[0])
                }
                view = {scene: scene, warmup: now, begin: 0, capture: 0, samples: [], expectedState: '', expectedLoad: 0}
                return
            }

            var name = view.scene[0]
            if (view.capture > 0) {
                if (name === 'reload-before' && !reloadCompleted) {
                    if (reloadRequestedAt === 0 && now - view.capture >= 2000) {
                        reloadRequestedAt = now
                        send(player, 'reload', name)
                    }
                    if (receipt.pending <= refillAt && age - lastFedAt >= 20) feed(level, player, command, 64 - receipt.pending)
                    assert(reloadRequestedAt === 0 || now - reloadRequestedAt < 240000, 'resource reload timeout')
                    return
                }
                if (now - view.capture >= 2000) {
                    index++
                    view = null
                }
                return
            }
            if (view.begin === 0) {
                if (routeOptions.celestialStress && name==='celestial-unload' && !secondary.unloaded) {
                    assert(now-view.warmup<90000,'server kept the unloaded control chunk ticket')
                    return
                }
                if (routeOptions.celestialStress && name==='celestial-return' && !secondary.resumed) return
                if (now - view.warmup < (routeOptions.compatibility ? 8000 : 4500)) return
                // Renew the queue before timing so a 60 s limit-load window does not run out.
                feed(level, player, command, 64 - receipt.pending)
                view.begin = now
                view.expectedState = receipt.state
                view.expectedLoad = receipt.load
                send(player, 'begin', name, routeOptions.compatibility ? {compatibility: routeOptions.compatibility} : null)
                return
            }
            var longWindow = routeOptions.longViews.indexOf(name) !== -1
            assert(receipt.state === view.expectedState && receipt.load === view.expectedLoad,
                'unstable camera workload at ' + name + ' state=' + receipt.state + ' load=' + receipt.load)
            if (compositionScenes) {
                assert(receipt.state === 'limit' && receipt.load === 100, 'composition lost its full-load receipt at ' + name)
            }
            if (receipt.pending <= refillAt && age - lastFedAt >= 20) feed(level, player, command, 64 - receipt.pending)
            view.samples.push(tickTime(server))
            var seconds = (now - view.begin) / 1000
            if (seconds < (longWindow ? routeOptions.longSeconds + 0.5 : compositionScenes ? 2.5 : 0.8)) return
            if (routeOptions.celestialStress) receipt.secondary = {seed:secondary.seed,accepted:secondary.accepted,
                unloaded:secondary.parked && secondary.unloaded, resumed:secondary.resumed,
                completed:secondary.reading.completed, load:secondary.reading.load, state:secondary.reading.state}
            view.capture = now
            record('WINDOW', {name: name, seconds: seconds,
                timing: rawTickTimes ? 'MinecraftServer.tickTimes' : 'MinecraftServer.getAverageTickTime',
                mspt: sampleStats(view.samples), telemetry: receipt})
            if (routeOptions.dysonOnly) receipt.expected_camera = view.scene[2]
            if (compositionScenes) receipt.expected_composition = true
            if (routeOptions.orbitScenes) receipt.expected_orbit = true
            if (routeOptions.compatibility) receipt.expected_compatibility = routeOptions.compatibility
            send(player, 'capture', name, receipt)
        } catch (error) {
            stopped = true
            console.error(prefix + 'FAIL ' + error)
            send(player, 'fail', '')
        }
    })
})()
