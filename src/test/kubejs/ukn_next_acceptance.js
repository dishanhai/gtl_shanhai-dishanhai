// Author: dishanhai
// Run for both release JARs in isolated copies of the same Forge test world.
var nextMinecraft = Java.loadClass('net.minecraft.client.Minecraft')
var nextCommands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var nextScreenshot = Java.loadClass('net.minecraft.client.Screenshot')
var nextPerformance = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var nextGlfw = Java.loadClass('org.lwjgl.glfw.GLFW')
var nextBoolean = Java.loadClass('java.lang.Boolean')
var nextInteger = Java.loadClass('java.lang.Integer')
var nextSettings = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var nextLayout = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeLayout')
var nextBaseline = nextBoolean.getBoolean('gtsh.uknNext.baseline')
var nextFull = nextBoolean.getBoolean('gtsh.uknNext.fullOpening')
var nextStage = 0
var nextWait = 0
var nextOpened = 0
var nextFrameAt = 0
var nextFrameIndex = 0
var nextResizeAt = 0
var nextWarm = false
var nextOriginal
var nextPages = ['KNOWLEDGE', 'GROUP', 'PRODUCTS', 'RECORDS', 'CIVILIZATION', 'HOME', 'PERSONAL']
var nextDossier = 'gt_shanhai:worldview_index#overview'

function nextRead(owner, name) {
    var member = owner.getClass().getDeclaredField(name)
    member.setAccessible(true)
    return member.get(owner)
}

function nextCheck(result, message) {
    if (!result) throw new Error(message)
    console.info('[UKN-NEXT] PASS ' + message)
}

function nextShot(client, name) {
    var window = client.getWindow()
    console.info('[UKN-NEXT] SHOT ' + name + ' ' + window.getWidth() + 'x' + window.getHeight() +
        ' gui=' + window.getGuiScale() + ' logical=' + window.getGuiScaledWidth() + 'x' + window.getGuiScaledHeight())
    nextScreenshot.grab(client.gameDirectory, name + '.png', client.getMainRenderTarget(), () => {})
}

function nextResize(client, width, height, scale) {
    var window = client.getWindow()
    client.options.guiScale().set(nextInteger.valueOf(String(scale)))
    nextGlfw.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
    window.setWindowed(width, height)
    nextGlfw.glfwSetWindowSize(window.getWindow(), width, height)
    window.setWidth(width)
    window.setHeight(height)
    client.resizeDisplay()
    window.setGuiScale(scale)
    if (client.screen) client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}

function nextClick(screen, target) {
    var x = target.getX() + target.getWidth() / 2, y = target.getY() + target.getHeight() / 2
    screen.mouseClicked(x, y, 0)
    screen.mouseReleased(x, y, 0)
}

function nextGo(screen, index) {
    nextClick(screen, nextRead(screen, 'nav').get(index))
    nextCheck(String(nextRead(screen, 'page').name()) === nextPages[index], 'navigate to ' + nextPages[index])
}

function nextTool(screen, icon) {
    for (var widget of screen.children()) {
        if (String(widget.getClass().getSimpleName()) !== 'ArchiveButton' || !widget.visible) continue
        var contents = widget.getMessage().getContents()
        if (String(nextRead(widget, 'icon')) === icon || contents.getKey && String(contents.getKey()).endsWith(icon))
            return widget
    }
    throw new Error('missing action ' + icon)
}

// The next GLFW framebuffer callback reapplies the vanilla minimum logical height.
// Exercise the stress viewport only after that callback, and assert what the screen actually received.
function nextCompact(client) {
    var window = client.getWindow()
    window.setGuiScale(3)
    client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}

function nextFinish(client, success) {
    nextStage = 99
    try {
        if (nextOriginal) {
            nextSettings.setNexusOpening(nextOriginal.opening)
            nextSettings.setKnowledgeLayout(nextOriginal.layout)
            nextSettings.setKnowledgeUiScale(nextOriginal.scale)
            nextSettings.setKnowledgeComparison(nextOriginal.comparison)
            client.options.guiScale().set(nextInteger.valueOf(String(nextOriginal.gui)))
        }
        if (success) console.info('[UKN-NEXT] COMPLETE')
    } finally {
        client.stop()
    }
}

function nextTraverse(screen, back) {
    var method = screen.getClass().getDeclaredMethod('traverseReads', nextBoolean.TYPE)
    method.setAccessible(true)
    return method.invoke(screen, back ? nextBoolean.TRUE : nextBoolean.FALSE)
}

