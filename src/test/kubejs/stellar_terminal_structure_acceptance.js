// Run only in a disposable copy of the SHDT-TierRoundTrip Forge save.
;(function () {
    var Mc = Java.loadClass('net.minecraft.client.Minecraft')
    var Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    var Overlay = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay')
    var Preview = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Shot = Java.loadClass('net.minecraft.client.Screenshot')
    var Part = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview$GuidePart')
    var Surface = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterGeometry$Surface')
    var Blur = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$StellarSceneOption').BLUR
    var baseline = false
    var trainingOnly = false
    var step = 0, next = 0, deadline = 0, screen, terminal, workbench, scene, workspace, desk
    var replacementSite, replacementPart

    function field(receiver, name) {
        var member = receiver.getClass().getDeclaredField(name)
        member.setAccessible(true)
        return member.get(receiver)
    }
    function call(receiver, name, argument) {
        var arity = argument == null ? 0 : 1
        for (var method of receiver.getClass().getDeclaredMethods()) {
            if (String(method.getName()).split('$')[0] !== name || method.getParameterCount() !== arity) continue
            method.setAccessible(true)
            return arity === 0 ? method.invoke(receiver) : method.invoke(receiver, argument)
        }
        throw new Error('Missing method ' + name)
    }
    function check(result, label) {
        if (!result && !baseline) throw new Error(label)
        console.info('[STC-STRUCTURE] ' + (result ? 'PASS ' : 'BASELINE ') + label)
    }
    function click(workshop, input, id) {
        var list = field(workshop, workshop === workbench ? 'buttons' : 'actions')
        for (var button of list) {
            if (String(field(button, 'id')) !== id) continue
            if (workshop === workbench && !field(button, 'visible')) continue
            var area = field(button, 'area')
            var x = workshop === workbench ? area.getX() + area.getWidth() / 2 : area.getCx()
            var y = workshop === workbench ? area.getY() + area.getHeight() / 2 : area.getCy()
            if (workshop === workbench) {
                input.mouseClicked(x, y, 0)
                input.mouseReleased(x, y, 0)
            } else {
                input.pointer(Math.round(x), Math.round(y))
                input.press(x, y, 0)
                input.release(x, y, 0)
            }
            return true
        }
        return false
    }
    function capture(client, label) {
        Shot.grab(client.gameDirectory, label + '.png', client.getMainRenderTarget(), () => {})
    }
    function enabled(id) {
        for (var action of field(desk, 'actions')) {
            if (String(field(action, 'id')) === id) return String(field(action, 'enabled')) === 'true'
        }
        return false
    }

    ClientEvents.tick(() => {
        var client = Mc.getInstance()
        if (step < 0 || !client.level || !client.player) return
        var now = Date.now()
        if (!next) { next = now + 2500; deadline = now + 110000 }
        if (now < next) return
        var delay = 500
        try {
            if (now > deadline) throw new Error('Timed out at step ' + step)
            switch (step) {
                case 0:
                    if (client.screen != null) client.screen.onClose()
                    client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                        new Hit(new Vec(603, 204.5, 514.5), Direction.EAST, new Pos(602, 204, 514), false))
                    break
                case 1:
                    if (client.screen == null || !client.screen.getMenu) return
                    screen = client.screen
                    for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                        if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) terminal = widget
                    }
                    if (!terminal) return
                    if (Display.bootLocked(screen)) screen.keyPressed(256, 0, 0)
                    break
                case 2:
                    if (Display.bootLocked(screen) || !Display.isActive(screen)) return
                    workbench = Display.workbench(screen)
                    check(client.screen === screen && !field(workbench, 'expanded'), 'Right-click opens the windowed workbench')
                    if (!click(workbench, screen, 'size')) return
                    scene = field(workbench, 'scene')
                    Blur.save(100)
                    delay = 1100
                    break
                case 3:
                    check(Display.workbench(screen) === workbench && field(workbench, 'expanded'),
                        'The same workbench expands for the structure preview')
                    if (trainingOnly) {
                        if (!click(workbench, screen, 'training')) return
                        step = 10
                        break
                    }
                    if (!click(workbench, screen, 'nav.extraction')) return
                    break
                case 4:
                    capture(client, 'extraction-glass')
                    if (!click(workbench, screen, 'knowledge')) return
                    delay = 140
                    break
                case 5:
                    if (client.screen === screen) return
                    var pose = field(scene, 'pose')
                    check(Math.abs(pose[0]) < 3 && Math.abs(pose[1]) < 3, 'Archive underlay camera yaw=' + pose[0] + ', pitch=' + pose[1])
                    capture(client, 'knowledge-opening')
                    client.screen.onClose()
                    break
                case 6:
                    if (client.screen !== screen || !click(workbench, screen, 'nav.overview')) return
                    break
                case 7:
                    if (!click(workbench, screen, 'camera.pause')) return
                    delay = 600
                    break
                case 8:
                    capture(client, 'structure-opaque')
                    if (!click(workbench, screen, 'camera.translucent')) return
                    delay = 800
                    break
                case 9:
                    capture(client, 'structure-transparent')
                    if (!click(workbench, screen, 'camera.translucent') || !click(workbench, screen, 'camera.explode')) return
                    delay = 800
                    break
                case 10:
                    capture(client, 'structure-exploded')
                    if (!baseline) {
                        var star = Preview.workbenchStellarCenter()
                        for (var ring = 0; ring < 4; ring++) {
                            var anchor = null
                            for (var surface of Surface.values()) {
                                anchor = Preview.guideAnchor(new Part(ring, surface))
                                if (anchor != null) break
                            }
                            check(anchor != null && (anchor.x < star.x) === (ring % 2 === 0) && (anchor.y < star.y) === (ring < 2),
                                'Separated ring ' + (ring + 1) + ' has a visible surface and matching picking in its quadrant')
                        }
                    }
                    if (!click(workbench, screen, 'training')) return
                    break
                case 11:
                    if (!Overlay.isActive(screen)) return
                    workspace = field(terminal, 'researchWorkspace')
                    desk = call(workspace, 'getTrainingDesk')
                    var course = field(desk, 'course')
                    if (course == null) return
                    call(desk, 'beginGuided', course.getById().get('promotion'))
                    break
                case 12:
                    if (!click(desk, workspace, 'diagnostics')) return
                    break
                case 13:
                    capture(client, 'promotion-before-scan')
                    if (!click(desk, workspace, 'scan')) return
                    check(String(field(desk, 'scanned')) === 'true', 'Guided promotion records an actual structure scan')
                    break
                case 14:
                    if (!click(desk, workspace, 'find_fault')) return
                    check(String(field(desk, 'locate')) === 'true', 'Scanned fault can be located in the practice structure')
                    capture(client, 'promotion-located')
                    call(desk, 'beginGuided', field(desk, 'course').getById().get('practicum'))
                    break
                case 15:
                    if (!click(desk, workspace, 'diagnostics')) return
                    break
                case 16:
                    var initialStructure = field(desk, 'active').getStructure()
                    check(initialStructure.getFaults().size() === 3, 'Practicum starts with three actual component faults')
                    check(!enabled('find_fault'), 'Practicum location is gated before the scan')
                    capture(client, 'practicum-before-scan')
                    if (!click(desk, workspace, 'scan')) return
                    break
                case 17:
                    var structure = field(desk, 'active').getStructure()
                    var fault = structure.getFaults().iterator().next()
                    var viewport = field(desk, 'viewport')
                    check(structure.actual(fault) == null, 'First assessment fault is a missing component')
                    check(String(viewport.getCenter()) === String(fault), 'Practicum scan centers the real missing slot')
                    check(enabled('find_fault'), 'Practicum location is available after the scan')
                    capture(client, 'practicum-scanned')
                    if (baseline) { step = 20; break }
                    var point = call(viewport, 'screenPoint', fault)
                    check(point != null, 'Missing slot can be picked in the scan view')
                    workspace.pointer(Math.round(point.x()), Math.round(point.y()))
                    workspace.press(point.x(), point.y(), 0)
                    workspace.release(point.x(), point.y(), 0)
                    check(viewport.getSelection().contains(fault), 'Click selects the missing slot')
                    break
                case 18:
                    var repairStructure = field(desk, 'active').getStructure()
                    var expected = repairStructure.target(repairStructure.getFaults().iterator().next())
                    // Rhino exposes the Kotlin part symbol as its numeric JVM char value.
                    var symbol = String.fromCharCode(expected.getSymbol())
                    if (String(field(desk, 'paletteOpen')) === 'true') {
                        if (!click(desk, workspace, 'part_' + symbol) && String(field(desk, 'paletteQuery')) === '')
                            workspace.typed(symbol, 0)
                        return
                    }
                    var tool = call(desk, 'toolPart')
                    if (tool.getSymbol() !== expected.getSymbol()) { click(desk, workspace, 'palette'); return }
                    if (tool.getTier() !== expected.getTier()) { click(desk, workspace, 'tier_' + expected.getTier()); return }
                    if (!click(desk, workspace, 'install')) return
                    check(repairStructure.getFaults().size() === 2, 'Installing the part clears the first fault')
                    break
                case 19:
                    if (!click(desk, workspace, 'find_fault')) return
                    break
                case 20:
                    var nextFault = field(desk, 'active').getStructure().getFaults().iterator().next()
                    var nextViewport = field(desk, 'viewport')
                    check(String(nextViewport.getCenter()) === String(nextFault) && call(nextViewport, 'screenPoint', nextFault) != null,
                        'Locate brings the next remaining fault into the pickable scan view')
                    check(field(desk, 'engine').getHintsUsed() === 0, 'Scan and locate do not consume an assessment hint')
                    capture(client, 'practicum-next-fault')
                    if (baseline) step = 23
                    break
                case 21:
                    var occupiedStructure = field(desk, 'active').getStructure()
                    replacementSite = occupiedStructure.getFaults().iterator().next()
                    replacementPart = occupiedStructure.target(replacementSite)
                    var installedPart = occupiedStructure.actual(replacementSite)
                    check(installedPart != null && installedPart.getSymbol() !== replacementPart.getSymbol(),
                        'The next fault contains a real wrong-type component')
                    var replacementPoint = call(field(desk, 'viewport'), 'screenPoint', replacementSite)
                    workspace.pointer(Math.round(replacementPoint.x()), Math.round(replacementPoint.y()))
                    workspace.press(replacementPoint.x(), replacementPoint.y(), 0)
                    workspace.release(replacementPoint.x(), replacementPoint.y(), 0)
                    check(field(desk, 'viewport').getSelection().contains(replacementSite), 'Click selects the occupied fault')
                    if (!click(desk, workspace, 'palette')) return
                    check(String(field(desk, 'paletteOpen')) === 'true', 'Part chooser opens from the construction controls')
                    break
                case 22:
                    if (String(field(desk, 'paletteQuery')) === '') capture(client, 'practicum-component-picker')
                    var replacementSymbol = String.fromCharCode(replacementPart.getSymbol())
                    if (!click(desk, workspace, 'part_' + replacementSymbol)) {
                        if (String(field(desk, 'paletteQuery')) === '') workspace.typed(replacementSymbol, 0)
                        return
                    }
                    check(String(field(desk, 'paletteOpen')) === 'false' &&
                        call(desk, 'toolPart').getSymbol() === replacementPart.getSymbol(),
                        'Clicking a component equips the selected model')
                    break
                case 23:
                    if (call(desk, 'toolPart').getTier() !== replacementPart.getTier()) {
                        click(desk, workspace, 'tier_' + replacementPart.getTier())
                        return
                    }
                    if (!click(desk, workspace, 'install')) return
                    var repairedStructure = field(desk, 'active').getStructure()
                    check(replacementPart.equals(repairedStructure.actual(replacementSite)) &&
                        !repairedStructure.getFaults().contains(replacementSite),
                        'Install replaces the occupied fault with the selected model and tier')
                    check(field(desk, 'engine').getHintsUsed() === 0, 'Part selection and replacement do not consume a hint')
                    break
                case 24:
                    if (!baseline) capture(client, 'practicum-component-replaced')
                    console.info('[STC-STRUCTURE] COMPLETE')
                    step = -1
                    client.stop()
                    return
            }
            step++
            next = now + delay
        } catch (error) {
            console.error('[STC-STRUCTURE] FAIL step ' + step + ' ' + error)
            step = -1
            client.stop()
        }
    })
})()
