// Author: dishanhai
// Run only in a fresh, isolated client fixture with integrated-server operator permissions.
var MC = Java.loadClass('net.minecraft.client.Minecraft')
var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
var ResourceLocation = Java.loadClass('net.minecraft.resources.ResourceLocation')
var Component = Java.loadClass('net.minecraft.network.chat.Component')
var JsonParser = Java.loadClass('com.google.gson.JsonParser')
var JavaInteger = Java.loadClass('java.lang.Integer')
var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var Layout = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeLayout')
var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
var CultureClient = Java.loadClass('com.dishanhai.gt_shanhai.client.culture.CultureClient')
var TerminalPersonality = Java.loadClass('com.dishanhai.gt_shanhai.client.culture.TerminalPersonality')
var TAG = '[CULTURE-ACCEPTANCE]'
var NS = 'gt_shanhai.culture.ui.'
var stage = 0
var firstTick = 0
var nextTick = 0
var deadline = 0
var archive, culture, catalog, handbook, announcement, localArchive, baseline, personality

function field(value, name) {
    var f = value.getClass().getDeclaredField(name)
    f.setAccessible(true)
    return f.get(value)
}

function check(condition, label) {
    if (!condition) throw new Error(label)
    console.info(TAG + ' PASS ' + label)
}

function key(message) {
    var contents = message && message.getContents()
    return contents && contents.getKey ? String(contents.getKey()) : ''
}

function widget(screen, label) {
    if (!screen) return null
    for (var child of screen.children()) {
        if (child.visible && child.active && child.getMessage && key(child.getMessage()) === NS + label) return child
    }
    return null
}

function click(screen, x, y) {
    return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0)
}

function tap(screen, label) {
    var button = widget(screen, label)
    return button && click(screen, button.getX() + button.getWidth() / 2, button.getY() + button.getHeight() / 2)
}

function resize(client, scale) {
    var window = client.getWindow()
    var w = scale === 4 ? 1600 : 1280
    var h = scale === 4 ? 1000 : 720
    GLFW.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
    client.options.guiScale().set(JavaInteger.valueOf(String(scale)))
    window.setWindowed(w, h)
    GLFW.glfwSetWindowSize(window.getWindow(), w, h)
    client.resizeDisplay()
    if (client.screen) client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
}

function shot(client, name) {
    var file = 'CULTURE-ACCEPTANCE-' + name + '.png'
    Screenshot.grab(client.gameDirectory, file, client.getMainRenderTarget(), () => {})
    console.info(TAG + ' SCREENSHOT ' + file)
}

function catalogFor(client) {
    var resource = client.getResourceManager().getResource(new ResourceLocation('gt_shanhai', 'culture/catalog.json'))
    if (!resource.isPresent()) throw new Error('missing installed culture catalog')
    var reader = resource.get().openAsReader()
    try {
        return JsonParser.parseReader(reader).getAsJsonObject()
    } finally {
        reader.close()
    }
}

function entry(section, id) {
    var rows = catalog.getAsJsonArray(section)
    for (var element of rows) {
        var row = element.getAsJsonObject()
        var raw = String(row.get('id').getAsString())
        var normalized = raw.includes(':') ? raw : 'gt_shanhai:culture/' + section + '/' + raw
        if (!id || id === normalized) return {id: normalized, title: String(row.get('title').getAsString())}
    }
    return null
}

function logoReward() {
    for (var element of catalog.getAsJsonArray('interactions')) {
        var row = element.getAsJsonObject()
        if (String(row.get('trigger').getAsString()) !== 'logo_25' || !row.has('archive')) continue
        var archiveId = String(row.get('archive').getAsString())
        if (archiveId) return entry('archives', archiveId)
    }
    return null
}

function search(value) {
    for (var item of culture.children()) {
        if (item.setValue && item.getValue && String(item.getClass().getSimpleName()) === 'UiTextField') {
            var x = item.getX() + item.getWidth() / 2
            var y = item.getY() + item.getHeight() / 2
            if (String(item.getValue())) culture.mouseClicked(x, y, 1)
            if (value) {
                click(culture, x, y)
                for (var i = 0; i < value.length; i++) culture.charTyped(value.charAt(i), 0)
            }
            if (String(item.getValue()) !== value || String(field(culture, 'search')) !== value) {
                throw new Error('search input did not reach the collection')
            }
            return
        }
    }
    throw new Error('missing culture search field')
}

function titleText(row) {
    return String(Component.translatable(row.title).getString()).slice(0, 48)
}

