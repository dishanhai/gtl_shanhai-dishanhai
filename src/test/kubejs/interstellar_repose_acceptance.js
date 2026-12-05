// Run in an isolated Forge test save. Uses native screen events and the release JAR.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
    var GL11 = Java.loadClass('org.lwjgl.opengl.GL11C')
    var GL15 = Java.loadClass('org.lwjgl.opengl.GL15C')
    var GL30 = Java.loadClass('org.lwjgl.opengl.GL30C')
    var Resource = Java.loadClass('net.minecraft.resources.ResourceLocation')
    var Shader = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.PublicObservatoryPass')
    var Archive = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringArchive')
    var Ambience = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.UniverseAmbience')
    var Trace = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var Quality = Java.loadClass('com.dishanhai.gt_shanhai.config.ShanhaiUiClientConfig$ArchiveQuality')
    var Culture = Java.loadClass('com.dishanhai.gt_shanhai.config.CultureDisplayConfig')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Notes = Java.loadClass('com.dishanhai.gt_shanhai.client.guide.GuidePrivateNotes')
    var ListTag = Java.loadClass('net.minecraft.nbt.ListTag')
    var tag = '[INTERSTELLAR-REPOSE]'
    var stage = 0, due = 0, started = Date.now(), assertions = 0, cycles = 0
    var source, room, activeIds, activeGeometry, parentPane, originalPage, originalOffset, oldScore, newScore, reload, oldShader, baselineY, noteDocument
    var noteBody = 'Forge fixture: a quiet moment by the window.'
    var visits = ['night', 'dawn', 'blue', 'memorial', 'quiet', 'daily']

    function field(object, name, obfuscated) {
        var type = object.getClass()
        while (type !== null) {
            for (var candidate of (obfuscated ? [name, obfuscated] : [name])) {
                try {
                    var result = type.getDeclaredField(candidate)
                    result.setAccessible(true)
                    return result
                } catch (ignored) {}
            }
            type = type.getSuperclass()
        }
        throw new Error('Missing field ' + name)
    }
    function get(object, key) { return field(object, key).get(object) }
    function flag(object, key) { return field(object, key).getBoolean(object) }
    function require(check, message) {
        if (!check) throw new Error(message)
        console.info(tag + ' PASS ' + (++assertions) + ' ' + message)
    }
    function name(screen) {
        return screen === null ? 'null' : String(screen.getClass().getSimpleName())
    }
    function click(screen, x, y) {
        var pressed = screen.mouseClicked(x, y, 0)
        var released = screen.mouseReleased(x, y, 0)
        if (!pressed || !released) throw new Error('click not consumed in ' + name(screen) + ' at ' + x + ', ' + y)
    }
    function button(screen, widget) {
        click(screen, widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2)
    }
    function objectWidget(key) {
        for (var entry of get(room, 'spots').entrySet())
            if (String(entry.getKey()) === key) return entry.getValue()
        throw new Error('unknown spot ' + key)
    }
    function cursor(widget) {
        var x = widget.getX() + widget.getWidth() / 2, y = widget.getY() + widget.getHeight() / 2
        if (widget.isMouseOver(x, y)) return [x, y]
        for (var radius = 4; radius <= 36; radius += 4) {
            for (var angle = 0; angle < 8; angle++) {
                var px = x + Math.round(Math.cos(angle * Math.PI / 4) * radius)
                var py = y + Math.round(Math.sin(angle * Math.PI / 4) * radius)
                if (widget.isMouseOver(px, py)) return [px, py]
            }
        }
        return null
    }
    function spot(key, requirePointer) {
        var widget = objectWidget(key), point = cursor(widget)
        if (requirePointer) require(point !== null, key + ' has a visible projected triangle hit')
        if (point !== null) return click(room, point[0], point[1])
        MC.getInstance().screen.setFocused(widget)
        require(room.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0), key + ' is keyboard accessible')
    }
    function eye() { return get(get(room, 'pose'), 'eye') }
    function row(screen, pane, key) {
        for (var block of get(pane, 'blocks')) for (var action of block.getActions()) {
            if (String(action.getId()) !== key) continue
            var x = pane.getContentLeft() + block.getLeft() + action.getLeft() + action.getWidth() / 2
            var y = pane.getY() + block.getTop() + block.getVisualOffset() + action.getTop() +
                action.getHeight() / 2 - Math.round(pane.getOffset())
            if (screen === room && (y < pane.getY() || y >= pane.getY() + pane.getHeight())) {
                screen.setFocused(pane)
                pane.restoreActionFocus(action.getId())
                if (!screen.keyPressed(GLFW.GLFW_KEY_ENTER, 0, 0)) throw new Error('key row not consumed: ' + key)
            } else click(screen, x, y)
            return
        }
        throw new Error('action row missing: ' + key)
    }
    function choose(key) { row(room, get(room, 'panel'), key) }
    function esc(screen) { screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0) }
    function ids() {
        var result = []
        for (var surface of get(get(get(room, 'backdrop'), 'pass'), 'surfaces')) {
            if (surface === null) continue
            var target = get(surface, 'target')
            if (target !== null) result.push([
                field(target, 'frameBufferId', 'f_83920_').getInt(target),
                target.getColorTextureId(), target.getDepthTextureId()
            ])
        }
        return result
    }
    function released(names) {
        return names.every(function (targets) {
            return !GL30.glIsFramebuffer(targets[0]) && !GL11.glIsTexture(targets[1]) &&
                (targets[2] < 0 || !GL11.glIsTexture(targets[2]))
        })
    }
    function geometryIds() {
        var pass = get(get(room,'backdrop'),'pass')
        return ['screenQuad','structureMesh'].map(function (key) {
            var buffer = get(pass,key)
            return [field(buffer,'vertexBufferId','f_231217_').getInt(buffer),
                field(buffer,'arrayObjectId','f_166862_').getInt(buffer)]
        })
    }
    function geometryReleased(names) {
        return names.every(function (target) { return !GL15.glIsBuffer(target[0]) && !GL30.glIsVertexArray(target[1]) })
    }
    function plaques(game) {
        return game.getTextureManager().getTexture(new Resource('gt_shanhai','textures/branding/repose_plaques.png')).getId()
    }
    function scene(bed) { return bed === null ? '' : String(get(bed, 'scene')) }
    function score() { return get(Ambience.INSTANCE, 'current') }
    function wait(ms) { due = Date.now() + ms }
    function shot(game, label) {
        Screenshot.grab(game.gameDirectory, 'repose-forge-' + label + '.png', game.getMainRenderTarget(), () => {})
    }

    ClientEvents.tick(function () {
        if (stage === 99 || Date.now() < due) return
        var game = MC.getInstance()
        try {
            if (Date.now() - started > 360000) throw new Error('timed out at stage ' + stage)
            if (!game.player || game.overlay !== null) return
            var screen = game.screen
            if (stage === 0) {
                if (!screen) {
                    game.getConnection().sendCommand('shpersonnel')
                    wait(1000)
                    return
                }
                if (name(screen) !== 'PersonnelScreen') return
                var window = game.getWindow()
                console.info(tag + ' window=' + window.getWidth() + 'x' + window.getHeight() +
                    ' scale=' + window.getGuiScale() + ' focused=' +
                    GLFW.glfwGetWindowAttrib(window.getWindow(), GLFW.GLFW_FOCUSED))
                source = screen
                originalPage = get(source, 'page')
                originalOffset = Number(get(source, 'pane').getOffset())
                Quality.set(Quality.HIGH)
                Culture.get().setReposeReducedMotion(false)
                Culture.get().setReposeParallax(true)
                Culture.get().setReposeMusicPercent(65)
                Culture.get().setReposeRoomPercent(55)
                button(source, get(source, 'reposeEntry'))
                stage = 1
                wait(2200)
            } else if (stage === 1) {
                require(name(screen) === 'InterstellarReposeScreen', 'terminal opens lounge')
                room = screen
                activeIds = ids()
                require(Shader.available() && activeIds.length === 5, 'shader and five FBOs allocated')
                require(activeIds.filter(function (id) { return id[2] >= 0 }).length === 1, 'cabin owns one depth attachment')
                oldScore = score()
                require(scene(oldScore) === 'REPOSE_STILL_LIGHT' && game.getSoundManager().isActive(oldScore),
                    'streaming day score starts')
                require(scene(get(Ambience.INSTANCE, 'room')) === 'REPOSE_ROOM', 'independent room ambience starts')
                shot(game, 'daily')
                Trace.mark('Repose.TestStableStart')
                stage = 2
                wait(6500)
            } else if (stage === 2) {
                Trace.mark('Repose.TestStableEnd')
                require(JSON.stringify(ids()) === JSON.stringify(activeIds), 'idle FBO names stay stable')
                var seatPoint = cursor(objectWidget('SEAT'))
                require(seatPoint !== null && room.mouseClicked(seatPoint[0], seatPoint[1], 0), 'seat press is captured')
                room.mouseReleased(1, 1, 0)
                require(!flag(room, 'seated'), 'releasing off the seat cancels activation')
                baselineY = Number(eye().y())
                spot('SEAT', true)
                require(flag(room, 'seated'), 'seat hotspot changes viewpoint')
                stage = 26
                wait(150)
            } else if (stage === 26) {
                require(Number(eye().y()) < baselineY - .018 && Number(eye().y()) > 1.25,
                    'seated camera takes an intermediate position')
                spot('SEAT')
                require(!flag(room, 'seated'), 'seated camera can reverse during travel')
                stage = 27
                wait(650)
            } else if (stage === 27) {
                require(Math.abs(Number(eye().y()) - baselineY) < .035, 'reverse returns to the panorama')
                room.keyPressed(GLFW.GLFW_KEY_TAB, 0, 0)
                require(room.getFocused() !== null, 'keyboard focus reaches the next control')
                spot('WINDOW', true)
                stage = 3
                wait(500)
            } else if (stage === 3) {
                if (visits.length === 6) Trace.mark('Repose.TestMotionStart')
                var key = visits.shift()
                choose(key)
                require(String(get(room, 'selected')) === key.toUpperCase(), key + ' preset selected')
                if (key === 'night') {
                    stage = 4
                    wait(150)
                } else if (visits.length === 0) {
                    Trace.mark('Repose.TestMotionEnd')
                    stage = 5
                    wait(350)
                } else wait(240)
            } else if (stage === 4) {
                newScore = score()
                require(scene(newScore) === 'REPOSE_NIGHT_WINDOW' && get(Ambience.INSTANCE, 'outgoing') === oldScore &&
                    Number(get(oldScore, 'target')) === 0, 'night score crossfades from the outgoing day score')
                stage = 3
                wait(180)
            } else if (stage === 5) {
                esc(room)
                require(!flag(room, 'panelOpen'), 'Esc folds the local panel')
                spot('DRINK', true)
                stage = 6
                wait(400)
            } else if (stage === 6) {
                require(Number(eye().x()) > 1.35, 'drink station moves the camera to its close view')
                shot(game, 'drink')
                var inventory = game.player.getInventory()
                var held = inventory.save(new ListTag())
                choose('water')
                choose('water')
                require(String(get(room, 'drink')) === 'water' && inventory.save(new ListTag()).equals(held),
                    'drink action gives local feedback without changing inventory')
                esc(room)
                spot('NOTES')
                require(String(get(room, 'section')) === 'NOTES', 'public noticeboard opens')
                stage = 60
                wait(420)
            } else if (stage === 60) {
                choose('private-note-edit')
                require(name(game.screen) === 'GuideNoteEditor', 'private message opens the existing note editor')
                var editor = game.screen
                noteDocument = String(get(get(editor,'note'),'document'))
                get(editor,'field').setValue(noteBody)
                button(editor,get(editor,'saveButton'))
                stage = 61
                wait(480)
            } else if (stage === 61) {
                require(game.screen === room && flag(room,'panelOpen'), 'private editor returns to its noticeboard')
                var noteFound = false
                for (var note of Notes.INSTANCE.forDocument(noteDocument)) {
                    if (String(note.getBody()) === noteBody) noteFound = true
                }
                require(noteFound, 'saved private message returns from the existing workspace store')
                esc(room)
                spot('HONORS')
                require(String(get(room, 'section')) === 'HONORS', 'personal honor display opens')
                esc(room)
                spot('POD')
                require(flag(room, 'quiet'), 'quiet mode enters from its physical hotspot')
                stage = 7
                wait(900)
            } else if (stage === 7) {
                shot(game, 'quiet')
                require(Number(eye().x()) > 2.3, 'quiet mode reaches the independent chair')
                esc(room)
                require(!flag(room, 'quiet'), 'Esc leaves quiet before leaving room')
                var panel = get(room, 'panel')
                button(room, get(room, 'nav'))
                require(flag(room, 'navigation') && flag(room, 'panelOpen') && room.getFocused() === panel,
                    'alternate navigation opens and focuses a common pane')
                stage = 70
                wait(420)
            } else if (stage === 70) {
                choose('immersive')
                require(flag(room, 'immersive') && !get(room, 'nav').visible && !get(room, 'exit').visible,
                    'immersive view hides navigation and exit chrome')
                stage = 28
                wait(780)
            } else if (stage === 28) {
                require(Number(eye().z()) > 4.2, 'immersive camera arrives at the window')
                shot(game, 'immersive')
                esc(room)
                require(!flag(room,'immersive') && room.getFocused() === objectWidget('WINDOW'),
                    'Escape restores window focus after immersion')
                spot('ECOLOGY')
                stage = 29
                wait(620)
            } else if (stage === 29) {
                require(Number(eye().x()) < -.98, 'ecology station reaches a distinct camera position')
                shot(game, 'ecology')
                esc(room)
                spot('MUSIC')
                stage = 20
                wait(500)
            } else if (stage === 20) {
                oldScore = score()
                require(oldScore !== null, 'music plays before pause')
                choose('music')
                stage = 21
                wait(180)
            } else if (stage === 21) {
                require(score() === null && get(Ambience.INSTANCE, 'outgoing') === oldScore &&
                    game.getSoundManager().isActive(oldScore), 'music pause fades the ongoing stream')
                choose('music')
                stage = 22
                wait(180)
            } else if (stage === 22) {
                require(score() === oldScore, 'reversing the pause resumes the same stream')
                esc(room)
                spot('MEMORY')
                stage = 8
                wait(400)
            } else if (stage === 8) {
                require(Number(eye().x()) < -1.0, 'archive station reaches its reading view')
                shot(game, 'memory')
                choose('worldview_index')
                stage = 9
                wait(750)
            } else if (stage === 9) {
                require(name(screen) === 'StellarEngineeringArchive', 'reading corner opens canonical UKN archive')
                esc(screen)
                stage = 10
                wait(700)
            } else if (stage === 10) {
                require(screen === room && String(get(room, 'section')) === 'MEMORY', 'return from reading keeps lounge panel')
                esc(room)
                oldShader = Shader.generation()
                reload = game.reloadResourcePacks()
                stage = 11
                wait(1000)
            } else if (stage === 11) {
                if (!reload.isDone()) return
                require(Shader.generation() !== oldShader && screen === room && ids().length === 5,
                    'resource reload retains the scene with rebuilt shader')
                esc(room)
                esc(room)
                require(!flag(room, 'closing'), 'second Esc reverses an in-progress exit')
                esc(room)
                stage = 12
                wait(1050)
            } else if (stage === 12) {
                require(screen === source && get(source, 'page') === originalPage &&
                    Math.abs(Number(get(source, 'pane').getOffset()) - originalOffset) < 1,
                    'terminal page and reading position restored')
                require(source.getFocused() === get(source, 'reposeEntry'), 'terminal entry focus restored')
                require(released(activeIds), 'exit releases all room framebuffer and texture names')
                button(source, get(source, 'observationEntry'))
                stage = 13
                wait(500)
            } else if (stage === 13) {
                require(flag(source, 'observing'), 'observatory still opens')
                button(source, get(source, 'observationRepose'))
                stage = 14
                wait(500)
            } else if (stage === 14) {
                require(name(screen) === 'InterstellarReposeScreen', 'observatory opens lounge')
                room = screen
                esc(room)
                stage = 15
                wait(1050)
            } else if (stage === 15) {
                require(screen === source && flag(source, 'observing') &&
                    source.getFocused() === get(source, 'observationRepose'), 'observatory returns to its room entry')
                esc(source)
                Archive.openWorkspace()
                stage = 16
                wait(800)
            } else if (stage === 16) {
                require(name(screen) === 'StellarEngineeringArchive', 'UKN workspace opens')
                source = screen
                parentPane = get(source, 'main')
                originalOffset = Number(parentPane.getOffset())
                row(source, parentPane, '(open, repose)')
                stage = 17
                wait(650)
            } else if (stage === 17) {
                require(name(screen) === 'InterstellarReposeScreen', 'UKN home opens lounge')
                Culture.get().setReposeReducedMotion(true)
                Culture.get().setReposeParallax(false)
                room = screen
                require(Math.abs(Number(eye().y()) - baselineY) < .01, 'reduced motion preserves the static panorama')
                activeIds = ids()
                activeGeometry = geometryIds()
                var atlas = plaques(game)
                activeGeometry.push(atlas)
                esc(room)
                stage = 18
                wait(480)
            } else if (stage === 18) {
                require(screen === source && source.getFocused() === parentPane &&
                    String(parentPane.focusedActionId()) === '(open, repose)' &&
                    Math.abs(Number(parentPane.getOffset()) - originalOffset) < 1, 'UKN reading and action focus restored')
                require(activeIds.length === 5 && released(activeIds), 'cycle ' + (cycles + 1) + ' releases its GPU objects')
                require(!GL11.glIsTexture(activeGeometry.pop()) && geometryReleased(activeGeometry),
                    'cycle ' + (cycles + 1) + ' releases vertex buffers, vertex arrays and plaque texture')
                if (++cycles < 6) {
                    row(source, parentPane, '(open, repose)')
                    stage = 17
                    wait(500)
                } else {
                    stage = 19
                    wait(4000)
                }
            } else if (stage === 19) {
                require(!scene(score()).startsWith('REPOSE') && !scene(get(Ambience.INSTANCE, 'room')).startsWith('REPOSE'),
                    'room score and ambience released after returning')
                Quality.set(Quality.LOW)
                GLFW.glfwSetWindowSize(game.getWindow().getWindow(), 720, 420)
                stage = 23
                wait(800)
            } else if (stage === 23) {
                require(game.getWindow().getWidth() === 720 && game.getWindow().getHeight() === 420,
                    'compact 720x420 viewport is active')
                parentPane = get(source, 'main')
                row(source, parentPane, '(open, repose)')
                stage = 24
                wait(600)
            } else if (stage === 24) {
                room = screen
                require(name(room) === 'InterstellarReposeScreen' && ids().length === 5, 'compact low quality renders')
                button(room, get(room, 'nav'))
                require(get(room, 'panel').getWidth() < 360 && get(room, 'panel').getHeight() > 0,
                    'compact navigation remains accessible')
                shot(game, 'compact-low')
                esc(room)
                esc(room)
                stage = 25
                wait(550)
            } else if (stage === 25) {
                require(screen === source, 'return works after compact relayout')
                GLFW.glfwSetWindowSize(game.getWindow().getWindow(), 1440, 900)
                console.info(tag + ' COMPLETE ' + assertions + ' assertions')
                stage = 99
                game.stop()
            }
        } catch (error) {
            console.error(tag + ' FAIL stage=' + stage + ' ' + error)
            stage = 99
            game.stop()
        }
    })
})()
