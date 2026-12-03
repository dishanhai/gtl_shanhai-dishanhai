// Author: dishanhai
// Run in the disposable Forge engineering world used by guixu_memorial_acceptance.js.
var Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
var Pos = Java.loadClass('net.minecraft.core.BlockPos')
var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
var Face = Java.loadClass('net.minecraft.core.Direction')
var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
var Forge = Java.loadClass('net.minecraftforge.client.ForgeHooksClient')
var Identities = Java.loadClass('java.util.IdentityHashMap')
var Collections = Java.loadClass('java.util.Collections')
var Snapshot = Java.loadClass('com.dishanhai.gt_shanhai.common.culture.GuixuMemorial$Snapshot')
var ArchiveState = Java.loadClass('com.dishanhai.gt_shanhai.common.culture.GuixuMemorial$State')
var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var Opt = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$NexusOpening')
var site = new Pos(1313, 190, 1129)
var clickSite = new Hit(new Vec(1314, 190.5, 1129.5), Face.EAST, site, false)
var baseline = false
var stage = 0, due = 0, deadline = 0, menu, shell, page, sample = [], lastFrames = []
var machinePage

function verify(ok, description) {
    if (!ok) throw new Error(description)
    console.info('[GUIXU-DUAL] PASS ' + description)
}

function same(first, second) {
    var identity = new Identities()
    identity.put(first, true)
    return identity.containsKey(second)
}

function click(screen, x, y) {
    screen.mouseClicked(x, y, 0)
    screen.mouseReleased(x, y, 0)
}

function tab(i) {
    click(menu, shell.getPositionX() + 16, shell.getPositionY() + 46 + 18 * i)
    return shell.getPageContainer().widgets.get(0)
}

function pageAction(i) {
    var width = page.getSizeWidth()
    click(menu, page.getPositionX() + Math.floor((i + .5) * (width + 4) / 5) - 2,
        page.getPositionY() + page.getSizeHeight() - 9)
}

function chrome(inset, y) {
    click(menu, shell.getPositionX() + shell.getSizeWidth() - inset, shell.getPositionY() + y)
}

function shot(game, name) {
    Screenshot.grab(game.gameDirectory, 'dual-' + name + '.png', game.getMainRenderTarget(), () => {})
}

function phase(name) {
    console.info('[GUIXU-DUAL-PHASE] ' + name + ' epoch_ms=' + Date.now())
    sample = []
}

function measure(game, name) {
    sample.sort((a, b) => a - b)
    lastFrames = []
    for (var nanos of game.getFrameTimer().getLog()) if (nanos > 0) lastFrames.push(Number(nanos) / 1000000)
    lastFrames.sort((a, b) => a - b)
    function q(values, fraction) {
        return values.length ? values[Math.ceil(values.length * fraction) - 1].toFixed(3) : 'n/a'
    }
    console.info('[GUIXU-DUAL-PERF] ' + name + ' fps_samples=' + sample.length + ' fps_p50=' + q(sample, .5) +
        ' frame_samples=' + lastFrames.length + ' frame_ms_p50=' + q(lastFrames, .5) + ' frame_ms_p95=' + q(lastFrames, .95))
}

function read(object, name) {
    var field = object.getClass().getDeclaredField(name)
    field.setAccessible(true)
    return field.get(object)
}

function displaySnapshot(screen, state) {
    var present = read(screen, 'snapshot')
    var update = screen.getClass().getDeclaredMethod('update', present.getClass())
    update.setAccessible(true)
    update.invoke(screen, new Snapshot(state, Collections.emptyList(), Collections.emptyList(), null))
    verify(String(read(screen, 'snapshot').getState()) === String(state), 'archive displays fixture state ' + state)
}

