// Author: dishanhai
// Run only in an isolated Forge fixture with a Star Lifter archive.
var GraphClient = Java.loadClass('net.minecraft.client.Minecraft')
var GraphCommands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var GraphScreenshot = Java.loadClass('net.minecraft.client.Screenshot')
var GraphGlfw = Java.loadClass('org.lwjgl.glfw.GLFW')
var GraphProfile = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var GraphConfig = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var GraphList = Java.loadClass('java.util.ArrayList')
var graphSizes = [10, 50, 100, 500, 1000]

ClientEvents.highPriorityAssets(event => {
    var charts = graphSizes.map(size => {
        var nodes = [], edges = []
        for (var i = 0; i < size; i++) {
            nodes.push({id: 'n' + i, label: i === 0 ? '配方工作刻 · Mixed-language long title with prerequisites, EU/t ≥ 32768 and measured output conditions' :
                '节点 ' + i + ' · Processing stage', type: i === 0 ? 'start' : i % 3 === 0 ? 'decision' : 'process',
                details: {description: 'Diagnostic node ' + i}})
            if (i > 0) edges.push({from: 'n' + Math.floor((i - 1) / 2), to: 'n' + i, label: i % 3 === 0 ? '是' : i % 5 === 0 ? '否' : ''})
            if (i > 6 && i % 23 === 0) edges.push({from: 'n' + i, to: 'n' + Math.floor(i / 3), relation: 'feedback'})
        }
        if (size === 10) {
            nodes[0].reference = 'doc:kubejs:graph_acceptance#missing-section'
            nodes[0].anchor = 'fixture'
        }
        return {type: 'uge:flowchart', id: 'g' + size, title: size + ' nodes', graph: {schemaVersion: 1, nodes: nodes, edges: edges}}
    })
    var external = charts[4]
    GuideDocuments.graph(event, 'kubejs:acceptance/large', external.id, external.title, external.graph)
    charts[4] = {type: 'uge:flowchart', src: '/graphs/acceptance/large.json'}
    GuideDocuments.json(event, 'kubejs:graph_acceptance', 'zh_cn', {
        title: 'Graph acceptance', content: [{type: 'heading', id: 'fixture', text: 'Graph fixture'}].concat(charts)
    })
})

var graphStage = 0, graphAfter = 0, graphArchive, operation, energy, graphIndex = 0, graphDeadline = 0
var graphFirstFrame = 0
var graphCompactPinned = false
var graphDossier = 'gt_shanhai:star_lifter', graphSplit

function gfield(value, name) {
    var property = value.getClass().getDeclaredField(name)
    property.setAccessible(true)
    return property.get(value)
}
function gcheck(value, label) {
    if (!value) throw new Error(label)
    console.info('[UKN-GRAPH] PASS ' + label)
}
function gscreen(screen, id) {
    return screen != null && String(screen.getClass().getSimpleName()) === 'KnowledgeGraphScreen' &&
        String(gfield(screen, 'state').getGraph().getId()) === id
}
function gready(screen, id, time) {
    if (gscreen(screen, id) && gfield(screen, 'geometry') != null) {
        if (!graphFirstFrame) graphFirstFrame = time
        return time - graphFirstFrame >= 325
    }
    if (time > graphDeadline) throw new Error('geometry timed out: ' + id + ', screen=' +
        (screen ? screen.getClass().getSimpleName() : 'none'))
    return false
}
function gshot(client, name) {
    GraphScreenshot.grab(client.gameDirectory, 'ukn-graph-' + name + '.png', client.getMainRenderTarget(), () => {})
}
function gtype(screen, query) {
    screen.keyPressed(70, 0, 2)
    for (var i = 0; i < query.length; i++) screen.charTyped(query.charAt(i), 0)
}
function gselected(screen) {
    var state = gfield(screen, 'state')
    var i = state.getSelected()
    return i < 0 ? '' : String(new GraphList(state.getGraph().getNodes()).get(i).getId())
}
function gtap(screen, name) {
    var control = gfield(screen, name)
    var x = control.getX() + control.getWidth() / 2, y = control.getY() + control.getHeight() / 2
    screen.mouseClicked(x, y, 0)
    screen.mouseReleased(x, y, 0)
}
function gresize(client, width, height, scale) {
    var window = client.getWindow()
    client.options.guiScale().set(Java.loadClass('java.lang.Integer').valueOf(String(scale)))
    GraphGlfw.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
    window.setWindowed(width, height)
    GraphGlfw.glfwSetWindowSize(window.getWindow(), width, height)
    client.resizeDisplay()
    window.setGuiScale(scale)
    if (client.screen) client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}
