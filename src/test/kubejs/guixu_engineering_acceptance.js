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
var stage = 0, after = 0, targetDeadline = 0, menuDeadline = 0, hit
var pages = ['guixu#evolution', 'guixu_vision_core#structure', 'guixu_penrose_containment_field#safety',
    'guixu_hyperdimensional_link#binding', 'guixu_processes#matter', 'guixu_auxiliary#matrix']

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
function openVector(screen) {
    var pane = field(screen, 'main')
    for (var block of field(pane, 'blocks')) for (var entry of field(block, 'actions')) {
        var label = String(field(entry, 'label').getString())
        if (!label.includes('horizon array') && !label.includes('三域視界') && !label.includes('三域视界')) continue
        var top = Number(field(block, 'top')) + Number(field(entry, 'top')) + Number(field(entry, 'height')) / 2
        pane.jump(Math.max(0, top - pane.getHeight() / 2))
        var x = pane.getContentLeft() + Number(field(block, 'left')) + Number(field(entry, 'left')) + 12
        var y = pane.getY() + top - Math.round(pane.getOffset() - Number(field(pane, 'pageOffset')))
        return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0)
    }
    return false
}
ClientEvents.tick(() => {
    var client = MC.getInstance(), now = Date.now()
    if (!client.player || stage === 99) return
    if (!after) after = now + 7000
    if (after > now) return
    var wait = 550
    try {
        if (stage < pages.length * 2) {
            var page = pages[Math.floor(stage / 2)]
            if (stage % 2 === 0) {
                if (stage === 0) {
                    UiConfig.setNexusOpening(Opening.OFF)
                    Commands.runCommand('ukn profile start')
                }
                check(Commands.runCommand('ukn gt_shanhai:' + page), 'open ' + page)
                wait = 1600
            } else {
                check(top(client).indexOf('Archive') >= 0, 'reader active for ' + page + ' (' + top(client) + ')')
                shot(client, page.split('#')[0])
            }
        } else if (stage === 12) {
            check(Commands.runCommand('ukn gt_shanhai:guixu_vision_core#structure'), 'open topology section')
            wait = 950
        } else if (stage === 13) {
            check(openVector(client.screen), 'open structure visual through reader')
            wait = 1200
        } else if (stage === 14) {
            check(top(client).indexOf('Svg') >= 0, 'fullscreen vector screen')
            shot(client, 'fullscreen-topology')
            wait = 800
        } else if (stage === 15) {
            check(GuideResources.INSTANCE.getLatestBuild().getResources().containsKey(id('guide/shared/blueprints/guixu_topology.svg')),
                'shared vector resolves in the live resource manager')
            var graph = GuideResources.INSTANCE.getLibrary().getDocuments().get(id('guixu')).getGraphs().get('engineering_tree')
            check(graph.getNodes().size() === 9, 'technical lineage loads all nine nodes')
            for (var line of Profile.report()) console.info('[GUIXU-ACCEPTANCE] ' + line)
            close(client)
            client.player.connection.sendCommand('tp @s 1316.5 189 1129.5')
            targetDeadline = now + 45000
            wait = 4500
        } else if (stage === 16) {
            var target = new Pos(1313, 190, 1129)
            var name = String(client.level.getBlockState(target).getBlock().getDescriptionId())
            if (!name.endsWith('guixu_vision_core') && now < targetDeadline) {
                after = now + 500
                return
            }
            check(name.endsWith('guixu_vision_core'), 'formed Guixu controller available in fixture (' + name + ')')
            hit = new Hit(new Vec(1314, 190.5, 1129.5), Face.EAST, target, false)
            client.gameMode.useItemOn(client.player, Hand.MAIN_HAND, hit)
            menuDeadline = now + 20000
            wait = 1600
        } else if (stage === 17) {
            var screen = client.screen
            if ((!screen || !screen.getMenu) && now < menuDeadline) {
                client.gameMode.useItemOn(client.player, Hand.MAIN_HAND, hit)
                after = now + 1200
                return
            }
            check(screen && screen.getMenu && screen.getMenu().getModularUI(), 'opened normal Guixu controller menu')
            var ui = screen.getMenu().getModularUI()
            var frame = ui.mainGroup.widgets.get(0)
            check(String(frame.getClass().getSimpleName()) === 'GuixuWorkbench', 'machine opens in the Guixu workbench')
            check(frame.getCurrentPage() === frame.getMainPage(), 'workbench opens on the host overview')
            wait = 2000
        } else if (stage === 18) {
            var topology = null, telemetry = null
            for (var widget of client.screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                if (String(widget.getClass().getSimpleName()) === 'Topology') topology = widget
                if (String(widget.getClass().getSimpleName()) === 'GuixuTerminalData') telemetry = widget
            }
            check(topology && telemetry && telemetry.getParameters(), 'live topology and server telemetry mounted on screen')
            shot(client, 'terminal')
            console.info('[GUIXU-ACCEPTANCE] COMPLETE')
            stage = 99
            client.stop()
            return
        }
        stage++
        after = now + wait
    } catch (e) {
        console.error('[GUIXU-ACCEPTANCE] FAILED at ' + stage + ': ' + e)
        stage = 99
        client.stop()
    }
})

