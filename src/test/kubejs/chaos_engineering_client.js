// Record the actual Minecraft main framebuffer and SHDT from the isolated orbital route.
;(() => {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    const Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    const Config = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig')
    const Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig$Quality')
    const Controller = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.chaos.OrbitalControllerBlockEntity')
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const CompoundTag = Java.loadClass('net.minecraft.nbt.CompoundTag')
    const GL = Java.loadClass('org.lwjgl.opengl.GL11')
    const origin = new Pos(5120, 128, 4096)
    const prefix = '[CHAOS-ENGINEERING] '
    const clientOptions = /* orbital_engineering_forge.py inserts client options here */ {}
    const packets = []
    let reload = null
    let heapUnavailable = false
    let pendingFrame = null
    let motionClock, UiPreferences, Iris
    let resolution, resolutionWindow, resolutionLast, hudMessage, windowTrial

    function heapBytes() {
        if (heapUnavailable) return null
        try {
            var SystemReport = Java.loadClass('net.minecraft.SystemReport')
            var report = String(new SystemReport().toLineSeparatedString())
            var memory = /^Memory: (\d+) bytes[^/]+\/ (\d+) bytes[^\n]+ up to (\d+) bytes/m.exec(report)
            if (memory == null) throw new Error('missing heap line in the Minecraft system report')
            var committed = Number(memory[2])
            return {used: committed - Number(memory[1]), committed: committed, max: Number(memory[3])}
        } catch (error) {
            heapUnavailable = true
            console.info(prefix + 'HEAP_UNAVAILABLE ' + error)
            return null
        }
    }

    function cameraPosition(camera) {
        var eye = camera.getPosition()
        return [Number(eye.x()), Number(eye.y()), Number(eye.z())]
    }

    function cameraMatches(position, yaw, pitch, eye, expectedYaw, expectedPitch) {
        return position.every((coordinate, axis) => isFinite(coordinate) && Math.abs(coordinate - eye[axis]) < 0.04)
            && Math.abs(((yaw - expectedYaw) % 360 + 540) % 360 - 180) < 0.1 && Math.abs(pitch - expectedPitch) < 0.1
    }

    function gameTick(game) {
        if (!motionClock) motionClock = game.level.getClass().getMethod('m_46467_')
        return Number(motionClock.invoke(game.level))
    }

    function qualityReceipt(name) {
        var active = Config.quality()
        var budget = Config.budget(active, 0)
        var result = {name: name, quality: String(active), budget: {
            geometry_detail: Number(budget.geometryDetail()), volume_quality: String(budget.volume()),
            flow_detail: Number(budget.flowDetail()), visible_distance: Number(budget.visibleDistance())
        }}
        if (clientOptions.categoryAxes) {
            result.category_budget = {}
            clientOptions.categoryAxes.forEach(axis => result.category_budget[axis] = Number(budget[axis]()))
        }
        return result
    }

    function setCategory(values, name) {
        var custom = values.get('custom').valueMap()
        var overrides = clientOptions.categorySweep[name] || {}
        var Integer = Java.loadClass('java.lang.Integer')
        clientOptions.categoryAxes.forEach(axis => {
            var detail = axis in overrides ? overrides[axis] : clientOptions.categoryDefaults[axis]
            custom.get(axis).set(Integer.valueOf(String(detail)))
        })
    }

    function resolutionReceipt() {
        if (!resolution) resolution = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalWorldResolution')
        var config = Config.worldResolution()
        var game = Minecraft.getInstance()
        return {config: {enabled: config.enabled(), minimumScale: config.minimumScale(),
                maximumScale: config.maximumScale(), targetFps: config.targetFps()}, mode: String(resolution.mode()),
            world: [Number(resolution.lastWorldWidth()), Number(resolution.lastWorldHeight())],
            native: [Number(resolution.lastNativeWidth()), Number(resolution.lastNativeHeight())],
            scale: Number(resolution.lastScale()), target_allocated: resolution.allocated(),
            scaled_stencil: resolution.scaledStencil(),
            last_world_gpu_ns: Number(resolution.lastGpuTimeNanos()), active_window: game.isWindowActive(),
            window_frame_cap: Number(game.getWindow().getFramerateLimit()), vsync: String(game.options.enableVsync().get()) === 'true'}
    }

    function recordResolutionTransition() {
        if (!resolutionWindow) return
        var sample = resolutionReceipt()
        var key = [sample.mode, sample.scale, sample.world, sample.native].join(':')
        if (key === resolutionLast) return
        resolutionLast = key
        sample.name = resolutionWindow
        sample.time_ms = Date.now()
        console.info(prefix + 'WORLD_RESOLUTION ' + JSON.stringify(sample))
    }

    function monitorResolution(name) {
        resolutionWindow = name
        resolutionLast = null
        recordResolutionTransition()
    }

    function startWindowTrial(game) {
        windowTrial = {started: Date.now(), prior: resolutionReceipt(), phase: 'pause', tick: null}
        game.pauseGame(false)
    }

    function observeWindowTrial(game) {
        var trial = windowTrial
        var now = Date.now()
        if (now - trial.started > 12000) throw new Error('world resolution trial timed out in ' + trial.phase)
        if (trial.phase === 'pause') {
            if (!game.isPaused()) return
            if (trial.tick === null) {
                trial.tick = gameTick(game)
                trial.pausedAt = now
            }
            if (now - trial.pausedAt < 1000) return
            trial.paused = {seconds: (now - trial.pausedAt) / 1000, before: trial.tick, after: gameTick(game)}
            if (trial.paused.before !== trial.paused.after) throw new Error('client world clock advanced during the native pause')
            game.setScreen(null)
            var size = clientOptions.resizeTo
            game.getWindow().setWindowed(size[0], size[1])
            trial.phase = 'resize'
            trial.started = now
            return
        }
        var rendered = resolutionReceipt()
        if (trial.phase === 'resize' && rendered.mode === 'SCALED'
                && rendered.native.join(':') === clientOptions.resizeTo.join(':')) {
            trial.resized = rendered
            Screenshot.grab(game.gameDirectory, 'debug-world-resized.png', game.getMainRenderTarget(), () => {})
            game.getWindow().setWindowed(trial.prior.native[0], trial.prior.native[1])
            trial.phase = 'restore'
            trial.started = now
        } else if (trial.phase === 'restore' && rendered.mode === 'SCALED'
                && rendered.native.join(':') === trial.prior.native.join(':')) {
            console.info(prefix + 'WORLD_LIFECYCLE ' + JSON.stringify({paused: trial.paused, prior: trial.prior,
                resized: trial.resized, restored: rendered}))
            monitorResolution('reload-overlay')
            reload = {started: Date.now(), future: game.reloadResourcePacks()}
            windowTrial = null
        }
    }

    function compatibilityReceipt(mode) {
        if (!Iris) Iris = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris')
        var Lens = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleLensRenderer')
        Iris.update(Lens.upcomingFrameSerial())
        var receipt = {
            shader_transparency: Minecraft.useShaderTransparency(), pipeline_active: Iris.pipelineActive(),
            shaders_enabled: Iris.shadersEnabled(), mod_loaded: Iris.modLoaded(), probe_failed: Iris.reflectionBroken(),
            probe_source: String(Iris.source()), hdr_requested: Config.hdr(), bloom_requested: Config.bloom()
        }
        if (mode === 'oculus' && receipt.pipeline_active) {
            try {
                var Oculus = Java.loadClass('net.irisshaders.iris.Iris')
                var name = Oculus.getCurrentPackName()
                if (name !== null) receipt.active_pack = String(name)
            } catch (error) {
                receipt.pack_name_unavailable = String(error)
            }
        }
        return receipt
    }

    function framebufferReceipt(game, name, server, mechanical, lifecycle, flow) {
        var visible = Controller.visibleIn(game.level).iterator()
        var state = null
        var secondary = null
        while (visible.hasNext()) {
            var entry = visible.next()
            if (entry.origin().equals(origin)) state = entry
            if (server.secondary && entry.origin().equals(origin.offset(288,0,0))) secondary = entry
        }
        if (state == null || !state.formed() || (!lifecycle && (!state.computing()
                || String(state.state()) !== server.state || state.load() !== server.load))) {
            throw new Error('client did not receive the active GT telemetry for ' + name)
        }
        var camera = game.gameRenderer.getMainCamera()
        var target = game.getMainRenderTarget()
        var receipt = {
            name: name, telemetry: server, camera: cameraPosition(camera),
            yaw: camera.getYRot(), pitch: camera.getXRot(), width: Number(target.width), height: Number(target.height),
            fov: Number(game.options.fov().get()), gui_scale: game.getWindow().getGuiScale(),
            graphics: String(game.options.graphicsMode().get()), quality: String(Config.quality()),
            hdr: Config.hdr(), bloom: Config.bloom(), gpu: String(GL.glGetString(GL.GL_RENDERER))
        }
        if (server.secondary) {
            var control = origin.offset(288,38,0)
            // ClientLevel.hasChunk always returns true. Inspect the actual client cache.
            var held = game.level.getChunkSource().hasChunk(control.getX() >> 4, control.getZ() >> 4)
            var match = secondary == null ? null : /(?:\[|, )seed=(-?\d+)(?=,|\])/.exec(String(secondary))
            receipt.second_site = {loaded:held, present:secondary!=null, seed:match ? match[1] : null,
                state:secondary ? String(secondary.state()) : '', load:secondary ? secondary.load() : 0}
            if (name==='celestial-dual' || name==='celestial-return') {
                if (!held || !match || match[1]!==server.secondary.seed || secondary.load()!==100
                        || !secondary.computing() || !secondary.energized())
                    throw new Error('two running client machines were not visible at '+name)
            }
            if (name==='celestial-unload' && (held || !server.secondary.unloaded))
                throw new Error('client/server chunks still loaded in the parked view')
        }
        if (clientOptions.showHud) receipt.hud = {hidden: game.options.hideGui, probe: clientOptions.hudProbe}
        if (clientOptions.worldResolution) receipt.world_resolution = resolutionReceipt()
        var expected = server.expected_camera
        var composition = server.expected_composition
        var performance = server.expected_performance
        var orbit = server.expected_orbit
        var orbitHdr = orbit === true && server.expected_orbit_hdr === true
        if (mechanical || lifecycle || flow || expected || composition || performance || orbit) {
            receipt.energy_fields = Config.fields()
            receipt.kinetic_assemblies = Config.kinetic()
            receipt.reduced_motion = UiPreferences.configured().reducedMotion()
            receipt.mechanical_view = String(Config.mechanicalView())
            if (!composition && (receipt.energy_fields !== (flow || !!performance || !!orbit || (expected ? expected.energy_fields : false))
                    || !receipt.kinetic_assemblies || receipt.hdr !== orbitHdr || receipt.bloom !== orbitHdr
                    || receipt.mechanical_view !== 'NORMAL')) {
                throw new Error('incorrect mechanical, energy-field or HDR/Bloom settings for ' + name)
            }
        }
        if (mechanical || lifecycle) {
            var tick = gameTick(game)
            var drive = state.kinetics('ring', 1).sample(tick)
            var phase = Number(drive.getPhase())
            var speed = Number(drive.getSpeed())
            receipt.client_drive = {game_tick: tick, phase_turns: phase, rotor_turns: phase * 1.05,
                rpm: speed, state: String(drive.getState())}
            if (lifecycle) {
                receipt.client_drive.inner_rpm = Number(drive.getInnerSpeed())
                receipt.client_drive.latch = Number(drive.getLatchOpening())
            }
            if (!isFinite(phase) || !isFinite(speed) || receipt.reduced_motion
                    || (mechanical && (Math.abs(speed - 1.35) >= 0.02 || receipt.client_drive.state !== 'HIGH_LOAD'))) {
                throw new Error('mechanical capture lacks the real moving drive')
            }
        }
        if (lifecycle) {
            receipt.client_lifecycle = {state: String(state.state()), stage: state.stage(), pending: state.pending(),
                energized: state.energized(), computing: state.computing(), load: state.load(), dyson_active: state.dysonActive()}
        }
        if (flow) {
            receipt.client_game_tick = gameTick(game)
            receipt.client_flow = {capture_working_mask: state.captureWorkingMask(), ring_mask: state.ringMask()}
            if (receipt.reduced_motion || (receipt.client_flow.capture_working_mask & 1) === 0
                    || (receipt.client_flow.ring_mask & 2) === 0) {
                throw new Error('flow frame lacks active client animation or the synchronized capture and computation receipt')
            }
        }
        if (orbit) {
            // Java's record string preserves the signed long before Rhino can convert it to a double.
            var seed = /(?:\[|, )seed=(-?\d+)(?=,|\])/.exec(String(state))
            if (seed === null || seed[1] !== server.seed || !state.energized() || state.captureWorkingMask() === 0
                    || state.dysonActive() !== 0xffffff) {
                throw new Error('missing synchronized full-load orbital seed for ' + name)
            }
            receipt.client_orbit = {seed: seed[1], state: String(state.state()), load: state.load(),
                capture_working_mask: state.captureWorkingMask(), dyson_active: state.dysonActive(), game_tick: gameTick(game)}
        }
        if (server.expected_compatibility) {
            var expectedPack = server.expected_compatibility
            var compatibility = compatibilityReceipt(expectedPack.mode)
            receipt.compatibility = compatibility
            if (orbit && (!compatibility.mod_loaded || !compatibility.pipeline_active || !compatibility.shaders_enabled
                    || compatibility.probe_failed || compatibility.shader_transparency
                    || compatibility.active_pack !== expectedPack.shaderpack || compatibility.hdr_requested
                    || compatibility.bloom_requested)) {
                throw new Error('orbital framebuffer lacks the active Oculus LDR fixture: ' + JSON.stringify(compatibility))
            }
        }
        if (composition || performance || orbit) {
            if (!Iris) Iris = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.blackhole.BlackHoleIris')
            receipt.world_time = Number(game.level.getDayTime()) % 24000
            receipt.gamma = Number(game.options.gamma().get())
            receipt.shader_pack = {active: Iris.pipelineActive(), enabled: Iris.shadersEnabled(),
                probe_failed: Iris.reflectionBroken()}
        }
        if (performance) {
            receipt.fps_cap = Number(game.options.framerateLimit().get())
            receipt.vsync = String(game.options.enableVsync().get()) === 'true'
            receipt.render_distance = Number(game.options.renderDistance().get())
            receipt.simulation_distance = Number(game.options.simulationDistance().get())
        }
        if (server.expected_quality || clientOptions.categoryAxes) {
            var activeQuality = qualityReceipt(name)
            receipt.quality = activeQuality.quality
            receipt.budget = activeQuality.budget
            if (clientOptions.categoryAxes) receipt.category_budget = activeQuality.category_budget
        }
        if (server.expected_frame_cap) receipt.window_fps_cap = Number(game.getWindow().getFramerateLimit())
        if (expected) {
            receipt.client_dyson = {active_shell_mask: state.dysonActive(), receiving_node_mask: state.dysonNodeMask()}
            if (!cameraMatches(receipt.camera, receipt.yaw, receipt.pitch, expected.eye, expected.yaw, expected.pitch)) {
                throw new Error('Dyson camera did not reach ' + name + ': ' + JSON.stringify(receipt.camera))
            }
            if (receipt.client_dyson.active_shell_mask !== 0xffffff || receipt.client_dyson.receiving_node_mask !== 0xff) {
                throw new Error('Dyson client did not receive full shell and node supply for ' + name)
            }
        }
        return receipt
    }

    function lifecycleMatches(receipt, label) {
        var state = receipt.client_lifecycle
        var drive = receipt.client_drive
        if (label === 'idle') {
            return state.state === 'dormant' && state.pending === 0 && drive.rpm === 0 && drive.inner_rpm === 0
                && drive.latch === 0 && (drive.state === 'LOCKED' || drive.state === 'PARKED')
        }
        if (label === 'accelerating') {
            return !state.computing && state.pending === 0 && state.energized && state.stage >= 6
                && state.dyson_active === 0xffffff && drive.rpm > 0 && drive.rpm < 1
                && ['STARTING', 'ACCELERATING', 'SYNCHRONIZING'].indexOf(drive.state) >= 0
        }
        return state.computing && state.state === 'limit' && state.load === 100 && state.pending > 0 && drive.rpm > 0
    }

    function confirmRestart(receipt, milestone, acknowledge) {
        var state = receipt.client_lifecycle
        var drive = receipt.client_drive
        if (milestone === 'locked' && state.state === 'dormant' && !state.energized && !state.computing
                && state.pending > 0 && drive.state === 'LOCKED' && drive.rpm === 0 && drive.inner_rpm === 0 && drive.latch === 0) {
            acknowledge.putString('milestone', milestone)
        } else if (milestone === 'resumed' && state.state === 'limit' && state.energized && state.computing
                && state.load === 100 && state.pending > 0 && drive.rpm > 0 && drive.latch === 1) {
            acknowledge.putString('milestone', milestone)
        }
    }

    function captureSequenceFrame(game) {
        if (pendingFrame == null || pendingFrame.writing) return
        var step = pendingFrame
        var camera = game.gameRenderer.getMainCamera()
        if (!cameraMatches(cameraPosition(camera), camera.getYRot(), camera.getXRot(), step.expected_eye, step.yaw, step.pitch)) return
        var suffix = ('000' + step.index).slice(-3)
        var mechanical = step.route === 'mechanical'
        var lifecycle = step.route === 'lifecycle'
        var flow = step.route === 'flow'
        var restart = step.route === 'restart'
        var orbit = step.route === 'orbit'
        var name = step.route + '-' + (lifecycle ? step.label : suffix)
        var receipt = framebufferReceipt(game, name, step.telemetry, mechanical, lifecycle || restart, flow)
        if (lifecycle && !lifecycleMatches(receipt, step.label)) return
        receipt.index = step.index
        if (mechanical || lifecycle || restart) {
            receipt.server_drive = step.server_drive
            receipt.captured_ms = Date.now()
            if (restart) receipt.interval = step.interval
        } else if (flow || orbit) {
            receipt.server_game_tick = step.server_game_tick
            receipt.captured_ms = Date.now()
        } else {
            receipt.path_index = step.path_index
            receipt.direction = step.index <= 120 ? 'entering' : 'exiting'
        }
        step.writing = true
        if (orbit && step.telemetry.expected_compatibility) {
            Profile.mark('Chaos.Engineering.OrbitFrame.' + step.index)
        }
        Screenshot.grab(game.gameDirectory, 'chaos-engineering-' + name + '.png',
            game.getMainRenderTarget(), message => game.execute(() => {
                try {
                    if (String(message.getContents().getKey()) !== 'screenshot.success') {
                        throw new Error(message.getString())
                    }
                    var label = lifecycle ? 'CAPTURE ' : mechanical ? 'MECHANICAL_FRAME ' : flow ? 'FLOW_FRAME '
                        : restart ? 'RESTART_FRAME ' : orbit ? 'ORBIT_FRAME ' : 'CROSSING_FRAME '
                    console.info(prefix + label + JSON.stringify(receipt))
                    pendingFrame = null
                    var acknowledge = new CompoundTag()
                    acknowledge.putInt('index', step.index)
                    if (mechanical) acknowledge.putDouble('rotor_turns', receipt.client_drive.rotor_turns)
                    if (flow) acknowledge.putLong('game_tick', receipt.client_game_tick)
                    if (restart) confirmRestart(receipt, step.check, acknowledge)
                    game.player.sendData('chaos_engineering_' + step.route, acknowledge)
                } catch (error) {
                    console.error(prefix + 'FAIL ' + name + ' screenshot: ' + error)
                    game.stop()
                }
            }))
    }

    NetworkEvents.dataReceived('chaos_engineering_capture', event => {
        packets.push({kind: String(event.data.getString('kind')), name: String(event.data.getString('name')),
            receipt: String(event.data.getString('receipt'))})
    })

    ClientEvents.tick(() => {
        var game = Minecraft.getInstance()
        if (!game.level || !game.player) return
        if (game.screen && windowTrial == null) game.setScreen(null)
        game.options.hideGui = !clientOptions.showHud
        try {
            if (clientOptions.showHud) {
                if (!hudMessage) hudMessage = Java.loadClass('net.minecraft.network.chat.Component').literal(clientOptions.hudProbe)
                game.gui.setTimes(0, 20, 0)
                game.gui.setTitle(hudMessage)
            }
            if (windowTrial != null) {
                observeWindowTrial(game)
                return
            }
            recordResolutionTransition()
            captureSequenceFrame(game)
            if (reload !== null && reload.future.isDone()) {
                reload.future.join()
                var report = new CompoundTag()
                report.putDouble('seconds', (Date.now() - reload.started) / 1000)
                game.player.sendData('chaos_engineering_reload', report)
                reload = null
            }
            var packet = packets.shift()
            if (!packet) return
            var name = packet.name
            if (packet.kind === 'fail' || packet.kind === 'complete') {
                game.stop()
            } else if (packet.kind === 'pose') {
                var values = Config.SPEC.getValues().valueMap()
                var poseSettings = packet.receipt ? JSON.parse(packet.receipt) : null
                var enhanced = poseSettings !== null && poseSettings.enhanced === true
                var selectedQuality = poseSettings !== null && poseSettings.quality
                    ? Quality.valueOf(String(poseSettings.quality)) : Quality.MEDIUM
                values.get('quality').set(selectedQuality)
                if (clientOptions.categoryAxes) setCategory(values, name)
                values.get('hdr').set(enhanced)
                values.get('bloom').set(enhanced)
                if (clientOptions.resolutionPressure) monitorResolution(name)
                if (name === 'mechanical' || poseSettings !== null) {
                    UiPreferences = Java.loadClass('com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences')
                    var MechanicalView = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig$MechanicalView')
                    values.get('energyFields').set(poseSettings !== null && poseSettings.energy_fields)
                    values.get('kineticAssemblies').set(true)
                    values.get('mechanicalView').set(MechanicalView.NORMAL)
                }
            } else if (packet.kind === 'begin') {
                if (clientOptions.depthTrace && name.startsWith('compat-depth-'))
                    Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.chaos.OrbitalDepthTrace').request(name)
                if (packet.receipt) {
                    var requestedMode = JSON.parse(packet.receipt)
                    if (requestedMode.compatibility) {
                        console.info(prefix + 'COMPAT_READY ' + JSON.stringify({name: name,
                            compatibility: compatibilityReceipt(requestedMode.compatibility.mode)}))
                    } else {
                        var qualityReady
                        if (requestedMode.frame_cap) {
                            Config.SPEC.getValues().valueMap().get('quality').set(Quality.ADAPTIVE)
                            game.getWindow().setFramerateLimit(requestedMode.frame_cap)
                            qualityReady = {name: name, quality: String(Config.quality()),
                                window_fps_cap: Number(game.getWindow().getFramerateLimit())}
                            if (qualityReady.window_fps_cap !== requestedMode.frame_cap) {
                                throw new Error('adaptive frame cap did not take effect for ' + name)
                            }
                        } else {
                            qualityReady = qualityReceipt(name)
                        }
                        if (qualityReady.quality !== requestedMode.quality) {
                            throw new Error('expected orbital quality ' + requestedMode.quality + ' but read ' + qualityReady.quality + ' for ' + name)
                        }
                        console.info(prefix + 'QUALITY_READY ' + JSON.stringify(qualityReady))
                    }
                } else if (clientOptions.categoryAxes) console.info(prefix + 'QUALITY_READY ' + JSON.stringify(qualityReceipt(name)))
                Profile.mark('Chaos.Engineering.Start.' + name)
                if (clientOptions.worldResolution && resolutionWindow !== name) monitorResolution(name)
            } else if (packet.kind === 'reload') {
                if (clientOptions.resizeTo) startWindowTrial(game)
                else reload = {started: Date.now(), future: game.reloadResourcePacks()}
            } else if (packet.kind === 'crossing-pose' || packet.kind === 'mechanical-pose'
                    || packet.kind === 'lifecycle-pose' || packet.kind === 'flow-pose' || packet.kind === 'restart-pose'
                    || packet.kind === 'orbit-pose') {
                pendingFrame = JSON.parse(packet.receipt)
                pendingFrame.route = name
            } else if (packet.kind === 'crossing-end' || packet.kind === 'sequence-end') {
                Profile.mark('Chaos.Engineering.End.' + name)
            } else if (packet.kind === 'capture') {
                Profile.mark('Chaos.Engineering.End.' + name)
                resolutionWindow = null
                var server = JSON.parse(packet.receipt)
                var receipt = framebufferReceipt(game, name, server)
                Screenshot.grab(game.gameDirectory, 'chaos-engineering-' + name + '.png', game.getMainRenderTarget(), () => {})
                console.info(prefix + 'CAPTURE ' + JSON.stringify(receipt))
                console.info(prefix + 'HEAP ' + JSON.stringify({name: name, heap_bytes: heapBytes()}))
            }
        } catch (error) {
            console.error(prefix + 'FAIL ' + error)
            game.stop()
        }
    })
})()
