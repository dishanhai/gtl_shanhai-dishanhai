// Author: dishanhai
// Run in an isolated Forge fixture with a local save and the release JAR.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Commands = Java.loadClass('net.minecraftforge.client.ClientCommandHandler')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
    var Integer = Java.loadClass('java.lang.Integer')
    var Culture = Java.loadClass('com.dishanhai.gt_shanhai.config.CultureDisplayConfig')
    var Motion = Java.loadClass('com.dishanhai.gt_shanhai.config.CultureDisplayConfig$Motion')
    var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.ArchivePerformance')
    var SoundSource = Java.loadClass('net.minecraft.sounds.SoundSource')
    var config = Culture.get()
    var tag = '[MARKETING-114]'
    var scene, initialScreen, initialInventory, score, next = 0, ready = 0, phase = 0, launched = 0, largeCaptured = false

    function field(object, name) {
        var member = object.getClass().getDeclaredField(name)
        member.setAccessible(true)
        return member.get(object)
    }

    function check(value, label) {
        if (!value) throw new Error(label)
        console.info(tag + ' PASS ' + label)
    }

    function coords(x, y) {
        return [Number(field(scene, 'left')) + x * Number(field(scene, 'scale')),
            Number(field(scene, 'top')) + y * Number(field(scene, 'scale'))]
    }

    function click(x, y) {
        var p = coords(x, y)
        var clicked = scene.mouseClicked(p[0], p[1], 0)
        scene.mouseReleased(p[0], p[1], 0)
        return clicked
    }

    function cursor(client, x, y) {
        var w = client.getWindow()
        var p = coords(x, y)
        GLFW.glfwSetCursorPos(w.getWindow(), p[0] * w.getScreenWidth() / w.getGuiScaledWidth(),
            p[1] * w.getScreenHeight() / w.getGuiScaledHeight())
    }

    function preview(client) {
        initialScreen = client.screen
        check(Commands.runCommand('shstarharvester preview'), 'preview command dispatched')
        launched = Date.now()
    }

    function opening(client) {
        return client.screen && String(client.screen.getClass().getSimpleName()) === 'SkeletonOpeningScreen'
    }

    function resize(client, w, h, scale) {
        var window = client.getWindow()
        GLFW.glfwSetWindowAttrib(window.getWindow(), 131077, 0)
        client.options.guiScale().set(Integer.valueOf(String(scale)))
        window.setWindowed(w, h)
        GLFW.glfwSetWindowSize(window.getWindow(), w, h)
        client.resizeDisplay()
        if (client.screen) client.screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
    }

    function screenshot(client, key) {
        var target = client.getMainRenderTarget()
        var name = key + '-' + target.width + 'x' + target.height + '.png'
        Screenshot.grab(client.gameDirectory, name, target, () => {})
        console.info(tag + ' CAPTURE ' + name + ' GUI=' + client.getWindow().getGuiScale())
    }

    function playback() { return field(scene, 'playing') }
    function scenePhase() { return String(playback().getPhase()) }
    function soundMap() { return field(field(scene, 'audio'), 'playing') }

    function scoreTrack() {
        var tracks = soundMap().entrySet().iterator()
        while (tracks.hasNext()) {
            var entry = tracks.next()
            if (String(entry.getKey()) === 'MUSIC') return entry.getValue()
        }
        return null
    }

    function report(label) {
        for (var line of Profile.report()) {
            if (String(line).startsWith('client_frame')) console.info(tag + ' PROFILE ' + label + ' ' + line)
        }
    }

    function keyEscape() { return scene.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0) }

    ClientEvents.tick(() => {
        if (phase === 99) return
        var client = MC.getInstance()
        var now = Date.now()
        if (!ready) ready = now
        try {
            if (now - ready > 300000) throw new Error('fixture deadline at phase ' + phase)
            if (!client.player || client.getOverlay() || now < next) return
            switch (phase) {
            case 0:
                if (client.screen) { client.screen.onClose(); return }
                initialScreen = client.screen
                initialInventory = String(client.player.getInventory().items)
                config.setMotion(Motion.FULL)
                config.setSounds(true)
                check(client.options.getSoundSourceVolume(SoundSource.MUSIC) > 0, 'fixture music channel is audible')
                resize(client, 1280, 720, 2)
                next = now + 12000
                break
            case 1:
                report('world-1280x720')
                preview(client)
                next = now + 6600
                break
            case 2:
                check(opening(client), 'preview opened the installed V2 screen')
                scene = client.screen
                cursor(client, 320, 102)
                score = scoreTrack()
                check(scenePhase() === 'AD' && score && client.getSoundManager().isActive(score), 'advert and original score are active')
                check(field(field(scene, 'art'), 'shader') !== null, 'bone-space RGB shader linked')
                var gear = field(scene, 'equipment').getClass()
                var itemField = gear.getDeclaredField('items')
                itemField.setAccessible(true)
                var rows = itemField.get(field(scene, 'equipment')).iterator()
                var stacks = 0
                while (rows.hasNext()) {
                    var row = rows.next().iterator()
                    while (row.hasNext()) {
                        var stack = field(row.next(), 'stack')
                        if (!stack.isEmpty()) stacks++
                    }
                }
                check(stacks === 8, 'all eight exhibition slots resolve real item stacks')
                next = now + 650
                break
            case 3:
                screenshot(client, 'opening')
                report('full-1280x720')
                var outside = coords(355, 251)
                check(!scene.mouseClicked(outside[0], outside[1], 0), 'click outside the metal circle is rejected')
                var inside = coords(320, 289)
                check(scene.mouseClicked(inside[0], inside[1], 0), 'press inside button arms release')
                scene.mouseReleased(outside[0], outside[1], 0)
                check(scenePhase() === 'AD' && playback().workAge(10000) < 0, 'drag out before release cancels')
                check(scene.mouseScrolled(coords(87, 280)[0], coords(87, 280)[1], -2), 'left reward viewport handles wheel input')
                check(click(148, 315), 'claim button accepts input')
                next = now + 1550
                break
            case 4:
                check(String(playback().notice().getEvent()) === 'RECLAIM', 'claimed bonus later retracted')
                cursor(client, 509, 197)
                next = now + 1650
                break
            case 5:
                check(click(506, 197), 'actual equipment slot starts loot preview')
                next = now + 750
                break
            case 6:
                screenshot(client, 'equipment-drop')
                next = now + 1150
                break
            case 7:
                screenshot(client, 'equipment-tooltip')
                check(click(506, 197), 'dismiss inspected equipment')
                resize(client, 1600, 1000, 4)
                cursor(client, 320, 101)
                next = now + 2500
                break
            case 8:
                if (!largeCaptured) {
                    screenshot(client, 'opening-large')
                    report('full-1600x1000')
                    largeCaptured = true
                    next = launched + 24900
                    return
                }
                screenshot(client, 'ensemble-fall')
                check(click(320, 289), 'work button accepts press and release')
                next = now + 880
                break
            case 9:
                screenshot(client, 'jackpot')
                next = now + 3070
                break
            case 10:
                check(scenePhase() === 'CORRECTION', 'normal work exit reached correction after interruption')
                check(!scoreTrack() && !client.getSoundManager().isActive(score) &&
                    field(field(scene, 'art'), 'geometry') === null, 'normal exit cut score and released mesh')
                screenshot(client, 'brand-correction')
                check(keyEscape(), 'Escape closes correction')
                check(soundMap().isEmpty(), 'normal exit stopped all scene audio')
                check(client.screen === initialScreen || client.screen && client.screen.equals(initialScreen),
                    'normal exit restored exact parent ' + (initialScreen ? initialScreen.getClass().getSimpleName() : 'world'))
                check(initialInventory === String(client.player.getInventory().items), 'players received only visual rewards')
                config.setMotion(Motion.REDUCED)
                resize(client, 1024, 768, 2)
                next = now + 600
                break
            case 11:
                preview(client)
                next = now + 5100
                break
            case 12:
                check(opening(client), 'reduced-motion replay opened')
                scene = client.screen
                check(field(field(scene, 'art'), 'shader') === null, 'reduced motion skips the RGB shader')
                screenshot(client, 'reduced-motion')
                report('reduced-1024x768')
                check(keyEscape() && scenePhase() === 'SIGNAL', 'Escape immediately interrupted a live advert')
                check(!scoreTrack(), 'forced skip stopped the score before the correction')
                check(keyEscape() && soundMap().isEmpty(), 'second Escape skipped correction and cleared the bus')
                next = now + 700
                break
            case 13:
                preview(client)
                break
            case 14:
                if (!opening(client) && now - launched < 3500) return
                check(opening(client), 'third replay opened')
                scene = client.screen
                check(keyEscape(), 'first-frame Escape accepted')
                check(keyEscape() && (client.screen === initialScreen || client.screen && client.screen.equals(initialScreen)),
                    'first-frame skip returned to parent')
                check(initialInventory === String(client.player.getInventory().items), 'inventory stable after all replays')
                next = now + 720
                break
            case 15:
                console.info(tag + ' COMPLETE')
                phase = 99
                client.stop()
                return
            }
            phase++
        } catch (error) {
            console.error(tag + ' FAILED phase=' + phase + ' ' + error)
            phase = 99
            client.stop()
        }
    })
})()
