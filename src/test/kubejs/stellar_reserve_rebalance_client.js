// Run in the disposable SHDT-TierRoundTrip world with the pre-rebalance star and a T0 account.
;(function () {
    var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    var Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Face = Java.loadClass('net.minecraft.core.Direction')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var start = 0, step = 0, view, workbench

    function field(object, name) {
        var member = object.getClass().getDeclaredField(name)
        member.setAccessible(true)
        return member.get(object)
    }

    function check(ok, detail) {
        if (!ok) throw new Error(detail)
        console.info('[STELLAR-RESERVE] PASS ' + detail)
    }

    function click(screen, id) {
        for (var button of field(workbench, 'buttons')) {
            if (String(field(button, 'id')) !== id || !field(button, 'visible')) continue
            var area = field(button, 'area')
            var x = area.getX() + area.getWidth() / 2, y = area.getY() + area.getHeight() / 2
            screen.mouseClicked(x, y, 0)
            screen.mouseReleased(x, y, 0)
            return true
        }
        return false
    }

    ClientEvents.tick(() => {
        var client = Minecraft.getInstance()
        if (!client.level || !client.player || step >= 99) return
        var now = Date.now()
        if (!start) start = now
        if (now - start < 4500) return
        try {
            if (now - start > 40000) throw new Error('terminal did not synchronize at step ' + step)
            if (step === 0) {
                if (client.screen) client.screen.onClose()
                client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                    new Hit(new Vec(603, 204.5, 514.5), Face.EAST, new Pos(602, 204, 514), false))
                step++
                return
            }
            var screen = client.screen
            if (!screen || !screen.getMenu) return
            if (!view) {
                for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                    if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
                }
            }
            if (!view) return
            var state = field(field(view, 'sync'), 'state').getCompound('evolution')
            if (!state.contains('accessibleReservePermille')) return
            if (step === 1) {
                var total = Number(state.getString('remaining'))
                var accessible = Number(state.getString('accessible'))
                check(state.getInt('operating') === 0, 'server reports T0')
                check(total >= 187500000 && total < 337500000, 'legacy default star rebalanced to ' + total + ' SU')
                check(accessible === Math.floor(total / 10), 'only the surface layer is open at T0: ' + accessible + ' SU')
                check(state.getInt('accessibleReservePermille') === 1000, 'unmined surface remains full')
                step++
            } else if (step === 2) {
                if (Display.bootLocked(screen)) {
                    screen.keyPressed(256, 0, 0)
                    return
                }
                if (!Display.isActive(screen)) return
                workbench = Display.workbench(screen)
                if (!click(screen, 'nav.star')) return
                step++
            } else if (step === 3) {
                if (String(field(workbench, 'page')) !== 'STAR') return
                if (!field(workbench, 'layout').getInspector() && !click(screen, 'dock.workbench_panels')) return
                start = now - 3500
                step++
            } else {
                check(Display.workbench(screen) === workbench && String(field(workbench, 'page')) === 'STAR' &&
                    field(workbench, 'sync') === field(view, 'sync') && field(workbench, 'layout').getInspector() != null,
                    'stellar inspector opens against the same synchronized reserve')
                Screenshot.grab(client.gameDirectory, 'stellar-reserve-t0.png', client.getMainRenderTarget(), () => {})
                console.info('[STELLAR-RESERVE] COMPLETE')
                step = 99
                client.stop()
            }
        } catch (error) {
            console.error('[STELLAR-RESERVE] FAIL ' + error)
            step = 99
            client.stop()
        }
    })
})()
