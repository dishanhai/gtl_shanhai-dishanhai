// Author: dishanhai
// Run inside a disposable copy of a Forge world with command access.
var MC = Java.loadClass('net.minecraft.client.Minecraft')
var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
var GuideResources = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.GuideResources')
var GuideId = Java.loadClass('com.dishanhai.uge.GuideId')
var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var Pos = Java.loadClass('net.minecraft.core.BlockPos')
var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
var Face = Java.loadClass('net.minecraft.core.Direction')
var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
var UiConfig = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var Opening = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$NexusOpening')
function check(value, label) {
    if (!value) throw new Error(label)
    console.info('[GUIXU-ACCEPTANCE] PASS ' + label)
}
function id(path) { return GuideId.Companion.parse('gt_shanhai:' + path) }
function field(value, name) {
    var f = value.getClass().getDeclaredField(name)
    f.setAccessible(true)
    return f.get(value)
}
function shot(client, name) {
    Screenshot.grab(client.gameDirectory, 'guixu-' + name + '.png', client.getMainRenderTarget(), () => {})
}
function top(client) { return String(client.screen && client.screen.getClass().getSimpleName()) }
function close(client) {
    if (client.screen) client.screen.onClose()
}

var baseline = false
var Readouts = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuArchiveReadouts')
var Catalog = Java.loadClass('com.dishanhai.gt_shanhai.common.engineering.EngineeringCatalog')
var Link = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.primordial.guixu.GuixuEngineLink')
var Machine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
var stage = 0, after = 0, deadline = 0, warm = 0, hit, terminal, data
var reload

if (!baseline) ClientEvents.highPriorityAssets(event => {
    GuideDocuments.engineeringArchive(event, 'kubejs:guixu_acceptance', {
        id: 'ITC-GX-QA', project: 'guixu', document: 'gt_shanhai:guixu',
        classification: 'core', manufacturer: 'UUHI', technologyProvider: 'imagination_technology',
        vector: 'gt_shanhai:guide/shared/blueprints/guixu_mark.svg', recipes: []
    })
})

function report(name) {
    console.info('[GUIXU-PHASE] ' + name + ' end=' + Date.now())
    for (var line of Profile.report()) console.info('[GUIXU-PERF] ' + (baseline ? 'BASE' : 'NEW') + ' ' + name + ' ' + line)
    try {
        var frames = []
        for (var nanos of MC.getInstance().getFrameTimer().getLog()) if (nanos > 0) frames.push(Number(nanos))
        frames.sort((a, b) => b - a)
        if (frames.length) {
            var slowest = frames.slice(0, Math.ceil(frames.length * 0.01))
            var low = 1e9 / (slowest.reduce((total, duration) => total + duration, 0) / slowest.length)
            console.info('[GUIXU-PERF] ' + (baseline ? 'BASE' : 'NEW') + ' ' + name + ' 1pct_low=' + low.toFixed(2) + ' fps')
        }
    } catch (error) {
        console.warn('[GUIXU-PERF] raw frame ring unavailable: ' + error)
    }
}
function begin(name) {
    console.info('[GUIXU-PHASE] ' + name + ' begin=' + Date.now())
    Profile.start()
}
function archiveButton(screen, expected) {
    var pane = field(screen, 'main')
    for (var block of field(pane, 'blocks')) for (var entry of field(block, 'actions')) {
        if (String(field(entry, 'label').getString()) !== expected) continue
        var top = Number(field(block, 'top')) + Number(field(entry, 'top')) + Number(field(entry, 'height')) / 2
        pane.jump(Math.max(0, top - pane.getHeight() / 2))
        var x = pane.getContentLeft() + Number(field(block, 'left')) + Number(field(entry, 'left')) + 12
        var y = pane.getY() + top - Math.round(pane.getOffset() - Number(field(pane, 'pageOffset')))
        return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0)
    }
    return false
}
function press(screen, key) {
    var wanted = String(Readouts.text(key).getString())
    for (var button of screen.children()) {
        if (!button.getMessage || String(button.getMessage().getString()) !== wanted) continue
        return pressWidget(button)
    }
    return false
}
function pressWidget(button) {
    var x = button.getX() + 4, y = button.getY() + 8
    return button.mouseClicked(x, y, 0) && button.mouseReleased(x, y, 0)
}
function clickTerminal(screen, action) {
    var frame = screen.getMenu().getModularUI().mainGroup.widgets.get(0)
    var x, y
    if (action === 'topology') {
        x = terminal.getPositionX() + 15
        y = terminal.getPositionY() + terminal.getSizeHeight() - 8
    } else {
        x = frame.getPositionX() + frame.getSizeWidth() - (action === 'journal' ? 81 : 37)
        y = frame.getPositionY() + 13
    }
    return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0)
}

