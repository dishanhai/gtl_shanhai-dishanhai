// Install only in a disposable Forge client fixture launched into a local test world.
var phaseReloadOnly = false // Enable on the second launch to check saved zoom and retry resource reload.
var PhaseMc = Java.loadClass('net.minecraft.client.Minecraft')
var PhaseCommands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var PhaseShot = Java.loadClass('net.minecraft.client.Screenshot')
var PhaseGlfw = Java.loadClass('org.lwjgl.glfw.GLFW')
var PhaseConfig = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var PhaseEffect = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ArchiveEffect')
var PhaseLayout = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeLayout')
var PhaseInventory = Java.loadClass('net.minecraft.client.gui.screens.inventory.InventoryScreen')
var PhaseRegistry = Java.loadClass('net.minecraftforge.registries.ForgeRegistries')
var PhaseResource = Java.loadClass('net.minecraft.resources.ResourceLocation')
var PhaseStack = Java.loadClass('net.minecraft.world.item.ItemStack')
var PhaseContext = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.KnowledgeAccessContextManager')
var PhaseHints = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.KnowledgeHints')
var PhaseAccess = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess')
var PhaseKey = Java.loadClass('net.minecraft.client.KeyMapping')
var PhaseKeys = Java.loadClass('com.mojang.blaze3d.platform.InputConstants$Type')
var PhaseKeyModifier = Java.loadClass('net.minecraftforge.client.settings.KeyModifier')
var PhaseForge = Java.loadClass('net.minecraftforge.common.MinecraftForge')
var PhaseForgeKey = Java.loadClass('net.minecraftforge.client.event.InputEvent$Key')
var PhaseLong = Java.loadClass('java.lang.Long')
var PhaseDouble = Java.loadClass('java.lang.Double')

var phaseSizes = [[1280, 720, 2], [1920, 1080, 3], [2560, 1440, 3], [2560, 1600, 4],
    [3840, 2160, 4], [2560, 1080, 2], [870, 560, 2]]
var phaseStage = 0, phaseAt = 0, phaseFrame = 0, phaseEntry = null
var phaseOriginalReduced = false
var phaseInventory = null, phaseWorldHit = null
var phaseReload = null, phaseReloadUntil = 0, phaseModelZoom = 1

function phaseCheck(value, detail) {
    if (!value) throw new Error(detail)
    console.info('[UKN-P2] PASS ' + detail)
}
function phaseField(object, name) {
    var field = object.getClass().getDeclaredField(name)
    field.setAccessible(true)
    return field.get(object)
}
function phaseKind(screen, name) {
    return screen != null && String(screen.getClass().getName()).endsWith(name)
}
function phasePointer(client) {
    return !client.mouseHandler.isMouseGrabbed() &&
        PhaseGlfw.glfwGetInputMode(client.getWindow().getWindow(), 208897) === 212993
}
function phaseShot(client, label) {
    PhaseShot.grab(client.gameDirectory, 'ukn-p2-' + label + '.png', client.getMainRenderTarget(), () => {})
}
function phaseResize(client, spec) {
    var window = client.getWindow()
    // Windows clamps decorated windows near the desktop height. Test a borderless framebuffer.
    PhaseGlfw.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
    window.setWindowed(spec[0], spec[1])
    if (window.getWidth() !== spec[0] || window.getHeight() !== spec[1]) {
        PhaseGlfw.glfwSetWindowSize(window.getWindow(), spec[0], spec[1])
    }
    client.resizeDisplay()
    // Rhino boxes script numbers as Double. Update the window directly instead of OptionInstance<Integer>.
    window.setGuiScale(spec[2])
    if (client.screen) client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}
