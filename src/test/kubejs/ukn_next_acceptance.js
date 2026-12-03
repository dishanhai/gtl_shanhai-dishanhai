// Author: dishanhai
// Run for both release JARs in isolated copies of the same Forge test world.
var nextMinecraft = Java.loadClass('net.minecraft.client.Minecraft')
var nextCommands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var nextScreenshot = Java.loadClass('net.minecraft.client.Screenshot')
var nextPerformance = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var nextGlfw = Java.loadClass('org.lwjgl.glfw.GLFW')
var nextBoolean = Java.loadClass('java.lang.Boolean')
var nextInteger = Java.loadClass('java.lang.Integer')
var nextBaseline = nextBoolean.getBoolean('gtsh.uknNext.baseline')
var nextFull = nextBoolean.getBoolean('gtsh.uknNext.fullOpening')
var nextStage = 0
var nextWait = 0
var nextOpened = 0
var nextFrameAt = 0
var nextFrameIndex = 0
var nextResizeAt = 0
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

function nextGo(screen, index) {
    var target = nextRead(screen, 'nav').get(index)
    var x = target.getX() + target.getWidth() / 2, y = target.getY() + target.getHeight() / 2
    screen.mouseClicked(x, y, 0)
    screen.mouseReleased(x, y, 0)
    nextCheck(String(nextRead(screen, 'page').name()) === nextPages[index], 'navigate to ' + nextPages[index])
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
            if (screen) screen.onClose()
            nextResize(client, 1440, 900, 2)
            if (nextFull) {
                var settings = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
                var opening = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$NexusOpening')
                settings.setNexusOpening(opening.FULL)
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
                console.info('[UKN-NEXT] COMPLETE')
                nextStage = 99
                client.stop()
                return
            }
            nextCheck(nextRead(screen, 'sync') == null, 'public archive without live machine data')
            nextCheck(String(nextRead(screen, 'readingEntry')) === nextDossier, 'preserve stable dossier and anchor')
            nextShot(client, 'archive-1440x900-gui2')
            nextPerformance.start()
            delay = 8500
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
            nextCheck(Number(nextRead(screen, 'railWidth')) === 0, 'compact layout collapses the navigation rail')
            nextCheck(screen.keyPressed(70, 0, 2), 'Ctrl+F opens dossier search')
            nextCheck(String(nextRead(screen, 'searchDocument')) === 'gt_shanhai:worldview_index',
                'Ctrl+F is scoped to the current dossier')
        } else if (nextStage === 11) {
            nextShot(client, 'in-dossier-search-960x540-gui3')
            nextCheck(screen.keyPressed(256, 0, 0) && !nextRead(screen, 'commandSearch'),
                'Escape dismisses the search layer')
            nextCheck(String(nextRead(screen, 'readingEntry')) === nextDossier, 'search cancellation restores the dossier')
            nextShot(client, 'archive-960x540-gui3')
        }
        if (nextStage === (nextBaseline ? 7 : 12)) {
            console.info('[UKN-NEXT] COMPLETE')
            nextStage = 99
            client.stop()
        } else {
            nextStage++
            nextWait = now + delay
        }
    } catch (error) {
        console.error('[UKN-NEXT] FAIL stage ' + nextStage + ' ' + error)
        nextStage = 99
        client.stop()
    }
})
