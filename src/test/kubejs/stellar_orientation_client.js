// Run only in the disposable SHDT-TierRoundTrip client. Repeat with the saved profile to verify resuming.
;(function () {
    var Mc = Java.loadClass('net.minecraft.client.Minecraft')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Face = Java.loadClass('net.minecraft.core.Direction')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Shot = Java.loadClass('net.minecraft.client.Screenshot')
    var Overlay = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay')
    var Preview = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterTerminalPreview')
    var index = 0, after = 0, deadline = 0, view, guide, originalScale, resuming = false

    function field(object, name) {
        var value = object.getClass().getDeclaredField(name)
        value.setAccessible(true)
        return value.get(object)
    }
    function method(object, name) {
        for (var value of object.getClass().getDeclaredMethods()) {
            if (String(value.getName()).split('$')[0] === name) {
                value.setAccessible(true)
                return value
            }
        }
        throw new Error('missing method ' + name)
    }
    function check(result, message) {
        if (!result) throw new Error(message)
        console.info('[STC-ORI] PASS ' + message)
    }
    function button(id) {
        for (var item of field(guide, 'buttons')) if (String(field(item, 'id')) === id) return item
        return null
    }
    function press(x, y) {
        guide.pointer(Math.round(x), Math.round(y))
        guide.press(x, y, 0)
        guide.release(x, y, 0)
    }
    function click(id) {
        var item = button(id)
        check(item != null && String(field(item, 'active')) === 'true', 'active ' + id)
        var area = field(item, 'area')
        press(area.getCx(), area.getCy())
    }
    function stepId() {
        var lesson = method(guide, 'getOrientation').invoke(guide).getStep()
        return lesson == null ? '' : String(lesson.getId())
    }

    ClientEvents.tick(() => {
        var client = Mc.getInstance()
        if (!client.level || !client.player || index >= 99) return
        var now = Date.now()
        if (after === 0) { after = now + 7000; deadline = now + 110000 }
        if (now < after) return
        try {
            if (now > deadline) throw new Error('timed out at step ' + index)
            var screen = client.screen
            if (index === 0) {
                if (screen != null) screen.onClose()
                client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                    new Hit(new Vec(603, 204.5, 514.5), Face.EAST, new Pos(602, 204, 514), false))
            } else if (index === 1) {
                if (!screen || !screen.getMenu) return
                for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                    if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
                }
                if (!view) return
                method(view, 'openResearchWorkspace').invoke(view, false)
                if (!Overlay.isActive(screen)) return
                guide = field(view, 'researchWorkspace')
            } else if (index === 2) {
                if (!field(guide, 'inputReady')) return
                if (!button('orientation_start')) {
                    if (!button('orientation_entry') || stepId() !== 'graph') return
                    click('orientation_entry')
                    resuming = true
                    index = 10
                    after = now + 900
                    return
                }
                check(button('orientation_quick') != null, 'first visit offered optional full and quick training')
                Shot.grab(client.gameDirectory, 'stellar-orientation-welcome.png', client.getMainRenderTarget(), () => {})
                click('orientation_hide')
            } else if (index === 3) {
                if (!button('orientation_entry')) return
                click('orientation_entry')
            } else if (index === 4) {
                if (!button('orientation_quick')) return
                click('orientation_quick')
            } else if (index === 5) {
                if (!button('orientation_learn')) return
                click('orientation_learn')
            } else if (index === 6) {
                if (!screen || !String(screen.getClass().getName()).endsWith('StellarEngineeringArchive')) return
                check(true, 'lesson opened the real Knowledge Nexus')
                var action = screen['guideView$gt_shanhai']('research')
                check(action != null, 'on-site workspace reference offers a return')
                action.invoke()
            } else if (index === 7) {
                if (!Overlay.isActive(screen) || !button('orientation_continue') || !field(guide, 'inputReady')) return
                check(button('orientation_learn') != null, 'returned to the same lesson')
                click('orientation_continue')
            } else if (index === 8) {
                var model = field(guide, 'orientationModel')
                if (!model) return
                check(model.getWidth() >= 40, 'lesson uses the interactive 3D model')
                var picked = null
                for (var y = 2; y < 18 && !picked; y++) for (var x = 2; x < 18 && !picked; x++) {
                    if (Preview.pickGuidePart(x / 20, y / 20) != null) picked = [x / 20, y / 20]
                }
                check(picked != null, 'model exposes actual pick targets')
                press(model.getLeft() + model.getWidth() * picked[0], model.getTop() + model.getHeight() * picked[1])
            } else if (index === 9) {
                check(stepId() === 'graph', 'real model selection advanced and known research was recognized')
                var window = client.getWindow()
                originalScale = window.getGuiScale()
                window.setGuiScale(originalScale === 4 ? 2 : 4)
                screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
            } else if (index === 10) {
                if (!button('orientation_close')) return
                check(button('orientation_continue') != null, 'lesson controls remain present after GUI scaling')
                if (resuming) {
                    check(stepId() === 'graph', 'restarted client restored the saved graph lesson')
                } else {
                    Shot.grab(client.gameDirectory, 'stellar-orientation-compact.png', client.getMainRenderTarget(), () => {})
                    var window = client.getWindow()
                    window.setGuiScale(originalScale)
                    screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
                }
                click('orientation_close')
            } else {
                if (!button('orientation_assistant')) {
                    if (!button('branches')) return
                    click('branches')
                    after = now + 900
                    return
                }
                click('orientation_assistant')
                console.info('[STC-ORI] COMPLETE ' + (resuming ? 'saved lesson and engineering navigation' :
                    'welcome, optional entry, knowledge return, model selection, scaling and navigation'))
                index = 99
                return
            }
            index++
            after = now + 1100
        } catch (error) {
            index = 99
            console.error('[STC-ORI] FAIL ' + error)
        }
    })
})()
