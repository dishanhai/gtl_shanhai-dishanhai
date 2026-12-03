// Author: dishanhai
// Client-only. Combine with guixu_memorial_audio_acceptance.js for the original-score run.
// Use the disposable engineering fixture world with 10,000 memorial rows and a valid White Address receipt.
var MC = Java.loadClass('net.minecraft.client.Minecraft')
var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
var Forge = Java.loadClass('net.minecraftforge.client.ForgeHooksClient')
var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
var Component = Java.loadClass('net.minecraft.network.chat.Component')
var Util = Java.loadClass('net.minecraft.Util')
var IdentityMap = Java.loadClass('java.util.IdentityHashMap')
var Score = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.GuixuMemorialScore')
var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
var Opening = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$NexusOpening')
var Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$GuixuMemorialQuality')
var Ui = Java.loadClass('com.dishanhai.sh_better_ui.client.api.ShBetterUiApi')
var Settings = Java.loadClass('com.dishanhai.sh_better_ui.config.ClientUiSettings')
var Pos = Java.loadClass('net.minecraft.core.BlockPos')
var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
var Face = Java.loadClass('net.minecraft.core.Direction')
var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
var Machine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
var target = new Pos(1313, 190, 1129)
var stage = 0, after = 0, deadline = 0, reader, parent, pane, reading, started, cached, terminal, hostStamp, hit
var pagesTraversed = 0, maxLines = 0, pressureRows
var visits = 0, soaking = false
var audio, contrastCaptured = false
var fullQualityReady = false

function verify(value, label) {
    if (!value) throw new Error(label)
    console.info('[GUIXU-MEMORIAL] PASS ' + label)
}

function member(value, name) {
    var item = value.getClass().getDeclaredField(name)
    item.setAccessible(true)
    return item
}

function field(value, name) {
    return member(value, name).get(value)
}

function same(first, second) {
    var reference = new IdentityMap()
    reference.put(first, true)
    return reference.containsKey(second)
}

function shot(game, name) {
    Screenshot.grab(game.gameDirectory, 'guixu-memorial-' + name + '.png', game.getMainRenderTarget(), () => {})
}

function percentiles(nanoseconds) {
    var sorted = nanoseconds.slice().sort((a, b) => a - b)
    return [0.50, 0.95, 0.99].map(fraction =>
        (sorted[Math.ceil(sorted.length * fraction) - 1] / 1000000).toFixed(3)).join('/')
}