function gbutton(screen, suffix) {
    for (var widget of screen.children()) {
        var message = widget.getMessage && widget.getMessage()
        var key = message && message.getContents().getKey && message.getContents().getKey()
        if (!key || !String(key).endsWith(suffix)) continue
        var x = widget.getX() + widget.getWidth() / 2, y = widget.getY() + widget.getHeight() / 2
        return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0)
    }
    return false
}
function gopen(command) {
    gcheck(GraphCommands.runCommand(command), command)
    graphDeadline = Date.now() + 16000
    graphFirstFrame = 0
}

function gopenMap(screen, side) {
    var pane = gfield(screen, side), strip = gfield(pane, 'stickyBlock')
    gcheck(screen.children().contains(pane) && strip && pane.getOffset() >= gfield(strip, 'top'),
        side + ' reader shows the pinned view selector')
    for (var action of gfield(strip, 'actions')) {
        if (String(gfield(action, 'id')) !== 'mindmap') continue
        var x = pane.getContentLeft() + Number(gfield(strip, 'left')) + Number(gfield(action, 'left')) +
            Number(gfield(action, 'width')) / 2
        var y = pane.getY() + Number(gfield(action, 'top')) + Number(gfield(action, 'height')) / 2
        gcheck(screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0), 'click the ' + side + ' mind map')
        graphDeadline = Date.now() + 16000
        graphFirstFrame = 0
        return
    }
    throw new Error('missing mind map in ' + side)
}
function gcheckReaders(screen, side) {
    gcheck(screen === graphSplit.archive && screen.getFocused() === gfield(screen, side),
        'return to the originating reader ' + side)
    gcheck(String(gfield(screen, 'readingEntry')) === graphDossier + '#structure' &&
        String(gfield(screen, 'comparisonEntry')) === graphDossier + '#energy' &&
        Math.abs(gfield(screen, 'main').getOffset() - graphSplit.a) <= 1 &&
        Math.abs(gfield(screen, 'comparison').getOffset() - graphSplit.b) <= 1,
        'both readers retain their own chapter and scroll')
}
function grestoreLayout() {
    if (!graphSplit) return
    GraphConfig.setKnowledgeLayout(graphSplit.layout)
    GraphConfig.setKnowledgeComparison(graphSplit.comparison)
}

