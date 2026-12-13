// Author: dishanhai
// Run after the primary UKN V2 suite, using its isolated save and client configuration.
var Game = Java.loadClass('net.minecraft.client.Minecraft')
var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var Shots = Java.loadClass('net.minecraft.client.Screenshot')
var Settings = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var stage = 0, next = 0, archive, readyBy = 0
var missingProduct = '#products ukn-v2-no-such-asset'
function field(value, name) {
    var member = value.getClass().getDeclaredField(name)
    member.setAccessible(true)
    return member.get(value)
}
function check(value, message) {
    if (!value) throw new Error(message)
    console.info('[UKN-V2-EDGE] PASS ' + message)
}
function tap(screen, x, y) { return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0) }
function widget(screen, key) {
    for (var node of screen.children()) {
        var value = node.getMessage && node.getMessage().getContents()
        if (value && value.getKey && String(value.getKey()) === key && node.visible && node.active) return node
    }
    throw new Error('missing widget ' + key)
}
function click(screen, target) { return tap(screen, target.getX() + target.getWidth()/2, target.getY() + target.getHeight()/2) }
function openCivilization(client) {
    var nav = field(archive, 'nav'), target = nav.get(4)
    if (target.visible) check(click(archive, target), 'activate civilization navigation')
    else {
        check(click(archive, nav.get(field(archive, 'page').ordinal())), 'open compact navigation')
        var menu = client.screen
        check(String(menu.getClass().getSimpleName()) === 'KnowledgeConnectionsScreen', 'sections menu is in front')
        var choices = field(menu, 'choices')
        for (var i = 0; i < choices.size(); i++) {
            if (menu.getFocused().getMessage().equals(target.getMessage())) break
            if (!menu.keyPressed(264, 0, 0)) throw new Error('cannot move through sections')
        }
        check(i < choices.size() && menu.keyPressed(257, 0, 0), 'select civilization in the sections menu')
    }
    check(client.screen === archive && String(field(archive, 'page').name()) === 'CIVILIZATION' &&
        archive.children().contains(field(archive, 'main')), 'open civilization archive')
}
function action(screen, pane, id) {
    for (var row of field(pane, 'blocks')) for (var part of field(row, 'actions')) {
        if (String(field(part, 'id')) !== id) continue
        var y = Number(field(row, 'top')) + Number(field(row, 'visualOffset')) +
            Number(field(part, 'top')) + Number(field(part, 'height'))/2
        pane.jump(Math.max(0, y - pane.getHeight()/2))
        return tap(screen, pane.getContentLeft() + Number(field(row, 'left')) + Number(field(part, 'left')) +
            Number(field(part, 'width'))/2, pane.getY() + y - Math.round(pane.getOffset() - Number(field(pane, 'pageOffset'))))
    }
    return false
}
function shot(client, name) { Shots.grab(client.gameDirectory, name + '.png', client.getMainRenderTarget(), () => {}) }
ClientEvents.tick(() => {
    var client = Game.getInstance(), now = Date.now()
    if (!client.player || stage === 99) return
    if (!next) next = now + 1250
    if (now < next) return
    var delay = 350
    try {
        switch(stage) {
        case 0:
            check(String(Settings.knowledgeMotion().name()) === 'REDUCED' && Settings.knowledgeUiScale() === 100 &&
                String(Settings.knowledgeLayout().name()) === 'STANDARD', 'fresh JVM loads saved motion, scale and workspace mode')
            check(Commands.runCommand('ukn gt_shanhai:star_lifter'), 'open installed dossier after restart')
            readyBy = now + 16000
            break
        case 1:
            archive = client.screen
            // The command is queued. Wait for its screen and the first unobscured frame.
            var sequence = archive && String(archive.getClass().getSimpleName()) === 'StellarEngineeringArchive' &&
                field(archive, 'nexus')
            if (!sequence || String(field(sequence, 'state').name()) !== 'INTERACTIVE' || field(archive, 'workspaceClip') != null) {
                if (now >= readyBy) throw new Error('archive did not finish opening')
                next = now + 100
                return
            }
            check(String(field(sequence, 'access').name()) === 'REDUCED_MOTION', 'persisted reduced motion controls startup')
            var search = widget(archive, 'key.gt_shanhai.ukn_search')
            var sx = search.getX() + search.getWidth() / 2, sy = search.getY() + search.getHeight() / 2
            check(archive.mouseClicked(sx, sy, 0), 'click public search')
            archive.mouseReleased(sx, sy, 0)
            check(archive.getFocused() === search || (field(archive, 'commandSearch') &&
                archive.getFocused() === field(archive, 'commandInput')), 'public search has input focus')
            for (var ch of missingProduct) archive.charTyped(ch, 0)
            check(String(field(field(archive, 'guide'), 'query')) === missingProduct, 'enter the entire query')
            delay = 750
            break
        case 2:
            var guide = field(archive, 'guide')
            check(String(field(guide, 'query')) === missingProduct, 'retain the exact query')
            check(field(guide, 'commandHits').isEmpty() && field(guide, 'visibleHits').isEmpty(),
                'impossible catalog search returns no hits')
            check(field(archive, 'commandSearch'), 'empty result preserves command panel')
            shot(client, 'search-no-matches')
            check(archive.keyPressed(256, 0, 0) && !field(archive, 'commandSearch') && client.screen === archive,
                'Escape restores the original reader')
            Commands.runCommand('ukn gt_shanhai:ukn_v2_missing_document')
            break
        case 3:
            check(client.screen === archive && String(field(field(archive, 'guide'), 'selected')) === 'gt_shanhai:star_lifter',
                'missing dossier leaves the loaded text and route intact')
            openCivilization(client)
            delay = 450
            break
        case 4:
            var main = field(archive, 'main')
            check(action(archive, main, 'scale-universe'), 'select a qualitative civilization scale')
            check(field(field(archive, 'pages'), 'civilizationScale').active('universe'), 'qualitative scale retains selected level')
            delay = 400
            break
        case 5:
            shot(client, 'civilization-scale')
            check(action(archive, field(archive, 'main'), 'entity-matter'), 'select a documented entity relationship')
            check(field(field(archive, 'pages'), 'civilizationEntities').active('matter'), 'selection persists for use by relationship rendering')
            break
        case 6:
            shot(client, 'civilization-entities')
            console.info('[UKN-V2-EDGE] COMPLETE')
            stage = 99
            client.stop()
            return
        }
        stage++
        next = now + delay
    } catch (error) {
        console.error('[UKN-V2-EDGE] FAIL stage=' + stage + ' ' + error)
        stage = 99
        client.stop()
    }
})
