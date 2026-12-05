// Captures the actual Forge framebuffer and marks equal-camera SHDT windows.
;(() => {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    const BooleanFlag = Java.loadClass('java.lang.Boolean')
    const equalV2 = BooleanFlag.getBoolean('gt_shanhai.chaosFxV2.test')
    const qualityOverride = BooleanFlag.getBoolean('gt_shanhai.chaosFxV4.medium') ? 'MEDIUM'
        : BooleanFlag.getBoolean('gt_shanhai.chaosFxV4.highest') ? 'VERY_HIGH' : ''
    const renderComparison = BooleanFlag.getBoolean('gt_shanhai.chaosFxV5.compare')
    const control = new Pos(4608, 166, 4096)
    const views = {'4760/248': 'isometric', '4608/292': 'front', '4800/96': 'side', '4609/96': 'top',
        '4623/124': 'boundary', '4615/101': 'inside', '4770/85': 'capture', '4700/189': 'dyson', '4675/132': 'compute',
        '4844/332': 'far'}
    let age = 0, held = 0, previousView = '', previousState = '', runningFrames = 0, faultFrames = 0
    let offscreenTarget, mainTargetField, failedOffscreen = false
    let reload, reloadWait = 0
    let protectionFrames = 0, recoveredFrames = 0
    let readTime, writeTime
    const seen = {}

    function save(game, name) {
        Screenshot.grab(game.gameDirectory, 'chaos-' + name + '.png', game.getMainRenderTarget(), () => {})
    }

    function offscreen(game, name) {
        if (failedOffscreen) return
        const Target = Java.loadClass('com.mojang.blaze3d.pipeline.TextureTarget')
        const Render = Java.loadClass('com.mojang.blaze3d.systems.RenderSystem')
        const Pose = Java.loadClass('com.mojang.blaze3d.vertex.PoseStack')
        const Matrix = Java.loadClass('org.joml.Matrix4f')
        const Util = Java.loadClass('net.minecraft.Util')
        const GL11 = Java.loadClass('org.lwjgl.opengl.GL11')
        const GL30 = Java.loadClass('org.lwjgl.opengl.GL30')
        const old = game.getMainRenderTarget()
        const projection = new Matrix(Render.getProjectionMatrix()), sorting = Render.getVertexSorting()
        const stack = Render.getModelViewStack()
        const frozen = renderComparison && (name.indexOf('running') === 0 || name.indexOf('inside') === 0 || name.indexOf('far') === 0)
        let originalTick
        const LongValue = Java.loadClass('java.lang.Long')
        if (frozen) {
            // Forge 47 production SRG names. Rhino shadows the mapped Level#getGameTime.
            if (!readTime) {
                readTime = game.level.getClass().getMethod('m_46467_')
                writeTime = game.level.getClass().getMethod('m_104637_', LongValue.TYPE)
            }
            originalTick = String(readTime.invoke(game.level))
        }
        stack.pushPose()
        try {
            if (!mainTargetField) {
                var fields = game.getClass().getDeclaredFields()
                for (var i = 0; i < fields.length; i++) {
                    var field = fields[i]
                    if (String(field.getType().getName()) !== 'com.mojang.blaze3d.pipeline.RenderTarget') continue
                    field.setAccessible(true)
                    if (old.equals(field.get(game))) { mainTargetField = field; break }
                }
            }
            if (!mainTargetField) throw Error('world framebuffer field unavailable')
            if (!offscreenTarget) offscreenTarget = new Target(old.viewWidth, old.viewHeight, true, false)
            mainTargetField.set(game, offscreenTarget)
            offscreenTarget.clear(false)
            offscreenTarget.bindWrite(true)
            var expected = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
            if (frozen) writeTime.invoke(game.level, LongValue.valueOf('360480'))
            game.gameRenderer.renderLevel(frozen ? 0 : game.getFrameTime(), Util.getNanos(), new Pose())
            var actual = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
            if (actual !== expected || !offscreenTarget.equals(game.getMainRenderTarget())) {
                throw Error('scene finished on framebuffer ' + actual + ', expected ' + expected)
            }
            Screenshot.grab(game.gameDirectory, 'chaos-fbo-' + name + '.png', offscreenTarget, () => {})
            console.info('[CHAOS-FX] offscreen ' + name + ' fbo=' + actual)
        } catch (error) {
            failedOffscreen = true
            console.error('[CHAOS-FX] offscreen failure ' + error)
        } finally {
            if (frozen) writeTime.invoke(game.level, LongValue.valueOf(originalTick))
            if (mainTargetField) mainTargetField.set(game, old)
            old.bindWrite(true)
            stack.popPose()
            Render.applyModelViewMatrix()
            Render.setProjectionMatrix(projection, sorting)
        }
    }

    function bloomPair(game, name) {
        const Config = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig')
        const values = Config.SPEC.getValues().valueMap()
        const bloom = values.get('bloom')
        const hdr = values.get('hdr')
        if (!bloom) return
        const wasBloom = bloom.get()
        const wasHdr = hdr ? hdr.get() : false
        try {
            if (hdr) {
                hdr.set(false)
                offscreen(game, name + '-ldr')
                hdr.set(true)
            }
            bloom.set(true)
            offscreen(game, name + '-bloom-on')
            bloom.set(false)
            offscreen(game, name + '-bloom-off')
        } finally {
            bloom.set(wasBloom)
            if (hdr) hdr.set(wasHdr)
        }
    }

    ClientEvents.tick(() => {
        const game = Minecraft.getInstance()
        if (!game.level || !game.player) return
        if (game.screen) { game.setScreen(null); return }
        if (qualityOverride && !seen.quality) {
            const Config = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig')
            const Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig$Quality')
            const values = Config.SPEC.getValues().valueMap()
            values.get('quality').set(qualityOverride === 'MEDIUM' ? Quality.MEDIUM : Quality.VERY_HIGH)
            const hdr = values.get('hdr')
            if (hdr) hdr.set(false)
            values.get('bloom').set(false)
            seen.quality = true
            console.info('[CHAOS-FX] quality=' + values.get('quality').get() + ' hdr=' + (hdr ? hdr.get() : 'v3-auto'))
        }
        game.options.hideGui = true
        if (++age > (equalV2 ? 3700 : 2300)) { console.error('[CHAOS-FX] client timeout'); game.stop(); return }
        const key = Math.floor(game.player.getX()) + '/' + Math.floor(game.player.getZ() - 4000)
        const view = views[key]
        if (!view) return
        if (view !== previousView) {
            if (previousView) Profile.mark('Chaos.TestViewEnd.' + previousView)
            previousView = view
            held = 0
        }
        held++
        const entity = game.level.getBlockEntity(control)
        const tag = entity == null ? null : entity.getUpdateTag()
        const state = tag == null ? '' : String(tag.getString('state'))
        const candidate = tag != null && tag.contains('startupSince')
        const running = state === 'stable' || state === 'high' || state === 'limit'
        if (held === 20) Profile.mark('Chaos.TestViewStart.' + view)
        if (view === 'isometric' && state && state !== previousState && !seen[state]) {
            previousState = state
            seen[state] = true
            save(game, 'state-' + state)
            if (candidate && state !== 'limit' && state !== 'high') offscreen(game, 'state-' + state)
        }
        if (view === 'isometric' && running && ++runningFrames === (equalV2 ? 31 : 72)) Profile.mark('Chaos.TestStableStart')
        if (view === 'isometric' && runningFrames === (equalV2 ? 96 : 140) && !seen.stableEnd) {
            seen.stableEnd = true
            Profile.mark('Chaos.TestStableEnd')
            save(game, 'running-isometric')
            if (candidate) offscreen(game, 'running-isometric')
        }
        const dayTime = Number(game.level.getDayTime()) % 24000
        if (equalV2 && candidate && view === 'isometric' && runningFrames >= 114 && dayTime === 6000 && !seen.day) {
            seen.day = true
            console.info('[CHAOS-FX] day receipt state=' + state + ' load=' + tag.getInt('load')
                + ' dayTime=' + dayTime)
            offscreen(game, 'running-day')
            bloomPair(game, 'running-day')
        }
        if (state !== 'fault' && (held === 42 || (view === 'boundary' && held > 42 && held <= 102 && held % 5 === 0))) {
            save(game, view + '-' + held)
            if (candidate && held === 42 && view !== 'isometric') offscreen(game, view)
            console.info('[CHAOS-FX] captured ' + view + ' ' + held + ' ' + state)
        }
        if (equalV2 && candidate && view === 'inside' && running && held === 46) bloomPair(game, 'inside')
        if (equalV2 && candidate && view === 'far' && running && held === 46 && dayTime === 18000) {
            offscreen(game, 'far-midnight')
        }
        if (renderComparison && view === 'far' && held === 64) {
            Profile.mark('Chaos.TestViewEnd.far')
            console.info('[CHAOS-FX] COMPLETE render comparison')
            if (offscreenTarget) offscreenTarget.destroyBuffers()
            game.stop()
            return
        }
        if (candidate && view === 'boundary' && running && held === 113 && !seen.fov) {
            seen.fov = true
            var fov = game.options.fov(), original = fov.get()
            var Integer = Java.loadClass('java.lang.Integer')
            var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig')
            var Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.OrbitalClientConfig$Quality')
            var quality = Config.SPEC.getValues().valueMap().get('quality'), priorQuality = quality.get()
            try {
                quality.set(Quality.OFFSCREEN)
                fov.set(Integer.valueOf('43'))
                offscreen(game, 'boundary-fov-43')
                fov.set(Integer.valueOf('100'))
                offscreen(game, 'boundary-fov-100')
                fov.set(original)
                quality.set(Quality.VERY_LOW)
                offscreen(game, 'boundary-very-low')
                quality.set(Quality.OFF)
                offscreen(game, 'boundary-disabled')
            } finally {
                fov.set(original)
                quality.set(priorQuality)
            }
        }
        if (state === 'fault' && runningFrames > 0) {
            faultFrames++
            if (faultFrames === 30) save(game, 'fault')
        }
        if (state === 'protected' && ++protectionFrames === 20) {
            save(game, 'protected')
            offscreen(game, 'protected')
        }
        if (candidate && faultFrames > 0 && running && !reload && (++recoveredFrames > 65 || protectionFrames > 0)) {
            save(game, 'restored')
            Profile.mark('Chaos.TestReloadStart')
            reload = game.reloadResourcePacks()
        }
        if ((!candidate && faultFrames > 96) || (reload && reload.isDone() && game.getOverlay() == null && ++reloadWait === 24)) {
            if (reload) {
                if (reload.isCompletedExceptionally()) console.error('[CHAOS-FX] resource reload failed')
                else {
                    save(game, 'after-reload')
                    Profile.mark('Chaos.TestReloadEnd')
                    console.info('[CHAOS-FX] resource reload complete')
                }
            }
            console.info('[CHAOS-FX] COMPLETE')
            Profile.mark('Chaos.TestViewEnd.' + view)
            if (offscreenTarget) offscreenTarget.destroyBuffers()
            game.stop()
        }
    })
})()