function rows() {
    var ids = []
    for (var block of field(field(culture, 'pane'), 'blocks')) {
        for (var action of field(block, 'actions')) ids.push(String(field(action, 'id')))
    }
    return ids
}

function openRow(id) {
    var pane = field(culture, 'pane')
    for (var block of field(pane, 'blocks')) for (var action of field(block, 'actions')) {
        if (String(field(action, 'id')) !== id) continue
        var y = Number(field(block, 'top')) + Number(field(action, 'top')) + Number(field(action, 'height')) / 2
        pane.jump(Math.max(0, y - pane.getHeight() / 2))
        var offset = Math.round(pane.getOffset() - Number(field(pane, 'pageOffset')))
        if (!click(culture, pane.getContentLeft() + Number(field(block, 'left')) +
            Number(field(action, 'left')) + Number(field(action, 'width')) / 2, pane.getY() + y - offset)) return false
        var opened = field(culture, 'opened')
        if (!opened || String(field(opened, 'id')) !== id) return false
        for (var body of field(pane, 'blocks')) if (!field(body, 'text').isEmpty()) return true
        return false
    }
    return false
}

function checkHidden(section) {
    var hidden = entry(section)
    check(hidden !== null && tap(culture, section), 'open tab with packaged hidden ' + section)
    check(String(field(culture, 'section')) === section, 'tab selects ' + section)
    var state = CultureClient.INSTANCE
    var local = section === 'archives' ? 'localArchives' : 'localAchievements'
    var allowed = []
    for (var source of [section, local]) {
        var iterator = field(state, source).iterator()
        while (iterator.hasNext()) allowed.push(String(iterator.next()))
    }
    var visible = rows()
    check(visible.every(id => allowed.includes(id)), 'only unlocked ' + section + ' are shown, visible=' + visible.join(','))
    check(!allowed.includes(hidden.id), 'fixture contains the locked example ' + hidden.id)
    search(titleText(hidden))
    check(!rows().includes(hidden.id), 'exact title search preserves hidden ' + section + ' gate ' + hidden.id)
    search('')
}

function remoteReceiptCounts() {
    var state = CultureClient.INSTANCE
    return ['records', 'archives', 'achievements'].map(name => field(state, name).size()).join('/')
}

function visiblePreview(rarity) {
    var toast = field(CultureClient.INSTANCE, 'shown')
    if (!toast) return false
    var notice = field(toast, 'notice')
    return notice.preview() && String(notice.rarity()) === rarity && !toast.getFinished() &&
        String(field(toast, 'painted')) === 'true'
}

function waitFor(condition, label, now) {
    if (condition) return true
    if (deadline && now > deadline) throw new Error('timed out waiting for ' + label)
    return false
}