function capture(game, screen, name, frames, draw, size) {
    var TextureTarget = Java.loadClass('com.mojang.blaze3d.pipeline.TextureTarget')
    var Graphics = Java.loadClass('net.minecraft.client.gui.GuiGraphics')
    var GL15 = Java.loadClass('org.lwjgl.opengl.GL15C')
    var GL33 = Java.loadClass('org.lwjgl.opengl.GL33C')
    var Render = Java.loadClass('com.mojang.blaze3d.systems.RenderSystem')
    var Matrix = Java.loadClass('org.joml.Matrix4f')
    var Sorting = Java.loadClass('com.mojang.blaze3d.vertex.VertexSorting')
    var window = game.getWindow()
    var windowWidth = size ? size[0] : window.getWidth(), windowHeight = size ? size[1] : window.getHeight()
    var oldScale = window.getGuiScale(), oldWidth = window.getGuiScaledWidth(), oldHeight = window.getGuiScaledHeight()
    var testScale = size ? size[2] : oldScale
    var logicalWidth = Math.ceil(windowWidth / testScale), logicalHeight = Math.ceil(windowHeight / testScale)
    var widthField, heightField, actualWidth, actualHeight
    var target = new TextureTarget(windowWidth, windowHeight, true, false)
    var graphics = new Graphics(game, game.renderBuffers().bufferSource())
    var stack = Render.getModelViewStack()
    var projection = new Matrix(Render.getProjectionMatrix()), sorting = Render.getVertexSorting()
    var submit = [], gpu = [], queries = []
    if (size) {
        widthField = windowField(window, 'framebufferWidth', 'f_85361_')
        heightField = windowField(window, 'framebufferHeight', 'f_85362_')
        actualWidth = widthField.getInt(window)
        actualHeight = heightField.getInt(window)
        widthField.setInt(window, windowWidth)
        heightField.setInt(window, windowHeight)
        window.setGuiScale(testScale)
        screen.resize(game, logicalWidth, logicalHeight)
    }
    stack.pushPose()
    stack.setIdentity()
    stack.translate(0, 0, -2000)
    Render.applyModelViewMatrix()
    Render.setProjectionMatrix(new Matrix().setOrtho(
        0, logicalWidth, logicalHeight, 0, 1000, 3000), Sorting.ORTHOGRAPHIC_Z)
    try {
        target.setClearColor(0.031, 0.047, 0.078, 1)
        for (var i = frames ? -12 : 0; i < Math.max(1, frames); i++) {
            target.clear(false)
            target.bindWrite(true)
            var sample = frames > 0 && i >= 0
            if (sample) {
                queries.push(GL15.glGenQueries())
                GL15.glBeginQuery(GL33.GL_TIME_ELAPSED, queries[queries.length - 1])
            }
            var start = Util.getNanos()
            try {
                if (draw) draw(graphics)
                else screen.render(graphics, -1, -1, 0)
                graphics.flush()
            } finally {
                if (sample) GL15.glEndQuery(GL33.GL_TIME_ELAPSED)
            }
            if (sample) submit.push(Number(Util.getNanos() - start))
        }
        for (var query of queries) gpu.push(Number(GL33.glGetQueryObjectui64(query, GL15.GL_QUERY_RESULT)))
        Screenshot.grab(game.gameDirectory, 'offscreen-' + name + '.png', target, () => {})
        if (frames) console.info('[GUIXU-MEMORIAL-PERF] ' + name + ' ' + windowWidth + 'x' + windowHeight + ' scale=' + testScale +
            ' samples=' + frames + ' submit_p50/p95/p99_ms=' + percentiles(submit) +
            ' gpu_p50/p95/p99_ms=' + percentiles(gpu))
    } finally {
        for (var query of queries) GL15.glDeleteQueries(query)
        stack.popPose()
        Render.applyModelViewMatrix()
        Render.setProjectionMatrix(projection, sorting)
        target.destroyBuffers()
        game.getMainRenderTarget().bindWrite(true)
        if (size) {
            widthField.setInt(window, actualWidth)
            heightField.setInt(window, actualHeight)
            window.setGuiScale(oldScale)
            screen.resize(game, oldWidth, oldHeight)
        }
    }
}

function windowField(window, mapped, production) {
    try { return member(window, mapped) } catch (error) { return member(window, production) }
}

// LDLib composites from its own framebuffer into the active Minecraft frame.
function capturePresentedFrame(game, name) {
    var TextureTarget = Java.loadClass('com.mojang.blaze3d.pipeline.TextureTarget')
    var GL30 = Java.loadClass('org.lwjgl.opengl.GL30C')
    var main = game.getMainRenderTarget()
    var width = targetInt(main, 'width', 'f_83915_')
    var height = targetInt(main, 'height', 'f_83916_')
    var target = new TextureTarget(width, height, false, false)
    try {
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, targetInt(main, 'frameBufferId', 'f_83920_'))
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, targetInt(target, 'frameBufferId', 'f_83920_'))
        GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, width, height,
            GL30.GL_COLOR_BUFFER_BIT, GL30.GL_NEAREST)
        Screenshot.grab(game.gameDirectory, 'offscreen-' + name + '.png', target, () => {})
    } finally {
        target.destroyBuffers()
        game.getMainRenderTarget().bindWrite(true)
    }
}

function targetInt(target, mapped, production) {
    var type = target.getClass().getSuperclass()
    var item
    try { item = type.getDeclaredField(mapped) } catch (error) { item = type.getDeclaredField(production) }
    item.setAccessible(true)
    return item.getInt(target)
}

function backgroundCaptures(game, screen) {
    var Scene = Java.loadClass('com.dishanhai.gt_shanhai.client.gui.guixu.GuixuMemorialSky$Scene')
    var sky = field(screen, 'sky')
    var window = game.getWindow()
    for (var name of ['BLACK', 'WHITE', 'COVER', 'HISTORY', 'THANKS', 'READING']) {
        var scene = Scene.valueOf(name)
        capture(game, screen, 'background-' + name.toLowerCase(), 0, graphics => {
            sky.render(graphics, window.getGuiScaledWidth(), window.getGuiScaledHeight(), scene,
                true, false, 2, false, true, 16, 1, 0, 0, 1, 1)
        })
    }
}

