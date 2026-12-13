// Install only in an isolated copy of SHDT-TierRoundTrip or OrbitalAccessPaused.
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
    var step = 0, next = 0, deadline = 0, screen, terminal, workbench, windowWidth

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
    function click(entry) {
        var area = field(entry, 'area')
        var x = area.getX() + area.getWidth() / 2, y = area.getY() + area.getHeight() / 2
        screen.mouseClicked(x, y, 0)
        screen.mouseReleased(x, y, 0)
    }
    function sameOverview(client, expanded) {
        return client.screen === screen && client.player.containerMenu === screen.getMenu() &&
            Display.workbench(screen) === workbench && field(workbench, 'expanded') === expanded &&
            String(field(workbench, 'page')) === 'OVERVIEW'
    }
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
                    if (!client.screen || !client.screen.getMenu) {
                        if (client.screen && String(client.screen.getClass().getName()).endsWith('PersonnelScreen')) client.screen.onClose()
                        if (client.screen != null || client.overlay != null) return
                        step = 0
                        next = now + 800
                        return
                    }
                    screen = client.screen
                    for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                        if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) terminal = widget
                    }
                    if (!terminal) return
                    if (Display.bootLocked(screen)) press(Keys.GLFW_KEY_ESCAPE)
                    break
                case 2:
                    if (Display.bootLocked(screen) || !Display.isActive(screen)) return
                    workbench = Display.workbench(screen)
                    var size = button('size')
                    if (!size) return
                    check(sameOverview(client, false) && field(size, 'visible'), 'Right-click opens the windowed workbench')
                    windowWidth = field(workbench, 'window').getWidth()
                    click(size)
                    break
                case 3:
                    if (!button('nav.overview')) return
                    check(sameOverview(client, true) && field(workbench, 'window').getWidth() > windowWidth &&
                        field(workbench, 'window').getWidth() === client.getWindow().getGuiScaledWidth(),
                        'Expanding widens the same workbench and keeps the overview')
                    capture(client, 'fullscreen-overview')
                    var entry = button('nav.research')
                    check(entry != null && field(entry, 'visible') && field(entry, 'action') != null &&
                        button('dock.research') == null, 'Only the navigation rail exposes the technology tree')
                    click(entry)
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
                    check(sameOverview(client, true), 'Esc returns to the same fullscreen terminal')
                    break
                case 5:
                    var window = client.getWindow()
                    window.setGuiScale(6)
                    screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
                    break
                case 6:
                    if (!button('nav.research')) return
                    press(Keys.GLFW_KEY_TAB)
                    for (var i = 0; i < 100 && String(field(workbench, 'focus')) !== 'nav.research'; i++) press(Keys.GLFW_KEY_TAB)
                    break
                case 7:
                    check(String(field(workbench, 'focus')) === 'nav.research' && field(button('nav.research'), 'visible'),
                        'Tab reaches the same visible research entry at compact width')
                    capture(client, 'fullscreen-compact-overview')
                    press(Keys.GLFW_KEY_ENTER)
                    check(Overlay.isActive(screen), 'Enter opens the same research workspace from the navigation rail')
                    break
                case 8:
                    if (Overlay.isActive(screen)) { press(Keys.GLFW_KEY_ESCAPE); return }
                    check(sameOverview(client, true), 'Compact workflow returns to the same fullscreen terminal')
                    press(Keys.GLFW_KEY_ESCAPE)
                    break
                case 9:
                    check(sameOverview(client, false), 'Escape restores the windowed overview on the same menu')
                    press(Keys.GLFW_KEY_ESCAPE)
                    break
                case 10:
                    check(client.screen !== screen && !Display.isActive(screen), 'Escape at the window root closes the terminal')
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
