// Author: dishanhai
// Run in an isolated Forge fixture. The test resets the fixture's local UKN history.
(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
    var Config = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig')
    var Opening = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$NexusOpening')
    var Motion = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeMotion')
    var Layout = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$KnowledgeLayout')
    var Notes = Java.loadClass('com.dishanhai.uge.GuideNoteType')
    var Profiler = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
    var Access = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.KnowledgeAccess')
    var Inventory = Java.loadClass('net.minecraft.client.gui.screens.inventory.InventoryScreen')
    var Keys = Java.loadClass('com.mojang.blaze3d.platform.InputConstants$Type')
    var KeyMapping = Java.loadClass('net.minecraft.client.KeyMapping')
    var ForgeKey = Java.loadClass('net.minecraftforge.client.event.InputEvent$Key')
    var Forge = Java.loadClass('net.minecraftforge.common.MinecraftForge')
    var Registry = Java.loadClass('net.minecraftforge.registries.ForgeRegistries')
    var Id = Java.loadClass('net.minecraft.resources.ResourceLocation')
    var ItemStack = Java.loadClass('net.minecraft.world.item.ItemStack')
    var Collections = Java.loadClass('java.util.Collections')
    var List = Java.loadClass('java.util.ArrayList')
    var Modifier = Java.loadClass('net.minecraftforge.client.settings.KeyModifier')
    var Context = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.KnowledgeAccessContextManager')
    var Artwork = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.NexusArtwork')
    var Visits = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.NexusVisits')
    var Resources = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.GuideResources')
    var Library = Java.loadClass('com.dishanhai.uge.GuideLibrary')
    var Build = Java.loadClass('com.dishanhai.uge.GuideBuild')
    var state = 0, after = 0, start = 0, archive, inv, binding, record
    var buildMember, buildBefore, worldBinding, worldModifier
    var shots = [320, 900, 1630, 2240, 2990, 3510], shotIndex = 0

    function field(value, name) {
        var member = value.getClass().getDeclaredField(name)
        member.setAccessible(true)
        return member.get(value)
    }
    function pass(value, message) {
        if (!value) throw new Error(message)
        console.info('[UKN-NEXUS] PASS ' + message)
    }
    function kind(screen, name) { return screen && String(screen.getClass().getName()).endsWith(name) }
    function timeline(screen) { return field(screen, 'nexus') }
    function phase(screen) { return String(timeline(screen).getState()) }
    function mode(screen) { return String(timeline(screen).getAccess()) }
    function shot(client, name) {
        Screenshot.grab(client.gameDirectory, 'ukn-nexus-' + name + '.png', client.getMainRenderTarget(), function () {})
    }
    function operate(client, command) {
        pass(Commands.runCommand(command), command + ' accepted')
        start = Date.now()
    }
    function resize(client, width, height, scale) {
        var win = client.getWindow()
        win.setWindowed(width, height)
        client.resizeDisplay()
        win.setGuiScale(scale)
        if (client.screen) client.screen.resize(client, win.getGuiScaledWidth(), win.getGuiScaledHeight())
    }
    function cursor(client, slot) {
        var win = client.getWindow()
        var row = kind(inv, 'CreativeModeInventoryScreen') ? 119 : 150
        GLFW.glfwSetCursorPos(win.getWindow(),
            (inv.getGuiLeft() + 16 + slot * 18) * win.getScreenWidth() / win.getGuiScaledWidth(),
            (inv.getGuiTop() + row) * win.getScreenHeight() / win.getGuiScaledHeight())
    }
    function key(action) { Forge.EVENT_BUS.post(new ForgeKey(68, 32, action, 0)) }
    function report(label) {
        for (var line of Profiler.report()) console.info('[UKN-NEXUS] PROFILE ' + label + ' ' + line)
    }
    ClientEvents.tick(function () {
        var client = MC.getInstance(), now = Date.now(), screen = client.screen, delay = 0
        if (!client.player || state === 99) return
        if (!after) after = now + 3500
        if (now < after) return
        try {
            switch (state) {
            case 0:
                if (screen) { screen.onClose(); after = now + 250; return }
                Config.setNexusAccounts(Collections.emptyList())
                Config.setNexusOpening(Opening.AUTO)
                Config.setKnowledgeMotion(Motion.BALANCED)
                Config.setKnowledgeMotionSpeed(100)
                Config.setKnowledgeLayout(Layout.STANDARD)
                resize(client, 1280, 720, 2)
                client.getWindow().updateVsync(false)
                client.getWindow().setFramerateLimit(144)
                Profiler.start()
                operate(client, 'ukn')
                break
            case 1:
                if (!kind(screen, 'StellarEngineeringArchive')) return
                archive = screen
                pass(mode(screen) === 'FIRST_ACCESS' && phase(screen) === 'ACTIVATING', 'fresh account enters full activation')
                pass(!client.mouseHandler.isMouseGrabbed(), 'archive owns the native cursor')
                var mark = field(field(Artwork.INSTANCE, 'current'), 'mark')
                pass(mark && mark.animated() && new List(mark.diagnostics()).isEmpty(),
                    'official paths compiled with the live UUK SVG backend')
                pass(String(mark.hit(.7, 1024, 1024, 512, 512, Collections.singleton('core'))) === 'core',
                    'the animated official core keeps both axes at its final pose')
                break
            case 2:
                if (shotIndex < shots.length && timeline(screen).getFrame().getFilm() >= shots[shotIndex]) {
                    shot(client, 'phase-' + ++shotIndex)
                }
                if (phase(screen) !== 'INTERACTIVE') return
                pass(now - start >= 3700, 'full sequence lasts ' + (now - start) + ' ms')
                pass(!field(screen, 'skip').visible && field(screen, 'workspaceClip') === null,
                    'finished sequence releases its input and clipping overlay')
                pass(String(field(screen, 'cachedStatus').getContents().getKey()).endsWith('public_ready'),
                    'ready status comes from the published archive')
                report('full')
                screen.onClose()
                pass(phase(screen) === 'SUSPENDING' && client.screen === screen, 'Esc starts closing while preserving screen ownership')
                delay = 320
                break
            case 3:
                pass(!screen && client.mouseHandler.isMouseGrabbed(), 'completed close restores world mouse control')
                operate(client, 'ukn')
                break
            case 4:
                if (!kind(screen, 'StellarEngineeringArchive')) return
                archive = screen
                if (phase(screen) !== 'INTERACTIVE') return
                pass(mode(screen) === 'QUICK_ACCESS', 'second normal access selects quick opening')
                screen.onClose()
                delay = 48
                break
            case 5:
                pass(client.screen === archive && phase(archive) === 'SUSPENDING', 'reopen starts while close still owns the screen')
                operate(client, 'ukn')
                delay = 390
                break
            case 6:
                pass(screen === archive && phase(archive) === 'INTERACTIVE', 'reverse restores the identical screen instance')
                var guide = field(screen, 'guide')
                guide.newNote(false, Notes.NOTE, null)
                pass(kind(client.screen, 'GuideNoteEditor'), 'private editor opened from the real archive')
                field(client.screen, 'field').setValue('Nexus fixture private draft')
                client.screen.onClose()
                archive.onClose()
                delay = 320
                break
            case 7:
                operate(client, 'ukn')
                delay = 460
                break
            case 8:
                pass(kind(screen, 'GuideNoteEditor') && String(field(screen, 'field').getValue()) === 'Nexus fixture private draft',
                    'workspace resumes the uncommitted draft')
                field(screen, 'field').setValue('')
                screen.onClose()
                client.screen.onClose()
                record = String(new List(Config.nexusAccounts()).get(0))
                delay = 320
                break
            case 9:
                Config.setNexusAccounts(Collections.singletonList(record.replace('|1|', '|obsolete|')))
                operate(client, 'ukn')
                delay = 360
                break
            case 10:
                pass(mode(screen) === 'VERSION_UPGRADE', 'obsolete knowledge version selects network reconstruction')
                var skip = field(screen, 'skip')
                var sx = skip.getX() + 3, sy = skip.getY() + 4
                pass(skip.visible && screen.mouseClicked(sx, sy, 0) && screen.getFocused() === skip &&
                    screen.mouseReleased(sx, sy, 0),
                    'click and release skip during activation')
                delay = 360
                break
            case 11:
                pass(phase(screen) === 'INTERACTIVE' && String(new List(Config.nexusAccounts()).get(0)).indexOf('|1|') >= 0,
                    'skipping blends into the workspace and confirms the actual loaded version')
                screen.onClose()
                delay = 300
                break
            case 12:
                Config.setKnowledgeMotion(Motion.REDUCED)
                operate(client, 'ukn')
                break
            case 13:
                if (!kind(screen, 'StellarEngineeringArchive')) return
                pass(mode(screen) === 'REDUCED_MOTION', 'reduced motion takes the opacity-only route')
                resize(client, 858, 550, 3)
                delay = 190
                break
            case 14:
                pass(phase(screen) === 'INTERACTIVE' && field(screen, 'workspaceClip') === null,
                    'resize and GUI Scale 3 settle without a stale clip')
                shot(client, 'compact')
                screen.onClose()
                delay = 240
                break
            case 15:
                Config.setKnowledgeMotion(Motion.BALANCED)
                Config.setNexusOpening(Opening.OFF)
                operate(client, 'ukn')
                delay = 220
                break
            case 16:
                pass(mode(screen) === 'DISABLED' && phase(screen) === 'INTERACTIVE', 'disabled motion opens immediately')
                screen.onClose()
                pass(!client.screen, 'disabled motion closes immediately')
                Config.setNexusOpening(Opening.AUTO)
                resize(client, 1280, 720, 2)
                binding = Access.INSTANCE.getGuiKey().getKey()
                Access.INSTANCE.getGuiKey().setKey(Keys.SCANCODE.getOrCreate(32))
                KeyMapping.resetMapping()
                client.player.getInventory().setItem(0, new ItemStack(Registry.ITEMS.getValue(new Id('gt_shanhai:star_lifter'))))
                client.player.getInventory().setItem(1, new ItemStack(Registry.ITEMS.getValue(new Id('gt_shanhai:star_lifter_beam'))))
                client.setScreen(new Inventory(client.player))
                inv = client.screen
                delay = 300
                break
            case 17:
                cursor(client, 0)
                delay = 220
                break
            case 18:
                key(1)
                delay = 110
                break
            case 19:
                key(0)
                pass(client.screen === inv, 'cancelled hold leaves inventory active')
                delay = 180
                break
            case 20:
                key(1)
                delay = 800
                break
            case 21:
                key(0)
                pass(kind(screen, 'KnowledgeSelector'), 'holding the rebound D scan code on multiple indexes opens selector')
                shot(client, 'selector')
                pass(screen.keyPressed(49, 0, 0), 'number key selects a visible index')
                pass(mode(client.screen) === 'DIRECT_ACCESS', 'selected index opens directly')
                delay = 380
                break
            case 22:
                pass(phase(screen) === 'INTERACTIVE', 'direct access settles on the selected archive')
                screen.onClose()
                delay = 300
                break
            case 23:
                pass(screen === inv, 'archive restores the originating inventory')
                cursor(client, 1)
                delay = 240
                break
            case 24:
                key(1)
                delay = 610
                break
            case 25:
                key(0)
                pass(kind(screen, 'StellarEngineeringArchive') && mode(screen) === 'DIRECT_ACCESS',
                    'single-index item bypasses selector and cinema')
                var old = screen
                operate(client, 'ukn gt_shanhai:star_lifter')
                pass(client.screen === old, 'open command during direct access retargets the existing workspace')
                delay = 350
                break
            case 26:
                pass(String(field(screen, 'readingEntry')) === 'gt_shanhai:star_lifter',
                    'retarget applied the new archive address')
                screen.onClose()
                delay = 320
                break
            case 27:
                pass(screen === inv, 'retargeted archive returns to inventory')
                Access.INSTANCE.getGuiKey().setKey(binding)
                KeyMapping.resetMapping()
                screen.onClose()
                report('mixed')
                field(Visits.INSTANCE, 'attended').clear()
                client.getWindow().setFramerateLimit(15)
                operate(client, 'ukn')
                delay = 250
                break
            case 28:
                if (!kind(screen, 'StellarEngineeringArchive')) return
                if (phase(screen) !== 'INTERACTIVE') return
                pass(mode(screen) === 'SESSION_FIRST_ACCESS', 'confirmed version selects the shorter first access of a fresh session')
                pass(client.getWindow().getFramerateLimit() === 15 && now - start >= 1700 && now - start < 4000,
                    '15 FPS cap preserves elapsed-time progression')
                screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)
                delay = 350
                break
            case 29:
                pass(!screen, 'Escape finishes at low FPS')
                client.getWindow().setFramerateLimit(144)
                buildMember = Resources.INSTANCE.getClass().getDeclaredField('latestBuild')
                buildMember.setAccessible(true)
                buildBefore = buildMember.get(Resources.INSTANCE)
                buildMember.set(Resources.INSTANCE, null)
                Config.setNexusOpening(Opening.OFF)
                operate(client, 'ukn')
                delay = 220
                break
            case 30:
                pass(phase(screen) === 'INTERACTIVE' &&
                    String(field(screen, 'cachedStatus').getContents().getKey()).endsWith('nexus.loading'),
                    'fully open workspace reports unpublished knowledge data as pending')
                pass(String(new List(field(field(screen, 'main'), 'blocks')).get(0).getId()) === 'nexus-pending',
                    'pending archive body reserves its own skeleton')
                shot(client, 'skeleton')
                buildMember.set(Resources.INSTANCE, new Build(Library.Companion.getEMPTY(), Collections.emptyMap(),
                    Collections.emptyList(), Collections.emptySet(), Collections.emptyMap(), Collections.emptyMap(),
                    Collections.emptyMap()))
                delay = 180
                break
            case 31:
                pass(String(field(screen, 'cachedStatus').getContents().getKey()).endsWith('nexus.unavailable'),
                    'published snapshot with the archive missing reports unavailable')
                buildMember.set(Resources.INSTANCE, buildBefore)
                delay = 250
                break
            case 32:
                pass(String(field(screen, 'cachedStatus').getContents().getKey()).endsWith('public_ready'),
                    'publishing real data restores the body without replaying the cinema')
                screen.onClose()
                Config.setNexusOpening(Opening.AUTO)
                var mapping = Access.INSTANCE.getWorldKey()
                worldBinding = mapping.getKey()
                worldModifier = mapping.getKeyModifier()
                mapping.setKeyModifierAndCode(Modifier.NONE, Keys.SCANCODE.getOrCreate(32))
                KeyMapping.resetMapping()
                var server = client.getSingleplayerServer()
                server.execute(function () {
                    var commands = server.getCommands(), source = server.createCommandSourceStack()
                    commands.performPrefixedCommand(source, 'execute as @a at @s run tp @s ~ ~ ~ 0 0')
                    commands.performPrefixedCommand(source, 'execute at @a run setblock ~ ~1 ~2 gt_shanhai:star_lifter_beam')
                })
                delay = 1800
                break
            case 33:
                var target = Context.INSTANCE.resolveCurrent()
                pass(!screen && target && target.getIndexes().size() === 1, 'a reachable indexed block is under the world crosshair')
                key(1)
                delay = 220
                break
            case 34:
                pass(!screen, 'world hold feedback does not open before its threshold')
                shot(client, 'world-hold')
                delay = 305
                break
            case 35:
                key(0)
                pass(kind(screen, 'StellarEngineeringArchive') && mode(screen) === 'DIRECT_ACCESS',
                    'world long hold opens directly and releases the mouse')
                var origin = field(screen, 'source')
                pass(origin && origin.getU() === .5 && origin.getV() === .5, 'direct transition starts from the actual crosshair')
                shot(client, 'world-direct')
                screen.onClose()
                delay = 300
                break
            case 36:
                pass(!screen && client.mouseHandler.isMouseGrabbed(), 'closing world direct access restores native capture')
                Access.INSTANCE.getWorldKey().setKeyModifierAndCode(worldModifier, worldBinding)
                KeyMapping.resetMapping()
                Config.setNexusOpening(Opening.FULL)
                operate(client, 'ukn')
                delay = 220
                break
            case 37:
                pass(mode(screen) === 'FIRST_ACCESS' && phase(screen) === 'ACTIVATING', 'manual full policy replays the ceremony')
                pass(screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0) && phase(screen) === 'SUSPENDING',
                    'Escape interrupts the full ceremony immediately')
                delay = 350
                break
            case 38:
                pass(!screen && client.mouseHandler.isMouseGrabbed(), 'cancelled ceremony relinquishes world input')
                Profiler.stop()
                console.info('[UKN-NEXUS] COMPLETE')
                state = 99
                client.stop()
                return
            }
            state++
            after = now + delay
        } catch (error) {
            if (buildBefore) buildMember.set(Resources.INSTANCE, buildBefore)
            console.error('[UKN-NEXUS] FAIL stage=' + state + ' ' + error)
            shot(client, 'failed-' + state)
            state = 99
            client.stop()
        }
    })
})()