function archiveStateCaptures(game, screen) {
    var State = Java.loadClass('com.dishanhai.gt_shanhai.common.culture.GuixuMemorial$State')
    var Snapshot = Java.loadClass('com.dishanhai.gt_shanhai.common.culture.GuixuMemorial$Snapshot')
    var Collections = Java.loadClass('java.util.Collections')
    var update = screen.getClass().getDeclaredMethod('update', Snapshot)
    update.setAccessible(true)
    var original = field(screen, 'snapshot')
    try {
        for (var name of ['EMPTY', 'MISSING']) {
            update.invoke(screen, new Snapshot(State.valueOf(name), Collections.emptyList(), Collections.emptyList(), null))
            renderArchive(game, screen, 'data-' + name.toLowerCase())
        }
    } finally { update.invoke(screen, original) }
}

function sampleGameFrames(game, name) {
    var framesBefore = []
    for (var sample of game.getFrameTimer().getLog()) if (sample > 0) framesBefore.push(Number(sample))
    if (framesBefore.length) console.info('[GUIXU-MEMORIAL-PERF] ' + name +
        ' game_frame_p50/p95/p99_ms=' + percentiles(framesBefore))
}

function renderArchive(game, screen, name, frames) {
    sampleGameFrames(game, name)
    var transition = String(screen.getClass().getSimpleName()) === 'GuixuMemorialScreen'
        ? member(screen, 'chapterChanged') : null
    var startedAt = transition ? transition.getLong(screen) : 0
    try {
        if (transition) transition.setLong(screen, 0)
        var draw = null
        if (transition && !frames && !field(screen, 'contrast') && Config.guixuMemorialBackdrop()) {
            var scene = screen.getClass().getDeclaredMethod('scene')
            scene.setAccessible(true)
            var view = scene.invoke(screen)
            var window = game.getWindow()
            var sky = field(screen, 'sky')
            draw = graphics => {
                sky.render(graphics, window.getGuiScaledWidth(), window.getGuiScaledHeight(), view,
                    true, false, 2, false, true, 16, 1, 0, 0,
                    Config.guixuMemorialLight(), Config.guixuMemorialHalo())
                screen.render(graphics, -1, -1, 0)
            }
        }
        capture(game, screen, name, frames || 0, draw)
    } finally {
        if (transition) transition.setLong(screen, startedAt)
    }
}

function captureOpening(game, screen) {
    var startedField = member(screen, 'started')
    var openingField = member(screen, 'opening')
    var priorStarted = startedField.getLong(screen), priorOpening = openingField.getBoolean(screen)
    try {
        openingField.setBoolean(screen, true)
        for (var elapsed of [80, 320, 640, 1090]) {
            startedField.setLong(screen, Number(Util.getMillis()) - elapsed)
            capture(game, screen, 'opening-' + elapsed + 'ms', 0)
        }
    } finally {
        startedField.setLong(screen, priorStarted)
        openingField.setBoolean(screen, priorOpening)
    }
}

function press(screen, code, modifiers) {
    screen.keyPressed(code, 0, modifiers || 0)
    screen.keyReleased(code, 0, modifiers || 0)
}

function click(screen, id) {
    var button = field(screen, 'buttons').get(id)
    if (!button || !button.active) throw new Error('unavailable control ' + id)
    var x = button.getX() + button.getWidth() / 2, y = button.getY() + button.getHeight() / 2
    screen.mouseClicked(x, y, 0)
    screen.mouseReleased(x, y, 0)
}

function chapter(screen, name) {
    if (!field(screen, 'buttons').containsKey('chapter.' + name)) click(screen, 'contents')
    click(screen, 'chapter.' + name)
}

function openTerminalArchive(screen, overview) {
    var x = overview.getPositionX() + overview.getSizeWidth() - 22
    var y = overview.getPositionY() + overview.getSizeHeight() - 8
    screen.mouseClicked(x, y, 0)
    screen.mouseReleased(x, y, 0)
}

function findWidget(widgets, name) {
    for (var widget of widgets) {
        if (String(widget.getClass().getSimpleName()) === name) return widget
        if (widget.widgets) {
            var child = findWidget(widget.widgets, name)
            if (child) return child
        }
    }
    return null
}