function phaseFrames(client, label) {
    var timer = client.getFrameTimer()
    var values = timer.getLog()
    var end = timer.getLogEnd()
    var samples = []
    for (var i = 1; i <= 100; i++) {
        var ms = Number(values[(end + values.length - i) % values.length]) / 1e6
        if (ms > 0) samples.push(ms)
    }
    samples.sort((a, b) => a - b)
    var pct = p => samples[Math.ceil(samples.length * p) - 1]
    console.info('[UKN-P2] FRAME ' + label + ' n=' + samples.length + ' p95=' + pct(.95) + ' p99=' + pct(.99))
}
function phaseOpenView(screen, needle) {
    var pane = phaseField(screen, 'main')
    var blocks = phaseField(pane, 'blocks')
    for (var block of blocks) {
        for (var action of phaseField(block, 'actions')) {
            if (!String(phaseField(action, 'label').getString()).includes(needle)) continue
            phaseField(action, 'run').invoke()
            return true
        }
    }
    return false
}
function phaseButton(screen, suffix) {
    for (var widget of screen.children()) {
        var msg = widget.getMessage && widget.getMessage()
        var key = msg && msg.getContents().getKey && msg.getContents().getKey()
        if (!key || !String(key).endsWith(suffix)) continue
        var x = widget.getX() + widget.getWidth() / 2
        var y = widget.getY() + widget.getHeight() / 2
        screen.mouseClicked(x, y, 0)
        screen.mouseReleased(x, y, 0)
        return true
    }
    return false
}

function phaseSidebars(screen) {
    var handles = []
    for (var handle of phaseField(screen, 'dividers').values()) handles.push(Number(handle))
    phaseCheck(handles.length === 2, 'reading workspace shows both sidebars where they fit')
    var y = phaseField(screen, 'main').getY() + 24
    var left = phaseField(screen, 'index').getWidth()
    var right = phaseField(screen, 'contents').getWidth()
    screen.mouseClicked(handles[1], y, 0)
    screen.mouseDragged(handles[1] - 20, y, 0, -20, 0)
    phaseCheck(screen.keyPressed(256, 0, 0) && phaseField(screen, 'contents').getWidth() === right, 'Esc cancels inspector drag')
    screen.mouseClicked(handles[0], y, 0)
    screen.mouseDragged(handles[0] + 20, y, 0, 20, 0)
    screen.mouseReleased(handles[0] + 20, y, 0)
    phaseCheck(phaseField(screen, 'index').getWidth() > left, 'navigation divider persists released width')
}

function phaseAim(client) {
    var server = client.getSingleplayerServer()
    server.execute(() => {
        var commands = server.getCommands()
        var source = server.createCommandSourceStack()
        commands.performPrefixedCommand(source, 'execute as @a at @s run tp @s ~ ~ ~ 0 0')
        commands.performPrefixedCommand(source, 'execute at @a run setblock ~ ~1 ~2 gt_shanhai:star_lifter_beam')
    })
}
function phaseSlot(client, column) {
    var w = client.getWindow()
    var x = phaseInventory.getGuiLeft() + 16 + 18 * column
    var y = phaseInventory.getGuiTop() + (phaseKind(phaseInventory, 'CreativeModeInventoryScreen') ? 119 : 150)
    var px = x * w.getScreenWidth() / w.getGuiScaledWidth()
    var py = y * w.getScreenHeight() / w.getGuiScaledHeight()
    if (PhaseGlfw.glfwGetWindowAttrib(w.getWindow(), 131073) === 1) PhaseGlfw.glfwSetCursorPos(w.getWindow(), px, py)
    var move = client.mouseHandler.getClass().getDeclaredMethod('m_91561_', PhaseLong.TYPE, PhaseDouble.TYPE, PhaseDouble.TYPE)
    move.setAccessible(true)
    move.invoke(client.mouseHandler, PhaseLong.valueOf(String(w.getWindow())), PhaseDouble.valueOf(px), PhaseDouble.valueOf(py))
}
function phaseHold(action) {
    PhaseForge.EVENT_BUS.post(new PhaseForgeKey(68, 32, action, 0))
}

