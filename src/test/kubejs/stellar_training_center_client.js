// Run in the disposable Forge Star Lifter fixture at 602, 204, 514 with a fresh training profile.
;(function () {
    var Mc = Java.loadClass('net.minecraft.client.Minecraft')
    var Pos = Java.loadClass('net.minecraft.core.BlockPos')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Face = Java.loadClass('net.minecraft.core.Direction')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Shot = Java.loadClass('net.minecraft.client.Screenshot')
    var JString = Java.loadClass('java.lang.String')
    var Overlay = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarResearchOverlay')
    var step = 0, after = 0, deadline = 0, originalScale = null, welcomeSeen = 0
    var view, workspace, desk, profile, live, instance, selectedFault, initialFaults, sectionStep = 0
    var demoPositive = false, demoProgress = 0, researchReplayStarted, researchEvidence
    var firstCertificateTick = 0, certificationInvalidated = false
    var lastReplayCue = ''
    var constructionReceipt = 0, constructionTarget, constructionBefore, constructionCueCount
    var constructionFirst = false

    function field(object, key) {
        var member = object.getClass().getDeclaredField(key)
        member.setAccessible(true)
        return member.get(object)
    }

    function method(object, name, arity) {
        for (var member of object.getClass().getDeclaredMethods()) {
            if (String(member.getName()).split('$')[0] === name && member.getParameterCount() === arity) {
                member.setAccessible(true)
                return member
            }
        }
        throw new Error('missing method ' + name)
    }

    function check(result, message) {
        if (!result) throw new Error(message)
        console.info('[STC-TRAINING] PASS ' + message)
    }

    function action(id, list) {
        for (var item of list) if (String(field(item, 'id')) === id) return item
        return null
    }

    function button(id) { return action(id, field(desk, 'actions')) }

    function clickArea(input, area) {
        var x = area.getCx(), y = area.getCy()
        input.pointer(Math.round(x), Math.round(y))
        input.press(x, y, 0)
        input.release(x, y, 0)
    }

    function click(id) {
        var item = button(id)
        if (!item || String(field(item, 'enabled')) !== 'true') return false
        clickArea(workspace, field(item, 'area'))
        return true
    }

    function group(name) {
        var sync = field(view, 'sync')
        var get = sync.getClass().getDeclaredMethod('group', JString)
        get.setAccessible(true)
        return get.invoke(sync, name)
    }

    function session() { return field(desk, 'active') }
    function faults() { return session().getStructure().getFaults() }
    function completed(id) { return field(desk, 'engine').getCompleted().contains(id) }
    function oneFault() { return faults().iterator().next() }
    function targetPart(pos) { return session().getStructure().target(pos) }
    function pickPart(pos) {
        var viewport = field(desk, 'viewport')
        var point = method(viewport, 'screenPoint', 1).invoke(viewport, pos)
        if (point == null) return false
        var x = point.x(), y = point.y()
        workspace.press(x, y, 0)
        workspace.release(x, y, 0)
        return viewport.getSelection().contains(pos)
    }
    function screenShot(name) {
        var client = Mc.getInstance()
        Shot.grab(client.gameDirectory, name, client.getMainRenderTarget(), () => {})
    }

    function traceReplay(demo, name) {
        var playback = field(demo, 'playback')
        var cue = name + ' ' + playback.getIndex() + ' ' + playback.getCue()
        if (cue === lastReplayCue) return
        lastReplayCue = cue
        console.info('[STC-TRAINING] CUE ' + cue)
    }

    function changeScale(client, screen, scale) {
        var window = client.getWindow()
        window.setGuiScale(scale)
        screen.resize(client, window.getGuiScaledWidth(), window.getGuiScaledHeight())
    }

    ClientEvents.tick(() => {
        var client = Mc.getInstance()
        if (!client.level || !client.player || step >= 99) return
        var now = Date.now()
        if (after === 0) { after = now + 6500; deadline = now + 240000 }
        if (now < after) return
        try {
            if (now > deadline) throw new Error('timed out at step ' + step)
            var screen = client.screen
            var delay = 450
            if (step === 0) {
                if (screen != null) screen.onClose()
                client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                    new Hit(new Vec(603, 204.5, 514.5), Face.EAST, new Pos(602, 204, 514), false))
            } else if (step === 1) {
                if (screen == null || !screen.getMenu) return
                for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                    if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
                }
                if (!view) return
                method(view, 'openResearchWorkspace', 1).invoke(view, false)
                if (!Overlay.isActive(screen)) return
                workspace = field(view, 'researchWorkspace')
                desk = method(workspace, 'getTrainingDesk', 0).invoke(workspace)
            } else if (step === 2) {
                if (!(button('start') || button('resume'))) return
                if (!group('evolutionResearch').contains('levels')) return
                if (welcomeSeen === 0) welcomeSeen = now
                if (now - welcomeSeen < 1300) return
                live = group('evolutionResearch').getCompound('levels').copy()
                if (constructionFirst) {
                    step = 41
                    after = now + delay
                    return
                }
                check(button('skip') != null && button('resume') == null && button('specialized') != null &&
                    button('assessment') != null && String(field(button('assessment'), 'enabled')) === 'false',
                    'first use offers optional training and shows the locked final assessment')
                screenShot('stellar-training-center-welcome.png')
                if (!click('reading')) return
                step = 20
                after = now + delay
                return
            } else if (step === 20) {
                check(String(field(desk, 'page')) === 'READING' && session() == null,
                    'induction address opens without creating a simulation')
                screenShot('stellar-training-center-induction.png')
                if (!click('humanistic_on')) return
                step = 34
                after = now + delay
                return
            } else if (step === 34) {
                check(button('humanistic_off') != null && session() == null,
                    'optional humanistic notices can be disabled independently of reading and training progress')
                if (!click('humanistic_off')) return
                step = 35
                after = now + delay
                return
            } else if (step === 35) {
                if (!click('leave')) return
                step = 21
                after = now + delay
                return
            } else if (step === 21) {
                if (!click('start')) return
                step = 3
                after = now + delay
                return
            } else if (step === 3) {
                instance = String(session().getId())
                if (!demoPositive) {
                    if (!click('start_work')) return
                    check(!session().getWorking() && !completed('start'),
                        'strong guidance ignored unrelated startup before the self-test')
                    screenShot('stellar-training-center-focus.png')
                    if (!click('demo')) return
                    step = 22
                    after = now + delay
                    return
                }
                if (!click('inspect')) return
                check(completed('check'), 'terminal self-test advanced the guided course')
            } else if (step === 22) {
                var playingDemo = field(desk, 'demo')
                if (playingDemo == null) throw new Error('demonstration ended before completing the start operation')
                var demoSession = field(playingDemo, 'session')
                var playback = field(playingDemo, 'playback')
                if (demoSession.getWorking()) demoProgress = 1
                if (demoSession.getLastBatch() == null) return
                check(demoProgress > 0 && demoSession.getWorking(), 'visual replay operated and settled an actual simulation batch')
                check(String(demoSession.getId()) !== instance && !completed('check') && !session().getWorking(),
                    'the cue sequence ran only in the isolated demonstration instance')
                var pausedIndex = playback.getIndex()
                if (!click('pause')) return
                demoProgress = pausedIndex
                screenShot('stellar-training-center-demonstration.png')
                step = 23
                after = now + 700
                return
            } else if (step === 23) {
                var pausedDemo = field(desk, 'demo')
                check(field(pausedDemo, 'playback').getIndex() === demoProgress, 'demonstration pause held the timeline')
                if (!click('dismiss')) return
                check(String(session().getId()) === instance && !completed('check') && session().getLastBatch() == null,
                    'dismissing replay restored the unchanged player worksite and evidence')
                demoPositive = true
                step = 3
                after = now + delay
                return
            } else if (step === 4) {
                if (!click('star')) return
                check(completed('star'), 'opening the star page supplied the actual view event')
            } else if (step === 5) {
                if (!click('start_work')) return
                check(session().getWorking() && completed('start'), 'start operates on the isolated engine')
            } else if (step === 6) {
                if (session().getLastBatch() == null || !click('stop_work')) return
                check(!session().getWorking() && completed('stop'), 'harvest and stop ran in the simulated terminal')
                profile = field(desk, 'profile')
                check(profile.getProgress().getCompleted().contains('induction'), 'only finished operations earn a course record')
                if (!click('official')) return
            } else if (step === 7) {
                var lobby = action('orientation_entry', field(workspace, 'buttons'))
                if (lobby == null) return
                clickArea(workspace, field(lobby, 'area'))
            } else if (step === 8) {
                if (!click('specialized')) return
            } else if (step === 9) {
                if (!click('lesson_diagnosis')) {
                    click('next')
                    return
                }
                check(String(session().getId()) !== instance, 'specialized training starts an independent instance')
                instance = String(session().getId())
                initialFaults = faults().size()
                check(initialFaults > 1, 'seeded structure starts with multiple actual block faults')
            } else if (step === 10) {
                if (!click('diagnostics')) return
            } else if (step === 11) {
                if (button('region_next') != null && sectionStep < 2) {
                    if (sectionStep === 0) {
                        if (!click('fixtures')) return
                    } else {
                        var construction = field(desk, 'viewport')
                        var before = construction.getRegion()
                        if (!click('region_next')) return
                        check(construction.getRing() === 4 && construction.getRegion() !== before,
                            'fixed components are reachable through multiple template sections')
                    }
                    sectionStep++
                    after = now + delay
                    return
                }
                if (!click('scan')) return
                check(completed('discover'), 'scan reads the current structure fault state')
            } else if (step === 12) {
                if (!click('find_fault')) return
                selectedFault = oneFault()
            } else if (step === 13) {
                var viewport = field(desk, 'viewport')
                var point = method(viewport, 'screenPoint', 1).invoke(viewport, selectedFault)
                if (point == null) return
                var px = point.x(), py = point.y()
                workspace.press(px, py, 0)
                workspace.release(px, py, 0)
            } else if (step === 14) {
                var repair = targetPart(selectedFault)
                var symbol = String(repair.getSymbol())
                if (String(field(desk, 'paletteOpen')) === 'true') {
                    if (!click('part_' + symbol) && String(field(desk, 'paletteQuery')) === '')
                        workspace.typed(symbol.charAt(0), 0)
                    return
                }
                var tool = method(desk, 'toolPart', 0).invoke(desk)
                if (String(tool.getSymbol()) !== symbol) { click('palette'); return }
                if (tool.getTier() !== repair.getTier()) { click('tier_' + repair.getTier()); return }
                if (!click('install')) return
                check(!faults().contains(selectedFault), 'ray-picked virtual block was replaced')
                check(faults().size() < initialFaults, 'replacement updated real template validation')
                if (!faults().isEmpty()) {
                    initialFaults = faults().size()
                    step = 12
                    after = now + delay
                    return
                }
                check(completed('repair'), 'all seeded faults were repaired through player inputs')
                originalScale = client.getWindow().getGuiScale()
                changeScale(client, screen, originalScale === 4 ? 2 : 4)
                screenShot('stellar-training-center-construction.png')
            } else if (step === 15) {
                if (!click('diagnostics')) return
            } else if (step === 16) {
                if (!click('scan')) return
                check(completed('verify'), 'repaired structure passed a fresh scan at the second GUI scale')
                if (!click('pause')) return
            } else if (step === 17) {
                if (!click('official')) return
                changeScale(client, screen, originalScale)
            } else if (step === 18) {
                var reenter = action('orientation_entry', field(workspace, 'buttons'))
                if (reenter == null) return
                clickArea(workspace, field(reenter, 'area'))
            } else if (step === 19) {
                if (!click('resume')) return
                check(String(session().getId()) === instance && completed('verify') && faults().isEmpty(),
                    'return restored the saved scenario and verified block edits')
                check(group('evolutionResearch').getCompound('levels').equals(live),
                    'official technology levels did not receive simulation changes')
                screenShot('stellar-training-center-resume.png')
                step = 24
                after = now + delay
                return
            } else if (step === 24) {
                if (!click('leave')) return
            } else if (step === 25) {
                if (!click('specialized')) return
            } else if (step === 26) {
                if (!click('lesson_research')) {
                    click('next')
                    return
                }
            } else if (step === 27) {
                researchEvidence = session().getResearchLevels().getOrDefault('stellar_core_matrix', 0)
                if (!click('demo')) return
                researchReplayStarted = now
            } else if (step === 28) {
                var researchDemo = field(desk, 'demo')
                if (researchDemo == null) throw new Error('research replay finished without a research receipt')
                traceReplay(researchDemo, 'research')
                var demoResearch = field(researchDemo, 'session')
                if (demoResearch.getResearchLevels().getOrDefault('stellar_core_matrix', 0) < 1) return
                check(researchEvidence === session().getResearchLevels().getOrDefault('stellar_core_matrix', 0)
                    && !completed('research'), 'research replay settled its own queued research and kept player evidence unchanged')
                check(now > researchReplayStarted, 'research receipt arrived after graph interaction')
                var replayGraph = field(desk, 'graph')
                var replayReply = method(replayGraph, 'operationReply', 1).invoke(replayGraph, 'action.applied')
                var officialReply = method(workspace, 'operationReply', 1).invoke(workspace, 'action.applied')
                check(String(replayReply.getContents().getKey()).endsWith('.training.operation_received')
                    && String(officialReply.getContents().getKey()).endsWith('.terminal.action.applied'),
                    'the shared graph uses simulated acknowledgement text only inside training')
                screenShot('stellar-training-center-research-replay.png')
                if (!click('dismiss')) return
                step = 60
                after = now + delay
                return
            } else if (step === 60) {
                method(desk, 'openGraph', 1).invoke(desk, '')
            } else if (step === 61) {
                var trainingGraph = field(desk, 'graph')
                if (!trainingGraph || String(field(trainingGraph, 'inputReady')) !== 'true') return
                var search = method(field(trainingGraph, 'canvas'), 'getSearch', 0).invoke(field(trainingGraph, 'canvas'))
                workspace.key(70, 0, 2) // Ctrl+F
                check(search.isFocused(), 'training tree received keyboard focus through the terminal')
                workspace.key(256, 0, 0) // Escape
                check(!search.isFocused() && String(field(desk, 'page')) === 'TREE',
                    'Escape dismissed the search focus before leaving the training tree')
                check(trainingGraph.applyTrainingCue('graph_exit', '') && String(field(desk, 'page')) === 'TERMINAL',
                    'the training exit cue returned to its simulation desk')
                step = 29
                after = now + delay
                return
            } else if (step === 29) {
                if (!click('leave')) return
            } else if (step === 30) {
                if (!click('specialized')) return
            } else if (step === 31) {
                if (!click('lesson_certification')) {
                    click('next')
                    return
                }
            } else if (step === 32) {
                if (!click('demo')) return
            } else if (step === 33) {
                var certificateDemo = field(desk, 'demo')
                if (certificateDemo == null) throw new Error('certification replay ended before a renewed certificate')
                traceReplay(certificateDemo, 'certification')
                var demoCertificate = field(certificateDemo, 'session')
                var valid = demoCertificate.certified('certification_0')
                var issued = demoCertificate.certificationHistory('certification_0').getCompound('passed').getLong('tick')
                if (valid && issued > 0 && firstCertificateTick === 0) {
                    firstCertificateTick = issued
                    screenShot('stellar-training-center-certification-replay.png')
                    return
                }
                if (firstCertificateTick > 0 && !valid) certificationInvalidated = true
                if (!certificationInvalidated || !valid || issued <= firstCertificateTick) return
                check(!session().certified('certification_0') && !completed('revalidate'),
                    'replay issued, invalidated, repaired, and renewed the simulated certificate only in its copy')
                if (!click('dismiss')) return
                check(group('evolutionResearch').getCompound('levels').equals(live),
                    'the formal research ledger still matches the opening snapshot')
                step = 40
                after = now + delay
                return
            } else if (step === 40) {
                if (!click('leave')) return
            } else if (step === 41) {
                if (!click('specialized')) return
            } else if (step === 42) {
                if (!click('lesson_construction')) { click('next'); return }
                constructionTarget = oneFault()
                constructionBefore = session().checkpoint().getCompound('blocks').copy()
            } else if (step === 43) {
                if (!click('demo')) return
            } else if (step === 44) {
                var buildDemo = field(desk, 'demo')
                if (buildDemo == null) throw new Error('construction replay disappeared')
                traceReplay(buildDemo, 'construction')
                var buildPlayback = field(buildDemo, 'playback')
                var replayFault = field(buildDemo, 'fault')
                if (replayFault != null) throw new Error('construction replay stopped at ' + buildPlayback.getCue() + ': ' + replayFault)
                if (buildPlayback.getCue() != null) return
                constructionCueCount = buildPlayback.getCues().size()
                check(field(buildDemo, 'session').getStructure().actual(constructionTarget).getTier() === 2,
                    'replay selected, installed, verified, upgraded and redid the same construction target')
                screenShot('stellar-training-round2-replay-verified.png')
                var timeline = field(desk, 'timeline')
                workspace.press(timeline.getRight() - 1, timeline.getCy(), 0)
                workspace.drag(timeline.getLeft() + 1, timeline.getCy(), 0, -timeline.getWidth() + 2, 0)
                workspace.release(timeline.getLeft() + 1, timeline.getCy(), 0)
                check(buildPlayback.getIndex() === 0 && field(buildDemo, 'session').getStructure().getFaults().contains(constructionTarget),
                    'timeline drag restored the first checkpoint and its original component')
            } else if (step === 45) {
                var end = field(desk, 'timeline')
                workspace.press(end.getRight() - .5, end.getCy(), 0)
                workspace.release(end.getRight() - .5, end.getCy(), 0)
                var restored = field(desk, 'demo')
                check(field(restored, 'playback').getIndex() === constructionCueCount
                    && field(restored, 'session').getStructure().actual(constructionTarget).getTier() === 2,
                    'seeking to the final node restored verified work without replaying clicks')
                if (!click('dismiss')) return
                check(session().checkpoint().getCompound('blocks').equals(constructionBefore),
                    'replay and timeline seeking left the employee construction state unchanged')
            } else if (step === 46) {
                var structure = session().getStructure()
                var expected = targetPart(constructionTarget)
                var currentViewport = field(desk, 'viewport')
                var ringId = currentViewport.ringFor(constructionTarget)
                var receipts = ['view', 'ring', 'region', 'block', 'inspect', 'compare', 'type', 'tier', 'place',
                    'verify_install', 'upgrade', 'undo', 'redo', 'rescan', 'verify']
                var operations = ['construction', ringId === 4 ? 'fixtures' : 'ring_' + ringId, 'work_region', null,
                    'inspect_component', 'compare_component', null, 'tier_' + expected.getTier(), 'install',
                    'verify_install', null, 'undo', 'redo', 'scan', 'verify_engineering']
                var n = constructionReceipt
                if (n === 3) {
                    if (!pickPart(constructionTarget)) return
                    screenShot('stellar-training-round2-construction.png')
                } else if (n === 6) {
                    if (String(field(desk, 'paletteOpen')) !== 'true') { click('palette'); return }
                    if (!click('part_' + expected.getSymbol())) return
                } else if (n === 10) {
                    if (field(desk, 'tier') !== expected.getTier() + 1) { click('tier_' + (expected.getTier() + 1)); return }
                    if (!click('install')) return
                } else {
                    if (n === 13 && String(field(desk, 'page')) !== 'DIAGNOSTICS') { click('diagnostics'); return }
                    if (!click(operations[n])) return
                }
                check(completed(receipts[n]), 'construction accepted only the ' + receipts[n] + ' receipt')
                constructionReceipt++
                if (constructionReceipt === 9) {
                    originalScale = client.getWindow().getGuiScale()
                    changeScale(client, screen, originalScale === 4 ? 2 : 4)
                }
                if (constructionReceipt < receipts.length) { after = now + delay; return }
                changeScale(client, screen, originalScale)
                check(structure.actual(constructionTarget).getTier() === expected.getTier() + 1 && faults().isEmpty(),
                    'upgraded material and fresh scan matched the bound target')
                check(group('evolutionResearch').getCompound('levels').equals(live),
                    'official technology ledger matches the opening snapshot after both construction flows')
                console.info('[STC-TRAINING] COMPLETE')
                step = 99
                return
            }
            step++
            after = now + delay
        } catch (error) {
            if (originalScale != null && client.screen != null) changeScale(client, client.screen, originalScale)
            step = 99
            console.error('[STC-TRAINING] FAIL ' + error)
        }
    })
})()