function scale(game, value) {
    var window = game.getWindow()
    window.setGuiScale(value)
    var w = window.getGuiScaledWidth(), h = window.getGuiScaledHeight()
    game.screen.resize(game, w, h)
    Forge.resizeGuiLayers(game, w, h)
}

function display(contrast, reduced) {
    var current = Settings.current()
    return Ui.settings().save(current.withDisplay(contrast, reduced, current.widgetBackdropBlur()))
}

function openHistoryEntry(screen) {
    var name = String(Component.translatable('gt_shanhai.guixu.memorial.title').getString())
    pane = field(screen, 'main')
    for (var block of field(pane, 'blocks')) for (var action of field(block, 'actions')) {
        if (String(field(action, 'label').getString()) !== name) continue
        var y = Number(field(block, 'top')) + Number(field(action, 'top')) + Number(field(action, 'height')) / 2
        pane.jump(Math.max(0, y - pane.getHeight() / 2))
        reading = pane.readingPosition()
        var x = pane.getContentLeft() + Number(field(block, 'left')) + Number(field(action, 'left')) + 12
        y += pane.getY() - Math.round(pane.getOffset() - Number(field(pane, 'pageOffset')))
        return screen.mouseClicked(x, y, 0) && screen.mouseReleased(x, y, 0)
    }
    return false
}

function workingFacts(game) {
    var host = Machine.getMachine(game.level, target)
    return String(host.hasEngineLink()) + ':' + String(host.isHostWhiteHoleUnlocked()) + ':' + String(host.isFormed())
}

