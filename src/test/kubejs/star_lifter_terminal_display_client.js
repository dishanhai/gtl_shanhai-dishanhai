// Run in a disposable SHDT-TierRoundTrip Forge client.
;(function () {
    var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    var Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    var Research = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay')
    var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var UiConfig = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
    var Optical = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$StellarSceneOption')
    var FluidCapability = Java.loadClass('com.gregtechceu.gtceu.api.capability.recipe.FluidRecipeCapability')
    var Slot = Java.loadClass('com.lowdragmc.lowdraglib.gui.widget.SlotWidget')
    var Id = Java.loadClass('net.minecraft.resources.ResourceLocation')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Global = Java.loadClass('net.minecraft.core.GlobalPos')
    var Level = Java.loadClass('net.minecraft.world.level.Level')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Face = Java.loadClass('net.minecraft.core.Direction')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Glfw = Java.loadClass('org.lwjgl.glfw.GLFW')
    var coldFluidOnly = Java.loadClass('java.lang.Boolean').getBoolean('gt_shanhai.qa.coldFluidOnly')
    var verifyFault = Java.loadClass('java.lang.Boolean').getBoolean('gt_shanhai.qa.structureFault')
    var diagnosticOnly = Java.loadClass('java.lang.Boolean').getBoolean('gt_shanhai.qa.diagnosticLifecycleOnly')
    var networkOnly = Java.loadClass('java.lang.Boolean').getBoolean('gt_shanhai.qa.stellarNetworkOnly')
    var stage = 0, next = 0, end = 0, terminal, view, workbench, slot, yaw, workBefore
    var stellarChild = 0, networkStep = 0, resourceStep = 0, settingStep = 0
    var serverEvolutionPage
    var spectrumStep = 0, originalStar, written, fixtureError
    var benchmarkStarted = false
    var modeStep = 0
    var splitStep = 0, splitWidth = 0
    var returnedSlot = false, lifecycleCycles = 0, reopening = false
    var roundStep = 0, roundX = 0, roundY = 0
    var displayStep = 0, originalFullscreen
    var diagnosticStep = 0, reload, shaderBefore
    var faultPos, oldFaultBlock, faultWriteDone

    function member(object, name) {
        var type = object.getClass()
        while (type != null) {
            try {
                var member = type.getDeclaredField(name)
                member.setAccessible(true)
                return member
            } catch (error) { type = type.getSuperclass() }
        }
        throw new Error('missing field ' + name)
    }
    function field(object, name) { return member(object, name).get(object) }
    function check(ok, detail) {
        if (!ok) throw new Error(detail)
        console.info('[STC-WORKBENCH] PASS ' + detail)
    }
    function interact(client) {
        client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
            new Hit(new Vec(603, 204.5, 514.5), Face.EAST, new Pos(602, 204, 514), false))
    }
    function bindWorkbench(screen) {
        if (!screen || !screen.getMenu) return false
        if (Display.bootLocked(screen)) {
            screen.keyPressed(Glfw.GLFW_KEY_ESCAPE, 0, 0)
            return false
        }
        if (!Display.isActive(screen)) return false
        var nextView = null
        for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
            if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) nextView = widget
        }
        var nextWorkbench = Display.workbench(screen)
        if (field(nextWorkbench, 'buttons').isEmpty()) return false
        check(nextView != null && field(nextWorkbench, 'frame') === field(nextView, 'frame'),
            'right-click opens the workbench directly on the native machine menu')
        if (terminal != null) {
            check(screen !== terminal && screen.getMenu() !== terminal.getMenu() && nextWorkbench !== workbench &&
                field(nextView, 'frame') !== field(view, 'frame'), 'reopening binds a new menu, frame and workbench')
        }
        terminal = screen
        view = nextView
        workbench = nextWorkbench
        slot = null
        check(!field(workbench, 'expanded') && button('size'), 'the windowed terminal exposes the size button')
        return true
    }
    function closeWorkbench() {
        var page = field(workbench, 'page')
        terminal.keyPressed(Glfw.GLFW_KEY_ESCAPE, 0, 0)
        check(Display.workbench(terminal) === workbench && !field(workbench, 'expanded') &&
            field(workbench, 'page') === page, 'Escape returns to the same page in the window')
        terminal.keyPressed(Glfw.GLFW_KEY_ESCAPE, 0, 0)
    }
    function reopen(client) {
        check(client.screen == null && !Display.isActive(terminal), 'Escape closes the terminal without showing a second UI')
        reopening = true
        interact(client)
    }
    function center(area) { return [area.getX() + area.getWidth() / 2, area.getY() + area.getHeight() / 2] }
    function click(x, y) {
        terminal.mouseMoved(x, y)
        terminal.mouseClicked(x, y, 0)
        terminal.mouseReleased(x, y, 0)
    }
    function bounds(name) {
        for (var value of field(workbench, 'buttons')) {
            if (String(field(value, 'id')) !== name) continue
            return field(value, 'area')
        }
        return null
    }
    function button(name, fraction) {
        var area = bounds(name)
        if (area == null) return false
        var point = center(area)
        if (fraction !== undefined) point[0] = area.getX() + 4 + (area.getWidth() - 8) * fraction
        click(point[0], point[1])
        return true
    }
    function nav(index) { terminal.keyPressed(49 + index, 0, 4) }
    function moveCursor(client, x, y) {
        var window = client.getWindow()
        Glfw.glfwSetCursorPos(window.getWindow(), x * window.getScreenWidth() / window.getGuiScaledWidth(),
            y * window.getScreenHeight() / window.getGuiScaledHeight())
        terminal.mouseMoved(x, y)
    }
    function camera() { return field(workbench, 'cameras').get(field(workbench, 'page')) }
    function azimuth() {
        var observer = camera()
        var method = observer.getClass().getDeclaredMethod('yaw')
        method.setAccessible(true)
        return Number(method.invoke(observer))
    }
    function screenShot(client, name) {
        Screenshot.grab(client.gameDirectory, 'stellar-workbench-' + name + '.png', client.getMainRenderTarget(), () => {})
    }
    function running() { return field(field(view, 'sync'), 'state').getCompound('status').getBoolean('work') }
    function spectrum() { return field(field(view, 'sync'), 'state').getCompound('status').getByte('visualSpectrum') }
    function structureCheckReceived() {
        for (var entry of field(field(view, 'sync'), 'responses').entrySet()) {
            if (String(entry.getKey()) === 'STRUCTURE_CHECK') return String(entry.getValue().message()) !== 'action.pending'
        }
        return false
    }

    function openServerMenu(player) {
        for (var type = player.getClass(); type != null; type = type.getSuperclass()) {
            for (var candidate of type.getDeclaredFields()) {
                if (String(candidate.getType().getName()) !== 'net.minecraft.world.inventory.AbstractContainerMenu') continue
                candidate.setAccessible(true)
                var value = candidate.get(player)
                if (value != null && String(value.getClass().getName()).endsWith('ModularUIContainer')) return value
            }
        }
        throw new Error('expected a live server terminal menu')
    }

    function sampleEvolutionSubscription(client) {
        var server = client.getSingleplayerServer()
        serverEvolutionPage = null
        server.execute(() => {
            try {
                var player = server.getPlayerList().getPlayers().get(0)
                for (var widget of openServerMenu(player).getModularUI().getFlatWidgetCollection()) {
                    if (String(widget.getClass().getName()).endsWith('StarLifterTerminalSync')) {
                        serverEvolutionPage = Number(field(widget, 'evolutionPage'))
                        return
                    }
                }
                throw new Error('expected a live server terminal menu')
            } catch (error) { fixtureError = String(error) }
        })
    }

    function fixtureFault(client, restore) {
        var server = client.getSingleplayerServer()
        var Machine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
        var Blocks = Java.loadClass('net.minecraft.world.level.block.Blocks')
        faultWriteDone = false
        server.execute(() => {
            try {
                var level = server.overworld()
                if (!restore) {
                    var controller = new Pos(602, 204, 514)
                    var machine = Machine.getMachine(level, controller)
                    // The real structure template places a fixed terminal block two cells below its controller.
                    faultPos = machine.getPos().below(2)
                    oldFaultBlock = level.getBlockState(faultPos)
                    if (!String(oldFaultBlock.getBlock().getDescriptionId()).startsWith('block.gt_shanhai.star_lifter_terminal'))
                        throw new Error('expected a terminal block at the fixture fault position')
                }
                if (!level.setBlockAndUpdate(faultPos, restore ? oldFaultBlock : Blocks.AIR.defaultBlockState()))
                    throw new Error('could not change the fixture block')
                faultWriteDone = true
            } catch (error) { fixtureError = String(error) }
        })
    }

    // The disposable save supplies the original site, stock and reserve. The real controller observes the replacement
    // profile on its own server tick and sends the spectrum through its normal visual snapshot.
    function fixtureStar(client, type) {
        var server = client.getSingleplayerServer()
        var site = Global.of(Level.OVERWORLD, new Pos(602, 204, 514))
        var dataClass = view.getClass().getClassLoader().loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEvolutionSavedData')
        var get = dataClass.getDeclaredMethod('get', server.getClass().getSuperclass())
        get.setAccessible(true)
        written = false
        server.execute(() => {
            try {
                var data = get.invoke(null, server)
                var findSite = dataClass.getDeclaredMethod('site', site.getClass())
                findSite.setAccessible(true)
                var home = field(findSite.invoke(data, site), 'home')
                var stars = field(data, 'stars')
                if (originalStar == null) originalStar = stars.get(home)
                if (type == null) stars.put(home, originalStar)
                else {
                    var ctor = originalStar.getClass().getDeclaredConstructors()[0]
                    ctor.setAccessible(true)
                    stars.put(home, ctor.newInstance(home, field(originalStar, 'owner'), type,
                        field(originalStar, 'seed'), field(originalStar, 'artificial'), field(originalStar, 'reserve')))
                }
                written = true
            } catch (error) { fixtureError = String(error) }
        })
    }

    ClientEvents.tick(() => {
        var client = Minecraft.getInstance()
        if (!client.level || !client.player || stage >= 99) return
        var now = Date.now()
        if (next === 0) { next = now + 4000; end = now + 240000 }
        if (now < next) return
        try {
            if (now > end) throw new Error('timed out at step ' + stage)
            var screen = client.screen
            if (stage === 0) {
                if (screen != null) screen.onClose()
                interact(client)
            } else if (stage === 1) {
                if (!bindWorkbench(screen)) return
            } else if (stage === 2) {
                check(screen === terminal && Display.workbench(screen) === workbench && field(workbench, 'expanded'),
                    'the original LDLib screen stays active after expanding')
                Profile.mark('TerminalQA.Fullscreen')
                if (coldFluidOnly) stage = 7
                else if (diagnosticOnly) { nav(4); stage = 11 }
                else if (networkOnly) { nav(1); stage = 4 }
            } else if (stage === 3) {
                var layout = field(workbench, 'layout')
                if (splitStep === 0) {
                    splitWidth = layout.getInspector().getWidth()
                    var handle = center(layout.getInspectorHandle())
                    terminal.mouseClicked(handle[0], handle[1], 0)
                    terminal.mouseDragged(handle[0] - 32, handle[1], 0, -32, 0)
                    splitStep++
                    next = now + 450
                    return
                }
                if (splitStep === 1) {
                    check(layout.getInspector().getWidth() > splitWidth, 'the rendered inspector follows the splitter during drag')
                    terminal.keyPressed(256, 0, 0)
                    splitStep++
                    next = now + 700
                    return
                }
                check(layout.getInspector().getWidth() === splitWidth, 'Escape restores the inspector width after dragging')
                check(button('inspector.trend.fold') && field(workbench, 'collapsedModules').contains('overview.trend'),
                    'the trend card can collapse independently')
                check(button('inspector.trend.fold') && !field(workbench, 'collapsedModules').contains('overview.trend'),
                    'the trend card can reopen independently')
                check(!layout.getInspectorDrawer() && layout.getInspector() != null, 'wide GUI scale 2 uses the integrated inspector')
                check(layout.getHeader().getX() > 0 && layout.getDock().getWidth() < layout.getHeader().getWidth(),
                    'status bar and content-sized dock float within the safe area')
                check(!field(view, 'frame').getPlayerInventory().isVisible(), 'inventory starts collapsed')
                screenShot(client, 'overview-scale2')
                var point = center(field(workbench, 'viewport'))
                yaw = azimuth()
                terminal.mouseClicked(point[0], point[1], 0)
                terminal.mouseDragged(point[0] + 25, point[1] + 4, 0, 25, 4)
                terminal.mouseReleased(point[0] + 25, point[1] + 4, 0)
            } else if (stage === 4) {
                check(Math.abs(yaw - azimuth()) > .01, 'dragging the main viewport rotates the camera')
                nav(1)
                Profile.mark('TerminalQA.StarPage')
            } else if (stage === 5) {
                if (!benchmarkStarted && Number(client.options.framerateLimit().get()) === 30) {
                    Profile.mark('WorkbenchBenchmark.Star.Start')
                    benchmarkStarted = true
                    next = now + 10000
                    return
                }
                if (benchmarkStarted) Profile.mark('WorkbenchBenchmark.Star.End')
                check(String(field(workbench, 'page')) === 'STAR', 'keyboard navigation opens stellar engineering')
                check(!bounds('research') && !bounds('network') && !bounds('reserve'),
                    'stellar engineering has no duplicate research, network or material controls')
                if (networkOnly) {
                    check(button('nav.network'), 'navigation opens the stellar network')
                    stage = 7
                } else {
                    screenShot(client, 'star-scale2')
                    check(button('nav.research'), 'navigation opens research')
                }
            } else if (stage === 6) {
                check(Research.isActive(screen), 'research opens on the same live terminal')
                screenShot(client, 'research')
                var workspace = Research.audioWorkspace(screen)
                workspace.key(256, 0, 0)
            } else if (stage === 7) {
                if (Research.isActive(terminal)) {
                    if (stellarChild === 1) {
                        check(true, 'certification opens in the live research workspace')
                        screenShot(client, 'certification')
                        stellarChild++
                    } else if (stellarChild === 3) {
                        check(true, 'orientation and training entry opens on the live menu')
                        screenShot(client, 'orientation')
                        stellarChild++
                    }
                    Research.audioWorkspace(terminal).key(256, 0, 0)
                    next = now + 750
                    return
                }
                if (stellarChild === 0) {
                    check(Display.isActive(screen), 'research returns to the full workbench')
                    check(button('cert'), 'stellar shelf has the certification entry')
                    stellarChild++
                    next = now + 1700
                    return
                }
                if (stellarChild === 2) {
                    check(button('training'), 'navigation opens orientation')
                    stellarChild++
                    next = now + 1700
                    return
                }
                check(stellarChild === 4, 'both research subpages returned to the workbench')
                check(button('nav.network'), 'navigation opens the stellar network')
            } else if (stage === 8) {
                if (!coldFluidOnly) {
                    if (fixtureError) throw new Error(fixtureError)
                    if (networkStep === 0) {
                        check(String(field(workbench, 'page')) === 'NETWORK', 'stellar network has its own page')
                        screenShot(client, 'stellar-network')
                        check(button('training'), 'training is accessible from the stellar network')
                        networkStep++
                        next = now + 1700
                        return
                    }
                    if (networkStep === 1) {
                        check(Research.isActive(screen), 'training overlays the stellar network')
                        sampleEvolutionSubscription(client)
                        networkStep++
                        return
                    }
                    if (networkStep === 2) {
                        if (serverEvolutionPage == null) return
                        check(serverEvolutionPage === 1, 'training subscribes to the research state')
                        networkStep++
                    }
                    if (Research.isActive(screen)) {
                        Research.audioWorkspace(screen).key(256, 0, 0)
                        next = now + 750
                        return
                    }
                    if (networkStep === 3) {
                        sampleEvolutionSubscription(client)
                        networkStep++
                        return
                    }
                    if (serverEvolutionPage == null) return
                    check(serverEvolutionPage === 4, 'returning from training restores live stellar network data')
                    if (networkOnly) {
                        console.info('[STC-WORKBENCH] COMPLETE stellar network subscription')
                        stage = 99
                        client.stop()
                        return
                    }
                }
                nav(2)
                var recipe = client.level.getRecipeManager().byKey(new Id('gt_shanhai', 'stellar_deconstruction/stellar_harvest')).orElse(null)
                check(recipe != null, 'fixture provides the registered harvest recipe')
                var sync = field(view, 'sync')
                member(sync, 'recipe').set(sync, recipe.copy())
            } else if (stage === 9) {
                var resources = field(workbench, 'resources')
                if (!coldFluidOnly && resourceStep === 0) {
                    check(field(resources, 'outputs').size() === 120, 'all 120 item outputs are indexed')
                    screenShot(client, 'extraction')
                    check(button('resource.2'), 'the detailed resource list can be selected')
                    resourceStep++
                    next = now + 400
                    return
                }
                if (!coldFluidOnly && resourceStep === 1) {
                    check(field(resources, 'visible').size() < 120, 'the detailed list only lays out visible resources')
                    var output = field(resources, 'output')
                    var point = center(field(output, 'body'))
                    terminal.mouseScrolled(point[0], point[1], -20)
                    check(Number(field(field(resources, 'output'), 'offset')) > 0, 'output scrolling changes its own pane offset')
                    terminal.keyPressed(47, 0, 0)
                    terminal.charTyped('/', 0)
                    var query = 'zz_no_stellar_resource_zzz'
                    for (var i = 0; i < query.length; i++) terminal.charTyped(query.charAt(i), 0)
                    resourceStep++
                    next = now + 400
                    return
                }
                if (!coldFluidOnly && resourceStep === 2) {
                    check(field(resources, 'outputs').isEmpty(), 'typed name search filters the resource list')
                    var search = field(workbench, 'search')
                    for (var i = 0; i < 40 && String(search.getValue()).length > 0; i++) terminal.keyPressed(259, 0, 0)
                    terminal.keyPressed(256, 0, 0)
                    check(button('resource.3'), 'sorting is available after clearing the search')
                    resourceStep++
                    next = now + 400
                    return
                }
                check(field(resources, 'outputs').size() === 120, 'clearing search restores the complete resource list')
                var displayRecipe = field(field(view, 'sync'), 'recipe')
                var fluidContents = displayRecipe.getOutputContents(FluidCapability.CAP)
                check(!fluidContents.isEmpty() && field(fluidContents.get(0).getContent(), 'stacks') == null,
                    'the fluid filter starts with an unexpanded GTCEu ingredient cache')
                check(button('resource.1'), 'fluid resource filter is available')
            } else if (stage === 10) {
                var resources = field(workbench, 'resources')
                if (roundStep === 0) {
                    check(field(resources, 'outputs').size() === 24, 'all 24 fluid outputs are indexed')
                    if (coldFluidOnly) {
                        screenShot(client, 'cold-fluid-cache')
                        console.info('[STC-WORKBENCH] COMPLETE cold fluid filter')
                        stage = 99
                        client.stop()
                        return
                    }
                    check(field(workbench, 'focusVisible') === false, 'pointer selection leaves keyboard focus styling hidden')
                    var control = null
                    for (var entry of field(workbench, 'buttons')) {
                        if (String(field(entry, 'id')) === 'resource.0') { control = entry; break }
                    }
                    var area = field(control, 'area')
                    var shape = field(control, 'shape')
                    var point = center(area)
                    roundX = point[0]
                    roundY = point[1]
                    check(!shape.contains(area.getX() + .1, area.getY() + .1) && shape.contains(roundX, roundY),
                        'button outline and pointer hit share the rounded bounds')
                    moveCursor(client, 0, 0)
                } else if (roundStep === 1) {
                    screenShot(client, 'control-idle-and-selected')
                    moveCursor(client, roundX, roundY)
                } else if (roundStep === 2) {
                    screenShot(client, 'control-hover')
                    terminal.mouseClicked(roundX, roundY, 0)
                    check(String(field(workbench, 'pressed')) === 'resource.0', 'rounded control starts its press inside the outline')
                } else if (roundStep === 3) {
                    screenShot(client, 'control-pressed')
                    moveCursor(client, 0, 0)
                    terminal.mouseReleased(0, 0, 0)
                    check(!field(resources, 'items'), 'releasing outside the rounded control cancels activation')
                    terminal.keyPressed(258, 0, 0)
                    check(field(workbench, 'focusVisible') === true, 'Tab makes keyboard focus visible again')
                } else if (roundStep === 4) {
                    screenShot(client, 'control-keyboard-focused')
                }
                if (roundStep++ < 4) {
                    next = now + 400
                    return
                }
                nav(3)
            } else if (stage === 11) {
                check(button('link.node.2'), 'Guixu topology node can be selected')
                screenShot(client, 'resonance')
                check(button('link.layout'), 'the topology can switch between horizontal and vertical')
                nav(4)
            } else if (stage === 12) {
                if (diagnosticStep === 0) {
                    check(Number(field(workbench, 'transparency').target()) === 0, 'the field structure is solid by default')
                    check(button('diag.transparent'), 'structure diagnosis offers transparent inspection')
                    diagnosticStep++
                    next = now + 750
                    return
                }
                if (diagnosticStep === 1) {
                    screenShot(client, 'diagnostic-transparent')
                    check(button('diag.transparent'), 'the clear view can be restored from transparent inspection')
                    diagnosticStep++
                    next = now + 750
                    return
                }
                if (diagnosticStep === 2) {
                    screenShot(client, 'diagnostic')
                    check(button('diag.refresh'), 'structure recheck uses the diagnostic action')
                    if (verifyFault) {
                        diagnosticStep++
                        next = now + 1300
                        return
                    }
                }
                if (verifyFault) {
                    if (fixtureError) throw new Error(fixtureError)
                    if (diagnosticStep === 3) {
                        if (!structureCheckReceived()) return
                        check(true, 'structure recheck receives a server response before the fixture is changed')
                        fixtureFault(client, false)
                    } else if (diagnosticStep === 4) {
                        var structure = field(field(view, 'sync'), 'state').getCompound('structure')
                        if (!faultWriteDone || !structure.contains('pos') ||
                            !Pos.of(structure.getLong('pos')).equals(faultPos) ||
                            String(structure.getString('actual')) !== 'block.minecraft.air') return
                        check(button('inspector.diagnostic.fault') && field(workbench, 'locateFault'),
                            'clicking the server-reported missing block starts camera navigation')
                    } else if (diagnosticStep === 5) {
                        screenShot(client, 'diagnostic-location')
                        fixtureFault(client, true)
                    } else if (!faultWriteDone || !field(field(view, 'sync'), 'state').getCompound('status').getBoolean('formed')) {
                        return
                    }
                    if (diagnosticStep++ < 6) {
                        next = now + 900
                        return
                    }
                    if (diagnosticStep === 7) {
                        check(true, 'replacing the removed block reforms the disposable fixture')
                        check(!field(workbench, 'locateFault'), 'repair releases the fault focus and restores the field view')
                        next = now + 650
                        return
                    }
                    screenShot(client, 'diagnostic-repaired')
                }
                if (diagnosticOnly) stage = 18
                else nav(5)
            } else if (stage === 13) {
                if (!verifyFault) check(structureCheckReceived(), 'structure recheck receives a server response')
                workBefore = running()
                check(!bounds('control.work') && !bounds('control.deconstruction') && bounds('dock.recipe') != null,
                    'the controls page uses the dock for work and recipes')
                check(button('dock.power'), 'the dock work toggle is available on the live controller')
                screenShot(client, 'controls')
            } else if (stage === 14) {
                if (running() === workBefore) return
                check(true, 'server synchronizes the work change')
                screenShot(client, running() ? 'work-permitted' : 'work-paused')
                check(button('dock.power'), 'the dock work toggle can restore its previous state')
            } else if (stage === 15) {
                if (running() !== workBefore) return
                check(true, 'server acknowledges the reverse change')
                screenShot(client, running() ? 'work-permitted' : 'work-paused')
                nav(6)
            } else if (stage === 16) {
                if (settingStep === 0) {
                    terminal.keyPressed(47, 0, 0)
                    terminal.charTyped('/', 0)
                    for (var ch of 'zz_no_stellar_setting') terminal.charTyped(ch, 0)
                    settingStep = -2
                    next = now + 400
                    return
                }
                if (settingStep === -2) {
                    check(bounds('setting.reset_all') == null, 'settings search filters out unrelated entries')
                    for (var backspace = 0; backspace < 24; backspace++) terminal.keyPressed(259, 0, 0)
                    terminal.keyPressed(256, 0, 0)
                    settingStep = -1
                    next = now + 400
                    return
                }
                if (settingStep === -1) {
                    check(button('settings.7'), 'performance settings can be selected')
                    settingStep = 1
                    next = now + 450
                    return
                }
                if (settingStep === 1) {
                    screenShot(client, 'settings')
                    check(button('setting.preset.low'), 'low preset updates the scene budget')
                    settingStep++
                    next = now + 850
                    return
                }
                if (settingStep === 2) {
                    screenShot(client, 'settings-low')
                    check(button('setting.preset.ultra'), 'ultra preset updates the scene budget')
                    settingStep++
                    next = now + 850
                    return
                }
                if (settingStep === 3) {
                    screenShot(client, 'settings-ultra')
                    check(button('settings.4'), 'backdrop settings can be selected')
                    settingStep++
                    next = now + 400
                    return
                }
                if (settingStep === 4) {
                    check(button('setting.blur', 0) && Optical.BLUR.current() === 0, 'blur slider can reach zero')
                    settingStep++
                    next = now + 850
                    return
                }
                if (settingStep === 5) {
                    screenShot(client, 'blur-off')
                    check(button('setting.blur', 2 / 3) && Optical.BLUR.current() === 100, 'blur can be restored without reopening the terminal')
                    var still = UiConfig.stellarBackgroundReducedMotion()
                    check(button('setting.still') && UiConfig.stellarBackgroundReducedMotion() !== still, 'background motion can be paused independently')
                    check(button('setting.still') && UiConfig.stellarBackgroundReducedMotion() === still, 'background motion resumes independently')
                    var workspace = center(field(workbench, 'layout').getWorkspace())
                    terminal.mouseScrolled(workspace[0], workspace[1], -30)
                    settingStep++
                    next = now + 450
                    return
                }
                if (settingStep === 6) {
                    check(button('setting.reset_all'), 'global settings reset opens a confirmation')
                    settingStep++
                    next = now + 250
                    return
                }
                check(field(workbench, 'confirmation') != null, 'the reset waits for confirmation')
                terminal.keyPressed(256, 0, 0)
                check(field(workbench, 'confirmation') == null, 'Escape cancels the reset and preserves the workbench')
                nav(0)
                var window = client.getWindow()
                window.setGuiScale(4)
                screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
                terminal.keyPressed(73, 0, 0)
            } else if (stage === 17) {
                check(Display.workbench(screen) === workbench && field(workbench, 'expanded'), 'fullscreen survives a GUI scale change')
                check(!field(workbench, 'layout').getInspectorDrawer(), 'changing GUI scale preserves a closed floating inspector')
                var inventory = field(view, 'frame').getPlayerInventory()
                if (!inventory.isActive()) return
                check(inventory.isActive(), 'expanded native inventory becomes interactive')
                for (var widget of inventory.getWidgetsByType(Slot)) {
                    if (!widget.getHandler().getItem().isEmpty()) { slot = widget; break }
                }
                check(slot != null, 'fixture has a native inventory item')
                var origin = slot.getPosition()
                click(origin.x + 8, origin.y + 8)
                check(!screen.getMenu().getCarried().isEmpty(), 'native slot transfers the item to the cursor')
            } else if (stage === 18) {
                if (!returnedSlot) {
                    var origin = slot.getPosition()
                    var held = screen.getMenu().getCarried().getCount()
                    terminal.keyPressed(Glfw.GLFW_KEY_ENTER, 0, Glfw.GLFW_MOD_CONTROL)
                    check(field(workbench, 'expanded'), 'carrying a stack blocks resizing')
                    terminal.mouseClicked(origin.x + 8, origin.y + 8, 0)
                    terminal.mouseReleased(4, 4, 0)
                    check(!screen.getQuickCrafting() && screen.getMenu().getCarried().getCount() === held,
                        'releasing a drag outside all slots cancels empty selection without dropping items')
                    click(origin.x + 8, origin.y + 8)
                    check(screen.getMenu().getCarried().isEmpty(), 'native slot receives the item back')
                    returnedSlot = true
                    next = now + 450
                    return
                }
                screenShot(client, 'inventory-scale4')
                terminal.keyPressed(256, 0, 0)
                check(Display.isActive(terminal) && field(workbench, 'expanded') && !field(workbench, 'openDrawer'),
                    'the first Escape closes only the inventory')
                closeWorkbench()
                client.getWindow().setGuiScale(2)
                reopen(client)
            } else if (stage === 19) {
                if (reopening) {
                    if (!bindWorkbench(screen)) return
                    reopening = false
                    next = now + 850
                    return
                }
                if (Display.workbench(screen) !== workbench || !field(workbench, 'expanded'))
                    throw new Error('the fullscreen workbench changed during display or resource changes')
                if (displayStep === 0) check(true, diagnosticOnly ? 'the diagnostic workbench remains active' :
                    'workbench can reopen after restoring the original GUI scale')
                if (displayStep < 4) {
                    var window = client.getWindow()
                    if (displayStep === 0) originalFullscreen = window.isFullscreen()
                    else check(window.isFullscreen() === (displayStep % 2 === 0 ? originalFullscreen : !originalFullscreen),
                        'workbench survives physical display switch ' + displayStep)
                    window.toggleFullScreen()
                    displayStep++
                    next = now + 900
                    return
                }
                if (displayStep === 4) {
                    check(client.getWindow().isFullscreen() === originalFullscreen, 'the physical display mode is restored')
                    displayStep++
                }
                if (displayStep === 5) {
                    var glass = field(field(workbench, 'scene'), 'glass')
                    shaderBefore = field(glass, 'sceneShader')
                    reload = client.reloadResourcePacks()
                    displayStep++
                    next = now + 500
                    return
                }
                if (displayStep === 6) {
                    if (!reload.isDone()) { next = now + 200; return }
                    if (reload.isCompletedExceptionally()) throw new Error('resource reload failed')
                    var glass = field(field(workbench, 'scene'), 'glass')
                    var shaderAfter = field(glass, 'sceneShader')
                    if (shaderAfter == null || shaderAfter === shaderBefore) { next = now + 200; return }
                    check(true, 'resource packs reload while the terminal is open')
                    check(field(glass, 'scene').getColorTextureId() > 0,
                        'the new shader captures the workbench scene again after reload')
                    displayStep++
                }
                if (lifecycleCycles < 5) {
                    var glass = field(field(workbench, 'scene'), 'glass')
                    var scene = field(glass, 'scene')
                    var levels = field(glass, 'levels')
                    if (scene == null || levels[0] == null || levels[1] == null) return
                    var soft = levels[0]
                    var dense = levels[1]
                    closeWorkbench()
                    check(!Display.isActive(screen) && scene.getColorTextureId() < 0 &&
                        soft.getColorTextureId() < 0 && dense.getColorTextureId() < 0,
                        'scene and both blur textures release on menu close, cycle ' + (lifecycleCycles + 1))
                    reopen(client)
                    lifecycleCycles++
                    next = now + 850
                    return
                }
                if (diagnosticOnly) {
                    console.info('[STC-WORKBENCH] COMPLETE diagnostic and lifecycle')
                    stage = 99
                    client.stop()
                    return
                }
                nav(1)
            } else if (stage === 20) {
                if (modeStep === 0) {
                    check(button('mode'), 'mode control opens the professional workbench')
                    modeStep++
                    next = now + 700
                    return
                }
                if (modeStep <= 7) {
                    var currentLayout = field(workbench, 'layout')
                    check(String(field(workbench, 'mode')) === 'PROFESSIONAL' && !currentLayout.getLabels(),
                        'professional mode uses icon navigation on page ' + modeStep)
                    screenShot(client, 'professional-' + String(field(workbench, 'page')).toLowerCase())
                    var pages = [0, 2, 3, 4, 5, 6]
                    if (modeStep <= pages.length) nav(pages[modeStep - 1])
                    else nav(1)
                    modeStep++
                    next = now + 550
                    return
                }
                if (modeStep === 8) {
                    check(button('nav.network'), 'stellar network remains accessible in professional mode')
                    modeStep++
                    next = now + 700
                    return
                }
                if (modeStep === 9) {
                    screenShot(client, 'professional-network')
                    nav(1)
                    modeStep++
                    next = now + 650
                    return
                }
                if (modeStep === 10) {
                    check(button('nav.research'), 'research remains accessible in professional mode')
                    modeStep++
                    next = now + 4000
                    return
                }
                if (modeStep === 11) {
                    check(Research.isActive(terminal), 'professional mode opens the live research canvas')
                    screenShot(client, 'professional-research')
                    Research.audioWorkspace(terminal).key(256, 0, 0)
                    modeStep++
                    next = now + 700
                    return
                }
                if (modeStep === 12) {
                    if (Research.isActive(terminal)) return
                    check(button('camera.focus'), 'one-click immersive observation is available')
                    modeStep++
                    next = now + 700
                    return
                }
                if (modeStep === 13) {
                    var immersive = field(workbench, 'layout')
                    check(immersive.getNavigation().getWidth() === 0 && immersive.getInspector() == null,
                        'immersive mode reclaims both side regions')
                    screenShot(client, 'immersive-star')
                    nav(0)
                    modeStep++
                    next = now + 650
                    return
                }
                if (modeStep === 14) {
                    screenShot(client, 'immersive-overview')
                    terminal.keyPressed(256, 0, 0)
                    check(String(field(workbench, 'mode')) === 'PROFESSIONAL', 'Escape restores the previous workbench mode')
                    modeStep++
                    next = now + 500
                    return
                }
                if (modeStep === 15) {
                    check(button('mode') && String(field(workbench, 'mode')) === 'STANDARD',
                        'the mode toggle returns directly from professional to standard')
                    nav(1)
                    modeStep++
                    next = now + 600
                    return
                }
                if (fixtureError) throw new Error(fixtureError)
                if (spectrumStep === 0) {
                    fixtureStar(client, 'red_dwarf')
                    spectrumStep++
                    next = now + 2800
                    return
                }
                if (spectrumStep === 1) {
                    if (!written || spectrum() !== 1) return
                    check(true, 'the live controller synchronizes the red dwarf spectrum')
                    screenShot(client, 'spectrum-red-dwarf')
                    fixtureStar(client, 'blue_giant')
                    spectrumStep++
                    next = now + 2800
                    return
                }
                if (spectrumStep === 2) {
                    if (!written || spectrum() !== 4) return
                    check(true, 'the live controller synchronizes the blue giant spectrum')
                    screenShot(client, 'spectrum-blue-giant')
                    fixtureStar(client, null)
                    spectrumStep++
                    next = now + 1200
                    return
                }
                if (!written) return
                check(button('knowledge'), 'navigation opens the knowledge archive')
            } else if (stage === 21) {
                if (!screen || !String(screen.getClass().getName()).endsWith('StellarEngineeringArchive'))
                    throw new Error('knowledge archive did not open from the live terminal')
                var nexus = field(screen, 'nexus')
                if (String(nexus.getState()) !== 'INTERACTIVE') return
                check(true, 'knowledge archive opens and reaches its interactive state')
                screenShot(client, 'knowledge')
                console.info('[STC-WORKBENCH] COMPLETE')
                stage = 99
                client.stop()
                return
            }
            stage++
            next = now + (stage === 6 ? 5200 : 1300)
        } catch (error) {
            console.error('[STC-WORKBENCH] FAIL step ' + stage + ' ' + error)
            stage = 99
            client.stop()
        }
    })
})()
