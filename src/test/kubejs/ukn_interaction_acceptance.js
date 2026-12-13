// Author: dishanhai
// Forge client fixture. Run against separate copies of the same instance and save.
var interactionClient = Java.loadClass('net.minecraft.client.Minecraft')
var interactionCommands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var interactionScreenshot = Java.loadClass('net.minecraft.client.Screenshot')
var interactionConfig = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var interactionOpening = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$NexusOpening')
var interactionMotion = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeMotion')
var interactionGlfw = Java.loadClass('org.lwjgl.glfw.GLFW')
var interactionBoolean = Java.loadClass('java.lang.Boolean')
var interactionInteger = Java.loadClass('java.lang.Integer')
var interactionOld = interactionBoolean.getBoolean('gtsh.uknInteraction.old')
var interactionStage = 0
var interactionNext = 0
var interactionDeadline = 0
var interactionOrigin = null
var interactionReader = null
var interactionOriginalTarget = 0
var interactionCaptured = -1
var interactionPinned = false
var interactionShotFrame = -1
var interactionShots = {
    2: 'organization-wide',
    3: 'organization-search-wide',
    6: 'in-dossier-search-compact',
    7: 'archive-compact'
}

function interactionRead(owner, name) {
    var field = owner.getClass().getDeclaredField(name)
    field.setAccessible(true)
    return field.get(owner)
}

function interactionCheck(ok, description) {
    if (!ok) throw new Error(description)
    console.info('[UKN-INTERACTION] PASS ' + description)
}

function interactionPage(screen) { return String(interactionRead(screen, 'page').name()) }
function interactionNav(screen, ordinal) { return interactionRead(screen, 'nav').get(ordinal) }

function interactionClick(screen, widget) {
    var x = widget.getX() + widget.getWidth() / 2, y = widget.getY() + widget.getHeight() / 2
    screen.mouseClicked(x, y, 0)
    screen.mouseReleased(x, y, 0)
}

function interactionShot(client, name) {
    var window = client.getWindow()
    console.info('[UKN-INTERACTION] SHOT ' + name + ' ' + window.getWidth() + 'x' + window.getHeight() +
        ' scale=' + window.getGuiScale() + ' logical=' + client.screen.width + 'x' + client.screen.height)
    interactionScreenshot.grab(client.gameDirectory, name + '.png', client.getMainRenderTarget(), () => {})
}

function interactionResize(client, width, height, scale) {
    var window = client.getWindow()
    client.options.guiScale().set(interactionInteger.valueOf(String(scale)))
    window.setWindowed(width, height)
    interactionGlfw.glfwSetWindowSize(window.getWindow(), width, height)
    window.setWidth(width)
    window.setHeight(height)
    client.resizeDisplay()
    window.setGuiScale(scale)
    if (client.screen) client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}

function interactionTraverse(screen, back) {
    var method = screen.getClass().getDeclaredMethod('traverseReads', interactionBoolean.TYPE)
    method.setAccessible(true)
    return method.invoke(screen, back ? interactionBoolean.TRUE : interactionBoolean.FALSE)
}

