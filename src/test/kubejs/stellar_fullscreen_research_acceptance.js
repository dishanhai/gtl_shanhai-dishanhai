// Install only in an isolated copy of the SHDT-TierRoundTrip Forge save.
;(function () {
    var Mc = Java.loadClass('net.minecraft.client.Minecraft')
    var Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    var Overlay = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Keys = Java.loadClass('org.lwjgl.glfw.GLFW')
    var KeyEvent = Java.loadClass('net.minecraftforge.client.event.ScreenEvent$KeyPressed$Pre')
    var baseline = false
    var step = 0, next = 0, deadline = 0, screen, terminal, workbench

    function field(object, name) {
        var member = object.getClass().getDeclaredField(name)
        member.setAccessible(true)
        return member.get(object)
    }
    function button(id) {
        for (var entry of field(workbench, 'buttons')) if (String(field(entry, 'id')) === id) return entry
        return null
    }
    function press(key) {
        if (Overlay.isActive(screen)) Overlay.key(new KeyEvent(screen, key, 0, 0))
        else screen.keyPressed(key, 0, 0)
    }
    function click(x, y) { screen.mouseClicked(x, y, 0); screen.mouseReleased(x, y, 0) }
    function check(result, detail) {
        if (!result) throw new Error(detail)
        console.info('[STC-FULL-RESEARCH] PASS ' + detail)
    }
    function capture(client, name) {
        Screenshot.grab(client.gameDirectory, name + '.png', client.getMainRenderTarget(), () => {})
    }

    ClientEvents.tick(() => {
        var client = Mc.getInstance()
        if (step < 0 || !client.level || !client.player) return
        var now = Date.now()
        if (!next) { next = now + 2500; deadline = now + 90000 }
        if (now < next) return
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
                    if (Display.bootLocked(screen)) press(Keys.GLFW_KEY_ESCAPE)
                    break
                case 2:
                    if (Display.bootLocked(screen)) return
                    var origin = terminal.getPosition()
                    click(origin.x + 260, origin.y + 9)
                    if (!Display.isActive(screen)) return
                    workbench = Display.workbench(screen)
                    break
                case 3:
                    if (!button('nav.overview')) return
                    capture(client, 'fullscreen-overview')
                    if (baseline) {
                        check(button('nav.research') == null && button('dock.research') == null, 'Baseline overview lacks a direct entry')
                        step = 7
                        break
                    }
                    var entry = button('nav.research')
                    check(entry != null && field(entry, 'visible') && field(entry, 'action') != null, 'Sidebar exposes the technology tree')
                    var area = field(entry, 'area')
                    click(area.getX() + area.getWidth() / 2, area.getY() + area.getHeight() / 2)
                    check(Overlay.isActive(screen), 'Sidebar click opens the research workspace')
                    break
                case 4:
                    if (Overlay.isActive(screen)) {
                        var overlay = Overlay.audioWorkspace(screen)
                        if (!overlay.getClosing()) {
                            if (!overlay.startupCompleted()) { press(Keys.GLFW_KEY_ENTER); return }
                            capture(client, 'fullscreen-technology-tree')
                            press(Keys.GLFW_KEY_ESCAPE)
                        }
                        return
                    }
                    check(client.screen === screen && Display.isActive(screen), 'Esc returns to the same fullscreen terminal')
                    break
                case 5:
                    var window = client.getWindow()
                    window.setGuiScale(6)
                    screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
                    break
                case 6:
                    if (!button('dock.research')) return
                    capture(client, 'fullscreen-compact-overview')
                    for (var i = 0; i < 100 && String(field(workbench, 'focus')) !== 'dock.research'; i++) press(Keys.GLFW_KEY_TAB)
                    check(String(field(workbench, 'focus')) === 'dock.research', 'Tab reaches the dock entry at compact width')
                    press(Keys.GLFW_KEY_ENTER)
                    check(Overlay.isActive(screen), 'Enter opens the same research workspace from the dock')
                    break
                case 7:
                    if (Overlay.isActive(screen)) { press(Keys.GLFW_KEY_ESCAPE); return }
                    check(client.screen === screen && Display.isActive(screen), 'Compact workflow returns to the same terminal')
                    break
                case 8:
                    console.info('[STC-FULL-RESEARCH] COMPLETE')
                    step = -1
                    client.stop()
                    return
            }
            step++
            next = now + (step === 4 ? 2300 : 700)
        } catch (error) {
            console.error('[STC-FULL-RESEARCH] FAIL step ' + step + ' ' + error)
            step = -1
            client.stop()
        }
    })
})()
