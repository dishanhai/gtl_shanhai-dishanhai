// Forge client verification for an isolated world. The capture variant reads Minecraft's framebuffer.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Preferences = Java.loadClass('com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences')
    var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var BooleanProperty = Java.loadClass('java.lang.Boolean')
    var baseline = BooleanProperty.getBoolean('gtsh.brand.baseline')
    var capture = BooleanProperty.getBoolean('gtsh.brand.capture')
    var worldPlate = BooleanProperty.getBoolean('gtsh.brand.worldplate')
    var plateOnly = BooleanProperty.getBoolean('gtsh.brand.plateOnly')
    var start = Date.now(), after = 0, stage = 0, frame = 0, cinemaAt = 0, previous
    var sawSound = false, captureStart = 0, priorMotion, lab, target, reload
    var playbackTimes = []
    var prefix = '[CIVILIZATION-BRAND] '

    function field(object, name) {
        var cls = object.getClass()
        while (cls != null) {
            try {
                var result = cls.getDeclaredField(name)
                result.setAccessible(true)
                return result.get(object)
            } catch (ignored) { cls = cls.getSuperclass() }
        }
        throw new Error('Missing ' + name)
    }
    function name(screen) { return screen ? String(screen.getClass().getSimpleName()) : '' }
    function check(value, label) {
        if (!value) throw new Error(label)
        console.info(prefix + 'PASS ' + label)
    }
    function button(screen, translation) {
        for (var child of screen.children()) {
            if (!child.getMessage || !child.visible || !child.active) continue
            var message = child.getMessage().getContents()
            if (!message.getKey || String(message.getKey()) !== translation) continue
            screen.setFocused(child)
            return screen.keyPressed(257, 0, 0)
        }
        return false
    }
    function shot(mc, label) {
        Screenshot.grab(mc.gameDirectory, 'brand-' + label + '.png', mc.getMainRenderTarget(), () => {})
    }
    function next(wait) { stage++; after = Date.now() + wait }
    function placeEngine(mc) {
        var Pos = Java.loadClass('net.minecraft.core.BlockPos')
        var at = mc.player.blockPosition()
        target = new Pos(at.getX()+1, at.getY(), at.getZ())
        mc.getConnection().sendCommand('setblock ' + target.getX() + ' ' + target.getY() + ' ' +
            target.getZ() + ' gt_shanhai:aetherophasic_engine_preview')
        stage = 11
        after = Date.now()+950
    }

    ClientEvents.tick(() => {
        if (stage === 99 || Date.now() < after) return
        var mc = MC.getInstance()
        try {
            if (Date.now() - start > 410000) throw new Error('Timed out at ' + stage + ' [' + name(mc.screen) + ']')
            if (mc.overlay != null || !mc.player) return
            if (stage === 0) {
                if (plateOnly) {
                    priorMotion = Preferences.reduceMotion()
                    if (mc.screen) mc.screen.onClose()
                    placeEngine(mc)
                    return
                }
                if (!mc.screen) {
                    mc.getConnection().sendCommand('shpersonnel')
                    after = Date.now()+1300
                    return
                }
                if (name(mc.screen) !== 'PersonnelScreen') return
                lab = mc.screen
                priorMotion = Preferences.reduceMotion()
                Preferences.setReduceMotion(false)
                var control = field(lab, 'observationEntry')
                lab.setFocused(control)
                lab.keyPressed(257, 0, 0)
                check(field(lab, 'observing'), 'Entered the public observatory by keyboard')
                Profile.mark('BrandQA.Observatory.Start')
                next(2800)
            } else if (stage === 1) {
                shot(mc, 'observatory')
                Profile.mark('BrandQA.Observatory.End')
                lab.keyPressed(256, 0, 0)
                check(!field(lab, 'observing'), 'Returned to the employee terminal')
                if (baseline) { stage = 10; after = Date.now()+600; return }
                var Guide = Java.loadClass('com.dishanhai.uge.GuideId')
                var Archive = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive')
                check(Archive.openPublic(new Guide('gt_shanhai','worldview_index'), null), 'Opened the knowledge nexus')
                next(950)
            } else if (stage === 2) {
                check(name(mc.screen) === 'StellarEngineeringArchive', 'Knowledge nexus is the live screen')
                var Atlas = Java.loadClass('com.dishanhai.gt_shanhai.client.branding.BrandAtlasScreen')
                Atlas.open()
                previous = mc.screen
                next(900)
            } else if (stage === 3) {
                check(name(previous) === 'BrandAtlasScreen', 'Registry-backed atlas on the knowledge nexus layer')
                shot(mc, 'knowledge-atlas')
                check(button(previous, 'gt_shanhai.brand.atlas.wall') && field(previous, 'wall'),
                    'Brand wall can be selected by keyboard')
                stage = 3.1
                after = Date.now()+480
            } else if (stage === 3.1) {
                shot(mc, 'brand-wall')
                check(button(previous, 'gt_shanhai.brand.atlas.radial') && !field(previous, 'wall'),
                    'Radial atlas returns from the brand wall')
                var nodes = field(previous, 'nodes')
                var reg = Java.loadClass('com.dishanhai.gt_shanhai.common.branding.BrandRegistry')
                var core = nodes.get(reg.GROUP)
                var x = core.getX() + core.getWidth()/2, y = core.getY() + core.getHeight()/2
                check(previous.mouseClicked(x, y, 0) && previous.mouseDragged(x+29, y+18, 0, 29, 18),
                    'Dragging an atlas node pans the viewport')
                check(Number(field(previous, 'panX')) === 29 && Number(field(previous, 'panY')) === 18,
                    'The atlas follows the pointer during drag')
                check(previous.keyPressed(256, 0, 0) && Number(field(previous, 'panX')) === 0 &&
                    Number(field(previous, 'panY')) === 0, 'Escape cancels the pan and restores the original viewport')
                check(previous.mouseClicked(x, y, 0) && previous.mouseDragged(x+24, y+13, 0, 24, 13) &&
                    previous.mouseReleased(x+24, y+13, 0), 'Releasing a drag preserves the panned viewport')
                previous.setFocused(nodes.get(reg.GUIXU))
                check(previous.keyPressed(257, 0, 0) && String(field(previous, 'branch').getId()) === 'guixu',
                    'Focused Guixu opens its three child marks')
                stage = 4
                after = Date.now()+700
            } else if (stage === 4) {
                shot(mc, 'guixu-atlas')
                check(button(previous, 'gt_shanhai.brand.opening.engineering'), 'Engineering opening is offered from a project')
                check(name(mc.screen) === 'BrandOpeningScreen', 'Engineering opening is the active layer')
                next(3100)
            } else if (stage === 5) {
                check(mc.screen === previous, 'Engineering opening restored its atlas')
                previous.keyPressed(256, 0, 0)
                check(String(field(previous, 'branch').getId()) === 'group', 'Escape restores the previous branch')
                check(Number(field(previous, 'panX')) === 24 && Number(field(previous, 'panY')) === 13,
                    'The group viewport is restored after visiting a project')
                check(previous.keyPressed(48, 0, 0) && Number(field(previous, 'panX')) === 0,
                    'The reset shortcut recenters the atlas')
                check(button(previous, 'gt_shanhai.brand.opening.main'), 'Main-history playback is an explicit action')
                cinemaAt = Date.now()
                captureStart = 0
                Profile.mark('BrandQA.Epic.Start')
                next(0)
            } else if (stage === 6) {
                if (name(mc.screen) === 'BrandOpeningScreen') {
                    var score = field(mc.screen, 'soundtrack')
                    if (score != null && mc.getSoundManager().isActive(score)) sawSound = true
                    var position = Number(field(mc.screen, 'position'))
                    if (position > 0 && captureStart === 0) captureStart = Date.now()
                    if (capture && captureStart !== 0) {
                        var id = '0000' + frame
                        shot(mc, 'film-' + id.slice(-4))
                        playbackTimes.push(frame + ',' + position + ',' + (Date.now()-captureStart))
                        frame++
                    }
                    return
                }
                Profile.mark('BrandQA.Epic.End')
                check(mc.screen === previous, 'Full opening returns to exactly the same screen')
                check(Date.now() - cinemaAt >= 15500, 'Full opening ran its complete timeline')
                check(sawSound, 'OpenAL played the registered original score')
                check(button(previous, 'gt_shanhai.brand.opening.archive'), 'History archive mode is available')
                next(2900)
            } else if (stage === 7) {
                check(String(field(mc.screen, 'mode')) === 'GENESIS_ARCHIVE', 'Genesis is isolated from group main history')
                shot(mc, 'genesis-archives')
                check(button(mc.screen, 'gt_shanhai.brand.opening.sound'), 'Sound toggle is keyboard accessible')
                check(button(mc.screen, 'gt_shanhai.brand.opening.skip'), 'Skip is keyboard accessible')
                next(450)
            } else if (stage === 8) {
                check(mc.screen === previous, 'Skip returned to the atlas')
                Preferences.setReduceMotion(true)
                check(button(previous, 'gt_shanhai.brand.opening.main'), 'Reduced motion accepts a replay request')
                next(650)
            } else if (stage === 9) {
                check(mc.screen === previous, 'Low-motion sequence promptly restored the destination')
                Preferences.setReduceMotion(false)
                var Opening = Java.loadClass('com.dishanhai.gt_shanhai.client.branding.BrandOpeningScreen')
                Opening.openStandard()
                check(name(mc.screen) === 'BrandOpeningScreen' && String(field(mc.screen, 'requested')) === 'STANDARD',
                    'Optional update preset opened on the current screen')
                after = Date.now()+6350
                stage = 9.1
            } else if (stage === 9.1) {
                check(mc.screen === previous, 'Standard preset handed back after six seconds')
                reload = mc.reloadResourcePacks()
                stage = 9.2
                after = Date.now()+1100
            } else if (stage === 9.2) {
                if (!reload.isDone()) { after = Date.now()+450; return }
                check(!reload.isCompletedExceptionally() && name(mc.screen) === 'BrandAtlasScreen',
                    'Client resource reload retained the current atlas')
                stage = 9.3
                after = Date.now()+950
            } else if (stage === 9.3) {
                shot(mc, 'atlas-after-reload')
                check(previous.keyPressed(256, 0, 0) && name(mc.screen) === 'StellarEngineeringArchive',
                    'Closing the atlas returned to the knowledge nexus')
                mc.screen.onClose()
                if (mc.screen) mc.screen.onClose()
                placeEngine(mc)
            } else if (stage === 11) {
                var actual = String(mc.level.getBlockState(target).getBlock().getDescriptionId())
                check(actual.endsWith('aetherophasic_engine_preview'), 'Real engine controller placed in the isolated fixture')
                if (worldPlate) {
                    var machine = mc.level.getBlockEntity(target).getMetaMachine()
                    var front = String(machine.getFrontFacing()).toLowerCase()
                    var step = { north: [0,-1], south: [0,1], east: [1,0], west: [-1,0] }[front]
                    var x = target.getX()+.5, y = target.getY(), z = target.getZ()+.5
                    mc.getConnection().sendCommand('tp @s ' + (x+step[0]*2.4) + ' ' + y + ' ' +
                        (z+step[1]*2.4) + ' facing ' + x + ' ' + (y+.4) + ' ' + z)
                    stage = 11.1
                    after = Date.now()+850
                    return
                }
                stage = 11.2
            } else if (stage === 11.1) {
                shot(mc, 'world-plate')
                stage = 11.2
                after = Date.now()+350
            } else if (stage === 11.2) {
                var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
                var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
                var Face = Java.loadClass('net.minecraft.core.Direction')
                var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
                mc.gameMode.useItemOn(mc.player, Hand.MAIN_HAND,
                    new Hit(new Vec(target.getX()+.5, target.getY()+1, target.getZ()+.5), Face.UP, target, false))
                stage = 12
                after = Date.now()+1300
            } else if (stage === 12) {
                var panel = mc.screen && mc.screen.getMenu ? mc.screen.getMenu().getModularUI().mainGroup : null
                check(panel != null, 'Industrial plate reached through the real engine UI')
                shot(mc, 'industrial-plate')
                stage = 10
                after = Date.now()+400
            } else if (stage === 10) {
                if (baseline) shot(mc, 'employee')
                Preferences.setReduceMotion(priorMotion)
                console.info(prefix + 'TIMING ' + playbackTimes.join(';'))
                console.info(prefix + 'DONE ' + frame + ' captured frames')
                stage = 99
                mc.stop()
            }
        } catch (error) {
            console.error(prefix + 'FAILED ' + stage + ' ' + error)
            stage = 99
            mc.stop()
        }
    })
})()