ClientEvents.tick(() => {
    var game = Minecraft.getInstance()
    var now = Date.now()
    if (stage === 99 || !game.player) return
    if (stage === 2 || stage === 3 || stage === 7) sample.push(game.getFps())
    if (!due) {
        due = now + 5000
        deadline = now + 60000
    }
    if (now < due) return
    try {
        var wait = 1200
        switch (stage) {
        case 0:
            Config.setNexusOpening(Opt.OFF)
            game.player.connection.sendCommand('tp @s 1316.5 190 1129.5 90 0')
            wait = 3500
            break
        case 1:
            if (game.screen && game.screen.getMenu) {
                menu = game.screen
                shell = menu.getMenu().getModularUI().mainGroup.widgets.get(0)
                baseline = typeof shell.getSelectedModule !== 'function'
                page = shell.getPageContainer().widgets.get(0)
                verify(String(page.getClass().getSimpleName()) === 'Page', 'native overview opened')
                verify(menu.getMenu().slots.size() === 41, 'overview has five machine slots and 36 player slots')
                phase('overview')
                wait = 6500
                break
            }
            if (now > deadline) throw new Error('native terminal did not open')
            game.gameMode.useItemOn(game.player, Hand.MAIN_HAND, clickSite)
            due = now + 700
            return
        case 2:
            shot(game, 'overview')
            measure(game, 'overview')
            machinePage = tab(1)
            phase('machine')
            wait = 6500
            break
        case 3:
            shot(game, 'machine')
            measure(game, 'machine')
            if (!baseline) {
                var report = read(machinePage, 'report')
                var diagnostics = read(machinePage, 'diagnostics')
                verify(report && !report.isVisible(), 'machine opens on the structured summary')
                var x = diagnostics.getPositionX() + 9, y = diagnostics.getPositionY() + 7
                click(menu, x, y)
                verify(report.isVisible(), 'native machine diagnostics can be expanded')
                click(menu, x, y)
                verify(!report.isVisible(), 'native machine diagnostics can be collapsed')
                if (String(game.gameDirectory.getName()).endsWith('-structured')) {
                    stage = 18
                    due = now
                    return
                }
            }
            page = tab(2)
            if (!baseline) {
                verify(String(page.getClass().getSimpleName()) === 'GuixuModulePage', 'module matrix opened')
                var cell = Number(read(page, 'cell'))
                click(menu, page.getPositionX() + 4 + cell * 3 + Math.floor(cell / 2), page.getPositionY() + 32)
                verify(shell.getSelectedModule() === 3, 'matrix selected actual local slot 4')
            }
            phase('modules')
            wait = 1800
            break
        case 4:
            shot(game, 'modules')
            if (!baseline) {
                page = tab(0)
                var project = read(shell, 'terminal')
                verify(String(read(read(project, 'state'), 'selected')) === 'slot-4', 'overview kept the selected module')
            }
            page = tab(3)
            phase('mounts')
            wait = 2200
            break
        case 5:
            shot(game, 'mounts')
            var mountSlots = 0
            for (var widget of page.widgets) if (String(widget.getClass().getSimpleName()) === 'SlotWidget') mountSlots++
            verify(mountSlots === 3, 'mount page has three active machine slot widgets')
            page = tab(0)
            pageAction(0)
            phase('topology')
            break
        case 6:
            verify(String(game.screen.getClass().getSimpleName()) === 'GuideSvgScreen', 'fullscreen topology opened')
            shot(game, 'topology')
            Forge.popGuiLayer(game)
            verify(same(game.screen, menu), 'fullscreen returned to the source menu')
            pageAction(4)
            phase('memorial')
            wait = 6500
            break
        case 7:
            verify(String(game.screen.getClass().getSimpleName()) === 'GuixuMemorialScreen', 'memorial opened from native menu')
            shot(game, 'memorial')
            measure(game, 'memorial')
            var buttons = read(game.screen, 'buttons')
            var snapshot = read(game.screen, 'snapshot')
            verify(String(snapshot.getState()) === 'ARCHIVED', 'persistent archive receipt loaded')
            if (!baseline) verify(buttons.get('back').getX() < 100, 'cover back control is at the upper left')
            var enter = buttons.get('enter')
            click(game.screen, enter.getX() + Math.floor(enter.getWidth() / 2), enter.getY() + 7)
            break
        case 8:
            shot(game, 'memorial-reading')
            game.screen.onClose()
            break
        case 9:
            verify(same(game.screen, menu), 'memorial returned to the original menu')
            if (baseline) {
                stage = 13
                due = now
                return
            }
            phase('input-checks')
            game.getWindow().setGuiScale(4)
            menu.resize(game, game.getWindow().getGuiScaledWidth(), game.getWindow().getGuiScaledHeight())
            verify(shell.getSizeWidth() < menu.width && shell.getSizeHeight() <= menu.height, 'overview fits GUI Scale 4')
            break
        case 10:
            shot(game, 'scale4-overview')
            for (var count = 0; count < 6 && String(Config.guixuRenderProfile()) !== 'LOW_MOTION'; count++) {
                chrome(59, 13)
            }
            verify(String(Config.guixuRenderProfile()) === 'LOW_MOTION', 'render profile entered reduced motion')
            chrome(16, shell.getSizeHeight() - 14)
            break
        case 11:
            verify(Number(read(shell, 'inventoryHeight')) === 27, 'reduced-motion tray reaches compact height')
            verify(menu.getMenu().slots.size() === 41, 'compact tray keeps original native slot identities')
            shot(game, 'inventory-compact')
            chrome(16, shell.getSizeHeight() - 14)
            tab(1)
            tab(2)
            page = tab(3)
            verify(String(page.getClass().getSimpleName()) === 'GuixuMountPage', 'rapid navigation ends at mounts')
            page = tab(0)
            pageAction(2)
            break
        case 12:
            verify(String(game.screen.getClass().getSimpleName()) === 'GuideSvgScreen', 'containment diagram opened')
            shot(game, 'containment')
            Forge.popGuiLayer(game)
            pageAction(3)
            break
        case 13:
            if (baseline) {
                stage = 18
                due = now
                return
            }
            verify(String(game.screen.getClass().getSimpleName()) === 'GuideSvgScreen', 'link diagram opened')
            shot(game, 'link')
            Forge.popGuiLayer(game)
            for (var count = 0; count < 6 && String(Config.guixuRenderProfile()) !== 'FULL'; count++) chrome(59, 13)
            verify(String(Config.guixuRenderProfile()) === 'FULL', 'render profile entered high quality')
            game.getWindow().setGuiScale(2)
            menu.resize(game, game.getWindow().getGuiScaledWidth(), game.getWindow().getGuiScaledHeight())
            phase('high-quality')
            wait = 2800
            break
        case 14:
            shot(game, 'overview-high')
            page = shell.getPageContainer().widgets.get(0)
            pageAction(4)
            break
        case 15:
            verify(String(game.screen.getClass().getSimpleName()) === 'GuixuMemorialScreen', 'memorial reopened for UI fixture states')
            displaySnapshot(game.screen, ArchiveState.MISSING)
            break
        case 16:
            shot(game, 'memorial-missing-fixture')
            displaySnapshot(game.screen, ArchiveState.EMPTY)
            break
        case 17:
            shot(game, 'memorial-empty-fixture')
            Forge.popGuiLayer(game)
            break
        case 18:
            menu.onClose()
            phase('finished')
            console.info('[GUIXU-DUAL] COMPLETE')
            stage = 99
            game.stop()
            return
        }
        stage++
        due = now + wait
    } catch (error) {
        console.error('[GUIXU-DUAL] FAILED at stage ' + stage + ': ' + error)
        stage = 99
        game.stop()
    }
})
