// Use only with stellar_engineering_certification_server.js in the disposable Forge fixture.
;(function () {
    var Mc = Java.loadClass('net.minecraft.client.Minecraft')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Face = Java.loadClass('net.minecraft.core.Direction')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var JString = Java.loadClass('java.lang.String')
    var Shot = Java.loadClass('net.minecraft.client.Screenshot')
    var Overlay = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay')
    var frame = 0, until = 0, deadline = 0, view, canvas, workspace, sync

    function field(value, key) {
        var found = value.getClass().getDeclaredField(key)
        found.setAccessible(true)
        return found.get(value)
    }
    function check(result, message) {
        if (!result) throw new Error(message)
        console.info('[STC-CERT-CLIENT] PASS ' + message)
    }
    function findButton(id) {
        for (var button of field(workspace, 'buttons')) if (String(field(button, 'id')) === id) return button
        return null
    }
    function click(id) {
        var button = findButton(id)
        check(button != null && String(field(button, 'active')) === 'true', 'usable ' + id)
        var area = field(button, 'area')
        var x = area.getCx(), y = area.getCy()
        workspace.pointer(Math.round(x), Math.round(y))
        workspace.press(x, y, 0)
        workspace.release(x, y, 0)
    }
    function state() { return String(canvas.certificate('certification_14')) }
    function group(name) {
        var method = sync.getClass().getDeclaredMethod('group', JString)
        method.setAccessible(true)
        return method.invoke(sync, name)
    }

    ClientEvents.tick(() => {
        var client = Mc.getInstance()
        if (!client.level || !client.player || frame >= 99) return
        var now = Date.now()
        if (until === 0) { until = now + 5000; deadline = now + 120000 }
        if (now < until) return
        try {
            if (now > deadline) throw new Error('timed out at step ' + frame)
            var screen = client.screen
            var delay = 900
            if (frame === 0) {
                if (screen != null) screen.onClose()
                client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                    new Hit(new Vec(603, 204.5, 514.5), Face.EAST, new Pos(602, 204, 514), false))
            } else if (frame === 1) {
                if (screen == null || !screen.getMenu) return
                for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                    if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
                }
                check(view != null, 'found the actual controller terminal')
                var entry = view.getClass().getDeclaredMethod('openCertification', JString)
                entry.setAccessible(true)
                entry.invoke(view, '')
                if (!Overlay.isActive(screen)) return
                workspace = field(view, 'researchWorkspace')
                canvas = field(workspace, 'canvas')
                sync = field(view, 'sync')
                delay = 4200
            } else if (frame === 2) {
                if (!field(workspace, 'inputReady') || canvas.getGraph().getNodes().size() <= 67 ||
                    canvas.getSelected() !== 'certification_14') return
                if (group('evolutionEngineering').getInt('aeNetworks') < 2) return
                check(String(canvas.getGraph().getById().get('certification_14').getKind()) === 'SYSTEM_CERTIFICATION',
                    'shortcut selected the native Ω certificate')
                check(!canvas.getShowAllLinks(), 'focused links are the default')
                workspace.key(76, 0, 0)
                check(canvas.getShowAllLinks(), 'complete dependencies remain available')
                workspace.key(76, 0, 0)
                Shot.grab(client.gameDirectory, 'stellar-certificate-upgrade.png', client.getMainRenderTarget(), () => {})
                click('cert_scan')
            } else if (frame === 3) {
                if (state() !== 'FAILED') return
                check(state() === 'FAILED', 'certification reads the physical tier deficiency from the server')
                click('cert_project_START_ae')
            } else if (frame === 4) {
                if (group('evolutionEngineering').getCompound('project').getString('State') !== 'COMPLETE' ||
                    !group('evolutionEngineering').getBoolean('certified')) return
                check(group('evolutionEngineering').getCompound('project').getBoolean('UseAe'), 'one-click started the AE project')
                click('cert_scan')
            } else if (frame === 5) {
                if (state() !== 'CERTIFIED') return
                click('view_route')
                check(canvas.getSelected() === 'certification_14', 'route retains the certified node selection')
            } else if (frame === 6) {
                click('view_system')
                check(canvas.getSelected() === 'certification_14', 'megastructure view retains the certified node')
            } else if (frame === 7) {
                check(field(workspace, 'diagnosisBounds') != null, '3D diagnostics uses the existing stellar preview')
                Shot.grab(client.gameDirectory, 'stellar-certificate-preview.png', client.getMainRenderTarget(), () => {})
                click('view_stellar')
                canvas.focus('fabrication_2')
                canvas.overview()
            } else {
                check(canvas.getSelected() === 'fabrication_2' && !canvas.getShowAllLinks(), 'stellar overview keeps focused link mode')
                Shot.grab(client.gameDirectory, 'stellar-certificate-focused-overview.png', client.getMainRenderTarget(), () => {})
                console.info('[STC-CERT-CLIENT] COMPLETE certification, exact AE upgrade and linked views')
                frame = 99
                return
            }
            frame++
            until = now + delay
        } catch (error) {
            frame = 99
            console.error('[STC-CERT-CLIENT] FAIL ' + error)
        }
    })
})()
