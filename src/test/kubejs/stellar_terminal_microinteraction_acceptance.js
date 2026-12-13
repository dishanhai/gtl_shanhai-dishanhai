// Isolated SHDT-TierRoundTrip or OrbitalAccessPaused copy, 1920x1080, operable controller and JEI.
;(function () {
    var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    var Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
    var Blur = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$StellarSceneOption').BLUR
    var Motion = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$StarLifterVisual').TERMINAL_MOTION
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Jei = Java.loadClass('com.lowdragmc.lowdraglib.jei.JEIPlugin')
    var G = Java.loadClass('org.lwjgl.glfw.GLFW')
    var stage = 0, next = 0, deadline = 0, screen, view, workbench, sync, sliderPoint, initialBlur, initialMotion, initialVolume
    var lastDraw = -1
    var originalWork, expectedWork, savedJei, windowWidth

    function member(object, name) {
        var result = object.getClass().getDeclaredField(name)
        result.setAccessible(true)
        return result
    }
    function field(object, name) { return member(object, name).get(object) }
    function check(condition, detail) {
        if (!condition) throw new Error(detail)
        console.info('[TERMINAL-MICRO] PASS ' + detail)
    }
    function control(id, required) {
        for (var value of field(workbench, 'buttons')) {
            if (String(field(value, 'id')) === id) return value
        }
        if (required !== false) throw new Error('Missing control ' + id)
        return null
    }
    function bounds(id) { return field(control(id), 'area') }
    function point(id) {
        var box = bounds(id)
        return [box.getX() + box.getWidth() / 2, box.getY() + box.getHeight() / 2]
    }
    function press(point) { screen.mouseClicked(point[0], point[1], 0) }
    function release(point) { screen.mouseReleased(point[0], point[1], 0) }
    function click(id) { var xy = point(id); press(xy); release(xy) }
    function key(code, modifiers) { screen.keyPressed(code, 0, modifiers || 0) }
    function samePage(client, page, expanded) {
        return client.screen === screen && client.player.containerMenu === screen.getMenu() &&
            Display.workbench(screen) === workbench && field(workbench, 'sync') === sync &&
            String(field(workbench, 'page')) === page && field(workbench, 'expanded') === expanded
    }
    function focus() { return String(field(workbench, 'focus')) }
    function tabTo(target, modifiers) {
        for (var i = 0; i < 80 && focus() !== target; i++) key(G.GLFW_KEY_TAB, modifiers)
        return focus() === target
    }
    function checkNavigation() {
        var nav = field(workbench, 'layout').getNavigation()
        var ids = ['nav', 'nav.overview', 'nav.star', 'nav.extraction', 'nav.link', 'nav.diagnostic',
            'nav.power', 'nav.render', 'nav.network', 'nav.research', 'training', 'knowledge']
        for (var id of ids) {
            var button = control(id)
            var box = field(button, 'area')
            check(field(button, 'visible') && nav.contains(box.getX(), box.getY()) &&
                nav.contains(box.getRight() - 1, box.getBottom() - 1), 'Scale 4 shows the full ' + id + ' control without scrolling')
        }
    }
    function scale(client, size) {
        var window = client.getWindow()
        window.setGuiScale(size)
        screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
    }
    function capture(client, name) {
        Screenshot.grab(client.gameDirectory, 'stellar-micro-' + name + '.png', client.getMainRenderTarget(), () => {})
    }
    function startSlider() {
        var box = bounds('setting.blur')
        sliderPoint = [box.getX() + 4, box.getY() + 8, box.getX() + box.getWidth() - 4]
        press(sliderPoint)
        screen.mouseDragged(sliderPoint[2], sliderPoint[1], 0, sliderPoint[2] - sliderPoint[0], 0)
    }
    function persistedBlur() { return Number(field(Blur, 'value').get()) }
    function status() { return field(sync, 'state').getCompound('status') }
    function receipt(command) {
        for (var response of field(sync, 'responses').values()) {
            if (String(response.command()) === command) return response
        }
        return null
    }
    function cleanUp() {
        if (savedJei != null) Jei.jeiRuntime = savedJei
        if (initialBlur != null) Blur.save(initialBlur)
        if (initialMotion != null && Motion.enabled() !== initialMotion) Motion.toggle()
        if (initialVolume != null) Config.setEngineeringVolume(initialVolume)
    }

    ClientEvents.tick(() => {
        var client = Minecraft.getInstance()
        if (stage < 0 || !client.player || !client.level) return
        var now = Date.now()
        if (!next) { next = now + 3200; deadline = now + 120000 }
        if (now < next) return
        var delay = 325
        try {
            if (now > deadline) throw new Error('Timed out at step ' + stage)
            // Several client ticks can fall between draws during a GUI scale change.
            if (workbench && client.screen === screen && Display.workbench(screen) === workbench) {
                var drawn = Number(field(workbench, 'now'))
                if (drawn === lastDraw || field(workbench, 'buttons').isEmpty()) return
                lastDraw = drawn
            }
            if (stage === 0) {
                if (client.screen != null) client.screen.onClose()
                if (initialVolume == null) {
                    initialBlur = persistedBlur()
                    initialMotion = Motion.enabled()
                    initialVolume = Config.engineeringVolume()
                    Config.setEngineeringVolume(0)
                }
                client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                    new Hit(new Vec(603, 204.5, 514.5), Direction.EAST, new Pos(602, 204, 514), false))
                delay = 1050
            } else if (stage === 1) {
                if (!client.screen || !client.screen.getMenu) {
                    if (client.screen && String(client.screen.getClass().getName()).endsWith('PersonnelScreen')) client.screen.onClose()
                    if (client.screen != null || client.overlay != null) return
                    stage = 0
                    next = now + 800
                    return
                }
                screen = client.screen
                for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                    if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
                }
                if (!view) return
                if (Display.bootLocked(screen)) key(G.GLFW_KEY_ESCAPE)
            } else if (stage === 2) {
                if (Display.bootLocked(screen) || !Display.isActive(screen)) return
                workbench = Display.workbench(screen)
                sync = field(workbench, 'sync')
                check(samePage(client, 'OVERVIEW', false) && sync === field(view, 'sync'),
                    'right-click opens the windowed workbench on the native menu')
                scale(client, 2)
                delay = 1500
            } else if (stage === 3) {
                if (Motion.enabled()) Motion.toggle()
                windowWidth = field(workbench, 'window').getWidth()
                capture(client, 'window-overview')
                click('size')
            } else if (stage === 4) {
                check(samePage(client, 'OVERVIEW', true) && field(workbench, 'window').getWidth() > windowWidth &&
                    field(workbench, 'window').getWidth() === client.getWindow().getGuiScaledWidth(),
                    'the size button expands the same overview and retains its native menu')
                check(tabTo('knowledge'), 'Scale 2 Tab reaches the knowledge service')
                check(tabTo('training', G.GLFW_MOD_SHIFT), 'Scale 2 Shift+Tab reaches training')
                capture(client, 'scale2-keyboard')
                scale(client, 4)
            } else if (stage === 5) {
                checkNavigation()
                check(control('leave') != null && !control('return', false) && !control('settings', false) &&
                    !control('dock.diagnostic', false) && !control('dock.research', false),
                    'the workbench has one close button and a single set of navigation controls')
                check(tabTo('knowledge'), 'Scale 4 Tab reaches the knowledge service')
            } else if (stage === 6) {
                check(field(control('knowledge'), 'visible'), 'Scale 4 keeps the focused service visible')
                capture(client, 'scale4-keyboard-reduced')
                check(tabTo('nav.overview', G.GLFW_MOD_SHIFT), 'Scale 4 reverse traversal reaches the first page')
            } else if (stage === 7) {
                check(field(control('nav.overview'), 'visible'), 'reverse traversal keeps the first page visible')
                click('nav.network')
            } else if (stage === 8) {
                check(String(field(workbench, 'page')) === 'NETWORK', 'the navigation button opens the stellar network')
                check(tabTo('dock.workbench_panels'), 'Tab reaches the inspector toggle')
                key(G.GLFW_KEY_ENTER)
            } else if (stage === 9) {
                check(field(workbench, 'layout').getInspectorDrawer(), 'Enter opens the narrow inspector drawer')
                check(tabTo('inspector.conditions.fold'), 'Tab moves focus into the inspector')
                key(G.GLFW_KEY_ESCAPE)
            } else if (stage === 10) {
                check(!field(workbench, 'layout').getInspectorDrawer() && focus() === 'dock.workbench_panels' &&
                    field(workbench, 'focusVisible'), 'Escape closes the inspector and restores visible focus to its toggle')
                key(G.GLFW_KEY_1, G.GLFW_MOD_ALT)
            } else if (stage === 11) {
                check(String(field(workbench, 'page')) === 'OVERVIEW', 'Alt+1 returns from the stellar network to overview')
                if (!Motion.enabled()) Motion.toggle()
                key(G.GLFW_KEY_2, G.GLFW_MOD_ALT)
            } else if (stage === 12) {
                check(tabTo('cert'), 'certification is keyboard reachable with the drawer closed')
                key(G.GLFW_KEY_I)
            } else if (stage === 13) {
                if (!field(view, 'frame').getPlayerInventory().isActive()) return
                var cert = point('cert')
                var inventory = field(workbench, 'layout').getInventory()
                check(inventory.contains(cert[0], cert[1]), 'the animated inventory drawer covers certification')
                check(focus() !== 'cert', 'covered certification loses focus')
                check(!tabTo('cert'), 'Tab skips certification behind the drawer')
                member(workbench, 'focus').set(workbench, 'cert')
                key(G.GLFW_KEY_ENTER)
                check(client.screen === screen, 'Enter cannot activate a covered control')
                capture(client, 'drawer-open')
                key(G.GLFW_KEY_I)
            } else if (stage === 14) {
                if (field(workbench, 'layout').getInventory().getHeight() > 0) return
                check(tabTo('cert'), 'closing the drawer restores keyboard access')
                if (Motion.enabled()) Motion.toggle()
                key(G.GLFW_KEY_3, G.GLFW_MOD_ALT)
            } else if (stage === 15) {
                check(tabTo('search') && field(workbench, 'search').isFocused(), 'extraction search joins Tab order')
                screen.charTyped('x', 0)
                check(String(field(workbench, 'search').getValue()) === 'x', 'focused extraction search accepts keyboard text')
                key(G.GLFW_KEY_ESCAPE)
                key(G.GLFW_KEY_SLASH)
                screen.charTyped('/', 0)
                var search = field(workbench, 'search')
                check(search.isFocused() && String(search.getValue()) === 'x', 'the slash shortcut focuses search without inserting a slash')
                screen.charTyped('y', 0)
                check(String(search.getValue()) === 'xy', 'search accepts normal text immediately after the shortcut')
                key(G.GLFW_KEY_SLASH)
                screen.charTyped('/', 0)
                check(String(search.getValue()) === 'xy/', 'an intentional slash is accepted in an already focused search')
                key(G.GLFW_KEY_ESCAPE)
                key(G.GLFW_KEY_7, G.GLFW_MOD_ALT)
            } else if (stage === 16) {
                check(tabTo('search'), 'settings search joins Tab order')
                key(G.GLFW_KEY_ESCAPE)
                click('settings.4')
                Blur.save(0)
            } else if (stage === 17) {
                startSlider()
                check(Blur.current() > 0 && persistedBlur() === 0, 'slider previews without saving')
                key(G.GLFW_KEY_ESCAPE)
                release(sliderPoint)
                check(Blur.current() === 0 && field(Blur, 'preview') == null, 'Escape restores the persisted value')
                startSlider()
                screen.mouseDragged(sliderPoint[0], sliderPoint[1], 0, sliderPoint[0] - sliderPoint[2], 0)
                release(sliderPoint)
                check(field(Blur, 'preview') == null && persistedBlur() === 0, 'returning to the start clears preview without saving')
                startSlider()
                screen.mouseScrolled(sliderPoint[0], sliderPoint[1], -8)
                release(sliderPoint)
                check(Blur.current() === 0 && field(Blur, 'preview') == null, 'scrolling out cancels the preview before release')
            } else if (stage === 18) {
                // Off-screen settings keep a row for Tab to reveal, but must not own pointer input.
                var hidden = control('setting.blur')
                check(!field(hidden, 'visible') && field(hidden, 'pageY') != null, 'scrolled slider is outside the visible list')
                press(sliderPoint)
                check(String(field(workbench, 'pressed')) !== 'setting.blur' && field(Blur, 'preview') == null,
                    'pressing the old slider position cannot edit the hidden value')
                if (field(workbench, 'pressed') != null) key(G.GLFW_KEY_ESCAPE)
                release([4, 4])
                check(tabTo('setting.blur'), 'Tab can reach the scrolled slider')
            } else if (stage === 19) {
                check(field(control('setting.blur'), 'visible') && focus() === 'setting.blur',
                    'Tab brings the focused slider back into view')
                startSlider()
                var chosenBlur = Blur.current()
                release([sliderPoint[2], sliderPoint[1]])
                check(chosenBlur > 0 && persistedBlur() === chosenBlur && field(Blur, 'preview') == null,
                    'normal release persists exactly the previewed value')
                screen.mouseScrolled(sliderPoint[0], sliderPoint[1], -40)
            } else if (stage === 20) {
                click('setting.reset')
                check(Blur.current() === persistedBlur() && field(Blur, 'preview') == null, 'section reset updates the effective background')
                click('setting.reset_all')
            } else if (stage === 21) {
                var modal = field(workbench, 'confirmation')
                check(modal != null && focus() === 'modal.cancel' && field(workbench, 'focusVisible'),
                    'mouse-opened confirmation highlights Cancel')
                check(String(field(modal, 'accept').getContents().getKey()).endsWith('.confirm.reset'),
                    'terminal reset has its own confirm label')
                capture(client, 'reset-confirmation')
                key(G.GLFW_KEY_ESCAPE)
            } else if (stage === 22) {
                check(focus() === 'setting.reset_all', 'Escape restores the opening control')
                key(G.GLFW_KEY_1, G.GLFW_MOD_ALT)
            } else if (stage === 23) {
                var power = control('dock.power')
                check(field(power, 'action') != null, 'fixture can operate the work toggle')
                var state = status()
                var wasWorking = state.getBoolean('work')
                originalWork = wasWorking
                var sequence = Number(field(sync, 'request'))
                var location = point('dock.power')
                press(location)
                state.putBoolean('work', !wasWorking)
                release(location)
                state.putBoolean('work', wasWorking)
                check(Number(field(sync, 'request')) === sequence, 'a snapshot between press and release cannot reverse the action')
                key(G.GLFW_KEY_5, G.GLFW_MOD_ALT)
            } else if (stage === 24) {
                var before = Number(field(sync, 'request'))
                click('diag.refresh')
                click('diag.refresh')
                check(Number(field(sync, 'request')) === before + 1, 'repeated click sends one structure recheck request')
            } else if (stage === 25) {
                var checked = receipt('STRUCTURE_CHECK')
                if (checked == null || String(checked.message()) === 'action.pending') return
                console.info('[TERMINAL-MICRO] recheck receipt ' + checked.message())
                capture(client, 'recheck-receipt-muted')
                check(String(checked.message()) === 'action.applied', 'integrated server confirms the diagnostic recheck')
                key(G.GLFW_KEY_1, G.GLFW_MOD_ALT)
            } else if (stage === 26 || stage === 28) {
                expectedWork = stage === 26 ? !originalWork : originalWork
                var before = Number(field(sync, 'request'))
                click('dock.power')
                click('dock.power')
                check(Number(field(sync, 'request')) === before + 1 && String(receipt('WORK').message()) === 'action.pending',
                    'the dock sends one work request while a receipt is pending')
            } else if (stage === 27 || stage === 29) {
                var workReceipt = receipt('WORK')
                if (workReceipt == null || String(workReceipt.message()) === 'action.pending') return
                if (String(workReceipt.message()) === 'action.applied' && status().getBoolean('work') !== expectedWork) return
                check(String(workReceipt.message()) === 'action.applied', 'server confirms work state ' + expectedWork)
                capture(client, 'dock-confirmed-' + expectedWork)
            } else if (stage === 30) {
                if (Jei.jeiRuntime == null) return
                check(field(control('dock.recipe'), 'action') != null, 'dock recipe is enabled with a ready JEI runtime')
                savedJei = Jei.jeiRuntime
                Jei.jeiRuntime = null
            } else if (stage === 31) {
                check(field(control('dock.recipe'), 'action') == null, 'dock recipe is disabled while JEI runtime is unavailable')
                click('dock.recipe')
                check(client.screen === screen, 'disabled recipe preserves the native menu')
                Jei.jeiRuntime = savedJei
                savedJei = null
            } else if (stage === 32) {
                check(field(control('dock.recipe'), 'action') != null, 'dock recipe recovers when JEI is ready')
                click('nav.network')
            } else if (stage === 33) {
                check(samePage(client, 'NETWORK', true), 'the fullscreen network is ready for a size change')
                key(G.GLFW_KEY_ENTER, G.GLFW_MOD_CONTROL)
            } else if (stage === 34) {
                check(samePage(client, 'NETWORK', false), 'Ctrl+Enter restores the window and keeps the network page')
                capture(client, 'window-network')
                click('nav.power')
            } else if (stage === 35) {
                check(samePage(client, 'POWER', false), 'the same navigation rail works in the window')
                key(G.GLFW_KEY_ENTER, G.GLFW_MOD_CONTROL)
            } else if (stage === 36) {
                check(samePage(client, 'POWER', true), 'Ctrl+Enter expands the same controls page')
                key(G.GLFW_KEY_ESCAPE)
            } else if (stage === 37) {
                check(samePage(client, 'POWER', false), 'Escape returns to the window without closing the controls page')
                key(G.GLFW_KEY_ESCAPE)
            } else {
                check(client.screen !== screen && !Display.isActive(screen), 'root Escape closes the native menu and releases the workbench')
                cleanUp()
                console.info('[TERMINAL-MICRO] COMPLETE')
                stage = -1
                client.stop()
                return
            }
            stage++
            next = now + delay
        } catch (error) {
            console.error('[TERMINAL-MICRO] FAIL step ' + stage + ' ' + error)
            cleanUp()
            stage = -1
            client.stop()
        }
    })
})()
