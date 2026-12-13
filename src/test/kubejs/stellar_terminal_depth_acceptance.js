// Compare workbench builds in an isolated SHDT-TierRoundTrip save.
;(function () {
    var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    var Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    var Preview = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview')
    var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var Culture = Java.loadClass('com.dishanhai.gt_shanhai.client.culture.CultureClient')
    var Glass = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$StellarSceneOption')
    var Visual = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$StarLifterVisual')
    var Candidate = Java.loadClass('java.lang.Boolean').getBoolean('gt_shanhai.qa.terminalDepthCandidate')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Glfw = Java.loadClass('org.lwjgl.glfw.GLFW')

    var stage = 0, next = 0, deadline = 0, screen, view, workbench, star, clicks = 0, blur, controlPoint
    var previewCenter, previewDisabled = false

    function field(object, name) {
        var member = object.getClass().getDeclaredField(name)
        member.setAccessible(true)
        return member.get(object)
    }
    function check(condition, detail) {
        if (!condition) throw new Error(detail)
        console.info('[TERMINAL-DEPTH] PASS ' + detail)
    }
    function box(area) { return [area.getX(), area.getY(), area.getWidth(), area.getHeight()].join(',') }
    function center(area) { return [area.getX() + area.getWidth() / 2, area.getY() + area.getHeight() / 2] }
    function click(x, y) {
        screen.mouseClicked(x, y, 0)
        screen.mouseReleased(x, y, 0)
    }
    function button(id) {
        for (var value of field(workbench, 'buttons')) {
            if (String(field(value, 'id')) === id) return center(field(value, 'area'))
        }
        throw new Error('Missing control ' + id)
    }
    function capture(client, name) {
        Screenshot.grab(client.gameDirectory, 'terminal-depth-' + name + '.png', client.getMainRenderTarget(), () => {})
    }
    function geometry(client, name) {
        var layout = field(workbench, 'layout')
        var positions = [layout.getHeader(), layout.getNavigation(), layout.getWorkspace(), layout.getInspector(), layout.getDock()]
            .map(area => area == null ? '-' : box(area))
        var controls = []
        for (var control of field(workbench, 'buttons')) controls.push(String(field(control, 'id')) + '=' + box(field(control, 'area')))
        console.info('[TERMINAL-DEPTH] GEOMETRY ' + name + ' ' + positions.join(';') + ' ' + controls.join(';'))
        capture(client, name)
    }
    function goToStar() { screen.keyPressed(50, 0, 4) }
    function goToOverview() { screen.keyPressed(49, 0, 4) }
    function locateStar(client) {
        var point = Preview.workbenchStellarCenter()
        check(point != null, 'production preview publishes its rendered stellar projection')
        var w = client.getWindow().getGuiScaledWidth(), h = client.getWindow().getGuiScaledHeight()
        var x = point.x * w, y = point.y * h
        for (var dy of [0, -5, 5, -10, 10, -15, 15]) for (var dx of [0, -5, 5, -10, 10, -15, 15]) {
            var hit = Preview.pickWorkbenchTarget((x + dx) / w, (y + dy) / h)
            if (hit != null && hit.ring() === -1) return [x + dx, y + dy]
        }
        throw new Error('No visible photosphere at the production projection')
    }

    ClientEvents.tick(() => {
        var client = Minecraft.getInstance()
        if (stage < 0 || !client.player || !client.level) return
        var now = Date.now()
        if (next === 0) { next = now + 3500; deadline = now + 95000 }
        if (now < next) return
        var delay = 500
        try {
            if (now > deadline) throw new Error('Timed out at step ' + stage)
            if (stage === 0) {
                if (client.screen != null) client.screen.onClose()
                client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                    new Hit(new Vec(603, 204.5, 514.5), Direction.EAST, new Pos(602, 204, 514), false))
            } else if (stage === 1) {
                if (!client.screen || !client.screen.getMenu) return
                screen = client.screen
                for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                    if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
                }
                if (!view) return
                if (Display.bootLocked(screen)) screen.keyPressed(256, 0, 0)
                Profile.mark('DepthQA.InitialOpen')
            } else if (stage === 2) {
                if (Display.bootLocked(screen) || !Display.isActive(screen)) return
                workbench = Display.workbench(screen)
                check(client.screen === screen && !field(workbench, 'expanded'), 'right-click opens the windowed workbench')
                var size = button('size')
                click(size[0], size[1])
                delay = 4800
            } else if (stage === 3) {
                check(Display.workbench(screen) === workbench && field(workbench, 'expanded'),
                    'fullscreen profiling uses the same workbench')
                var window = client.getWindow()
                Glfw.glfwSetCursorPos(window.getWindow(), window.getScreenWidth() * .50, window.getScreenHeight() * .55)
                Profile.mark('DepthQA.Overview.Start')
                delay = 4500
            } else if (stage === 4) {
                Profile.mark('DepthQA.Overview.End')
                geometry(client, 'overview-2')
                goToStar()
                delay = 800
            } else if (stage === 5) {
                Profile.mark('DepthQA.Star.Start')
                delay = 4500
            } else if (stage === 6) {
                Profile.mark('DepthQA.Star.End')
                geometry(client, 'star-2')
                if (Candidate) star = locateStar(client)
                if (!Candidate) stage = 7
            } else if (stage === 7) {
                if (clicks > 0) capture(client, 'stellar-motion-' + clicks)
                click(star[0], star[1])
                clicks++
                if (clicks < 7) { next = now + 220; return }
                var cooldowns = field(Culture.INSTANCE, 'terminalCooldowns')
                check(cooldowns.containsKey('stellar_touch'), 'seven visible stellar clicks activated the configured rule')
                capture(client, 'stellar-seven')
                delay = 4500
            } else if (stage === 8) {
                goToOverview()
                delay = 750
            } else if (stage === 9) {
                for (var ring = 0; ring < 4; ring++) {
                    var xy = button('camera.ring.' + ring)
                    click(xy[0], xy[1])
                    check(Number(field(workbench, 'selectedRing')) === ring, 'ring ' + (ring + 1) + ' remains an independent selection')
                }
                if (Candidate) check(field(Culture.INSTANCE, 'terminalCooldowns').containsKey('rings'),
                    'four distinct ring selections activated the configured rule')
                var window = client.getWindow()
                window.setGuiScale(4)
                screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
                delay = 900
            } else if (stage === 10) {
                geometry(client, 'overview-4')
                blur = Glass.BLUR.current()
                Glass.BLUR.preview(0)
                delay = 850
            } else if (stage === 11) {
                capture(client, 'glass-off')
                Glass.BLUR.preview(blur)
                delay = 850
            } else if (stage === 12) {
                capture(client, 'glass-restored')
                Glass.BLUR.cancelPreview()
                check(Display.isActive(screen), 'workbench stays active after resizing and blur changes')
                if (Candidate) {
                    controlPoint = button('camera.fit')
                    var pointerWindow = client.getWindow()
                    Glfw.glfwSetCursorPos(pointerWindow.getWindow(), controlPoint[0] * pointerWindow.getScreenWidth() / pointerWindow.getGuiScaledWidth(),
                        controlPoint[1] * pointerWindow.getScreenHeight() / pointerWindow.getGuiScaledHeight())
                    screen.mouseMoved(controlPoint[0], controlPoint[1])
                    delay = 400
                } else {
                    screen.onClose()
                    stage = 17
                }
            } else if (stage === 13) {
                capture(client, 'button-hover')
                screen.mouseClicked(controlPoint[0], controlPoint[1], 0)
                delay = 140
            } else if (stage === 14) {
                capture(client, 'button-pressed')
                check(String(field(workbench, 'pressed')) === 'camera.fit', 'scene action is held by the visible control')
                screen.mouseReleased(controlPoint[0], controlPoint[1], 0)
                delay = 170
            } else if (stage === 15) {
                capture(client, 'button-released')
                previewCenter = Preview.workbenchStellarCenter()
                check(previewCenter != null && Visual.PREVIEW.enabled(), 'preview is active before disabling it')
                Visual.PREVIEW.toggle()
                previewDisabled = true
            } else if (stage === 16) {
                check(Preview.workbenchStellarCenter() == null, 'disabling preview clears the retained model')
                check(Preview.pickWorkbenchTarget(previewCenter.x, previewCenter.y) == null, 'disabled preview cannot receive model clicks')
                capture(client, 'preview-off')
                Visual.PREVIEW.toggle()
                previewDisabled = false
            } else if (stage === 17) {
                check(Preview.workbenchStellarCenter() != null, 'restoring preview renders the model again')
                var leave = button('leave')
                click(leave[0], leave[1])
            } else if (stage === 18) {
                check(client.screen !== screen && !Display.isActive(screen), 'closing releases the native menu and workbench')
                console.info('[TERMINAL-DEPTH] COMPLETE')
                stage = -1
                client.stop()
                return
            }
            stage++
            next = now + delay
        } catch (error) {
            console.error('[TERMINAL-DEPTH] FAIL step ' + stage + ' ' + error)
            Glass.BLUR.cancelPreview()
            if (previewDisabled) Visual.PREVIEW.toggle()
            stage = -1
            client.stop()
        }
    })
})()
