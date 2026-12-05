// Author: dishanhai
// Use in an isolated Forge client. Captures real Screen output into a separate render target.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
    var Graphics = Java.loadClass('net.minecraft.client.gui.GuiGraphics')
    var TextureTarget = Java.loadClass('com.mojang.blaze3d.pipeline.TextureTarget')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Render = Java.loadClass('com.mojang.blaze3d.systems.RenderSystem')
    var Sorting = Java.loadClass('com.mojang.blaze3d.vertex.VertexSorting')
    var Matrix = Java.loadClass('org.joml.Matrix4f')
    var GL11 = Java.loadClass('org.lwjgl.opengl.GL11')
    var GL30 = Java.loadClass('org.lwjgl.opengl.GL30')
    var Atlas = Java.loadClass('com.dishanhai.gt_shanhai.client.branding.BrandAtlasScreen')
    var Personnel = Java.loadClass('com.dishanhai.gt_shanhai.client.personnel.PersonnelScreen')
    var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var Settings = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ArchiveQuality')
    var Branches = Java.loadClass('com.dishanhai.gt_shanhai.common.branding.BrandRegistry')
    var Prefs = Java.loadClass('com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences')
    var Film = Java.loadClass('com.dishanhai.gt_shanhai.client.branding.BrandOpeningScreen')
    var Memorial = Java.loadClass('com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMemorialScreen')
    var MemorialSky = Java.loadClass('com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMemorialSky$Scene')
    var warmArchive = Java.loadClass('java.lang.Boolean').getBoolean('gtsh.astral.warmArchive')
    var controls = Java.loadClass('java.lang.Boolean').getBoolean('gtsh.astral.controls')
    var stage = 0, ready = 0, start = Date.now(), priorQuality, priorMotion, reload, atlas
    var prefix = '[ASTRAL-INTERFACE] '
    var filmFrame = 0
    var filmTimes = [750, 2500, 5000, 7400, 9400, 11300, 13500, 15100]

    function field(object, names) {
        for (var name of names) {
            try {
                var f = object.getClass().getDeclaredField(name)
                f.setAccessible(true)
                return f
            } catch (ignored) {}
        }
        throw new Error('Missing field ' + names)
    }
    function check(available, label) {
        if (!available) throw new Error(label)
        console.info(prefix + 'PASS ' + label)
    }
    function type(screen) { return screen ? String(screen.getClass().getSimpleName()) : '' }
    function next(delay) { stage++; ready = Date.now() + delay }
    function close(mc) { if (mc.screen) mc.screen.onClose() }
    function control(screen, key) {
        for (var widget of screen.children()) {
            if (!widget.getMessage || !widget.visible || !widget.active) continue
            var label = widget.getMessage().getContents()
            if (label.getKey && String(label.getKey()) === key) return widget
        }
        throw new Error('Missing action ' + key)
    }
    function buttonPoint(button) {
        return [button.getX() + Math.round(button.getWidth() / 2),
                button.getY() + Math.round(button.getHeight() / 2)]
    }
    function finish(mc, marker) {
        Settings.set(priorQuality)
        Prefs.setReduceMotion(priorMotion)
        console.info(prefix + 'COMPLETE' + marker)
        stage = 99
        mc.stop()
    }
    function capture(mc, stem, width, height, scale, draw) {
        var screen = mc.screen, window = mc.getWindow()
        var widthField = field(window, ['framebufferWidth','f_85361_'])
        var heightField = field(window, ['framebufferHeight','f_85362_'])
        var oldWidth = widthField.getInt(window), oldHeight = heightField.getInt(window), oldScale = window.getGuiScale()
        var guiW = Math.ceil(width / scale), guiH = Math.ceil(height / scale)
        var target = new TextureTarget(width, height, true, false)
        var stack = Render.getModelViewStack(), sorting = Render.getVertexSorting()
        var oldProjection = new Matrix(Render.getProjectionMatrix())
        var output = new Graphics(mc, mc.renderBuffers().bufferSource())
        stack.pushPose()
        try {
            widthField.setInt(window, width); heightField.setInt(window, height); window.setGuiScale(scale)
            screen.resize(mc, guiW, guiH)
            stack.setIdentity()
            stack.translate(0, 0, -2000)
            Render.applyModelViewMatrix()
            Render.setProjectionMatrix(new Matrix().setOrtho(0, guiW, guiH, 0, 1000, 3000), Sorting.ORTHOGRAPHIC_Z)
            target.clear(false)
            target.bindWrite(true)
            var framebuffer = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING)
            if (draw) draw(output, guiW, guiH)
            else screen.render(output, -1, -1, 0)
            output.flush()
            check(GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING) === framebuffer, stem + ' preserves render target')
            for (var child of screen.children()) {
                if (!child.getX || !child.visible || !child.active) continue
                // Some graph/world controls are intentionally clipped by their own viewport.
                if (type(screen) === 'BrandAtlasScreen' && child.getY() >= guiH - 27) {
                    check(child.getX() >= 0 && child.getX() + child.getWidth() <= guiW, stem + ' footer fits')
                }
            }
            Screenshot.grab(mc.gameDirectory, 'astral-' + stem + '.png', target, () => {})
        } finally {
            stack.popPose()
            Render.applyModelViewMatrix()
            Render.setProjectionMatrix(oldProjection, sorting)
            target.destroyBuffers()
            mc.getMainRenderTarget().bindWrite(true)
            widthField.setInt(window, oldWidth); heightField.setInt(window, oldHeight); window.setGuiScale(oldScale)
            screen.resize(mc, window.getGuiScaledWidth(), window.getGuiScaledHeight())
        }
    }
    ClientEvents.tick(() => {
        var mc = MC.getInstance()
        if (stage === 99 || !mc.player || mc.overlay || Date.now() < ready) return
        try {
            if (Date.now() - start > 300000) throw new Error('Timed out at stage ' + stage)
            switch (stage) {
            case 0:
                close(mc)
                priorQuality = Settings.current()
                priorMotion = Prefs.reduceMotion()
                Settings.set(Settings.HIGH)
                Prefs.setReduceMotion(false)
                check(Commands.runCommand('ukn gt_shanhai:worldview_index'), 'open knowledge archive')
                next(warmArchive ? 16000 : 2100); break
            case 1:
                check(type(mc.screen) === 'StellarEngineeringArchive', 'native knowledge archive')
                Profile.mark('Astral.QA.Archive.Start')
                next(warmArchive ? 16000 : 5000); break
            case 2:
                Profile.mark('Astral.QA.Archive.End')
                if (warmArchive) {
                    if (!controls) finish(mc, ' warm archive profile')
                    else {
                        Atlas.open()
                        atlas = mc.screen
                        stage = 20
                        ready = Date.now() + 1100
                    }
                    return
                }
                capture(mc, 'civilization-archive-1920x1080-s3', 1920, 1080, 3)
                Atlas.open()
                atlas = mc.screen
                check(type(atlas) === 'BrandAtlasScreen', 'native brand atlas')
                next(1800); break
            case 3:
                Profile.mark('Astral.QA.Atlas.Start')
                next(5000); break
            case 4:
                Profile.mark('Astral.QA.Atlas.End')
                capture(mc, 'atlas-1280x720-s2', 1280, 720, 2)
                capture(mc, 'atlas-3440x1440-s3', 3440, 1440, 3)
                capture(mc, 'atlas-3840x2160-s4', 3840, 2160, 4)
                capture(mc, 'atlas-compact-720x420-s3', 720, 420, 3)
                Settings.set(Settings.LOW)
                Prefs.setReduceMotion(true)
                capture(mc, 'atlas-static-low-1280x720-s2', 1280, 720, 2)
                Settings.set(Settings.HIGH)
                Prefs.setReduceMotion(false)
                var nodes = field(atlas, ['nodes']).get(atlas)
                atlas.setFocused(nodes.get(Branches.GUIXU))
                check(atlas.keyPressed(257, 0, 0), 'keyboard enters Guixu branch')
                next(550); break
            case 5:
                capture(mc, 'atlas-horizon-1280x720-s2', 1280, 720, 2)
                check(atlas.keyPressed(256, 0, 0) && mc.screen === atlas, 'Escape returns to group atlas')
                reload = mc.reloadResourcePacks()
                next(800); break
            case 6:
                if (!reload.isDone()) return
                check(!reload.isCompletedExceptionally() && mc.screen === atlas, 'resource reload retains the atlas')
                capture(mc, 'atlas-reload-1280x720-s2', 1280, 720, 2)
                close(mc)
                close(mc)
                check(Commands.runCommand('ukn gt_shanhai:star_lifter#stellar_operation'), 'open knowledge graph')
                next(1700); break
            case 7:
                check(type(mc.screen) === 'KnowledgeGraphScreen', 'native knowledge graph')
                if (!field(mc.screen, ['geometry']).get(mc.screen)) return
                Profile.mark('Astral.QA.Graph.Start')
                next(5000); break
            case 8:
                Profile.mark('Astral.QA.Graph.End')
                capture(mc, 'knowledge-graph-2560x1440-s3', 2560, 1440, 3)
                close(mc)
                close(mc)
                mc.getConnection().sendCommand('shpersonnel')
                next(1500); break
            case 9:
                check(type(mc.screen) === 'PersonnelScreen', 'native personnel terminal')
                capture(mc, 'personnel-1280x720-s2', 1280, 720, 2)
                Personnel.openPublicObservatory()
                next(1200); break
            case 10:
                check(type(mc.screen) === 'PersonnelScreen', 'native observatory host')
                capture(mc, 'observatory-1920x1080-s3', 1920, 1080, 3)
                close(mc)
                close(mc)
                Memorial.Companion.open(null, null)
                next(2500); break
            case 11:
                check(type(mc.screen) === 'GuixuMemorialScreen', 'native memorial reader')
                capture(mc, 'guixu-memorial-1920x1080-s3', 1920, 1080, 3)
                var sky = field(mc.screen, ['sky']).get(mc.screen)
                for (var scene of [MemorialSky.BLACK, MemorialSky.WHITE, MemorialSky.COVER]) {
                    capture(mc, 'guixu-optics-' + String(scene).toLowerCase(), 1920, 1080, 3,
                        (g, w, h) => sky.render(g, w, h, scene, true, false, 2, false, true, 16, 1, 0, 0, 1, 1))
                }
                close(mc)
                Atlas.open()
                atlas = mc.screen
                Film.openEpic(false)
                check(type(mc.screen) === 'BrandOpeningScreen', 'native civilization opening')
                next(0); break
            case 12:
                if (mc.screen === atlas) {
                    check(filmFrame === filmTimes.length, 'captured all eight opening acts')
                    Film.openEpic(false)
                    next(1200); return
                }
                var position = Number(field(mc.screen, ['position']).getFloat(mc.screen))
                if (filmFrame < filmTimes.length && position >= filmTimes[filmFrame]) {
                    capture(mc, 'opening-' + (filmFrame + 1), 1280, 720, 2)
                    console.info(prefix + 'FILM act=' + (filmFrame + 1) + ' playback_ms=' + position)
                    filmFrame++
                }
                break
            case 13:
                check(type(mc.screen) === 'BrandOpeningScreen', 'opening can replay')
                var interruption = mc.screen
                interruption.setFocused(control(interruption, 'gt_shanhai.brand.opening.skip'))
                check(interruption.keyPressed(257, 0, 0), 'keyboard skips an active opening')
                next(650); break
            case 14:
                check(mc.screen === atlas, 'interrupted opening restores atlas')
                Prefs.setReduceMotion(true)
                Film.openEpic(false)
                next(900); break
            case 15:
                check(mc.screen === atlas, 'reduced motion restores atlas promptly')
                finish(mc, '')
                break
            case 20:
                check(type(atlas) === 'BrandAtlasScreen', 'native atlas controls')
                Prefs.setReduceMotion(true)
                var wallKey = 'gt_shanhai.brand.atlas.wall'
                capture(mc, 'atlas-hover', 1280, 720, 2, (g) => {
                    var point = buttonPoint(control(atlas, wallKey))
                    atlas.render(g, point[0], point[1], 0)
                })
                capture(mc, 'atlas-pressed', 1280, 720, 2, (g) => {
                    var point = buttonPoint(control(atlas, wallKey))
                    check(atlas.mouseClicked(point[0], point[1], 0), 'pointer press is accepted inside button bounds')
                    atlas.render(g, point[0], point[1], 0)
                    atlas.mouseReleased(-1, -1, 0)
                    check(!field(atlas, ['wall']).getBoolean(atlas), 'release outside cancels the press')
                })
                var point = buttonPoint(control(atlas, wallKey))
                atlas.mouseClicked(point[0], point[1], 0)
                atlas.mouseReleased(point[0], point[1], 0)
                check(field(atlas, ['wall']).getBoolean(atlas), 'release inside opens the wall once')
                capture(mc, 'atlas-wall', 1280, 720, 2)
                var ui = Java.loadClass('com.dishanhai.sh_better_ui.client.api.ShBetterUiApi')
                var display = Java.loadClass('com.dishanhai.sh_better_ui.config.ClientUiSettings').current()
                try {
                    ui.settings().save(display.withDisplay(true, true, display.widgetBackdropBlur()))
                    capture(mc, 'atlas-high-contrast', 1280, 720, 2)
                    var backdrop = field(atlas, ['backdrop']).get(atlas)
                    var surface = field(backdrop, ['surface']).get(backdrop)
                    check(field(surface, ['scene']).get(surface) == null, 'high contrast releases the sky surface')
                } finally {
                    ui.settings().save(display)
                }
                finish(mc, ' warm archive profile and controls')
                break
            }
        } catch (error) {
            console.error(prefix + 'FAILED phase=' + stage + ' ' + error)
            stage = 99
            mc.stop()
        }
    })
})()
