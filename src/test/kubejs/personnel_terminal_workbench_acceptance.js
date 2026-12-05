// Isolated Forge acceptance. Use a copy of a pre-personnel world with Star Harvester research and tier history.
// Start that copy with --quickPlaySingleplayer. The fixture changes the disposable employee profile.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Util = Java.loadClass('net.minecraft.Util')
    var Personnel = Java.loadClass('com.dishanhai.gt_shanhai.client.personnel.PersonnelClient')
    var Loading = Java.loadClass('com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences')
    var Culture = Java.loadClass('com.dishanhai.gt_shanhai.client.culture.CultureClient')
    var serviceFilterKey = 'gt_shanhai.personnel.observatory.service_filter.'
    function field(object, name) {
        var klass = object.getClass()
        while (klass) {
            try {
                var f = klass.getDeclaredField(name)
                f.setAccessible(true)
                return f
            } catch (error) { klass = klass.getSuperclass() }
        }
        throw new Error('Missing field ' + name)
    }
    function value(object, name) { return field(object, name).get(object) }
    function fixedAction(screen) {
        try { return value(screen, 'stageAction') } catch (ignored) { return null }
    }

    function click(screen, x, y) {
        screen.mouseMoved(x, y)
        screen.mouseClicked(x, y, 0)
        screen.mouseReleased(x, y, 0)
    }

    function button(screen, key) {
        for (var widget of screen.children()) {
            if (!widget.getMessage || !widget.active || !widget.visible) continue
            var text = widget.getMessage().getContents()
            var actual = text.getKey ? String(text.getKey()) : ''
            if (actual === key || key === 'gt_shanhai.personnel.page.training' && actual === 'gt_shanhai.personnel.training.nav' ||
                    key === 'gt_shanhai.personnel.page.services' && actual === 'gt_shanhai.personnel.service.nav_unread') {
                click(screen, widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2)
                return true
            }
        }
        return false
    }

    function link(screen, id, paneField) {
        var fixed = fixedAction(screen)
        if (fixed && ['start', 'confirm', 'issue', 'initialize', 'train'].includes(id)) {
            if (!fixed.active || !fixed.visible) return false
            var expected = 'gt_shanhai.personnel.terminal.action.'
            var key = String(fixed.getMessage().getContents().getKey())
            if (key !== expected + id && key !== expected + 'retry') return false
            click(screen, fixed.getX() + fixed.getWidth() / 2, fixed.getY() + fixed.getHeight() / 2)
            return true
        }
        var pane = value(screen, paneField || 'pane')
        var blocks = value(pane, 'blocks')
        var target = null, action = null
        for (var block of blocks) {
            for (var candidate of block.getActions()) if (String(candidate.getId()) === id) {
                target = block
                action = candidate
                break
            }
            if (action !== null) break
        }
        if (!action) return false
        pane.jumpTo(target.getId(), 5, true)
        var x = pane.getContentLeft() + target.getLeft() + action.getLeft() + Math.min(12, action.getWidth() / 2)
        var scrollTop = Math.round(pane.getOffset() - Number(value(pane, 'pageOffset')))
        var y = pane.getY() + target.getTop() + target.getVisualOffset() - scrollTop + action.getTop() + action.getHeight() / 2
        click(screen, x, y)
        return true
    }

    function enterText(screen, input) {
        for (var widget of screen.children()) {
            if (!widget.getValue || !widget.charTyped || !widget.active || !widget.visible) continue
            click(screen, widget.getX() + 8, widget.getY() + widget.getHeight() / 2)
            for (var index = 0; index < input.length; index++) screen.charTyped(input.charAt(index), 0)
            return String(widget.getValue()) === input
        }
        return false
    }

    function percentiles(nanoseconds) {
        var sorted = nanoseconds.slice().sort((a, b) => a - b)
        return [0.50, 0.95, 0.99].map(fraction =>
            (sorted[Math.ceil(sorted.length * fraction) - 1] / 1000000).toFixed(3)).join('/')
    }

    function offscreen(game, screen, name, frames, size, prepare, draw) {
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
            if (prepare) prepare()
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
                    if (draw) draw(graphics, logicalWidth, logicalHeight)
                    else screen.render(graphics, -1, -1, 0)
                    graphics.flush()
                } finally {
                    if (sample) GL15.glEndQuery(GL33.GL_TIME_ELAPSED)
                }
                if (sample) submit.push(Number(Util.getNanos() - start))
            }
            for (var query of queries) gpu.push(Number(GL33.glGetQueryObjectui64(query, GL15.GL_QUERY_RESULT)))
            Screenshot.grab(game.gameDirectory, 'offscreen-' + name + '.png', target, () => {})
            if (frames) console.info('[PERSONNEL-WORKSPACE-PERF] ' + name + ' ' + windowWidth + 'x' + windowHeight + ' scale=' + testScale +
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

    function member(object, name) {
        var klass = object.getClass()
        while (klass) {
            try { var field = klass.getDeclaredField(name); field.setAccessible(true); return field }
            catch (error) { klass = klass.getSuperclass() }
        }
        throw new Error('Missing field ' + name)
    }


    var tag = '[PERSONNEL-WORKBENCH]', stage = 0, due = 0, started = Date.now(), employee = '', issued = 0
    var noteId = 'd91bd459-f57e-45ba-ba1e-26068050ec45'
    var noteText = 'Observatory QA fixture'
    var resourceReload = null
    var cultureProbe = null
    var requestedTerminal = false
    var remainingTerminalLayers = 3
    function expect(ok, detail) {
        if (!ok) throw new Error(detail)
        console.info(tag + ' PASS ' + detail)
    }
    function next(ms) {
        stage++
        due = Date.now() + (ms || 450)
    }
    function page(screen) { return String(value(screen, 'page')) }
    function nav(screen, id) { return button(screen, 'gt_shanhai.personnel.page.' + id) }
    function run(screen, id) { expect(link(screen, id), 'activated ' + id) }
    function off(mc, screen, name) { offscreen(mc, screen, name, 0, [1280, 800, 2]) }
    function mainShot(mc, name) {
        Screenshot.grab(mc.gameDirectory, 'workbench-' + name + '.png', mc.getMainRenderTarget(), () => {})
    }
    function motionShot(mc, screen, name) { offscreen(mc, screen, 'motion-' + name, 0) }
    function frames(mc, label) {
        var values = []
        for (var sample of mc.getFrameTimer().getLog()) if (sample > 0) values.push(Number(sample))
        if (values.length) console.info(tag + ' PERF ' + label + ' n=' + values.length +
            ' frame_ms_p50/p95/p99=' + percentiles(values))
    }
    ClientEvents.tick(() => {
        if (stage >= 90 || Date.now() < due) return
        var mc = MC.getInstance(), screen = mc.screen, snapshot = Personnel.INSTANCE.getSnapshot()
        var personnel = screen && String(screen.getClass().getSimpleName()) === 'PersonnelScreen'
        try {
            if (Date.now() - started > 440000) throw new Error('timeout')
            if (!mc.player || mc.overlay !== null || !snapshot || snapshot.getBoolean('unavailable')) return
            if (stage > 0 && ![3, 25, 27, 28, 29, 31, 33, 34, 35, 36, 43].includes(stage) && !personnel) return
            var phase = String(snapshot.getString('phase'))
            switch (stage) {
                case 0:
                    if (!personnel) {
                        if (screen !== null || requestedTerminal) return
                        frames(mc, 'world')
                        requestedTerminal = true
                        mc.getConnection().sendCommand('shpersonnel')
                        due = Date.now() + 500
                        return
                    }
                    expect(snapshot.getBoolean('identityVerified') && snapshot.getBoolean('legacy'),
                        'integrated server authenticated the account and detected the pre-personnel save')
                    Loading.setReduceMotion(true)
                    if (page(screen) === 'WELCOME') button(screen, 'gt_shanhai.personnel.skip_show')
                    next()
                    return
                case 1:
                    off(mc, screen, 'stage-1-identity')
                    offscreen(mc, screen, 'identity-balanced', 70, [1280, 800, 2])
                    if (fixedAction(screen)) {
                        offscreen(mc, screen, 'stage-1-narrow', 0, [960, 720, 3], () => {
                            var action = value(screen, 'stageAction')
                            var body = value(screen, 'pane')
                            var rail = value(screen, 'condensedRail')
                            expect(rail && action.active && body.getHeight() >= 60 &&
                                action.getY() > body.getY() && action.getY() + action.getHeight() < mc.getWindow().getGuiScaledHeight(),
                                'compact phase rail and fixed action remain accessible, body=' + body.getHeight() + ', rail=' + rail)
                            screen.setFocused(action)
                        })
                        var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ArchiveQuality')
                        var quality = Config.current()
                        try {
                            Config.set(Config.LOW)
                            offscreen(mc, screen, 'identity-low', 70, [1280, 800, 2])
                        } finally { Config.set(quality) }
                        var AdvancementToast = Java.loadClass('net.minecraft.client.gui.components.toasts.AdvancementToast')
                        var Id = Java.loadClass('net.minecraft.resources.ResourceLocation')
                        var advancement = mc.getConnection().getAdvancements().getAdvancements().get(new Id('minecraft:story/mine_stone'))
                        expect(advancement !== null && advancement.getDisplay() !== null, 'loaded the vanilla advancement for toast coverage')
                        mc.getToasts().addToast(new AdvancementToast(advancement))
                        next(850)
                        stage = 38
                        return
                    }
                    run(screen, 'start')
                    break
                case 2:
                    if (phase !== 'IDENTITY_REGISTERED') return
                    if (fixedAction(screen)) motionShot(mc, screen, 'phase-identity-confirmed')
                    Loading.setReduceMotion(true)
                    employee = String(snapshot.getString('employeeId'))
                    expect(employee.length > 20, 'server assigned a stable employee number')
                    if (fixedAction(screen)) {
                        run(screen, 'acceptance')
                        expect(page(screen) === 'DECLARATION' &&
                            value(screen, 'pane').jumpTo('acceptance.line.19', 5, true),
                            'public declaration contains the end of the full text before issuance')
                        off(mc, screen, 'declaration-end')
                        value(screen, 'pane').jumpTo('acceptance.title', 0, true)
                        off(mc, screen, 'declaration-reader')
                        screen.keyPressed(256, 0, 0)
                        expect(page(screen) === 'ONBOARDING', 'Escape restored the current certification phase')
                    }
                    run(screen, 'declaration.life')
                    off(mc, screen, 'stage-2-declaration')
                    run(screen, 'declaration.topic.read')
                    break
                case 3:
                    if (!screen || String(screen.getClass().getSimpleName()) !== 'StellarEngineeringArchive' ||
                        String(value(screen, 'nexus').getState()) !== 'INTERACTIVE') return
                    expect(screen && !personnel, 'declaration opened in the knowledge reader')
                    screen.onClose()
                    break
                case 4:
                    expect(page(screen) === 'ONBOARDING' && String(value(screen, 'declarationTheme')) === 'life',
                        'returning preserved the declaration section')
                    run(screen, 'confirm')
                    break
                case 5:
                    if (phase !== 'DECLARATION_CONFIRMED') return
                    off(mc, screen, 'stage-3-credential')
                    Loading.setReduceMotion(false)
                    run(screen, 'issue')
                    expect(String(value(screen, 'pendingAction')) === 'issue', 'signing waited for the server')
                    motionShot(mc, screen, 'credential-request')
                    link(screen, 'issue')
                    next(150)
                    return
                case 6:
                    if (phase !== 'CREDENTIAL_ISSUED' || snapshot.getBoolean('archiveWritePending')) return
                    issued = Number(snapshot.getCompound('history').getLong('CREDENTIAL_ISSUED'))
                    expect(issued > 0 && String(snapshot.getString('employeeId')) === employee, 'signature kept the authoritative number')
                    mainShot(mc, 'credential-early')
                    motionShot(mc, screen, 'credential-issued')
                    Personnel.INSTANCE.send('issue', '')
                    break
                case 7:
                    expect(Number(snapshot.getCompound('history').getLong('CREDENTIAL_ISSUED')) === issued,
                        'repeated issuance kept the original signing time')
                    mainShot(mc, 'credential-mid')
                    motionShot(mc, screen, 'credential-mid')
                    next(1600)
                    return
                case 8:
                    mainShot(mc, 'credential-final')
                    motionShot(mc, screen, 'credential-final')
                    Loading.setReduceMotion(true)
                    off(mc, screen, 'stage-4-initialization')
                    // Exercise client timeout presentation without sending or changing the server archive.
                    field(screen, 'pendingAction').set(screen, 'initialize')
                    field(screen, 'pendingSince').setLong(screen, Util.getMillis() - 6000)
                    screen.tick()
                    expect(Number(value(screen, 'pendingSince')) === 0, 'initialization timeout cleared the client request gate')
                    off(mc, screen, 'initialization-timeout')
                    run(screen, 'initialize')
                    expect(String(value(screen, 'pendingAction')) === 'initialize', 'initialization waited for the server')
                    expect(Number(value(screen, 'pane').getOffset()) === 0,
                        'initialization returned to the pending notice and full credential summary')
                    off(mc, screen, 'initialization-pending')
                    break
                case 9:
                    if (phase !== 'TERMINAL_INITIALIZED') return
                    off(mc, screen, 'stage-5-training')
                    run(screen, 'train')
                    break
                case 10:
                    if (phase !== 'TRAINING_IN_PROGRESS' || page(screen) !== 'TRAINING') return
                    off(mc, screen, 'training-standard')
                    Loading.setReduceMotion(false)
                    motionShot(mc, screen, 'training-focus')
                    Loading.setReduceMotion(true)
                    run(screen, 'pause')
                    break
                case 11:
                    if (!snapshot.getBoolean('paused')) return
                    run(screen, 'pause')
                    break
                case 12:
                    if (snapshot.getBoolean('paused')) return
                    expect(nav(screen, 'profile'), 'opened the profile')
                    off(mc, screen, 'profile-standard')
                    offscreen(mc, screen, 'profile-compact', 0, [854, 480, 2])
                    offscreen(mc, screen, 'profile-ultrawide', 0, [3440, 1440, 2])
                    for (var size of [[1024,576,2], [1280,720,3], [1600,900,2], [1920,1080,3], [2560,1440,3], [3840,2160,4]]) {
                        offscreen(mc, screen, 'profile-' + size[0] + 'x' + size[1] + '-scale' + size[2], 0, size, () => {
                            var profilePane = value(screen, 'pane')
                            expect(profilePane.getHeight() > 28 && profilePane.getWidth() > 140,
                                'profile remained scrollable at ' + size[0] + 'x' + size[1] + ' GUI Scale ' + size[2])
                        })
                    }
                    var Settings = Java.loadClass('com.dishanhai.sh_better_ui.config.ClientUiSettings')
                    var UI = Java.loadClass('com.dishanhai.sh_better_ui.client.api.ShBetterUiApi')
                    var initial = Settings.current()
                    try {
                        expect(UI.settings().save(initial.withDisplay(true, true, initial.widgetBackdropBlur())),
                            'high contrast preference saved in the isolated fixture')
                        off(mc, screen, 'profile-high-contrast')
                    } finally { UI.settings().save(initial) }
                    run(screen, 'credential.fullscreen')
                    break
                case 13:
                    var original = mc.keyboardHandler.getClipboard()
                    try {
                        run(screen, 'credential.copy')
                        expect(String(mc.keyboardHandler.getClipboard()) === employee, 'copied the full authoritative number')
                    } finally { mc.keyboardHandler.setClipboard(original) }
                    expect(button(screen, 'gui.back') && nav(screen, 'training'), 'returned to practical training')
                    break
                case 14:
                    expect(String(snapshot.getCompound('training').getString('terminal_profile')) === 'OBSERVED',
                        'the terminal profile operation produced a real training observation')
                    Loading.setReduceMotion(false)
                    run(screen, 'skip_all')
                    next(150)
                    return
                case 15:
                    if (phase !== 'ONBOARDING_COMPLETED' || snapshot.getBoolean('archiveWritePending')) return
                    expect(String(snapshot.getCompound('training').getString('structure_certify')) === 'SKIPPED',
                        'skipping practice did not award a field pass')
                    if (page(screen) !== 'ONBOARDING') nav(screen, 'onboarding')
                    mainShot(mc, 'completion-early')
                    motionShot(mc, screen, 'ceremony-initial')
                    break
                case 16:
                    mainShot(mc, 'completion-mid')
                    motionShot(mc, screen, 'ceremony-mark')
                    next(1150)
                    stage = 39
                    return
                case 17:
                    mainShot(mc, 'completion-final')
                    motionShot(mc, screen, 'ceremony-completed')
                    Loading.setReduceMotion(true)
                    off(mc, screen, 'stage-6-completed')
                    if (fixedAction(screen)) {
                        expect(nav(screen, 'profile'), 'opened profile to review the welcome')
                        Loading.setReduceMotion(false)
                        run(screen, 'completion.replay')
                        expect(Number(value(screen, 'completionStarted')) > 0, 'profile replay started ceremony presentation')
                        expect(button(screen, 'gt_shanhai.personnel.skip_show') && Number(value(screen, 'completionStarted')) === 0,
                            'skip immediately restored the entire ceremony without changing the server receipt')
                        Loading.setReduceMotion(true)
                    }
                    Loading.setReduceMotion(false)
                    expect(nav(screen, 'engineering'), 'opened engineering history')
                    motionShot(mc, screen, 'navigation-enter')
                    Loading.setReduceMotion(true)
                    stage = 21
                    due = Date.now() + 6500
                    return
                case 21:
                    frames(mc, 'engineering')
                    var qualifications = snapshot.getList('qualifications', 8)
                    var keys = []
                    for (var q = 0; q < qualifications.size(); q++) keys.push(String(qualifications.getString(q)))
                    expect(keys.includes('research.stage_14') && keys.includes('structure_tier_4') &&
                        !keys.some(key => key.startsWith('certification.')),
                        'migration kept research and structural tier without creating unsupported certificates')
                    var recordId
                    for (var block of value(value(screen, 'pane'), 'blocks')) for (var row of block.getActions()) {
                        if (!String(row.getId()).startsWith('qualifications.')) continue
                        recordId = String(row.getId())
                        break
                    }
                    expect(recordId !== undefined, 'the timeline exposed an actual qualification')
                    offscreen(mc, screen, 'engineering-wide', 70, [1600, 900, 2])
                    off(mc, screen, 'engineering-standard')
                    offscreen(mc, screen, 'engineering-compact', 0, [960, 720, 3])
                    offscreen(mc, screen, 'engineering-compact-detail', 0, [960, 720, 3], () => {
                        run(screen, recordId)
                        expect(page(screen) === 'ENGINEERING_DETAIL', 'compact layout opened a separate record detail')
                    })
                    expect(button(screen, 'gui.back') && page(screen) === 'ENGINEERING', 'detail returned to its timeline')
                    run(screen, 'engineering.filter.certification')
                    expect(enterText(screen, 'cert_energy'), 'search accepted a certification identifier')
                    Loading.setReduceMotion(false)
                    expect(nav(screen, 'profile') && nav(screen, 'training') && nav(screen, 'engineering'),
                        'rapid tab clicks remained actionable')
                    Loading.setReduceMotion(true)
                    expect(String(value(screen, 'engineeringQuery')) === 'cert_energy', 'search persisted after switching tabs')
                    var focus = screen.getFocused()
                    var readingPosition = Number(value(screen, 'pane').getOffset())
                    expect(button(screen, 'gt_shanhai.personnel.observatory.enter') && value(screen, 'observing'),
                        'stargazing opened from the engineering workbench')
                    screen.keyPressed(256, 0, 0)
                    expect(!value(screen, 'observing') && page(screen) === 'ENGINEERING' &&
                        String(value(screen, 'engineeringQuery')) === 'cert_energy' &&
                        Number(value(screen, 'pane').getOffset()) === readingPosition &&
                        screen.getFocused() === focus, 'Esc restored the workbench, filter, scroll and focus')
                    expect(button(screen, 'gt_shanhai.personnel.observatory.enter'), 'reentered stargazing after pressing Esc')
                    var Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ArchiveQuality')
                    var quality = Quality.current()
                    try {
                        offscreen(mc, screen, 'observatory', 0, null)
                        Quality.set(Quality.LOW)
                        offscreen(mc, screen, 'observatory-low', 0, [854, 480, 2])
                        Quality.set(Quality.MAX)
                        offscreen(mc, screen, 'observatory-max', 0, [3440, 1440, 2])
                    } finally { Quality.set(quality) }
                    screen.keyPressed(256, 0, 0)
                    expect(!value(screen, 'observing') && page(screen) === 'ENGINEERING',
                        'exited stargazing after offscreen resize and quality changes')
                    break
                case 22:
                    expect(nav(screen, 'services'), 'opened the classified service workbench')
                    offscreen(mc, screen, 'services-wide', 0, [1600, 900, 2])
                    expect(enterText(screen, 'observationfixture-no-results'), 'service search accepted typed text')
                    var noServices = false
                    for (var block of value(value(screen, 'pane'), 'blocks'))
                        noServices = noServices || String(block.getId()) === 'no_services'
                    expect(noServices, 'service search displayed its empty state')
                    var queryField = value(screen, 'serviceSearch')
                    var length = String(queryField.getValue()).length
                    for (var i = 0; i < length; i++) screen.keyPressed(259, 0, 0)
                    expect(String(value(screen, 'serviceQuery')) === '', 'keyboard edits cleared the service search')
                    run(screen, 'favorite.diagnostics')
                    for (var filter of ['all', 'knowledge', 'engineering', 'employees', 'system'])
                        expect(button(screen, serviceFilterKey + filter), 'selected the next service filter from ' + filter)
                    expect(String(value(screen, 'serviceFilter')) === 'FAVORITES', 'opened favorite services')
                    run(screen, 'diagnostics')
                    break
                case 23:
                    var clipboard = mc.keyboardHandler.getClipboard()
                    try {
                        run(screen, 'diagnostic.copy')
                        var summary = String(mc.keyboardHandler.getClipboard())
                        expect(summary.length > 35 && !summary.includes(employee), 'copied service diagnostics without the employee number')
                    } finally { mc.keyboardHandler.setClipboard(clipboard) }
                    offscreen(mc, screen, 'diagnostics-compact', 0, [960, 720, 3])
                    expect(button(screen, 'gui.back'), 'diagnostics returned to services')
                    expect(button(screen, serviceFilterKey + 'favorites') && String(value(screen, 'serviceFilter')) === 'RECENT',
                        'opened recently visited services')
                    var sawDiagnostics = false
                    for (var block of value(value(screen, 'pane'), 'blocks'))
                        for (var action of block.getActions())
                            sawDiagnostics = sawDiagnostics || String(action.getId()) === 'diagnostics'
                    expect(sawDiagnostics, 'recent services included the observed diagnostic visit')
                    expect(button(screen, serviceFilterKey + 'recent'), 'returned to all services')
                    break
                case 24:
                    run(screen, 'career.honors')
                    break
                case 25:
                    expect(screen && String(screen.getClass().getSimpleName()) === 'PersonnelCareerScreen' &&
                        page(screen) === 'HONORS', 'the honor exhibition opened from services')
                    off(mc, screen, 'honors-standard')
                    screen.onClose()
                    break
                case 26:
                    run(screen, 'career.reports')
                    break
                case 27:
                    expect(screen && String(screen.getClass().getSimpleName()) === 'PersonnelCareerScreen' &&
                        page(screen) === 'REPORTS', 'the report workspace opened from services')
                    off(mc, screen, 'reports-standard')
                    expect(button(screen, 'gt_shanhai.personnel.career.generate'), 'requested a report through its control')
                    break
                case 28:
                    if (!snapshot.contains('careerReport') || !snapshot.getCompound('careerReport').getString('id')) return
                    if (!value(screen, 'snapshot').getCompound('careerReport').getString('id')) return
                    var reportId = String(snapshot.getCompound('careerReport').getString('id'))
                    var reports = snapshot.getList('reportArchive', 10)
                    var saved = false
                    for (var i = 0; i < reports.size(); i++) saved = saved || String(reports.getCompound(i).getString('id')) === reportId
                    expect(saved, 'generated report appeared in the saved archive')
                    off(mc, screen, 'reports-generated')
                    expect(button(screen, 'gt_shanhai.personnel.career.story_mode'), 'opened report playback')
                    break
                case 29:
                    off(mc, screen, 'reports-immersive')
                    screen.onClose()
                    expect(!value(screen, 'immersive') && mc.screen === screen, 'Esc exited playback to its report')
                    screen.onClose()
                    break
                case 30:
                    run(screen, 'career.chronicle')
                    break
                case 31:
                    expect(page(screen) === 'CHRONICLE', 'opened the civilization chronicle')
                    off(mc, screen, 'chronicle')
                    screen.onClose()
                    break
                case 32:
                    run(screen, 'service.notes')
                    break
                case 33:
                    expect(screen && String(screen.getClass().getSimpleName()) === 'GuideNotebookScreen',
                        'opened the private notebook from services')
                    var originalClipboard = mc.keyboardHandler.getClipboard()
                    try {
                        mc.keyboardHandler.setClipboard(JSON.stringify({version:3, notes:[{
                            id:noteId, document:'gt_shanhai:humanistic_declaration', body:noteText, type:'NOTE',
                            tags:['observatory-fixture'], createdAt:Date.now(), modifiedAt:Date.now()
                        }]}))
                        expect(button(screen, 'gt_shanhai.ukn.notes.import'), 'imported a private note into the disposable fixture')
                    } finally { mc.keyboardHandler.setClipboard(originalClipboard) }
                    break
                case 34:
                    var imported = false
                    for (var note of value(screen, 'notes')) imported = imported || String(note.getId()) === noteId
                    if (!imported) return
                    off(mc, screen, 'private-notes')
                    expect(link(screen, noteId, 'list'), 'opened the imported note in the private editor')
                    break
                case 35:
                    expect(screen && String(screen.getClass().getSimpleName()) === 'GuideNoteEditor', 'private editor opened')
                    expect(value(screen, 'observatory') !== null, 'private editor inherited the live scene')
                    expect(screen.charTyped('X', 0), 'private editor accepted typed text')
                    off(mc, screen, 'private-note-editor')
                    expect(button(screen, 'gt_shanhai.ukn.notes.save'), 'submitted the private note edit')
                    break
                case 36:
                    if (!screen || String(screen.getClass().getSimpleName()) !== 'GuideNotebookScreen') return
                    var edited = false
                    for (var note of value(screen, 'notes')) edited = edited ||
                        String(note.getId()) === noteId && String(note.getBody()).length === noteText.length + 1
                    if (!edited) return
                    expect(edited, 'private note edit was saved and returned to the notebook')
                    screen.onClose()
                    resourceReload = mc.reloadResourcePacks()
                    break
                case 37:
                    if (!resourceReload.isDone()) return
                    expect(!resourceReload.isCompletedExceptionally(), 'resource reload completed')
                    expect(button(screen, 'gt_shanhai.personnel.observatory.enter'), 'stargazing reopened after resource reload')
                    off(mc, screen, 'observatory-after-reload')
                    screen.keyPressed(256, 0, 0)
                    expect(nav(screen, 'onboarding'), 'completed onboarding remained accessible after returning from observation')
                    mc.getLanguageManager().setSelected('en_us')
                    resourceReload = mc.reloadResourcePacks()
                    stage = 40
                    return
                case 38:
                    offscreen(mc, screen, 'native-toast-safe-area', 0, [960, 720, 3], null, graphics => {
                        screen.render(graphics, -1, -1, 0)
                        mc.getToasts().render(graphics)
                    })
                    Loading.setReduceMotion(false)
                    run(screen, 'start')
                    expect(!link(screen, 'start'), 'fixed identity action prevented repeated requests while pending')
                    off(mc, screen, 'identity-pending')
                    stage = 2
                    due = Date.now() + 450
                    return
                case 39:
                    motionShot(mc, screen, 'ceremony-titles')
                    stage = 17
                    due = Date.now() + 1450
                    return
                case 40:
                    if (!resourceReload.isDone()) return
                    expect(!resourceReload.isCompletedExceptionally(), 'English resources loaded')
                    var Text = Java.loadClass('net.minecraft.network.chat.Component')
                    var declaredTitle = String(Text.translatable('gt_shanhai.personnel.terminal.declaration.title').getString())
                    expect(declaredTitle.startsWith('Universe United Group'), 'English declaration used the canonical organization name')
                    offscreen(mc, screen, 'stage-6-en-us-narrow', 0, [960, 720, 3], () => {
                        expect(String(fixedAction(screen).getMessage().getString()) === 'Open employee workspace' &&
                            value(screen, 'pane').getHeight() >= 60, 'English compact copy kept its scrollable body and primary action')
                    })
                    run(screen, 'finish.declaration')
                    off(mc, screen, 'declaration-en-us')
                    screen.keyPressed(256, 0, 0)
                    mc.getLanguageManager().setSelected('zh_tw')
                    resourceReload = mc.reloadResourcePacks()
                    stage = 41
                    return
                case 41:
                    if (!resourceReload.isDone()) return
                    expect(!resourceReload.isCompletedExceptionally(), 'Traditional Chinese resources loaded')
                    offscreen(mc, screen, 'stage-6-zh-tw-narrow', 0, [960, 720, 3], () => {
                        expect(String(fixedAction(screen).getMessage().getString()) === '進入員工主終端' &&
                            value(screen, 'pane').getHeight() >= 60, 'Traditional Chinese compact copy kept its primary action')
                    })
                    var Notice = Java.loadClass('com.dishanhai.gt_shanhai.common.culture.CultureNotice')
                    var ResourceId = Java.loadClass('net.minecraft.resources.ResourceLocation')
                    var Lists = Java.loadClass('java.util.Collections')
                    cultureProbe = new Notice(new ResourceId('gt_shanhai:qa_terminal_toast'), 'care', '', 'fantasy', 5,
                        'terminal_notification', 'gt_shanhai.culture.ui.notification', 'gt_shanhai.personnel.care.rest',
                        '', '', '', 120, true, 1, 0, 0, true)
                    Culture.receive(Lists.singletonList(cultureProbe), false, Lists.emptySet(), Lists.emptySet())
                    var queue = value(Culture.INSTANCE, 'queue')
                    expect(queue.remove(cultureProbe), 'cultural notice entered the existing queue')
                    queue.addFirst(cultureProbe)
                    field(Culture.INSTANCE, 'next').setLong(Culture.INSTANCE, 0)
                    break
                case 42:
                    expect(value(Culture.INSTANCE, 'queue').contains(cultureProbe),
                        'due cultural notice stayed queued while the certification header was visible')
                    screen.onClose()
                    break
                case 43:
                    if (personnel) {
                        expect(remainingTerminalLayers-- > 0, 'unwound the previous terminal layer before checking the world HUD')
                        screen.onClose()
                        due = Date.now() + 150
                        return
                    }
                    var shown = value(Culture.INSTANCE, 'shown')
                    if (!shown || !cultureProbe.equals(shown.getNotice()) || !shown.getPainted()) return
                    expect(true, 'queued cultural notice rendered after return to the world')
                    console.info(tag + ' COMPLETE')
                    stage = 90
                    mc.stop()
                    return
            }
            next()
        } catch (error) {
            console.error(tag + ' FAIL stage=' + stage + ' ' + String(error))
            if (mc.player) mainShot(mc, 'failure-' + stage)
            stage = 90
            mc.stop()
        }
    })

})()