ClientEvents.tick(() => {
    var client = nextMinecraft.getInstance(), now = Date.now(), screen = client.screen
    if (!client.player || nextStage === 99) return
    if (!nextWait) nextWait = now + 2500
    if (nextWait > now) return
    var delay = 550
    try {
        if (nextStage === 0) {
            nextOriginal = {
                opening: nextSettings.nexusOpening(), layout: nextSettings.knowledgeLayout(),
                scale: nextSettings.knowledgeUiScale(), comparison: nextSettings.knowledgeComparison(),
                gui: Number(client.options.guiScale().get())
            }
            if (screen) screen.onClose()
            nextResize(client, 1440, 900, 2)
            if (nextFull) {
                var opening = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$NexusOpening')
                nextSettings.setNexusOpening(opening.FULL)
                nextCheck(nextCommands.runCommand('ukn'), 'start the full wake-up at Home')
            } else nextCheck(nextCommands.runCommand('ukn ' + nextDossier), 'open dossier with a public deep link')
            nextOpened = now
            delay = nextBaseline ? 550 : 0
        } else if (nextStage === 1) {
            if (now - nextOpened > 20000) throw new Error('dossier timeout')
            if (!screen || String(screen.getClass().getSimpleName()) !== 'StellarEngineeringArchive') return
            var openingState = String(nextRead(nextRead(screen, 'nexus'), 'state').name())
            if (!nextBaseline && now >= nextFrameAt && nextFrameIndex < 12) {
                nextShot(client, 'opening-' + ('00' + nextFrameIndex).slice(-2))
                nextFrameIndex++
                nextFrameAt = now + 180
            }
            if (openingState !== 'INTERACTIVE') return
            if (nextFull) {
                nextCheck(String(nextRead(nextRead(screen, 'nexus'), 'access').name()) === 'FULL_ACCESS',
                    'full wake-up policy is active')
                nextCheck(nextFrameIndex >= 5 && String(nextRead(screen, 'page').name()) === 'HOME',
                    'full wake-up reaches Home over multiple rendered frames')
                nextFinish(client, true)
                return
            }
            if (!nextWarm) {
                nextWarm = true
                nextWait = now + 3500
                return
            }
            nextCheck(nextRead(screen, 'sync') == null, 'public archive without live machine data')
            nextCheck(String(nextRead(screen, 'readingEntry')) === nextDossier, 'preserve stable dossier and anchor')
            nextShot(client, 'archive-1440x900-gui2')
            nextPerformance.start()
            delay = 10000
        } else if (nextStage === 2) {
            for (var result of nextPerformance.report()) console.info('[UKN-NEXT] reading ' + result)
            nextPerformance.stop()
            nextGo(screen, 1)
        } else if (nextStage >= 3 && nextStage <= 6) {
            var index = nextStage - 2
            nextShot(client, nextPages[index].toLowerCase() + '-1440x900-gui2')
            if (index < 4) nextGo(screen, index + 1)
        } else if (nextStage === 7 && !nextBaseline) {
            nextCheck(nextTraverse(screen, true) && String(nextRead(screen, 'page').name()) === 'RECORDS',
                'Back restores the previous workspace')
            nextCheck(nextTraverse(screen, false) && String(nextRead(screen, 'page').name()) === 'CIVILIZATION',
                'Forward returns to civilization')
            nextCheck(nextCommands.runCommand('ukn'), 'open the standalone home entry')
            nextResizeAt = 0
        } else if (nextStage === 8) {
            if (String(nextRead(screen, 'page').name()) !== 'HOME') return
            if (nextResizeAt === 0) {
                nextResize(client, 2240, 1260, 2)
                nextResizeAt = now + 750
                return
            }
            if (now < nextResizeAt) return
            nextCheck(String(nextRead(screen, 'page').name()) === 'HOME', '/ukn opens Home')
            var wide = client.getWindow()
            console.info('[UKN-NEXT] wide ' + wide.getWidth() + 'x' + wide.getHeight() +
                ', logical ' + wide.getGuiScaledWidth() + 'x' + wide.getGuiScaledHeight())
            nextCheck(Number(nextRead(screen, 'railWidth')) > 0, 'wide layout uses the navigation rail')
            nextShot(client, 'home-wide')
            nextGo(screen, 6)
        } else if (nextStage === 9) {
            nextShot(client, 'personal-wide')
            nextCheck(nextCommands.runCommand('ukn ' + nextDossier), 'deep link bypasses Home')
            nextResize(client, 960, 540, 3)
        } else if (nextStage === 10) {
            nextCompact(client)
            nextCheck(Number(nextRead(screen, 'railWidth')) === 0, 'compact layout collapses the navigation rail')
            nextCheck(screen.keyPressed(70, 0, 2), 'Ctrl+F opens dossier search')
            nextCheck(String(nextRead(screen, 'searchDocument')) === 'gt_shanhai:worldview_index',
                'Ctrl+F is scoped to the current dossier')
            screen.charTyped('R', 0)
            delay = 1000
        } else if (nextStage === 11) {
            var window = client.getWindow()
            nextCheck(window.getGuiScaledWidth() === 320 && window.getGuiScaledHeight() === 180,
                'stress viewport is 320 by 180')
            nextShot(client, 'in-dossier-search-960x540-gui3')
            nextCheck(screen.keyPressed(256, 0, 0) && !nextRead(screen, 'commandSearch'),
                'Escape dismisses the search layer')
            nextCheck(String(nextRead(screen, 'readingEntry')) === nextDossier, 'search cancellation restores the dossier')
        } else if (nextStage === 12) {
            nextShot(client, 'archive-960x540-gui3')
            nextClick(screen, nextRead(screen, 'nav').get(0))
        } else if (nextStage === 13) {
            nextCheck(String(screen.getClass().getSimpleName()) === 'KnowledgeConnectionsScreen', 'open section menu')
            var choices = nextRead(screen, 'choices')
            nextCheck(choices.size() === 7, 'all seven sections fit without paging')
            nextShot(client, 'sections-compact')
            nextCheck(screen.getFocused() === choices.get(1), 'section menu focuses the current dossier section')
            nextCheck(screen.keyPressed(265, 0, 0) && screen.getFocused() === choices.get(0), 'Up selects Home')
            nextCheck(screen.keyPressed(257, 0, 0), 'Enter opens the highlighted section')
        } else if (nextStage === 14) {
            nextCheck(String(nextRead(screen, 'page').name()) === 'HOME', 'section menu returns to Home')
            nextShot(client, 'home-compact')
            nextSettings.setKnowledgeUiScale(150)
            nextCompact(client)
        } else if (nextStage === 15) {
            nextShot(client, 'home-compact-150')
            nextSettings.setKnowledgeLayout(nextLayout.SPLIT)
            nextSettings.setKnowledgeComparison('gt_shanhai:star_lifter')
            nextCheck(nextCommands.runCommand('ukn ' + nextDossier), 'open comparison at 150 percent')
        } else if (nextStage === 16) {
            nextShot(client, 'split-compact-150')
            var swap = nextTool(screen, 'navigation.show_comparison')
            var route = nextRead(screen, 'nav').get(0)
            nextCheck(route.getX() + route.getWidth() <= swap.getX(), 'route and swap controls do not overlap')
            nextClick(screen, swap)
            nextCheck(nextRead(screen, 'comparisonOnly'), 'show comparison on a narrow display')
        } else if (nextStage === 17) {
            nextShot(client, 'comparison-compact-150')
            nextCheck(screen.keyPressed(70, 0, 2) && String(nextRead(screen, 'searchDocument')) === 'gt_shanhai:star_lifter',
                'Ctrl+F searches the comparison dossier')
            screen.charTyped('R', 0)
            delay = 1000
        } else if (nextStage === 18) {
            nextShot(client, 'comparison-find-150')
            screen.keyPressed(256, 0, 0)
            nextCheck(screen.getFocused() === nextRead(screen, 'comparison'), 'restore focus to comparison')
            nextSettings.setKnowledgeUiScale(100)
            nextCompact(client)
            nextCheck(screen.keyPressed(269, 0, 0) && nextRead(screen, 'comparison').getProgress() >= .999,
                'End reaches the bottom of B')
            nextClick(screen, nextTool(screen, 'ukn_space'))
        } else if (nextStage === 19) {
            nextCheck(nextRead(screen, 'compactIndex') && !screen.children().contains(nextRead(screen, 'comparison')),
                'compact index replaces B')
            screen.keyPressed(256, 0, 0)
        } else if (nextStage === 20) {
            nextCheck(screen.getFocused() === nextRead(screen, 'comparison') &&
                nextRead(screen, 'comparison').getProgress() >= .999, 'index dismissal preserves B reading position')
            nextClick(screen, nextTool(screen, 'navigation.show_primary'))
            nextClick(screen, nextTool(screen, 'ukn_contents'))
        } else if (nextStage === 21) {
            nextShot(client, 'contents-compact')
            nextCheck(nextRead(screen, 'compactContents'), 'open the contents drawer')
            screen.keyPressed(256, 0, 0)
            nextCheck(!nextRead(screen, 'compactContents') && screen.getFocused() === nextRead(screen, 'main'),
                'Escape restores reading focus')
            nextResize(client, 1440, 900, 2)
        } else if (nextStage === 22) {
            nextShot(client, 'split-standard')
            nextCheck(screen.children().contains(nextRead(screen, 'main')) &&
                screen.children().contains(nextRead(screen, 'comparison')), 'both panes return when widened')
            screen.setFocused(nextRead(screen, 'comparison'))
            nextCheck(screen.keyPressed(70, 0, 2), 'open chapter search in the second pane')
        } else if (nextStage === 23) {
            var guide = nextRead(screen, 'guide')
            var hits = nextRead(guide, 'visibleHits')
            nextCheck(String(nextRead(guide, 'query')) === '' && hits.size() > 1, 'empty search lists chapters')
            nextShot(client, 'comparison-chapters')
            var second = hits.get(1)
            screen.keyPressed(264, 0, 0)
            screen.keyPressed(264, 0, 0)
            nextCheck(String(nextRead(guide, 'activeHit')) === String(nextRead(second, 'key')), 'Down selects second chapter')
            screen.keyPressed(257, 0, 0)
            var target = 'gt_shanhai:star_lifter#' + nextRead(nextRead(second, 'result'), 'anchor')
            nextCheck(!nextRead(screen, 'commandSearch') && String(nextRead(screen, 'comparisonEntry')) === target &&
                String(nextRead(screen, 'readingEntry')) === nextDossier, 'Enter navigates B without replacing A')
        } else if (nextStage === 24) {
            var secondary = nextRead(screen, 'comparison')
            screen.setFocused(secondary)
            screen.keyPressed(269, 0, 0)
            nextCheck(secondary.getOffset() > 0 && secondary.getProgress() >= .999, 'wide B is at the end')
            screen.setFocused(nextRead(screen, 'main'))
            nextResize(client, 960, 540, 3)
        } else if (nextStage === 25) {
            nextCompact(client)
            nextCheck(screen.children().contains(nextRead(screen, 'main')) &&
                !screen.children().contains(nextRead(screen, 'comparison')), 'resize hides the inactive pane')
            nextResize(client, 1440, 900, 2)
        } else if (nextStage === 26) {
            nextCheck(screen.children().contains(nextRead(screen, 'comparison')) &&
                nextRead(screen, 'comparison').getProgress() >= .999, 'restored B remains at the end after reflow')
            screen.setFocused(nextRead(screen, 'comparison'))
            nextResize(client, 960, 540, 3)
        } else if (nextStage === 27) {
            nextCompact(client)
            nextCheck(screen.keyPressed(70, 0, 2) && String(nextRead(screen, 'searchDocument')) === 'gt_shanhai:star_lifter',
                'open the B chapter list after narrowing again')
        } else if (nextStage === 28) {
            var results = nextRead(screen, 'commandResults')
            nextCheck(screen.keyPressed(264, 0, 0), 'highlight the first chapter')
            nextCheck(screen.mouseScrolled(results.getX() + 15, results.getY() + 15, -30), 'scroll past the highlighted chapter')
            delay = 1000
        } else if (nextStage === 29) {
            var list = nextRead(screen, 'commandResults')
            nextCheck(list.getOffset() > 40 && screen.getFocused() === nextRead(screen, 'commandInput'),
                'highlight is outside the viewport and input retains focus')
            nextShot(client, 'comparison-scrolled')
            nextCheck(screen.keyPressed(257, 0, 0) && nextRead(screen, 'commandSearch') && list.getOffset() < 20,
                'first Enter reveals the offscreen result without opening it')
        } else if (nextStage === 30) {
            nextShot(client, 'comparison-revealed')
            var first = nextRead(nextRead(screen, 'guide'), 'visibleHits').get(0)
            var entry = 'gt_shanhai:star_lifter#' + nextRead(nextRead(first, 'result'), 'anchor')
            nextCheck(screen.keyPressed(257, 0, 0) && !nextRead(screen, 'commandSearch') &&
                String(nextRead(screen, 'comparisonEntry')) === entry && String(nextRead(screen, 'readingEntry')) === nextDossier,
                'second Enter opens the visible result in B')
        }
        if (nextStage === (nextBaseline ? 7 : 30)) {
            nextFinish(client, true)
        } else {
            nextStage++
            nextWait = now + delay
        }
    } catch (error) {
        console.error('[UKN-NEXT] FAIL stage ' + nextStage + ' ' + error)
        nextFinish(client, false)
    }
})