ClientEvents.tick(() => {
    var client = PhaseMc.getInstance()
    if (!client.player || phaseStage === 99) return
    var now = Date.now()
    if (!phaseAt) phaseAt = now + 3000
    if (now < phaseAt) return
    var s = client.screen
    var w = client.getWindow()
    var delay = 2000
    try {
        if (phaseStage === 0) {
            if (s != null) s.onClose()
            if (phaseReloadOnly) {
                phaseCheck(PhaseConfig.knowledgeGraphZooms().size() > 0, 'guide zoom loads after restarting Forge')
                phaseCheck(Number(PhaseConfig.knowledgeModelZoom()) > 1, 'model zoom loads after restarting Forge')
                phaseCheck(PhaseCommands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling'), 'open coupling before hot reload')
                phaseStage = 26
                phaseAt = now + delay
                return
            }
            PhaseConfig.setKnowledgeLayout(PhaseLayout.STANDARD)
            PhaseConfig.setKnowledgePane(PhaseLayout.STANDARD, false, 0)
            PhaseConfig.setKnowledgePane(PhaseLayout.STANDARD, true, 0)
            PhaseConfig.setKnowledgeUiScale(100)
            PhaseConfig.setKnowledgeTextScale(100)
            PhaseConfig.setKnowledgeReadingZoom(100)
            PhaseConfig.setKnowledgeCompact(false)
            PhaseConfig.setKnowledgeContents(true)
            PhaseConfig.knowledgeModelZoom(1)
            phaseOriginalReduced = PhaseEffect.REDUCED.enabled()
            if (phaseOriginalReduced) PhaseEffect.REDUCED.toggle()
            phaseResize(client, phaseSizes[0])
            PhaseGlfw.glfwFocusWindow(w.getWindow())
            phaseCheck(PhaseCommands.runCommand('ukn'), '/ukn accepted')
        } else if (phaseStage <= phaseSizes.length) {
            phaseCheck(phaseKind(s, 'StellarEngineeringArchive') && phasePointer(client), 'native cursor in archive')
            var current = phaseSizes[phaseStage - 1]
            var observed = w.getWidth() + 'x' + w.getHeight()
            var requested = current[0] + 'x' + current[1]
            console.info('[UKN-P2] VIEW requested=' + requested + ' actual=' + observed + ' gui=' + w.getGuiScale())
            var label = requested + '-actual-' + observed + '-' + w.getGuiScale()
            phaseShot(client, label)
            if (phaseStage === 2) {
                phaseFrames(client, label)
                phaseSidebars(s)
            }
            if (phaseStage < phaseSizes.length) phaseResize(client, phaseSizes[phaseStage])
        } else if (phaseStage === 8) {
            phaseResize(client, phaseSizes[1])
            PhaseConfig.setKnowledgeUiScale(120)
            PhaseConfig.setKnowledgeTextScale(115)
            PhaseConfig.setKnowledgeReadingZoom(120)
            s.onClose()
            phaseCheck(client.screen == null && client.mouseHandler.isMouseGrabbed(), 'archive restores native world capture')
            phaseCheck(PhaseCommands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling'), 'open coupling document')
        } else if (phaseStage === 9) {
            phaseCheck(phaseKind(s, 'StellarEngineeringArchive'), 'coupling document open')
            phaseShot(client, 'coupling-inline')
            phaseEntry = s
            phaseCheck(phaseOpenView(s, '全屏'), 'embedded vector opens full screen')
        } else if (phaseStage === 10) {
            phaseCheck(phaseKind(s, 'GuideSvgScreen') && phasePointer(client), 'vector view preserves native cursor')
            phaseCheck(phaseField(s, 'drawing') != null, 'native vector geometry compiled')
            phaseFrame = Number(phaseField(s, 'time'))
            phaseShot(client, 'coupling-vector-a')
        } else if (phaseStage === 11) {
            phaseCheck(Number(phaseField(s, 'time')) > phaseFrame, 'SVG timeline advanced')
            phaseShot(client, 'coupling-vector-b')
            var x = w.getGuiScaledWidth() / 2
            var y = (w.getGuiScaledHeight() - 38) / 2
            phaseCheck(s.hoveredKnowledge(x, y) != null && s.hoveredKnowledge(14, 24) == null,
                'coupling hit uses painted geometry')
            s.mouseScrolled(x, y, 2)
            s.mouseClicked(x, y, 0)
            s.mouseReleased(x, y, 0)
            var state = phaseField(s, 'state')
            phaseCheck(Number(state.getZoom()) > 1 && String(state.getSelected()) === 'magnetic-coupling', 'zoom and selection')
            phaseFrames(client, 'coupling-vector')
            PhaseEffect.REDUCED.toggle()
            phaseFrame = Number(phaseField(s, 'time'))
        } else if (phaseStage === 12) {
            phaseCheck(Number(phaseField(s, 'time')) === phaseFrame, 'reduced motion freezes the live timeline')
            phaseCheck(phaseButton(s, 'vector.step'), 'single-step remains available in reduced motion')
        } else if (phaseStage === 13) {
            phaseCheck(Number(phaseField(s, 'time')) > phaseFrame, 'single-step advances one reduced-motion frame')
            PhaseEffect.REDUCED.toggle()
            s.onClose()
            phaseCheck(client.screen === phaseEntry && phasePointer(client), 'SVG back restores the same archive')
        } else if (phaseStage === 14) {
            phaseCheck(phaseOpenView(s, '全屏'), 'open the same vector again')
            phaseCheck(Number(phaseField(client.screen, 'state').getZoom()) > 1, 'vector zoom survives reopening')
            client.screen.onClose()
            client.screen.onClose()
            phaseCheck(PhaseCommands.runCommand('ukn gt_shanhai:star_lifter#stellar_knowledge'), 'mind-map deep link')
        } else if (phaseStage === 15) {
            phaseCheck(phaseKind(s, 'KnowledgeGraphScreen') && s.keyPressed(70, 0, 0), 'graph enters full screen')
            s.mouseScrolled(w.getGuiScaledWidth() / 2, w.getGuiScaledHeight() / 2, 2)
            phaseShot(client, 'mindmap')
            phaseCheck(s.keyPressed(256, 0, 0) && client.screen === s && phasePointer(client), 'graph restores its viewport')
            s.onClose()
            phaseCheck(PhaseConfig.knowledgeGraphZooms().size() > 0, 'guide zoom persists when the graph closes')
            client.screen.onClose()
            phaseCheck(PhaseCommands.runCommand('ukn'), 'archive can be reopened')
        } else if (phaseStage === 16) {
            phaseField(s, 'search').setValue('#graph')
            phaseCheck(String(phaseField(s, 'commandSearch')) === 'true', 'header search reveals the command panel')
        } else if (phaseStage === 17) {
            var guide = phaseField(s, 'guide')
            phaseCheck(phaseField(guide, 'results').size() > 0, 'type filter returns indexed diagrams')
            phaseShot(client, 'search')
            phaseCheck(s.keyPressed(256, 0, 0) && String(phaseField(s, 'commandSearch')) === 'false', 'Esc restores the archive from search')
            phaseCheck(phaseButton(s, 'archive.products'), 'product workspace opens')
            phaseCheck(s.keyPressed(70, 0, 0), '3D projection enters full screen')
            phaseModelZoom = Number(PhaseConfig.knowledgeModelZoom())
            s.mouseScrolled(w.getGuiScaledWidth() / 2, w.getGuiScaledHeight() / 2, 2)
        } else if (phaseStage === 18) {
            phaseShot(client, 'model')
            phaseCheck(Number(PhaseConfig.knowledgeModelZoom()) > phaseModelZoom, '3D model saves its independent zoom')
            phaseCheck(s.keyPressed(256, 0, 0) && client.screen === s && phasePointer(client), 'model exit preserves archive and cursor')
            s.onClose()
            phaseAim(client)
        } else if (phaseStage === 19) {
            var world = PhaseContext.INSTANCE.resolveCurrent()
            phaseCheck(world != null && world.getIndexes().size() > 0 && world.getScreen() == null, 'crosshair resolves registered world knowledge')
            phaseWorldHit = client.hitResult
            phaseCheck(PhaseHints.jadeLine(phaseWorldHit) != null, 'world target supplies the Jade entry')
            client.player.getInventory().setItem(0, new PhaseStack(PhaseRegistry.ITEMS.getValue(new PhaseResource('gt_shanhai:star_lifter'))))
            client.player.getInventory().setItem(1, new PhaseStack(PhaseRegistry.ITEMS.getValue(new PhaseResource('minecraft:stick'))))
            client.setScreen(new PhaseInventory(client.player))
            phaseInventory = client.screen
            phaseSlot(client, 1)
        } else if (phaseStage === 20) {
            client.hitResult = phaseWorldHit
            var background = PhaseContext.INSTANCE.resolveCurrent()
            phaseCheck(background == null || background.getScreen() === phaseInventory && background.getIndexes().isEmpty(),
                'inventory blocks stale crosshair context')
            phaseCheck(PhaseHints.jadeLine(phaseWorldHit) == null, 'inventory suppresses the world Jade row')
            phaseSlot(client, 0)
        } else if (phaseStage === 21) {
            var indexed = PhaseContext.INSTANCE.resolveCurrent()
            phaseCheck(indexed != null && indexed.getScreen() === phaseInventory && indexed.getIndexes().size() > 0,
                'inventory item provides its own knowledge indexes')
            PhaseAccess.INSTANCE.getGuiKey().setKeyModifierAndCode(PhaseKeyModifier.NONE, PhaseKeys.SCANCODE.getOrCreate(32))
            PhaseKey.resetMapping()
            phaseHold(1)
        } else if (phaseStage === 22) {
            if (phaseKind(s, 'KnowledgeSelector')) {
                phaseShot(client, 'index-selector')
                phaseCheck(s.keyPressed(49, 0, 0), 'player can choose a knowledge index')
            }
            phaseCheck(phaseKind(client.screen, 'StellarEngineeringArchive') && phasePointer(client),
                'inventory D hold opens the archive with native cursor')
            phaseHold(0)
            client.screen.onClose()
            phaseCheck(client.screen === phaseInventory, 'archive restores the original inventory')
            client.screen.onClose()
            client.keyboardHandler.keyPress(w.getWindow(), 68, 32, 1, 0)
        } else if (phaseStage === 23) {
            phaseCheck(client.screen == null && client.player.input.right, 'plain world D remains vanilla movement')
            client.keyboardHandler.keyPress(w.getWindow(), 68, 32, 0, 0)
            PhaseAccess.INSTANCE.getGuiKey().setToDefault()
            phaseReload = client.reloadResourcePacks()
            phaseReloadUntil = now + 90000
        } else if (phaseStage === 24) {
            if (!phaseReload.isDone() && now < phaseReloadUntil) {
                phaseAt = now + 500
                return
            }
            phaseCheck(phaseReload.isDone() && !phaseReload.isCompletedExceptionally(), 'client resource reload completes')
            if (phaseReloadOnly) {
                phaseCheck(phaseKind(s, 'GuideSvgScreen') && phaseField(s, 'drawing') != null,
                    'open SVG still has native vector geometry after hot reload')
                phaseShot(client, 'coupling-after-reload')
                s.onClose()
                client.screen.onClose()
            }
            phaseCheck(PhaseCommands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling'), 'archive reopens after resource reload')
        } else if (phaseStage === 25) {
            phaseCheck(phaseKind(s, 'StellarEngineeringArchive') && phasePointer(client), 'reloaded archive preserves native cursor')
            PhaseConfig.setKnowledgeUiScale(100)
            PhaseConfig.setKnowledgeTextScale(100)
            PhaseConfig.setKnowledgeReadingZoom(100)
            if (PhaseEffect.REDUCED.enabled() !== phaseOriginalReduced) PhaseEffect.REDUCED.toggle()
            console.info('[UKN-P2] COMPLETE')
            phaseStage = 99
            client.stop()
            return
        } else if (phaseStage === 26) {
            phaseCheck(phaseOpenView(s, '全屏'), 'open vector workspace before hot reload')
        } else if (phaseStage === 27) {
            phaseCheck(phaseKind(s, 'GuideSvgScreen') && phaseField(s, 'drawing') != null, 'native vector built before hot reload')
            phaseReload = client.reloadResourcePacks()
            phaseReloadUntil = now + 120000
            phaseStage = 24
            phaseAt = now + delay
            return
        }
        phaseStage++
        phaseAt = now + delay
    } catch (error) {
        console.error('[UKN-P2] FAIL stage=' + phaseStage + ' ' + error)
        phaseShot(client, 'failure-' + phaseStage)
        phaseStage = 99
        client.stop()
    }
})
