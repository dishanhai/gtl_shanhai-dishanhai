// Client-side Forge acceptance. Start an isolated copy of a connected world with --quickPlaySingleplayer.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Loading = Java.loadClass('com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences')
    var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ArchiveQuality')
    var Shader = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.PublicObservatoryPass')
    var Ambience = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.UniverseAmbience')
    var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
    var GL11 = Java.loadClass('org.lwjgl.opengl.GL11C')
    var GL30 = Java.loadClass('org.lwjgl.opengl.GL30C')
    var BufferUtils = Java.loadClass('org.lwjgl.BufferUtils')
    var orbitNode = 6.283185307179586
    var tag = '[PUBLIC-OBSERVATORY]'
    var stage = 0, due = 0, pendingReload, start = Date.now()
    var screen, scene, oldQuality, focus, page, offset, clock, fullScreen, shaderBeforeReload, bedBeforeExit
    var dragYaw, dragVelocity
    var motionStep = 0, motionX, motionY
    var baseline = Java.loadClass('java.lang.Boolean').getBoolean('gtsh.observatory.baseline')
    var record = Java.loadClass('java.lang.Boolean').getBoolean('gtsh.observatory.record')
    var soakOnly = Java.loadClass('java.lang.Boolean').getBoolean('gtsh.observatory.soakOnly')
    var focusOnly = Java.loadClass('java.lang.Boolean').getBoolean('gtsh.observatory.focusOnly')
    var videoStep = 0, videoDone = false
    var monitor, oldWindowX, oldWindowY, originalDpi, language, originalLanguage, localeIndex = 0
    var enduranceStart, enduranceTargets, outgoingScore, reentries = 0
    var locales = [['en_us', 'Return to terminal (Esc)'], ['zh_tw', '返回員工終端（Esc）']]

    function field(object, name, production) {
        var type = object.getClass()
        while (type !== null) {
            for (var candidate of (production ? [name, production] : [name])) {
                try {
                    var result = type.getDeclaredField(candidate)
                    result.setAccessible(true)
                    return result
                } catch (ignored) {}
            }
            type = type.getSuperclass()
        }
        throw new Error('Missing field ' + name)
    }
    function get(object, name) { return field(object, name).get(object) }
    function expect(check, message) {
        if (!check) throw new Error(message)
        console.info(tag + ' PASS ' + message)
    }
    function click(x, y) {
        var pressed = screen.mouseClicked(x, y, 0)
        var released = screen.mouseReleased(x, y, 0)
        return pressed && released
    }
    function entry() {
        var widget = get(screen, 'observationEntry')
        return click(widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2)
    }
    function selected() { return String(get(scene, 'selected')) }
    function selectForVideo(name) {
        for (var i = 0; i < 15 && selected() !== name; i++) screen.keyPressed(262, 0, 0)
        field(scene, 'hint').set(scene, null)
    }
    function surfaces() { return get(get(scene, 'layers'), 'surfaces') }
    function gpuObjects() {
        var objects = []
        for (var surface of surfaces()) {
            var target = get(surface, 'target')
            objects.push([field(target, 'frameBufferId', 'f_83920_').getInt(target),
                target.getColorTextureId(), target.getDepthTextureId()])
        }
        return objects
    }
    function released(objects) {
        return objects.every(function (ids) {
            return !GL30.glIsFramebuffer(ids[0]) && !GL11.glIsTexture(ids[1]) &&
                (ids[2] < 0 || !GL11.glIsTexture(ids[2]))
        })
    }
    function contentScale(handle, isMonitor) {
        var x = BufferUtils.createFloatBuffer(1), y = BufferUtils.createFloatBuffer(1)
        if (isMonitor) GLFW.glfwGetMonitorContentScale(handle, x, y)
        else GLFW.glfwGetWindowContentScale(handle, x, y)
        return Number(x.get(0))
    }
    function visibleRingPoint(width, height) {
        var radius = Number(get(scene, 'drawnRadius'))
        return [width / 2 + (Number(get(scene, 'drawnCenterX')) - radius * 1.65 * Math.cos(.34)) * height,
            (Number(get(scene, 'drawnCenterY')) - radius * 1.65 * Math.sin(.34)) * height]
    }
    function shot(mc, name) {
        Screenshot.grab(mc.gameDirectory, 'observatory-alloy-' + name + '.png', mc.getMainRenderTarget(), () => {})
    }
    function offscreen(mc, name, width, height, scale, pointer, orbitPhase) {
        var TextureTarget = Java.loadClass('com.mojang.blaze3d.pipeline.TextureTarget')
        var Graphics = Java.loadClass('net.minecraft.client.gui.GuiGraphics')
        var Render = Java.loadClass('com.mojang.blaze3d.systems.RenderSystem')
        var Matrix = Java.loadClass('org.joml.Matrix4f')
        var Sorting = Java.loadClass('com.mojang.blaze3d.vertex.VertexSorting')
        var window = mc.getWindow()
        var wf = field(window, 'framebufferWidth', 'f_85361_'), oldW = wf.getInt(window)
        var hf = field(window, 'framebufferHeight', 'f_85362_'), oldH = hf.getInt(window)
        var oldScale = window.getGuiScale(), oldGuiW = window.getGuiScaledWidth(), oldGuiH = window.getGuiScaledHeight()
        var gw = Math.ceil(width / scale), gh = Math.ceil(height / scale)
        var target = new TextureTarget(width, height, true, false)
        var graphics = new Graphics(mc, mc.renderBuffers().bufferSource())
        var stack = Render.getModelViewStack()
        var projection = new Matrix(Render.getProjectionMatrix()), sorting = Render.getVertexSorting()
        stack.pushPose()
        try {
            wf.setInt(window, width)
            hf.setInt(window, height)
            window.setGuiScale(scale)
            screen.resize(mc, gw, gh)
            if (!baseline) {
                var history = get(screen, 'observationHistory')
                expect(history.getX() >= 0 && history.getY() >= 0 && history.getX() + history.getWidth() <= gw &&
                    history.getY() + history.getHeight() <= gh, 'history control fits ' + name)
                var projector = get(screen, 'observationProjector')
                expect(projector.getX() >= 0 && projector.getY() >= 0 && projector.getX() + projector.getWidth() <= gw &&
                    projector.getY() + projector.getHeight() <= gh, 'projection control fits ' + name)
            }
            stack.setIdentity()
            stack.translate(0, 0, -2000)
            Render.applyModelViewMatrix()
            Render.setProjectionMatrix(new Matrix().setOrtho(0, gw, gh, 0, 1000, 3000), Sorting.ORTHOGRAPHIC_Z)
            target.clear(false)
            target.bindWrite(true)
            var targetFramebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
            if (orbitPhase !== undefined) {
                if (!isFinite(orbitPhase)) throw new Error('invalid fixture orbit phase ' + orbitPhase)
                field(scene, 'seconds').setFloat(scene, (orbitPhase - .82) / .070)
                field(scene, 'bodyDirty').setBoolean(scene, true)
            }
            screen.render(graphics, pointer ? Math.round(pointer[0] * gw) : -1,
                pointer ? Math.round(pointer[1] * gh) : -1, 0)
            graphics.flush()
            if (pointer) expect(String(get(scene, 'displayed')) === 'PLANET',
                'pointer inspection takes precedence over keyboard projector focus')
            if (name === 'body-ringed') {
                var point = visibleRingPoint(gw, gh)
                expect(click(point[0], point[1]), 'a stable visible ring accepts its own hit')
            }
            var pixel = BufferUtils.createByteBuffer(4)
            GL11.glReadPixels(Math.floor(width * .50), Math.floor(height * .99), 1, 1,
                GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel)
            var luma = ((pixel.get(0) & 255) + (pixel.get(1) & 255) + (pixel.get(2) & 255)) / 3
            var alpha = pixel.get(3) & 255
            var moonLuma
            if (orbitPhase !== undefined) {
                var moon = get(scene, 'drawnMoon')
                var u = Number(moon[0]), v = Number(moon[1])
                var x = u * Math.cos(.34) - v * Math.sin(.34)
                var y = u * Math.sin(.34) + v * Math.cos(.34)
                var r = Number(get(scene, 'drawnRadius'))
                var moonX = width / 2 + (Number(get(scene, 'drawnCenterX')) + r * x) * height
                var moonY = (Number(get(scene, 'drawnCenterY')) + r * y) * height
                GL11.glReadPixels(Math.round(moonX), height - 1 - Math.round(moonY), 1, 1,
                    GL11.GL_RGBA, GL11.GL_UNSIGNED_BYTE, pixel)
                moonLuma = ((pixel.get(0) & 255) + (pixel.get(1) & 255) + (pixel.get(2) & 255)) / 3
            }
            var actualFramebuffer = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING)
            Screenshot.grab(mc.gameDirectory, 'observatory-alloy-' + name + '.png', target, () => {})
            expect(luma > 16 && alpha > 247, name + ' keeps the opaque structural layer' +
                (luma > 16 && alpha > 247 ? '' : ' (luma=' + luma + ', alpha=' + alpha + ', target=' + targetFramebuffer +
                    ', read=' + actualFramebuffer + ', GL=' + GL11.glGetError() + ')'))
            return moonLuma
        } finally {
            stack.popPose()
            Render.applyModelViewMatrix()
            Render.setProjectionMatrix(projection, sorting)
            target.destroyBuffers()
            mc.getMainRenderTarget().bindWrite(true)
            wf.setInt(window, oldW)
            hf.setInt(window, oldH)
            window.setGuiScale(oldScale)
            screen.resize(mc, oldGuiW, oldGuiH)
        }
    }
    function after(ms) { stage++; due = Date.now() + ms }
    function simulateIdle(mc) {
        var window = mc.getWindow()
        field(scene, 'mouseX').setInt(scene,
            Math.trunc(mc.mouseHandler.xpos() * window.getGuiScaledWidth() / window.getScreenWidth()))
        field(scene, 'mouseY').setInt(scene,
            Math.trunc(mc.mouseHandler.ypos() * window.getGuiScaledHeight() / window.getScreenHeight()))
        field(scene, 'lastInput').setLong(scene, Number(get(scene, 'lastFrame')) - 95000)
    }

    ClientEvents.tick(() => {
        if (stage === 99) return
        var mc = MC.getInstance()
        try {
            if (Date.now() < due) {
                if (stage === 6) simulateIdle(mc)
                return
            }
            if (Date.now() - start > 390000) throw new Error('timed out at stage ' + stage)
            if (!mc.player || mc.overlay !== null) return
            if (stage === 0) {
                if (!mc.screen) {
                    mc.getConnection().sendCommand('shpersonnel')
                    due = Date.now() + 1600
                    return
                }
                if (String(mc.screen.getClass().getSimpleName()) !== 'PersonnelScreen') return
                screen = mc.screen
                oldQuality = Quality.current()
                Loading.setReduceMotion(false)
                focus = screen.getFocused()
                page = String(get(screen, 'page'))
                offset = Number(get(screen, 'pane').getOffset())
                expect(Shader.available(), 'production shader registered')
                if (soakOnly || focusOnly) screen.setFocused(get(screen, 'observationEntry'))
                expect(entry() && get(screen, 'observing'), 'opened from the employee terminal footer')
                scene = get(screen, 'publicObservatory')
                if (soakOnly || focusOnly) {
                    stage = .5
                    due = Date.now() + 1500
                } else after(1550)
            } else if (stage === .5) {
                shaderBeforeReload = Shader.generation()
                pendingReload = mc.reloadResourcePacks()
                stage = 13
            } else if (stage === 1) {
                shot(mc, 'restored-live')
                expect(Number(get(scene, 'seconds')) > 0, 'scene clock advances in the real client')
                var bed = get(Ambience.INSTANCE, 'current')
                expect(bed !== null && String(get(bed, 'scene')) === 'OBSERVATORY' && mc.getSoundManager().isActive(bed),
                    'registered ambience is playing through the shared sound mixer')
                var room = get(Ambience.INSTANCE, 'room')
                expect(room !== null && mc.getSoundManager().isActive(room), 'the cabin loop has its own active sound instance')
                var width = mc.getWindow().getGuiScaledWidth(), height = mc.getWindow().getGuiScaledHeight()
                var lastTarget
                for (var layer of surfaces()) {
                    var target = get(layer, 'target')
                    if (!target || target === lastTarget) throw new Error('a render layer has no independent GPU target')
                    lastTarget = target
                }
                expect(surfaces().length === 7, 'all seven linear layer targets are backed independently')
                if (!baseline) {
                    expect(get(surfaces()[5], 'target').getDepthTextureId() > 0 &&
                        get(surfaces()[6], 'target').getDepthTextureId() > 0 &&
                        get(get(scene, 'layers'), 'structureMesh') !== null,
                        'instanced structure mesh has private depth in the cabin and projector layers')
                }
                var x = width / 2 + Number(get(scene, 'cameraX')) * height
                var y = height * (.874 + Number(get(scene, 'cameraY')))
                expect(click(x, y) && selected() === 'GAS', 'plinth click selects the next target')
                var beforeRetarget = Number(get(scene, 'materials')[0])
                screen.keyPressed(262, 0, 0)
                expect(selected() === 'ICE_GIANT' && Math.abs(Number(get(scene, 'materials')[0]) - beforeRetarget) < .01,
                    'a second forward input redirects immediately from the current blend')
                screen.keyPressed(263, 0, 0)
                screen.keyPressed(263, 0, 0)
                expect(selected() === 'TERRESTRIAL', 'reverse key redirects an in-flight transition')
                for (var i = 0; i < (baseline ? 7 : 10); i++) screen.keyPressed(263, 0, 0)
                var ringPoint = visibleRingPoint(width, height)
                expect(selected() === 'RINGED' && !click(ringPoint[0], ringPoint[1]),
                    'a newly requested but invisible ring rejects hits')
                expect(!click(x + .18 * height, y), 'plinth silhouette excludes adjacent floor')
                expect(screen.mouseClicked(x, y, 0) && screen.mouseDragged(x + 30, y + 12, 0, 30, 12) &&
                    screen.mouseReleased(x + 30, y + 12, 0), 'plinth drag is captured through release')
                expect(Math.abs(Number(get(scene, 'yaw'))) > .1 && selected() === 'RINGED',
                    'drag rotates without switching the target')
                screen.keyPressed(70, 0, 0)
                expect(get(scene, 'lensFocused'), 'F sets optical focus')
                screen.keyPressed(82, 0, 0)
                expect(!get(scene, 'lensFocused') && get(scene, 'restoring'),
                    'R returns the lens and rotation to their defaults')
                if (!baseline) {
                    expect(screen.mouseClicked(x, y, 0) && screen.mouseDragged(x + 10, y, 0, 10, 0),
                        'short plinth drag remains over the clickable footprint')
                    screen.keyPressed(82, 0, 0)
                    expect(screen.mouseReleased(x + 10, y, 0) && selected() === 'RINGED',
                        'R during a drag never turns the release into a theme click')
                    screen.mouseScrolled(x, y, 2)
                    expect(Number(get(scene, 'zoom')) > 0, 'wheel magnifies the hovered instrument')
                    screen.keyPressed(82, 0, 0)
                    expect(Number(get(scene, 'zoom')) === 0, 'R also resets magnification')
                    var currentTarget = get(surfaces()[5], 'target')
                    screen.keyPressed(77, 0, 0)
                    expect(String(get(scene, 'viewMode')) === 'SCIENCE', 'M activates the scientific layer')
                    screen.keyPressed(77, 0, 0)
                    screen.keyPressed(77, 0, 0)
                    expect(String(get(scene, 'viewMode')) === 'NATURAL' && get(surfaces()[5], 'target') === currentTarget &&
                        selected() === 'RINGED', 'interrupting modes preserves the theme and render targets')
                    screen.keyPressed(80, 0, 0)
                    expect(!get(scene, 'projectorEnabled') && !screen.mouseClicked(x, y, 0),
                        'P disables projection and its picking surface')
                    expect(click(get(screen, 'observationProjector').getX() + 12,
                        get(screen, 'observationProjector').getY() + 9) && get(scene, 'projectorEnabled'),
                        'projection can be restored with the visible control')
                }
                var allocated = gpuObjects()
                screen.keyPressed(256, 0, 0)
                expect(!get(screen, 'observing') && String(get(screen, 'page')) === page &&
                    Number(get(screen, 'pane').getOffset()) === offset && screen.getFocused() === focus,
                    'Esc restores page, reading offset and focus')
                for (var layer of surfaces()) if (get(layer, 'target') !== null)
                    throw new Error('a layer retained its GPU target on exit')
                expect(true, 'leaving releases all seven GPU targets')
                expect(released(allocated), 'the driver reports no retained framebuffer, color or depth name from the session')
                if (!baseline) expect(get(get(scene, 'layers'), 'structureMesh') === null,
                    'leaving releases the cached instanced mesh')
                screen.setFocused(get(screen, 'observationEntry'))
                screen.keyPressed(257, 0, 0)
                expect(get(screen, 'observing'), 'can reenter with keyboard focus after disposal')
                screen.keyPressed(258, 0, 0)
                expect(get(scene, 'keyFocus'), 'Tab focuses the projector')
                screen.keyPressed(257, 0, 0)
                expect(selected() === 'GAS', 'Enter activates the focused projector')
                screen.keyPressed(258, 0, 0)
                if (!baseline) {
                    expect(screen.getFocused() === get(screen, 'observationMode'), 'Tab reaches the mode control')
                    screen.keyPressed(258, 0, 0)
                    expect(screen.getFocused() === get(screen, 'observationHistory'), 'Tab reaches civilizational history')
                    screen.keyPressed(257, 0, 0)
                    expect(mc.screen !== screen && String(mc.screen.getClass().getSimpleName()) === 'StellarEngineeringArchive',
                        'Enter opens the knowledge archive from the observatory')
                    mc.screen.onClose()
                    stage = 1.25
                    due = Date.now() + 750
                    return
                }
                expect(screen.getFocused() === get(screen, 'endObservation'), 'Tab restores exit focus')
                after(1200)
            } else if (stage === 1.25) {
                expect(mc.screen === screen && get(screen, 'observing') &&
                    screen.getFocused() === get(screen, 'observationHistory'),
                    'closing the archive restores the observing session and history focus')
                screen.keyPressed(258, 0, 0)
                expect(screen.getFocused() === get(screen, 'observationProjector'),
                    'Tab reaches the projection control after leaving the archive')
                screen.keyPressed(258, 0, 0)
                if (screen.getFocused() !== get(screen, 'endObservation')) {
                    expect(screen.getFocused() === get(screen, 'observationRepose'), 'Tab reaches the lounge entry')
                    screen.keyPressed(258, 0, 0)
                }
                expect(screen.getFocused() === get(screen, 'endObservation'), 'Tab restores exit focus')
                stage = 1
                after(450)
            } else if (stage === 2) {
                expect(Number(get(scene, 'transition')) === 1, 'material transition settles')
                if (dragYaw === undefined) {
                    var height = mc.getWindow().getGuiScaledHeight()
                    var x = mc.getWindow().getGuiScaledWidth() / 2 + Number(get(scene, 'cameraX')) * height
                    var y = height * (.874 + Number(get(scene, 'cameraY')))
                    screen.mouseClicked(x, y, 0)
                    screen.mouseDragged(x + 25, y, 0, 25, 0)
                    screen.mouseReleased(x + 25, y, 0)
                    dragYaw = Number(get(scene, 'yaw'))
                    dragVelocity = Number(get(scene, 'yawVelocity'))
                    due = Date.now() + 230
                    return
                }
                expect(Number(get(scene, 'yaw')) > dragYaw && Number(get(scene, 'yawVelocity')) < dragVelocity,
                    'released rotation continues with decreasing velocity')
                var bed = get(Ambience.INSTANCE, 'current')
                expect(Math.abs(Number(get(bed, 'targetPitch')) - .96) < .015,
                    'the gas giant sets its own ambience pitch')
                screen.keyPressed(82, 0, 0)
                Loading.setReduceMotion(true)
                Quality.set(Quality.HIGH)
                after(650)
            } else if (stage === 3) {
                clock = Number(get(scene, 'seconds'))
                after(550)
            } else if (stage === 4) {
                expect(Number(get(scene, 'seconds')) === clock && Number(get(scene, 'cameraX')) === 0,
                    'reduced motion freezes astronomy and centers parallax')
                var materialNames = ['gas', 'ice-giant', 'rock', 'frozen', 'ringed', 'compact-star',
                    'magnetic-star', 'nebula', 'megastructure', 'black-hole', 'white-hole']
                if (!baseline) materialNames.push('main-sequence', 'red-supergiant', 'blue-supergiant')
                materialNames.push('terrestrial')
                for (var name of materialNames) {
                    offscreen(mc, 'body-' + name, 1280, 720, 2)
                    if (name === 'ringed') {
                        var beforeNode = offscreen(mc, 'moon-before-orbit-node', 1280, 720, 2, null, orbitNode - .0005)
                        var afterNode = offscreen(mc, 'moon-after-orbit-node', 1280, 720, 2, null, orbitNode + .0005)
                        expect(beforeNode > 44 && afterNode > 44 && Math.abs(beforeNode - afterNode) < 12,
                            'the visible moon remains lit on both sides of the former depth seam')
                        field(scene, 'seconds').setFloat(scene, clock)
                        field(scene, 'bodyDirty').setBoolean(scene, true)
                    }
                    screen.keyPressed(262, 0, 0)
                }
                expect(get(scene, 'hint') !== null, 'repeated projector operation reveals the compiled broadcast inline')
                field(scene, 'hint').set(scene, null)
                for (var i = 0; i < 6; i++) screen.keyPressed(262, 0, 0)
                screen.keyPressed(70, 0, 0)
                offscreen(mc, 'magnetic-star-focused', 1440, 900, 2)
                screen.keyPressed(82, 0, 0)
                for (var i = 0; i < 6; i++) screen.keyPressed(263, 0, 0)
                field(scene, 'hint').set(scene, null)
                if (!baseline) {
                    for (var i = 0; i < 11; i++) screen.keyPressed(262, 0, 0)
                    field(scene, 'hint').set(scene, null)
                    offscreen(mc, 'mode-natural', 1440, 900, 2)
                    screen.keyPressed(77, 0, 0)
                    offscreen(mc, 'mode-science', 1440, 900, 2)
                    expect(Number(get(scene, 'science').value()) === 1 && selected() === 'MAIN_SEQUENCE',
                        'science exposes the calibrated main-sequence model at reduced motion')
                    expect(Shader.stellarTemperature(3) === 9500 && Shader.stellarPhysicalRadiusKm(3) === 1400000 &&
                        Shader.stellarPhysicalRadiusKm(5) > Shader.stellarPhysicalRadiusKm(6),
                        'science uses the white main-sequence spectrum and loads the independent stellar radius profiles')
                    offscreen(mc, 'mode-science-portrait', 720, 960, 3)
                    offscreen(mc, 'mode-science-compact', 854, 480, 2)
                    offscreen(mc, 'mode-science-ultrawide', 3440, 1440, 3)
                    screen.keyPressed(77, 0, 0)
                    offscreen(mc, 'mode-immersive', 1440, 900, 2)
                    expect(Number(get(scene, 'immersion').value()) === 1,
                        'deep immersion suppresses projection and chrome')
                    screen.keyPressed(77, 0, 0)
                    for (var i = 0; i < 11; i++) screen.keyPressed(263, 0, 0)
                    field(scene, 'hint').set(scene, null)
                }
                for (var quality of ['LOW', 'MEDIUM', 'HIGH', 'MAX']) {
                    Quality.set(Quality.valueOf(quality))
                    offscreen(mc, 'quality-' + quality.toLowerCase(), 1600, 900, 2)
                }
                offscreen(mc, 'portrait-720x960-scale3', 720, 960, 3)
                offscreen(mc, 'wide-2560x1080-scale3', 2560, 1080, 3)
                offscreen(mc, 'ultrawide-3440x1440-scale3', 3440, 1440, 3)
                offscreen(mc, '4k-3840x2160-scale4', 3840, 2160, 4)
                offscreen(mc, 'compact-854x480-scale2', 854, 480, 2)
                Quality.set(Quality.HIGH)
                screen.keyPressed(258, 0, 0)
                expect(get(scene, 'keyFocus'), 'keyboard projector focus remains registered before mouse inspection')
                offscreen(mc, 'planet-inspection', 1280, 720, 2, [.77, .476])
                screen.keyPressed(258, 0, 0)
                if (!baseline) {
                    screen.keyPressed(258, 0, 0)
                    screen.keyPressed(258, 0, 0)
                }
                Loading.setReduceMotion(false)
                Profile.mark('Observatory.TestStableStart')
                after(6500)
            } else if (stage === 5) {
                Profile.mark('Observatory.TestStableEnd')
                var h = mc.getWindow().getGuiScaledHeight()
                motionX = mc.getWindow().getGuiScaledWidth() / 2 + Number(get(scene, 'cameraX')) * h
                motionY = h * (.874 + Number(get(scene, 'cameraY')))
                screen.mouseClicked(motionX, motionY, 0)
                Profile.mark('Observatory.TestMotionStart')
                stage = 5.5
            } else if (stage === 5.5) {
                screen.keyPressed(motionStep % 4 < 3 ? 262 : 263, 0, 0)
                screen.mouseDragged(motionX + 27 * Math.sin(motionStep * .63),
                    motionY + 14 * Math.sin(motionStep * .47), 0, 0, 0)
                if (++motionStep < 52) {
                    due = Date.now() + 100
                    return
                }
                screen.mouseReleased(motionX, motionY, 0)
                Profile.mark('Observatory.TestMotionEnd')
                if (record && !videoDone) {
                    selectForVideo('MAIN_SEQUENCE')
                    stage = 13.5
                    due = Date.now() + 1250
                    return
                }
                stage = 5.75
            } else if (stage === 5.75) {
                var width = mc.getWindow().getGuiScaledWidth(), height = mc.getWindow().getGuiScaledHeight()
                var x = width / 2 + Number(get(scene, 'cameraX')) * height
                var y = height * (.057 + Number(get(scene, 'cameraY')))
                for (var i = 0; i < 5; i++) expect(click(x, y), 'emblem tap ' + (i + 1))
                expect(get(scene, 'hint') !== null, 'five taps reveal the compiled emblem hint inline')
                field(scene, 'hint').set(scene, null)
                simulateIdle(mc)
                stage = 5
                after(1900)
            } else if (stage === 6) {
                var rested = get(scene, 'rested'), chrome = Number(get(scene, 'chrome').value())
                expect(rested && chrome < .16, 'free viewing fades controls and emits the rest observation once' +
                    (rested && chrome < .16 ? '' : ' (rested=' + rested + ', control opacity=' + chrome + ')'))
                expect(get(scene, 'hint') !== null && Number(get(scene, 'power').value()) < .24,
                    'rest hint is inline and the projector enters its low-output state')
                shot(mc, 'free-view')
                screen.keyPressed(258, 0, 0)
                after(850)
            } else if (stage === 7) {
                expect(Number(get(scene, 'chrome').value()) > .85, 'keyboard activity restores controls')
                GLFW.glfwSetWindowSize(mc.getWindow().getWindow(), 1000, 660)
                after(1100)
            } else if (stage === 8) {
                var window = mc.getWindow()
                expect(window.getWidth() < 1440, 'resized the physical game window')
                shot(mc, 'window-resized')
                fullScreen = window.isFullscreen()
                window.toggleFullScreen()
                after(1300)
            } else if (stage === 9) {
                expect(mc.getWindow().isFullscreen() !== fullScreen && mc.screen === screen,
                    'physical fullscreen toggle preserves the viewing session')
                shot(mc, 'fullscreen')
                mc.getWindow().toggleFullScreen()
                shaderBeforeReload = Shader.generation()
                pendingReload = mc.reloadResourcePacks()
                after(800)
            } else if (stage === 10) {
                if (!pendingReload.isDone()) return
                expect(!pendingReload.isCompletedExceptionally() && Shader.available() &&
                    Shader.generation() !== shaderBeforeReload, 'resource reload restored the production shader')
                shot(mc, 'after-reload')
                expect(mc.screen === screen && get(screen, 'observing'), 'the scene stays open through resource reload')
                if (baseline) {
                    stage = 12
                    after(0)
                    return
                }
                var handle = mc.getWindow().getWindow()
                originalDpi = contentScale(handle, false)
                var monitors = GLFW.glfwGetMonitors()
                if (monitors !== null) {
                    for (var i = 0; i < monitors.limit(); i++) {
                        var display = monitors.get(i)
                        if (Math.abs(contentScale(display, true) - originalDpi) > .01) {
                            monitor = display
                            break
                        }
                    }
                }
                if (monitor !== undefined) {
                    var px = BufferUtils.createIntBuffer(1), py = BufferUtils.createIntBuffer(1)
                    GLFW.glfwGetWindowPos(handle, px, py)
                    oldWindowX = px.get(0)
                    oldWindowY = py.get(0)
                    var pw = BufferUtils.createIntBuffer(1), ph = BufferUtils.createIntBuffer(1)
                    GLFW.glfwGetMonitorWorkarea(monitor, px, py, pw, ph)
                    shot(mc, 'physical-dpi-' + originalDpi)
                    GLFW.glfwSetWindowPos(handle, px.get(0) + 30, py.get(0) + 30)
                }
                after(900)
            } else if (stage === 11) {
                if (monitor !== undefined) {
                    var handle = mc.getWindow().getWindow(), movedScale = contentScale(handle, false)
                    expect(Math.abs(movedScale - contentScale(monitor, true)) < .01 &&
                        Math.abs(movedScale - originalDpi) > .01 && mc.screen === screen && get(screen, 'observing'),
                        'physical per-monitor DPI changes from ' + originalDpi + ' to ' + movedScale + ' while the session stays open')
                    shot(mc, 'physical-dpi-' + movedScale)
                    GLFW.glfwSetWindowPos(handle, oldWindowX, oldWindowY)
                }
                language = mc.getLanguageManager()
                originalLanguage = language.getSelected()
                language.setSelected(locales[0][0])
                pendingReload = mc.reloadResourcePacks()
                after(0)
            } else if (stage === 12) {
                if (!pendingReload.isDone()) return
                var locale = locales[localeIndex]
                var exit = get(screen, 'endObservation')
                expect(!pendingReload.isCompletedExceptionally() && exit.getMessage().getString() === locale[1] &&
                    mc.screen === screen && get(screen, 'observing'), 'live UI resolves and draws ' + locale[0])
                shot(mc, 'language-' + locale[0])
                localeIndex++
                language.setSelected(localeIndex < locales.length ? locales[localeIndex][0] : originalLanguage)
                pendingReload = mc.reloadResourcePacks()
                if (localeIndex === locales.length) after(0)
            } else if (stage === 13) {
                if (!pendingReload.isDone()) return
                if (focusOnly) expect(!pendingReload.isCompletedExceptionally() && Shader.available() &&
                    Shader.generation() !== shaderBeforeReload, 'resource reload completed before restoring focus')
                if (!baseline && !focusOnly && enduranceStart === undefined) {
                    if (soakOnly) expect(!pendingReload.isCompletedExceptionally() && Shader.available() &&
                        Shader.generation() !== shaderBeforeReload, 'resource reload completed before the soak')
                    enduranceStart = Date.now()
                    enduranceTargets = gpuObjects().map(function (ids) { return ids.join(':') }).join('|')
                    stage = 13.25
                    due = enduranceStart + 120000
                    return
                }
                bedBeforeExit = get(Ambience.INSTANCE, 'current')
                screen.keyPressed(256, 0, 0)
                expect(screen.getFocused() === get(screen, 'observationEntry'),
                    focusOnly || soakOnly ? 'return restores the rebuilt entry after resource reload' :
                        'return restores the rebuilt entry after resizing, fullscreen and shader reload')
                Quality.set(oldQuality)
                after(1000)
            } else if (stage === 13.25) {
                expect(Date.now() - enduranceStart >= 120000 && get(screen, 'observing'),
                    'observing stayed open for a continuous two-minute soak after reload')
                expect(gpuObjects().map(function (ids) { return ids.join(':') }).join('|') === enduranceTargets,
                    'the long hold preserves all framebuffer and texture names')
                var score = get(Ambience.INSTANCE, 'current')
                expect(score && String(get(score, 'scene')) === 'OBSERVATORY' && mc.getSoundManager().isActive(score),
                    'the score remains active after the scheduled track change')
                outgoingScore = score
                field(score, 'age').setInt(score, 1839)
                stage = 13.28
                due = Date.now() + 240
            } else if (stage === 13.28) {
                var replacement = get(Ambience.INSTANCE, 'current')
                expect(replacement && get(replacement, 'cue') !== get(outgoingScore, 'cue') &&
                    get(Ambience.INSTANCE, 'outgoing') === outgoingScore && Number(get(outgoingScore, 'target')) === 0,
                    'the track boundary starts the alternate score while fading the outgoing track')
                stage = 13.30
            } else if (stage === 13.30) {
                if (get(screen, 'observing')) {
                    var objects = gpuObjects()
                    screen.keyPressed(256, 0, 0)
                    expect(released(objects), 'driver resources released after repeated session ' + reentries)
                    if (reentries === 8) {
                        expect(entry(), 'final entry reopens the facility after eight disposal cycles')
                        stage = 13
                        due = Date.now() + 750
                        return
                    }
                }
                expect(entry(), 'reopened observing session ' + (++reentries))
                due = Date.now() + 225
            } else if (stage === 13.5) {
                switch (videoStep++) {
                    case 0:
                        console.info(tag + ' VIDEO_START')
                        due = Date.now() + 7000
                        break
                    case 1:
                        screen.keyPressed(77, 0, 0)
                        screen.keyPressed(262, 0, 0)
                        due = Date.now() + 5500
                        break
                    case 2:
                        screen.keyPressed(262, 0, 0)
                        due = Date.now() + 6000
                        break
                    case 3:
                        var h = mc.getWindow().getGuiScaledHeight()
                        var x = mc.getWindow().getGuiScaledWidth() / 2 + Number(get(scene, 'cameraX')) * h
                        var y = h * (.874 + Number(get(scene, 'cameraY')))
                        screen.mouseScrolled(x, y, 4)
                        screen.mouseClicked(x, y, 0)
                        screen.mouseDragged(x + 35, y - 8, 0, 35, -8)
                        screen.mouseReleased(x + 35, y - 8, 0)
                        due = Date.now() + 5500
                        break
                    case 4:
                        screen.keyPressed(82, 0, 0)
                        screen.keyPressed(77, 0, 0)
                        due = Date.now() + 5500
                        break
                    case 5:
                        screen.keyPressed(77, 0, 0)
                        selectForVideo('RINGED')
                        due = Date.now() + 6500
                        break
                    default:
                        console.info(tag + ' VIDEO_END')
                        videoDone = true
                        stage = 5.75
                        due = Date.now() + 1000
                }
            } else {
                var returnedBed = get(Ambience.INSTANCE, 'current')
                expect(!returnedBed || String(get(returnedBed, 'scene')) !== 'OBSERVATORY',
                    'leaving restores the employee terminal soundscape')
                if (bedBeforeExit && String(get(bedBeforeExit, 'scene')) === 'OBSERVATORY')
                    expect(Number(get(bedBeforeExit, 'target')) === 0, 'outgoing observatory ambience fades toward silence')
                console.info(tag + ' COMPLETE')
                stage = 99
                mc.stop()
            }
        } catch (error) {
            console.error(tag + ' FAIL stage=' + stage + ' ' + error)
            stage = 99
            mc.stop()
        }
    })
})()