ClientEvents.tick(() => {
    var client = MC.getInstance(), now = Date.now()
    if (!client.player || stage === 99) return
    if (!after) {
        after = now + 6000
        deadline = now + 210000
    }
    if (after > now) return
    var wait = 1000
    try {
        if (stage === 0) {
            UiConfig.setNexusOpening(Opening.OFF)
            client.player.connection.sendCommand('tp @s 1316.5 190 1129.5 90 0')
            wait = 4000
        } else if (stage === 1) {
            var target = new Pos(1313, 190, 1129)
            var nearby = Math.abs(client.player.getX() - 1316.5) < 6 &&
                Math.abs(client.player.getY() - 190) < 6 && Math.abs(client.player.getZ() - 1129.5) < 6
            var name = String(client.level.getBlockState(target).getBlock().getDescriptionId())
            if ((!nearby || !name.endsWith('guixu_vision_core')) && now < deadline) {
                client.player.connection.sendCommand('tp @s 1316.5 190 1129.5 90 0')
                after = now + 3500
                return
            }
            var host = Machine.getMachine(client.level, target)
            if (!host || !host.isEngineLinkReady()) warm = 0
            else if (warm === 0) warm = now
            if ((!warm || now - warm < 24000) && now < deadline) { after = now + 1000; return }
            check(nearby && name.endsWith('guixu_vision_core'), 'client sees the loaded core at the common test viewpoint')
            check(warm && now - warm >= 24000, 'same linked installation warmed up for 24 seconds')
            begin('world')
            wait = 9000
        } else if (stage === 2) {
            report('world')
            check(Commands.runCommand('ukn gt_shanhai:guixu_vision_core#structure'), 'opened UKN structure section')
            begin('reader')
            wait = 9000
        } else if (stage === 3) {
            report('reader')
            if (!baseline) {
                check(archiveButton(client.screen, String(Readouts.text('structure_preview').getString())), 'open actual 3D pattern with the UKN document control')
                begin('3d')
            }
            wait = 13000
        } else if (stage === 4) {
            if (!baseline) {
                check(top(client) === 'GuideStructureScreen' && field(client.screen, 'scene') != null, 'native 3D pattern scene mounted')
                client.screen.mouseDragged(client.screen.width / 2, client.screen.height / 2, 0, 28, 13)
                client.screen.mouseScrolled(client.screen.width / 2, client.screen.height / 2, 1)
                shot(client, 'native-structure')
                report('3d')
                close(client)
                check(top(client).indexOf('Archive') >= 0, 'returns to the original UKN reader')
            }
            close(client)
            hit = new Hit(new Vec(1314, 190.5, 1129.5), Face.EAST, new Pos(1313, 190, 1129), false)
            client.gameMode.useItemOn(client.player, Hand.MAIN_HAND, hit)
            wait = 3000
        } else if (stage === 5) {
            var screen = client.screen
            if ((!screen || !screen.getMenu) && now < deadline) {
                client.gameMode.useItemOn(client.player, Hand.MAIN_HAND, hit)
                after = now + 1300
                return
            }
            check(screen && screen.getMenu && screen.getMenu().getModularUI(), 'opened native Guixu menu')
            var ui = screen.getMenu().getModularUI()
            var frame = ui.mainGroup.widgets.get(0)
            if (String(frame.getClass().getSimpleName()) === 'GuixuWorkbench') {
                terminal = frame.getPageContainer().widgets.get(0)
                check(String(terminal.getClass().getName()).endsWith('GuixuTerminal$Page'), 'overview opens as the main page')
            } else {
                var tabs = frame.getSideTabsWidget(), index = -1
                for (var i = 0; i < tabs.getSubTabs().size(); i++)
                    if (String(tabs.getSubTabs().get(i).getClass().getSimpleName()) === 'GuixuTerminal') { index = i; break }
                check(index >= 0, 'baseline exposes the Guixu tab')
                tabs.mouseClicked(tabs.getPositionX() + 12, tabs.getPositionY() + 20 + 24 * (index + 1), 0)
            }
            begin('terminal')
            wait = 12000
        } else if (stage === 6) {
            for (var widget of client.screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                var name = String(widget.getClass().getSimpleName())
                if (name === 'TerminalArt') terminal = widget
                if (name === 'GuixuTerminalData') data = widget
            }
            check(terminal != null, 'engineering widgets mounted')
            report('terminal')
            shot(client, 'continued-terminal')
            if (baseline) {
                console.info('[GUIXU-PRESENTATION] BASE COMPLETE')
                stage = 99
                client.stop()
                return
            }
            check(data && data.getHistory() && data.getHistory().size() > 0, 'actual journal history synchronized to menu')
            if (!data.getRemote() && now < deadline) { after = now + 3000; return }
            check(data.getRemote() && data.getRemote().getSlots().size() === 16, 'all 16 remote addresses synchronized from the live engine')
            check(String(data.getRemote().getDimension()) === 'kubejs:flat', 'remote coordinates are dimension-qualified')
            clickTerminal(client.screen, 'topology')
        } else if (stage === 7) {
            check(top(client) === 'GuideSvgScreen', 'topology opened using existing UUK vector controls')
            check(press(client.screen, 'filter.all') && press(client.screen, 'filter.local'), 'cycle to remote-only filter')
            var screen = client.screen
            var next = null
            for (var widget of screen.children()) {
                if (widget.getMessage && String(widget.getMessage().getString()).indexOf('Next') === 0) next = widget
            }
            // The fourth shared viewer control advances to the next visible part in every language.
            if (!next) next = screen.children().get(3)
            check(pressWidget(next), 'next visible slot control activated')
            check(String(field(field(screen, 'state'), 'selected')) === 'slot-25', 'remote filter selects first remote geometry slot')
            check(press(screen, 'locate'), 'remote location control activated')
            check(String(client.keyboardHandler.getClipboard()).startsWith('kubejs:flat '), 'clipboard receives real remote coordinates')
            wait = 1000
        } else if (stage === 8) {
            shot(client, 'remote-filter')
            close(client)
            wait = 1800
        } else if (stage === 9) {
            clickTerminal(client.screen, 'journal')
            check(top(client) === 'GuixuJournalScreen', 'event history opened from the real menu')
        } else if (stage === 10) {
            shot(client, 'event-history')
            close(client)
            var v = UiConfig.guixuVolume()
            clickTerminal(client.screen, 'audio')
            check(v !== UiConfig.guixuVolume(), 'independent Guixu audio volume changed')
            close(client)
            client.player.connection.sendCommand('execute in kubejs:flat run tp @s -3 -2 -5')
            deadline = now + 40000
            wait = 2000
        } else if (stage === 11) {
            if (String(Link.dimensionOf(client.level)) !== 'kubejs:flat' && now < deadline) { after = now + 1000; return }
            check(String(Link.dimensionOf(client.level)) === 'kubejs:flat', 'player switched into the engine dimension')
            client.player.connection.sendCommand('execute in minecraft:overworld run tp @s 1316.5 275 1129.5 -90 0')
            deadline = now + 40000
            wait = 2500
        } else if (stage === 12) {
            if (String(Link.dimensionOf(client.level)) !== 'minecraft:overworld' && now < deadline) { after = now + 1000; return }
            check(String(Link.dimensionOf(client.level)) === 'minecraft:overworld', 'player returned to the core dimension')
            reload = client.reloadResourcePacks()
            deadline = now + 180000
            wait = 2000
        } else if (stage === 13) {
            if (!reload.isDone() && now < deadline) { after = now + 1000; return }
            check(reload.isDone() && !reload.isCompletedExceptionally(), 'resource manager finished a real pack reload')
            var found = false
            for (var entry of Catalog.archives()) if (String(entry.getId()) === 'ITC-GX-QA') found = true
            check(found, 'generated engineering identity loaded through the KubeJS asset hook after reload')
            var window = client.getWindow()
            client.resizeDisplay()
            window.setGuiScale(4)
            check(Commands.runCommand('ukn gt_shanhai:guixu_vision_core#structure'), 'opened UKN at GUI Scale 4 after reload')
        } else if (stage === 14) {
            check(archiveButton(client.screen, String(Readouts.text('structure_preview').getString())), '3D link remains clickable at GUI Scale 4')
        } else if (stage === 15) {
            check(top(client) === 'GuideStructureScreen' && client.getWindow().getGuiScale() === 4, '3D layout mounts at GUI Scale 4')
            shot(client, 'native-structure-scale4')
            close(client)
            close(client)
            console.info('[GUIXU-PRESENTATION] NEW COMPLETE')
            stage = 99
            client.stop()
            return
        }
        stage++
        after = now + wait
    } catch (error) {
        console.error('[GUIXU-PRESENTATION] FAILED at ' + stage + ': ' + error)
        stage = 99
        client.stop()
    }
})