ClientEvents.tick(() => {
    var client = GraphClient.getInstance(), now = Date.now(), screen = client.screen
    if (!client.player || graphStage === 99) return
    if (!graphAfter) graphAfter = now + 1500
    if (now < graphAfter) return
    var delay = 500
    try {
        switch (graphStage) {
        case 0:
            if (screen) screen.onClose()
            GraphConfig.knowledgeGraphZooms(new GraphList())
            gresize(client, 1440, 900, 2)
            gopen('ukn gt_shanhai:star_lifter#stellar_operation')
            break
        case 1:
            if (!gready(screen, 'stellar_operation', now)) return
            operation = screen
            gcheck(gfield(screen, 'state').getGraph().getNodes().size() >= 15, 'source-backed operation nodes loaded')
            gshot(client, 'operation')
            gtype(screen, 'natural')
            gcheck(gfield(screen, 'results').size() === 1, 'search matches node id and exposes result')
            screen.keyPressed(257, 0, 0)
            gcheck(gselected(screen) === 'natural', 'search locates nested flow node')
            break
        case 2:
            gshot(client, 'operation-inspector')
            gtap(screen, 'openLink')
            graphDeadline = now + 12000
            graphFirstFrame = 0
            break
        case 3:
            if (!gready(screen, 'stellar_evolution_operation', now)) return
            gcheck(screen !== operation, 'node opens nested evolution flow')
            gshot(client, 'nested-evolution')
            screen.onClose()
            gcheck(client.screen === operation, 'nested Back restores the same graph')
            screen = client.screen
            gcheck(screen.keyPressed(70, 0, 0) && gfield(screen, 'state').getFull(), 'F enters fullscreen')
            var testView = gfield(screen, 'view')
            var cx = Number(testView.center().x()), cy = Number(testView.center().y())
            var testCamera = gfield(screen, 'state').getCamera()
            var pin = testCamera.world(-30, -12)
            screen.mouseScrolled(cx - 30, cy - 12, 2)
            graphArchive = pin
            delay = 850
            break
        case 4:
            var zoomCamera = gfield(screen, 'state').getCamera()
            var actual = zoomCamera.world(-30, -12)
            gcheck(Math.abs(Number(actual.x()) - Number(graphArchive.x())) < .03 &&
                Math.abs(Number(actual.y()) - Number(graphArchive.y())) < .03, 'pointer-anchored zoom preserves world coordinates')
            var viewport = gfield(screen, 'view')
            var px = Number(viewport.center().x()), py = Number(viewport.center().y())
            var before = zoomCamera.pose()
            screen.mouseClicked(px, py, 0)
            screen.mouseDragged(px + 29, py + 8, 0, 29, 8)
            screen.keyPressed(256, 0, 0)
            gcheck(Math.abs(Number(zoomCamera.pose().x()) - Number(before.x())) < .01 &&
                Math.abs(Number(zoomCamera.pose().y()) - Number(before.y())) < .01, 'Escape cancels drag and restores camera pose')
            screen.onClose()
            screen.onClose()
            gcheck(String(client.screen.getClass().getSimpleName()) === 'StellarEngineeringArchive', 'closing graph restores its archive layer')
            client.screen.onClose()
            gresize(client, 960, 540, 3)
            gopen('ukn gt_shanhai:star_lifter#stellar_power')
            break
        case 5:
            if (!energy) {
                if (!gready(screen, 'stellar_power', now)) return
                var window = client.getWindow()
                if (window.getGuiScale() !== 3 && !graphCompactPinned) {
                    graphCompactPinned = true
                    window.setGuiScale(3)
                    screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
                    graphFirstFrame = 0
                    return
                }
                gcheck(window.getWidth() === 960 && window.getHeight() === 540 && window.getGuiScale() === 3 &&
                    screen.width === 320 && screen.height === 180, 'compact energy graph at 320x180')
                gcheck(gfield(screen, 'state').getGraph().getNodes().size() >= 12, 'energy graph distinguishes ordinary and evolution inputs')
                gshot(client, 'energy-compact')
                var zoom = gfield(screen, 'zoomField')
                gtap(screen, 'zoomField')
                gcheck(screen.getFocused() === zoom && /%$/.test(String(zoom.getValue())),
                    'compact zoom control shows the current percentage and receives focus')
                zoom.setValue('85%')
                gcheck(screen.keyPressed(GraphGlfw.GLFW_KEY_ENTER, 0, 0) &&
                    Math.abs(gfield(screen, 'state').getCamera().requestedScale() - 0.85) < .001,
                    'Enter applies the requested zoom')
                energy = screen
                gcheck(gbutton(screen, 'graph.more_tools'), 'open the compact graph tools')
                graphAfter = now + 500
                return
            }
            gcheck(String(screen.getClass().getSimpleName()) === 'KnowledgeConnectionsScreen', 'tools open above the energy graph')
            gshot(client, 'compact-tools')
            var firstTool = screen.getFocused().getMessage().getString()
            gcheck(screen.keyPressed(GraphGlfw.GLFW_KEY_END, 0, 0) && gfield(screen, 'page') > 0, 'End reaches the final tools page')
            gcheck(screen.keyPressed(GraphGlfw.GLFW_KEY_DOWN, 0, 0) && Number(gfield(screen, 'page')) === 0 &&
                String(screen.getFocused().getMessage().getString()) === String(firstTool), 'Down wraps to the first tool')
            gcheck(screen.keyPressed(GraphGlfw.GLFW_KEY_PAGE_DOWN, 0, 0) && Number(gfield(screen, 'page')) === 1,
                'Page Down moves focus to the next tools page')
            gcheck(gbutton(screen, 'graph.step') && client.screen === energy, 'single-step from the compact tools menu')
            var demo = gfield(energy, 'playback')
            gcheck(demo.choices().size() === 2 && !demo.running(), 'demo waits for an authored branch decision')
            gtype(energy, 'wireless')
            energy.keyPressed(257, 0, 0)
            gcheck(gselected(energy) === 'wireless', 'find wireless energy input in compact view')
            delay = 900
            break
        case 6:
            gshot(client, 'energy-inspector')
            screen.onClose()
            client.screen.onClose()
            gresize(client, 1280, 720, 2)
            gopen('ukn kubejs:graph_acceptance#g' + graphSizes[graphIndex])
            break
        case 7:
            if (!gready(screen, 'g' + graphSizes[graphIndex], now)) return
            gcheck(gfield(screen, 'state').getGraph().getNodes().size() === graphSizes[graphIndex], 'game loads ' + graphSizes[graphIndex] + ' nodes')
            if (graphSizes[graphIndex] === 10) {
                gtype(screen, 'n0')
                screen.keyPressed(257, 0, 0)
                gcheck(gselected(screen) === 'n0', 'select the node with a missing reference')
            }
            GraphProfile.start()
            delay = 3000
            break
        case 8:
            if (graphSizes[graphIndex] === 10) {
                gtap(screen, 'openLink')
                gcheck(client.screen === screen, 'a missing reference keeps the graph open')
                var linkStatus = gfield(screen, 'status')
                gcheck(linkStatus != null && String(linkStatus.getContents().getKey()) === 'gt_shanhai.ukn.unavailable',
                    'a missing reference reports its unavailable status')
            }
            for (var sample of GraphProfile.report()) console.info('[UKN-GRAPH] nodes=' + graphSizes[graphIndex] + ' ' + sample)
            GraphProfile.stop()
            if (graphSizes[graphIndex] === 1000) {
                gshot(client, '1000-nodes')
                gcheck(gbutton(screen, 'graph.fit'), 'fit a thousand-node view through the toolbar')
                graphDeadline = now + 5000
                delay = 650
                break
            }
            screen.onClose()
            client.screen.onClose()
            graphIndex++
            gopen('ukn kubejs:graph_acceptance#g' + graphSizes[graphIndex])
            graphStage = 6
            break
        case 9:
            var fitState = gfield(screen, 'state')
            var fitBounds = gfield(screen, 'geometry').getRouting().bounds()
            var fitted = fitState.getCamera().world(gfield(screen, 'view'))
            var contains = fitted.contains(fitBounds.left(), fitBounds.top()) && fitted.contains(fitBounds.right(), fitBounds.bottom())
            if (!contains && now < graphDeadline) return
            gcheck(contains, 'overview contains all routed bounds')
            gshot(client, '1000-fit')
            GraphProfile.start()
            delay = 3000
            break
        case 10:
            for (var fullSample of GraphProfile.report()) console.info('[UKN-GRAPH] overview=1000 ' + fullSample)
            GraphProfile.stop()
            screen.onClose()
            client.screen.onClose()
            graphSplit = {layout: GraphConfig.knowledgeLayout(), comparison: GraphConfig.knowledgeComparison()}
            var layout = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeLayout')
            GraphConfig.setKnowledgeLayout(layout.SPLIT)
            GraphConfig.setKnowledgeComparison(graphDossier + '#energy')
            gresize(client, 2240, 1260, 2)
            gopen('ukn ' + graphDossier + '#structure')
            // Exercise a second layout before either reader gets a frame to animate.
            client.screen.resize(client, client.screen.width, client.screen.height)
            delay = 1500
            break
        case 11:
            graphSplit.archive = screen
            graphSplit.a = gfield(screen, 'main').getOffset()
            graphSplit.b = gfield(screen, 'comparison').getOffset()
            gcheck(String(gfield(screen, 'readingEntry')) === graphDossier + '#structure' &&
                String(gfield(screen, 'comparisonEntry')) === graphDossier + '#energy',
                'resize retains both chapter destinations before the first frame')
            gcheck(graphSplit.b > graphSplit.a && graphSplit.a > 0,
                'open the same article at two different chapters, A=' + graphSplit.a + ', B=' + graphSplit.b)
            gshot(client, 'two-readers')
            gopenMap(screen, 'comparison')
            break
        case 12:
            if (!gready(screen, 'stellar_knowledge', now)) return
            gcheck(gselected(screen) === 'energy', 'B map follows the energy chapter')
            gtap(screen, 'openLink')
            delay = 1000
            break
        case 13:
            gcheckReaders(screen, 'comparison')
            gopenMap(screen, 'main')
            break
        case 14:
            if (!gready(screen, 'stellar_knowledge', now)) return
            gcheck(gselected(screen) === 'structure', 'A map retains its structure node after reading B')
            gcheck(screen.keyPressed(256, 0, 0), 'Escape dismisses the main map')
            delay = 1000
            break
        case 15:
            gcheckReaders(screen, 'main')
            screen.onClose()
            grestoreLayout()
            console.info('[UKN-GRAPH] COMPLETE')
            graphStage = 99
            client.stop()
            return
        }
        graphStage++
        graphAfter = now + delay
    } catch (error) {
        console.error('[UKN-GRAPH] FAIL stage=' + graphStage + ' ' + error)
        gshot(client, 'failed-' + graphStage)
        grestoreLayout()
        graphStage = 99
        client.stop()
    }
});