ClientEvents.tick(() => {
    var game = MC.getInstance(), now = Date.now()
    if (!game.player || stage === 99) return
    if (!after) after = now + 6500
    if (after > now) return
    var wait = 650
    try {
        if (stage === 0) {
            Config.setNexusOpening(Opening.OFF)
            Config.setGuixuMemorialMuted(false)
            Config.setGuixuMemorialBackdrop(true)
            Config.setGuixuMemorialTextScale(100)
            display(false, false)
            if (typeof createGuixuMemorialAudioAcceptance === 'function') {
                audio = createGuixuMemorialAudioAcceptance(() => {
                    var original = reading
                    try {
                        verify(openHistoryEntry(parent), 'reopened the authored UKN archive entry')
                        return game.screen
                    } finally {
                        reading = original
                    }
                }, click, verify)
            }
            verify(Commands.runCommand('ukn gt_shanhai:guixu#primordial'), 'opened engineering history in UKN')
            scale(game, 2)
            wait = 6500
        } else if (stage === 1) {
            parent = game.screen
            renderArchive(game, parent, 'knowledge-entry')
            verify(openHistoryEntry(parent), 'opened memorial using the authored UKN control')
            reader = game.screen
            deadline = now + 20000
        } else if (stage === 2) {
            var data = field(reader, 'snapshot')
            if (String(data.getState()) === 'LOADING' && now < deadline) return
            if (audio && !audio.waitForTrack(game, reader, deadline)) return
            verify(String(data.getState()) === 'ARCHIVED' && data.getRows().size() === 10000 &&
                data.getReceipts().size() === 1, 'read all committed rows and the archive receipt over Forge')
            verify(String(field(reader, 'wide')) === 'true', 'three columns at wide GUI scale')
            if (!audio) verify(Score.blocksBackground() && field(Score.INSTANCE, 'track') == null, 'asset absent, no fallback music')
            started = field(reader, 'started')
            if (String(field(reader, 'opening')) === 'true') click(reader, 'skip')
            verify(field(reader, 'cover') == true, 'visit presents the cover before reading')
            captureOpening(game, reader)
            renderArchive(game, reader, 'cover')
            capture(game, reader, 'cover-scale1', 0, null, [game.getWindow().getWidth(), game.getWindow().getHeight(), 1])
            backgroundCaptures(game, reader)
            click(reader, 'enter')
            renderArchive(game, reader, 'overview')
            click(reader, 'chapter.timeline')
            cached = field(reader, 'lines')
        } else if (stage === 3) {
            if (!fullQualityReady) {
                shot(game, 'wide')
                renderArchive(game, reader, 'timeline', 48)
                verify(same(field(reader, 'lines'), cached) && cached.size() < 200,
                    'idle frames reused the bounded page layout (' + cached.size() + ' lines)')
                Config.setGuixuMemorialQuality(Quality.HIGH)
                fullQualityReady = true
                after = now + 1600
                return
            }
            capturePresentedFrame(game, 'timeline-full-quality-presented')
            renderArchive(game, reader, 'timeline-full-quality', 48)
            Config.setGuixuMemorialQuality(Quality.AUTO)
            for (var size of [[1280, 720, 2], [1920, 1080, 2], [2560, 1440, 2], [3840, 2160, 3], [800, 700, 2]]) {
                capture(game, reader, 'timeline-' + size[0] + 'x' + size[1] + '-scale' + size[2],
                    size[0] === 1920 ? 48 : 0, null, size)
            }
            // At scale 2 this page can fit in its entirety. Check scrolling at a smaller logical height.
            scale(game, 4)
            press(reader, 267)
            var offset = Number(field(reader, 'targetScroll'))
            verify(offset > 0, 'PageDown scrolls the document')
            click(reader, 'next')
            click(reader, 'history_back')
            verify(Number(field(reader, 'page')) === 0 && Number(field(reader, 'targetScroll')) === offset,
                'history restored chapter, page and reading position')
            press(reader, 268)
            var first = reader.getFocused()
            press(reader, 258)
            var next = reader.getFocused()
            press(reader, 258, 1)
            verify(!same(first, next) && same(reader.getFocused(), first), 'Tab and Shift+Tab change and restore focus')
            scale(game, 2)
        } else if (stage === 4) {
            if (!pressureRows) {
                pressureRows = field(reader, 'snapshot').getRows()
                click(reader, 'search')
                field(reader, 'fields').get('search.query').setValue('10099')
                field(reader, 'fields').get('search.from').setValue('10099')
                field(reader, 'fields').get('search.to').setValue('10099')
                click(reader, 'filter.apply')
                verify(field(reader, 'filteredRows').size() === 1, 'search and tick range found the persisted last event')
                click(reader, 'search')
                for (var name of ['query', 'from', 'to']) field(reader, 'fields').get('search.' + name).setValue('')
                click(reader, 'filter')
                click(reader, 'filter.apply')
                verify(field(reader, 'filter') != null, 'event filter selected a persisted event category')
                click(reader, 'search')
                for (var i = 0; i < 2; i++) click(reader, 'filter')
                click(reader, 'filter.apply')
                verify(field(reader, 'filter') == null, 'event filter returned to the complete timeline')
                click(reader, 'latest')
                click(reader, 'body.focus')
                if (field(reader, 'expanding') == null) press(reader, 257)
                verify(field(reader, 'expanding') != null, 'keyboard expanded a verified timeline row')
                renderArchive(game, reader, 'timeline-selected')
                press(reader, 264)
                var focus = String(field(reader, 'focusedAction')), scroll = Number(field(reader, 'scroll'))
                press(reader, 257)
                verify(String(field(reader, 'drawer')) === 'EVIDENCE', 'keyboard opened evidence for the focused row')
                renderArchive(game, reader, 'evidence-drawer')
                press(reader, 256)
                verify(String(field(reader, 'drawer')) === 'NONE' &&
                    String(field(reader, 'focusedAction')) === focus && Number(field(reader, 'scroll')) === scroll,
                    'closing evidence restored the source action and reading position')
            }
            for (var i = 0; i < 12 && pagesTraversed < 416; i++, pagesTraversed++) {
                click(reader, 'next')
                maxLines = Math.max(maxLines, field(reader, 'lines').size())
            }
            if (pagesTraversed < 416) { after = now + 50; return }
            verify(Number(field(reader, 'page')) === 416 && maxLines < 200 &&
                field(reader, 'historyBack').size() === 64 && same(field(reader, 'snapshot').getRows(), pressureRows),
                'traversed all 417 pages with bounded layout and navigation caches')
            click(reader, 'latest')
            scale(game, 4)
            verify(String(field(reader, 'wide')) === 'false' && Number(field(reader, 'started')) === Number(started),
                'GUI resize switched to the reader layout without replaying the opening')
            click(reader, 'contents')
            verify(String(field(reader, 'drawer')) === 'CONTENTS', 'narrow contents drawer opened')
        } else if (stage === 5) {
            shot(game, 'drawer')
            press(reader, 264)
            press(reader, 257)
            verify(String(field(reader, 'chapter')) === 'PARTICIPATION' && String(field(reader, 'drawer')) === 'NONE',
                'arrow and Enter select a chapter and close the drawer')
            renderArchive(game, reader, 'participation')
            click(reader, 'map')
            var map = field(reader, 'map'), x = Number(field(map, 'left')) + 36, y = Number(field(map, 'plotTop')) + 20
            reader.mouseScrolled(x, y, 1)
            verify(Number(field(map, 'zoom')) > 1, 'the wheel zoomed inside the map')
            click(reader, 'map.reset')
            verify(Number(field(map, 'zoom')) === 1, 'map reset restored the original zoom')
            renderArchive(game, reader, 'space-map')
            press(reader, 256)
            verify(same(game.screen, reader) && String(field(reader, 'drawer')) === 'NONE', 'Escape closes the map before leaving')
        } else if (stage === 6) {
            shot(game, 'narrow')
            renderArchive(game, reader, 'narrow')
            click(reader, 'reading')
            verify(String(field(reader, 'view')) === 'READING', 'reader mode hides the spatial layout')
            click(reader, 'settings')
            renderArchive(game, reader, 'settings')
            click(reader, 'immersive')
            click(reader, 'setting.background')
            verify(!Config.guixuMemorialBackdrop(), 'archive backdrop can be disabled independently')
            click(reader, 'setting.background')
            click(reader, 'setting.font')
            verify(Number(Config.guixuMemorialTextScale()) === 110, 'archive text size setting applies')
            Config.setGuixuMemorialTextScale(100)
            click(reader, 'settings.close')
            scale(game, 2)
            verify(String(field(reader, 'view')) === 'IMMERSIVE' && Number(field(reader, 'started')) === Number(started),
                'immersive layout preserved the existing visit')
            renderArchive(game, reader, 'immersive')
            press(reader, 256)
            chapter(reader, 'evidence')
            renderArchive(game, reader, 'evidence')
            chapter(reader, 'thanks')
            renderArchive(game, reader, 'thanks')
            Config.setGuixuMemorialQuality(Quality.STATIC)
            renderArchive(game, reader, 'static-background')
            Config.setGuixuMemorialQuality(Quality.AUTO)
            chapter(reader, 'overview')
            archiveStateCaptures(game, reader)
            chapter(reader, 'thanks')
            scale(game, 4)
            verify(display(true, true), 'enabled high contrast and reduced motion through the shared preferences')
            if (audio) {
                audio.sameSource(game, reader, 'chapter, evidence, layout and display changes retained the original source')
            } else {
                scale(game, 1)
                click(reader, 'mute')
                click(reader, 'mute')
                scale(game, 4)
                verify(field(Score.INSTANCE, 'track') == null, 'mute and unmute leave the consumed cue silent')
            }
        } else if (stage === 7) {
            if (!contrastCaptured) {
                verify(String(field(reader, 'contrast')) === 'true', 'high contrast reached the live reader')
                shot(game, 'contrast')
                renderArchive(game, reader, 'high-contrast')
                contrastCaptured = true
            }
            if (audio) {
                if (!audio.run(game, reader)) return
            } else press(reader, 256)
            verify(same(game.screen, parent) && same(game.screen.getFocused(), pane), 'returned to original knowledge reader and focus')
            verify(String(pane.readingPosition().getBlock()) === String(reading.getBlock()), 'returned to the knowledge reading anchor after resize')
            game.screen.onClose()
            game.player.connection.sendCommand('tp @s 1316.5 190 1129.5 90 0')
            deadline = now + 40000
            wait = 3000
        } else if (stage === 8) {
            var name = String(game.level.getBlockState(target).getBlock().getDescriptionId())
            if (!name.endsWith('guixu_vision_core') && now < deadline) { after = now + 500; return }
            verify(name.endsWith('guixu_vision_core'), 'located the real terminal fixture: ' + name)
            hostStamp = workingFacts(game)
            hit = new Hit(new Vec(1314, 190.5, 1129.5), Face.EAST, target, false)
            game.gameMode.useItemOn(game.player, Hand.MAIN_HAND, hit)
        } else if (stage === 9) {
            parent = game.screen
            if ((!parent || !parent.getMenu) && now < deadline) {
                game.gameMode.useItemOn(game.player, Hand.MAIN_HAND, hit)
                after = now + 700
                return
            }
            var root = parent.getMenu().getModularUI().mainGroup.widgets
            var frame = findWidget(root, 'GuixuWorkbench')
            if (!frame && now < deadline) {
                after = now + 250
                return
            }
            verify(frame != null, 'found the Guixu workbench in ' + parent.getClass().getSimpleName())
            terminal = frame.getPageContainer().widgets.get(0)
            wait = 1500
        } else if (stage === 10) {
            verify(String(terminal.getClass().getName()).endsWith('GuixuTerminal$Page'), 'opened the Guixu overview')
            capturePresentedFrame(game, 'terminal-entry')
            scale(game, 2)
            shot(game, 'terminal')
            sampleGameFrames(game, 'terminal')
            openTerminalArchive(parent, terminal)
            reader = game.screen
            verify(String(reader.getClass().getSimpleName()) === 'GuixuMemorialScreen', 'terminal uses the same native reader')
            deadline = now + 20000
        } else if (stage === 11) {
            var data = field(reader, 'snapshot')
            if (String(data.getState()) === 'LOADING' && now < deadline) return
            if (audio && !audio.waitForTrack(game, reader, deadline)) return
            verify(data.getRows().size() === 10000 && String(data.getState()) === 'ARCHIVED', 'terminal reads the same committed volume')
            verify(String(field(reader, 'opening')) === 'false', 'reduced motion skips the fresh opening')
            verify(field(reader, 'buttons').get('resume') != null, 'another visit offered the saved reading position')
            click(reader, 'resume')
            verify(String(field(reader, 'chapter')) === 'THANKS', 'continue reading restored the last chapter')
            chapter(reader, 'overview')
            click(reader, 'preview')
            verify(String(field(reader, 'preview')) === 'true', 'static preview can be opened explicitly')
            renderArchive(game, reader, 'preview')
            if (audio) {
                scale(game, 1)
                click(reader, 'mute')
            }
            press(reader, 256)
            verify(same(game.screen, parent), 'returned to the same machine menu and selected terminal')
            capture(game, parent, 'terminal-entry-direct-probe', 0)
            verify(field(reader, 'lines').isEmpty() && field(reader, 'snapshot').getRows().isEmpty(),
                'closing released page and archive data')
            verify(workingFacts(game) === hostStamp && !Score.blocksBackground(), 'visit left host state intact and released audio focus')
            pressureRows = null
            cached = null
            reader = null
            verify(display(false, true), 'repeat visits use the static optical frame with high contrast disabled')
            console.info('[GUIXU-MEMORIAL] SOAK START')
        } else if (stage === 12) {
            if (!soaking) {
                openTerminalArchive(parent, terminal)
                reader = game.screen
                if (same(reader, parent)) throw new Error('repeated terminal visit did not open')
                soaking = true
                deadline = now + 15000
                after = now + 900
                return
            }
            var data = field(reader, 'snapshot')
            if (String(data.getState()) === 'LOADING' && now < deadline) { after = now + 100; return }
            if (String(data.getState()) !== 'ARCHIVED' || data.getRows().size() !== 10000)
                throw new Error('committed volume changed during re-entry')
            press(reader, 256)
            if (!same(parent, game.screen) || !field(reader, 'snapshot').getRows().isEmpty() || Score.blocksBackground())
                throw new Error('closed visit retained data or audio ownership')
            reader = null
            soaking = false
            visits++
            if (visits < 20) { after = now + 1100; return }
            verify(workingFacts(game) === hostStamp, '20 repeated 10,000-row visits returned to the same terminal and released their source data')
            if (audio) Config.setGuixuMemorialMuted(false)
            console.info('[GUIXU-MEMORIAL] COMPLETE')
            stage = 99
            game.stop()
            return
        }
        stage++
        after = now + wait
    } catch (error) {
        console.error('[GUIXU-MEMORIAL] FAILED at stage ' + stage + ': ' + error)
        stage = 99
        game.stop()
    }
})