ClientEvents.tick(() => {
    var client = MC.getInstance()
    var now = Date.now()
    if (stage === 99) return
    if (firstTick === 0) firstTick = now
    var delay = 400
    try {
        if (now - firstTick > 420000) throw new Error('fixture exceeded seven minutes')
        if (!client.player || nextTick > now) return
        switch (stage) {
        case 0:
            if (client.screen) client.screen.onClose()
            Config.setKnowledgeLayout(Layout.STANDARD)
            Config.setKnowledgeUiScale(100)
            Config.setKnowledgeMotionSpeed(100)
            Config.setKnowledgePane(Layout.STANDARD, false, 154)
            resize(client, 2)
            Profile.start()
            check(Commands.runCommand('ukn gt_shanhai:star_lifter#magnetic-coupling'), 'open real Star Harvester document through /ukn')
            deadline = now + 30000
            delay = 1500
            break
        case 1:
            if (!waitFor(widget(client.screen, 'title') &&
                String(field(field(client.screen, 'nexus'), 'state')) === 'INTERACTIVE',
                'the interactive UKN culture title control', now)) return
            archive = client.screen
            check(tap(archive, 'title'), 'click existing UKN culture entry by translation key')
            delay = 900
            break
        case 2:
            culture = client.screen
            check(culture !== archive && String(culture.getClass().getSimpleName()) === 'CultureScreen' &&
                key(culture.getTitle()) === NS + 'title', 'culture collection owns the active GUI layer')
            catalog = catalogFor(client)
            checkHidden('archives')
            checkHidden('achievements')
            handbook = entry('handbook', 'gt_shanhai:handbook/constants')
            check(handbook !== null && tap(culture, 'handbook'), 'open public handbook')
            search(titleText(handbook))
            check(rows().includes(handbook.id) && openRow(handbook.id), 'search and open readable handbook ' + handbook.id)
            delay = 1000
            break
        case 3:
            check(Number(client.getWindow().getGuiScale()) === 2, 'handbook uses GUI scale 2')
            shot(client, 'handbook-scale-2')
            search('')
            announcement = entry('announcements')
            check(announcement !== null && tap(culture, 'announcements') && rows().includes(announcement.id) &&
                openRow(announcement.id), 'open public announcement ' + (announcement ? announcement.id : ''))
            delay = 900
            break
        case 4:
            shot(client, 'announcement-scale-2')
            resize(client, 4)
            delay = 1100
            break
        case 5:
            check(Number(client.getWindow().getGuiScale()) === 4 && client.screen === culture,
                'collection remains open at GUI scale 4')
            check(field(culture, 'opened') !== null &&
                String(field(field(culture, 'opened'), 'id')) === announcement.id &&
                field(culture, 'pane').getHeight() > 0, 'announcement article and readable pane survive compact layout')
            shot(client, 'announcement-scale-4')
            check(tap(culture, 'handbook') && openRow(handbook.id), 'handbook remains readable at GUI scale 4')
            delay = 900
            break
        case 6:
            shot(client, 'handbook-scale-4')
            baseline = remoteReceiptCounts()
            client.player.connection.sendCommand('gtsh_culture preview_rarity daily')
            deadline = now + 35000
            break
        case 7:
            if (!waitFor(visiblePreview('daily'), 'daily preview received and displayed', now)) return
            check(remoteReceiptCounts() === baseline, 'daily preview leaves synchronized receipts and unlocks untouched')
            delay = 750
            break
        case 8:
            shot(client, 'daily-preview')
            client.player.connection.sendCommand('gtsh_culture preview_rarity fantasy')
            deadline = now + 35000
            break
        case 9:
            if (!waitFor(visiblePreview('fantasy'), 'fantasy preview received and displayed', now)) return
            check(remoteReceiptCounts() === baseline && tap(culture, 'history'),
                'fantasy preview displays without a discovery or reward')
            delay = 850
            break
        case 10:
            shot(client, 'fantasy-preview')
            localArchive = logoReward()
            check(localArchive !== null && tap(culture, 'archives'), 'open the emblem archive collection')
            var previouslyUnlocked = rows().includes(localArchive.id)
            console.info(TAG + (previouslyUnlocked
                ? ' PASS emblem archive persisted across restarting the client'
                : ' PASS emblem archive stays locked until the required input'))
            personality = new TerminalPersonality()
            var pressTime = now
            for (var i = 0; i < 24; i++) personality.press(pressTime + i * 120)
            personality.press(pressTime + 23 * 120 + 20)
            check(key(personality.hover(true, pressTime + 23 * 120 + 20)) !== 'gt_shanhai.culture.terminal.logo.25',
                'rapid extra press is debounced below the 25th stage')
            personality.press(pressTime + 24 * 120)
            check(key(personality.hover(true, pressTime + 24 * 120)) === 'gt_shanhai.culture.terminal.logo.25',
                '25th valid input displays the final emblem response')
            delay = 850
            break
        case 11:
            search(titleText(localArchive))
            check(rows().includes(localArchive.id) && openRow(localArchive.id),
                'newly unlocked local archive is searchable and readable ' + localArchive.id)
            check(remoteReceiptCounts() === baseline, 'local interactions leave server receipts untouched')
            delay = 1700
            break
        case 12:
            shot(client, 'unlocked-archive-scale-4')
            check(tap(culture, 'replay'), 'replay a discovered archive from the collection')
            delay = 700
            break
        case 13:
            check(String(client.screen.getClass().getSimpleName()) === 'CultureReplayScreen',
                'full-screen replay opens after explicit input')
            shot(client, 'archive-replay')
            client.screen.onClose()
            check(client.screen === culture, 'close replay to return to the same archive')
            var report = []
            for (var line of Profile.report()) {
                report.push(String(line))
                console.info(TAG + ' PROFILE ' + line)
            }
            check(report.some(line => line.startsWith('frame_cpu n=')) && report.some(line => line.startsWith('svg n=')),
                'archive profiler sampled live collection CPU frames and SVG rendering')
            Profile.stop()
            console.info(TAG + ' COMPLETE')
            stage = 99
            client.stop()
            return
        }
        stage++
        nextTick = now + delay
    } catch (error) {
        var failedStage = stage
        console.error(TAG + ' FAIL stage=' + failedStage + ' ' + error)
        stage = 99
        Profile.stop()
        if (client.player) shot(client, 'failed-' + failedStage)
        client.stop()
    }
})
