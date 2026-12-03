// Run in the same isolated Forge instance for both release JARs.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
    var Trace = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ArchiveQuality')
    var Motion = Java.loadClass('com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences')
    var BlurHandler = Java.loadClass('icyllis.modernui.mc.BlurHandler')
    var tag = '[OBSERVATORY-BENCHMARK]'
    var start = Date.now(), due = 0, phase = 0, step = 0
    var screen, scene, previousQuality, dragX, dragY

    function field(object, name) {
        var result = object.getClass().getDeclaredField(name)
        result.setAccessible(true)
        return result.get(object)
    }

    ClientEvents.tick(function () {
        if (phase === 99 || Date.now() < due) return
        var game = MC.getInstance()
        try {
            if (Date.now() - start > 240000) throw new Error('timeout in phase ' + phase)
            if (!game.player || game.overlay !== null) return
            if (phase === 0) {
                if (!game.screen) {
                    game.getConnection().sendCommand('shpersonnel')
                    due = Date.now() + 1000
                    return
                }
                if (String(game.screen.getClass().getSimpleName()) !== 'PersonnelScreen') return
                screen = game.screen
                var window = game.getWindow()
                var inactiveLimit = Number(BlurHandler.sFramerateInactive)
                if (inactiveLimit !== 0) throw new Error('Modern UI inactive FPS cap is still enabled')
                if (window.getWidth() !== 1440 || window.getHeight() !== 900 || window.getGuiScale() !== 2)
                    throw new Error('expected 1440x900 and GUI Scale 2')
                console.info(tag + ' 1440x900 scale=2 inactiveLimit=' + inactiveLimit +
                    ' focused=' + GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_FOCUSED))
                previousQuality = Quality.current()
                Quality.set(Quality.HIGH)
                Motion.setReduceMotion(false)
                var entry = field(screen, 'observationEntry')
                var x = entry.getX() + entry.getWidth() / 2
                var y = entry.getY() + entry.getHeight() / 2
                if (!screen.mouseClicked(x, y, 0) || !screen.mouseReleased(x, y, 0))
                    throw new Error('terminal entry did not open')
                scene = field(screen, 'publicObservatory')
                screen.keyPressed(GLFW.GLFW_KEY_RIGHT, 0, 0)
                if (String(field(scene, 'selected')) !== 'GAS') throw new Error('unexpected starting theme')
                phase = 1
                due = Date.now() + 6000
            } else if (phase === 1) {
                Trace.mark('Observatory.TestStableStart')
                phase = 2
                due = Date.now() + 6500
            } else if (phase === 2) {
                Trace.mark('Observatory.TestStableEnd')
                var height = game.getWindow().getGuiScaledHeight()
                dragX = game.getWindow().getGuiScaledWidth() / 2 + Number(field(scene, 'cameraX')) * height
                dragY = height * (.874 + Number(field(scene, 'cameraY')))
                if (!screen.mouseClicked(dragX, dragY, 0)) throw new Error('projection picking failed')
                Trace.mark('Observatory.TestMotionStart')
                phase = 3
            } else {
                screen.keyPressed(step % 4 < 3 ? GLFW.GLFW_KEY_RIGHT : GLFW.GLFW_KEY_LEFT, 0, 0)
                screen.mouseDragged(dragX + 27 * Math.sin(step * .63), dragY + 14 * Math.sin(step * .47), 0, 0, 0)
                if (++step < 52) {
                    due = Date.now() + 100
                    return
                }
                screen.mouseReleased(dragX, dragY, 0)
                Trace.mark('Observatory.TestMotionEnd')
                screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)
                Quality.set(previousQuality)
                console.info(tag + ' COMPLETE')
                phase = 99
                game.stop()
            }
        } catch (error) {
            console.error(tag + ' FAIL ' + error)
            phase = 99
            game.stop()
        }
    })
})()