ClientEvents.tick(() => {
    var client = interactionClient.getInstance(), screen = client.screen, now = Date.now()
    if (!client.player || interactionStage === 99) return
    if (!interactionDeadline) {
        interactionDeadline = now + 45000
        interactionNext = now + 1400
    }
    if (now < interactionNext) return
    var delay = 400
    try {
        if (now > interactionDeadline) throw new Error('timeout')
        if (interactionStage === 0) {
            if (screen) screen.onClose()
            interactionResize(client, 2240, 1260, 2)
            interactionConfig.setNexusOpening(interactionOpening.OFF)
            interactionConfig.setKnowledgeMotion(interactionMotion.BALANCED)
            interactionCheck(interactionCommands.runCommand('ukn'), 'open standalone UKN')
        } else {
            var expectedScreen = interactionStage < 8 ? 'StellarEngineeringArchive' : 'KnowledgeGraphScreen'
            if (!screen || String(screen.getClass().getSimpleName()) !== expectedScreen) return
            if (interactionShots[interactionStage] && interactionCaptured !== interactionStage) {
                // Ticks can run back-to-back while the framebuffer still contains the previous screen
                // or the clear color from resizeDisplay. Require a new frame at the requested size.
                var frame = client.getFrameTimer().getLogEnd()
                if (interactionShotFrame < 0) {
                    interactionShotFrame = frame
                    interactionNext = now + 150
                    return
                }
                if (interactionShotFrame === frame) return
                interactionShotFrame = -1
                if (interactionStage === 6 || interactionStage === 7) {
                    var window = client.getWindow()
                    // Vanilla may reset the scale in its framebuffer callback, after the first resize.
                    if (!interactionPinned && window.getGuiScale() !== 3) {
                        interactionPinned = true
                        window.setGuiScale(3)
                        screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
                        interactionNext = now + 350
                        return
                    }
                    interactionCheck(window.getWidth() === 990 && window.getHeight() === 570 &&
                        window.getGuiScale() === 3 && screen.width === 330 && screen.height === 190,
                        'compact screenshot matches the 330x190 viewport')
                    if (interactionStage === 6 && !interactionOld) {
                        var focused = interactionRead(screen, 'commandInput')
                        interactionCheck(focused === screen.getFocused() && String(focused.getValue()) === 'R',
                            'query and focus survive the final framebuffer callback')
                    }
                }
                interactionShot(client, interactionShots[interactionStage])
                interactionCaptured = interactionStage
                interactionNext = now + 250
                return
            }
            if (interactionStage === 1) {
                interactionCheck(interactionPage(screen) === 'HOME', 'Home is the standalone entry')
                interactionCheck(Number(interactionRead(screen, 'railWidth')) > 0, 'wide layout has navigation rail')
                interactionOriginalTarget = Number(interactionRead(screen, 'indicator').target())
                interactionClick(screen, interactionNav(screen, 1))
                interactionCheck(interactionPage(screen) === 'GROUP', 'open Organization')
                interactionCheck(!screen.mouseReleased(4, 4, 0), 'unpaired release does not activate a widget')
            } else if (interactionStage === 2) {
                var expectedTarget = interactionOld ? interactionOriginalTarget : interactionNav(screen, 1).getY()
                interactionCheck(Number(interactionRead(screen, 'indicator').target()) === expectedTarget,
                    interactionOld ? 'baseline rail indicator uses the horizontal coordinate' : 'rail indicator follows the row position')
                interactionReader = interactionRead(screen, 'main')
                var children = screen.children()
                for (var child of children) {
                    if (String(child.getClass().getSimpleName()) === 'ArchiveButton' &&
                        String(interactionRead(child, 'icon')) === 'ukn_search') interactionOrigin = child
                }
                interactionCheck(interactionOrigin !== null, 'find global search action on Organization')
                interactionClick(screen, interactionOrigin)
                interactionCheck(interactionRead(screen, 'commandSearch'), 'open global search')
                interactionCheck(interactionPage(screen) === (interactionOld ? 'KNOWLEDGE' : 'GROUP'),
                    interactionOld ? 'reproduced navigation jumping to Archives under search' : 'modal keeps Organization active')
                if (!interactionOld) interactionCheck(screen.children().contains(interactionReader),
                    'Organization reader stays mounted beneath search')
            } else if (interactionStage === 3) {
                if (!interactionOld) {
                    var offset = interactionReader.getOffset()
                    screen.mouseScrolled(interactionReader.getX() + 4, interactionReader.getY() + 6, -4)
                    interactionCheck(interactionReader.getOffset() === offset, 'modal consumes background wheel')
                }
                interactionCheck(screen.keyPressed(256, 0, 0) && !interactionRead(screen, 'commandSearch'),
                    'Escape closes search')
                interactionCheck(interactionPage(screen) === 'GROUP', 'search cancellation returns to Organization')
                if (!interactionOld) interactionCheck(screen.getFocused() === interactionOrigin,
                    'modal restores the exact search trigger')
                interactionCheck(interactionTraverse(screen, true) && interactionPage(screen) === 'HOME',
                    'cancelled search does not add a Back entry')
                interactionCheck(interactionTraverse(screen, false) && interactionPage(screen) === 'GROUP',
                    'Forward restores Organization')
                if (!interactionOld) {
                    interactionOrigin = screen.getFocused()
                    interactionClick(screen, interactionOrigin)
                    interactionCheck(interactionRead(screen, 'commandSearch'), 'reopen global search')
                    interactionClick(screen, interactionRead(screen, 'commandClose'))
                    interactionCheck(!interactionRead(screen, 'commandSearch') && screen.getFocused() === interactionOrigin,
                        'clicking the modal close button restores the trigger')
                    interactionClick(screen, interactionOrigin)
                    for (var character of '#products') screen.charTyped(character, 0)
                    interactionCheck(screen.keyPressed(257, 0, 0) && interactionPage(screen) === 'PRODUCTS',
                        'Enter opens the first product found in global search')
                    interactionCheck(interactionTraverse(screen, true) && interactionPage(screen) === 'GROUP',
                        'Back from a search result restores the source workspace')
                }
            } else if (interactionStage === 4) {
                interactionResize(client, 960, 540, 3)
                interactionConfig.setKnowledgeMotion(interactionMotion.OFF)
                interactionCheck(interactionCommands.runCommand('ukn gt_shanhai:worldview_index#overview'),
                    'open compact public deep link')
            } else if (interactionStage === 5) {
                if (interactionPage(screen) !== 'KNOWLEDGE') return
                interactionCheck(Number(interactionRead(screen, 'railWidth')) === 0, 'compact layout collapses the navigation rail')
                interactionCheck(screen.keyPressed(70, 0, 2), 'Ctrl+F opens archive-scoped search')
                interactionCheck(String(interactionRead(screen, 'searchDocument')) === 'gt_shanhai:worldview_index',
                    'scoped search retains the archive identity')
                var input = interactionRead(screen, interactionOld ? 'search' : 'commandInput')
                interactionCheck(screen.getFocused() === input, 'search input receives focus')
                screen.charTyped('R', 0)
                interactionResize(client, 990, 570, 3)
                var resized = interactionRead(screen, interactionOld ? 'search' : 'commandInput')
                var preserved = String(resized.getValue()) === 'R' && resized === screen.getFocused()
                interactionCheck(interactionOld ? !preserved : preserved,
                    interactionOld ? 'baseline resize loses search query or focus' : 'resizing preserves query and focus')
            } else if (interactionStage === 6) {
                interactionCheck(screen.keyPressed(256, 0, 0) && !interactionRead(screen, 'commandSearch'),
                    'Escape dismisses compact search')
                interactionCheck(String(interactionRead(screen, 'readingEntry')) === 'gt_shanhai:worldview_index#overview',
                    'archive preserves the deep link')
            } else if (interactionStage === 7) {
                interactionResize(client, 1440, 900, 2)
                interactionCheck(interactionCommands.runCommand('ukn gt_shanhai:worldview_index#worldline_map'),
                    'open the worldview graph from its archive deep link')
            } else if (interactionStage === 8) {
                var map = interactionRead(screen, 'mapArea')
                if (map == null) return
                var camera = interactionRead(screen, 'state').getCamera()
                var before = camera.pose()
                var x = map.left() + 5, y = map.top() + 5
                screen.mouseScrolled(x, y, 1)
                if (!interactionOld) interactionCheck(camera.requestedScale() === before.scale(),
                    'minimap wheel stays above graph zoom')
                screen.mouseClicked(x, y, 0)
                screen.mouseDragged(x + 5, y + 2, 0, 5, 2)
                interactionCheck(camera.pose().x() !== before.x() || camera.pose().y() !== before.y(),
                    'minimap drag moves the graph camera')
                screen.keyPressed(256, 0, 0)
                if (!interactionOld) {
                    interactionCheck(client.screen === screen && !interactionRead(screen, 'draggingMap'),
                        'Escape cancels minimap drag and keeps the graph open')
                    interactionCheck(camera.pose().x() === before.x() && camera.pose().y() === before.y(),
                        'Escape restores the original graph camera')
                    interactionShot(client, 'graph-minimap-restored')
                }
                if (interactionOld) {
                    console.info('[UKN-INTERACTION] COMPLETE')
                    interactionStage = 99
                    client.stop()
                    return
                }
            } else {
                console.info('[UKN-INTERACTION] COMPLETE')
                interactionStage = 99
                client.stop()
                return
            }
        }
        interactionStage++
        interactionNext = now + delay
    } catch (error) {
        console.error('[UKN-INTERACTION] FAIL stage ' + interactionStage + ' ' + error)
        interactionStage = 99
        client.stop()
    }
})
