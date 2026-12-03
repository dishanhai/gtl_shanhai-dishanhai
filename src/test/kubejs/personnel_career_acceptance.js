// Disposable Forge 1.20.1 acceptance fixture. Install as kubejs/client_scripts/zz_personnel_acceptance.js.
// With Mode=dedicated, use a fresh test world on a server bound to 127.0.0.1:25593.
// Mode=dedicated-resume starts with real crafting on an already onboarded test account.
// PreferFixtureRecipe verifies crafting and certification using the optional isolated test datapack.
// Add --quickPlayMultiplayer 127.0.0.1:25593 to the client launch arguments because this KubeJS
// pack starts the tick driver after joining a world. For local modes, join the designated fixture
// world directly (for example --quickPlaySingleplayer SHDT-TierRoundTrip with Mode=legacy).
// Use the same successfully built mod jar on both ends. The test account must be in survival and
// be allowed to run give, recipe and setblock for the disposable crafting setup.
// Check [PERSONNEL-QA dedicated] COMPLETE and client/gt_shanhai/personnel-reports/personnel-report-*.json.
// Set RunIndustrialAssessment=false to isolate the preceding archive acceptance flow.
;(function () {
    var MC = Java.loadClass('net.minecraft.client.Minecraft')
    var Create = Java.loadClass('net.minecraft.client.gui.screens.worldselection.CreateWorldScreen')
    var Title = Java.loadClass('net.minecraft.client.gui.screens.TitleScreen')
    var Connect = Java.loadClass('net.minecraft.client.gui.screens.ConnectScreen')
    var Address = Java.loadClass('net.minecraft.client.multiplayer.resolver.ServerAddress')
    var Server = Java.loadClass('net.minecraft.client.multiplayer.ServerData')
    var Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    var Profile = Java.loadClass('com.dishanhai.gt_shanhai.client.renderer.preview.StarLifterProfile')
    var Component = Java.loadClass('net.minecraft.network.chat.Component')
    var Personnel = Java.loadClass('com.dishanhai.gt_shanhai.client.personnel.PersonnelClient')
    var Loading = Java.loadClass('com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingPreferences')
    var Recipes = Java.loadClass('net.minecraft.world.item.crafting.RecipeType')
    var Items = Java.loadClass('net.minecraftforge.registries.ForgeRegistries')
    var Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    var Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    var Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    var Direction = Java.loadClass('net.minecraft.core.Direction')
    var Click = Java.loadClass('net.minecraft.world.inventory.ClickType')
    var Mode = 'dedicated'
    var RunIndustrialAssessment = true
    var PreferFixtureRecipe = false
    var World = 'Personnel-QA'
    var resume = Mode === 'dedicated-resume'
    var dedicated = Mode === 'dedicated' || resume
    var tag = '[PERSONNEL-QA ' + (dedicated ? 'dedicated' : Mode) + ']'
    var stage = 0, started = Date.now(), next = 0, end = 0, measured = 0, samples = []
    var firstTick = true
    var employee = '', worldId = '', phase = '', enteredAt = 0
    var recipe = null, product = '', toolAt = null, craftSince = 0
    var craftingGrid = [], triedManualPlacement = false
    var archiveWithoutCraft = false
    var careerDeadline = 0, reportId = '', priorReportId = '', memoryId = '', craftEvidence = '', unionEvidence = ''
    var memoryText = 'Personnel QA first machine component ' + started
    var memoryDate = '2024-02-29', memoryWrittenAt = 0
    var industrialCourse = 'UUG-IND-006', assessmentSession = ''

    function expect(ok, detail) {
        if (!ok) throw new Error(detail)
        console.info(tag + ' PASS ' + detail)
    }

    function named(screen, type) {
        return screen && String(screen.getClass().getName()).endsWith('.' + type)
    }

    function page(screen, type, id) {
        return named(screen, type) && String(value(screen, 'page')) === id
    }

    function record(snapshot, key, field, expected) {
        var rows = snapshot.getList(key, 10)
        for (var index = 0; index < rows.size(); index++) {
            var row = rows.getCompound(index)
            if (String(row.getString(field)) === expected) return row
        }
        return null
    }

    function value(object, name) {
        var klass = object.getClass()
        while (klass) {
            try {
                var f = klass.getDeclaredField(name)
                f.setAccessible(true)
                return f.get(object)
            } catch (error) { klass = klass.getSuperclass() }
        }
        throw new Error('Missing field ' + name)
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
            if (text.getKey && String(text.getKey()) === key) {
                click(screen, widget.getX() + widget.getWidth() / 2, widget.getY() + widget.getHeight() / 2)
                return true
            }
        }
        return false
    }

    function link(screen, id) {
        var pane = value(screen, 'pane')
        var blocks = value(pane, 'blocks')
        var target = null
        for (var block of blocks) if (String(block.getId()) === id) { target = block; break }
        if (!target || target.getActions().isEmpty()) return false
        pane.jumpTo(id, 5, true)
        var action = target.getActions().get(0)
        var x = pane.getContentLeft() + action.getLeft() + 10
        var y = pane.getY() + target.getTop() + target.getVisualOffset() - pane.getOffset() + action.getTop() + 9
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

    function capture(mc, file) {
        Screenshot.grab(mc.gameDirectory, 'personnel-' + Mode + '-' + file + '.png', mc.getMainRenderTarget(), () => {})
    }

    function go(mc) {
        enteredAt = Date.now()
        if (dedicated) {
            var address = '127.0.0.1:25593'
            Connect.startConnecting(mc.screen, mc, Address.parseString(address), new Server('Personnel QA', address, false), false)
        } else {
            mc.createWorldOpenFlows().loadLevel(mc.screen, Mode === 'legacy' ? 'SHDT-TierRoundTrip' : World)
        }
    }

    function reconnect(mc, resumeStage) {
        mc.screen.onClose()
        var title = new Title()
        mc.getConnection().getConnection().disconnect(Component.translatable('menu.disconnect'))
        mc.clearLevel(title)
        mc.setScreen(title)
        // This KubeJS build does not call ClientEvents.tick on the title screen.
        go(mc)
        stage = resumeStage
        next = Date.now() + 700
    }

    function commands(mc, command) { mc.getConnection().sendCommand(command) }

    function continueWithRegistration(mc, reason) {
        if (!resume || assessmentSession) throw new Error(String(reason))
        archiveWithoutCraft = true
        console.info(tag + ' CRAFT UNVERIFIED ' + reason)
        if (mc.screen) mc.screen.onClose()
        commands(mc, 'shpersonnel')
        stage = 40
        next = Date.now() + 900
    }

    function firstIngredientStack(ingredient) {
        if (ingredient.first && typeof ingredient.first.isEmpty === 'function') return ingredient.first
        if (typeof ingredient.getFirst === 'function') return ingredient.getFirst()
        // KubeJS's IngredientKJS bridge is stable across Forge development and production mappings.
        return ingredient.getClass().getMethod('kjs$getFirst').invoke(ingredient)
    }

    function placeCraftingGrid(mc, menu) {
        if (craftingGrid.length !== 9) return false
        for (var gridIndex = 0; gridIndex < craftingGrid.length; gridIndex++) {
            var ingredient = craftingGrid[gridIndex]
            var destination = menu.getSlot(gridIndex + 1)
            if (!ingredient || !destination.getItem().isEmpty()) continue
            var source = null
            for (var index = 10; index < menu.slots.size(); index++) {
                var stack = menu.getSlot(index).getItem()
                if (!stack.isEmpty() && String(Items.ITEMS.getKey(stack.getItem())) === ingredient) {
                    source = index
                    break
                }
            }
            if (source === null) return false
            mc.gameMode.handleInventoryMouseClick(menu.containerId, source, 0, Click.PICKUP, mc.player)
            mc.gameMode.handleInventoryMouseClick(menu.containerId, gridIndex + 1, 1, Click.PICKUP, mc.player)
            mc.gameMode.handleInventoryMouseClick(menu.containerId, source, 0, Click.PICKUP, mc.player)
        }
        return true
    }

    function sample(mc, label) {
        if (!end) {
            end = Date.now() + 7000
            measured = 0
            samples = []
            Profile.mark('Personnel.' + label + '.Start')
        }
        if (Date.now() >= measured) {
            samples.push(mc.getFps())
            measured = Date.now() + 1000
        }
        if (Date.now() < end) return false
        capture(mc, label)
        console.info(tag + ' FPS ' + label + ' ' + samples.join(','))
        Profile.mark('Personnel.' + label + '.End')
        end = 0
        return true
    }

    ClientEvents.tick(() => {
        if (stage > 70 || Date.now() < next) return
        var mc = MC.getInstance()
        var screen = mc.screen
        if (firstTick) {
            console.info(tag + ' tick driver active, screen=' + (screen ? screen.getClass().getName() : 'none'))
            firstTick = false
        }
        var snapshot = Personnel.INSTANCE.getSnapshot()
        var personnel = named(screen, 'PersonnelScreen')
        var current = snapshot ? String(snapshot.getString('phase')) : ''
        var isWelcome = personnel && String(value(screen, 'page')) === 'WELCOME'
        try {
            if ((careerDeadline ? Date.now() > careerDeadline : Date.now() - started > 460000)) throw new Error('Timeout stage ' + stage + ', phase ' + current +
                ', screen ' + (screen ? screen.getClass().getName() : 'none'))
            switch (stage) {
            case 0:
                if (mc.player && snapshot) {
                    enteredAt = Date.now()
                    if (resume) {
                        if (mc.overlay != null || screen != null) return
                        employee = String(snapshot.getString('employeeId'))
                        worldId = String(snapshot.getString('worldId'))
                        expect(current === 'ONBOARDING_COMPLETED' && employee && worldId && !mc.player.isCreative(),
                            'resumed an already onboarded survival employee to perform real crafting')
                        careerDeadline = Date.now() + 120000
                        stage = 30
                        next = Date.now() + 700
                        return
                    }
                    Loading.setReduceMotion(false)
                    stage = 2
                    return
                }
                if (dedicated) return
                if (!(named(screen, 'TitleScreen') || named(screen, 'ExtendedMenuScreen')) || mc.overlay != null) return
                Loading.setReduceMotion(false)
                if (Mode === 'fresh') {
                    enteredAt = Date.now()
                    Create.openFresh(mc, screen)
                    break
                }
                go(mc)
                stage = 2
                return
            case 1:
                if (!named(screen, 'CreateWorldScreen')) return
                var ui = screen.getUiState()
                ui.setName(World)
                ui.setAllowCheats(true)
                if (!button(screen, 'selectWorld.create')) {
                    var method = screen.getClass().getDeclaredMethod('m_100972_')
                    method.setAccessible(true)
                    method.invoke(screen)
                }
                break
            case 2:
                if (!personnel || !snapshot || current !== 'WELCOME_PENDING') return
                expect(!mc.overlay && mc.player.isAlive(), 'first presentation waited for playable state after ' + (Date.now() - enteredAt) + ' ms')
                worldId = String(snapshot.getString('worldId'))
                if (Mode === 'legacy') {
                    expect(snapshot.getBoolean('legacy') && !isWelcome, 'old player loaded simplified onboarding')
                    capture(mc, 'old-save')
                    expect(link(screen, 'start'), 'identity action is reachable in legacy save')
                    stage = 7
                    return
                }
                expect(isWelcome, 'one full welcome screen for a new employee')
                expect(String(snapshot.getString('entryKind')) === (dedicated ? 'server' : 'new_world'), 'correct world entry classification')
                break
            case 3:
                if (!sample(mc, 'full')) return
                expect(button(screen, 'gt_shanhai.personnel.skip_show'), 'skip animation button hit')
                expect(isWelcome, 'animation skip kept the welcome controls available')
                break
            case 4:
                expect(button(screen, 'gt_shanhai.personnel.page.settings'), 'opened accessibility settings through the welcome controls')
                expect(link(screen, 'reduce') && Loading.reduceMotion(), 'enabled reduced motion with the actual settings control')
                expect(button(screen, 'gui.back'), 'returned from accessibility settings')
                break
            case 5:
                if (!sample(mc, 'reduced')) return
                expect(button(screen, 'gt_shanhai.personnel.later'), 'deferred onboarding')
                break
            case 6:
                if (mc.screen != null || !snapshot.getBoolean('deferred')) return
                expect(mc.player.isAlive(), 'deferral restored gameplay')
                commands(mc, 'shpersonnel')
                break
            case 7:
                if (!personnel) return
                if (current === 'WELCOME_PENDING') {
                    expect(link(screen, 'start'), 'started the real identity request')
                    return
                }
                if (current !== 'IDENTITY_REGISTERED') return
                employee = String(snapshot.getString('employeeId'))
                expect(employee.length > 20 && !isWelcome, 'server issued a stable employee identity')
                expect(link(screen, 'confirm'), 'confirmed the declaration using the in-game control')
                break
            case 8:
                if (current !== 'DECLARATION_CONFIRMED') return
                expect(link(screen, 'issue'), 'requested a credential through the terminal')
                break
            case 9:
                if (current !== 'CREDENTIAL_ISSUED') return
                expect(link(screen, 'initialize'), 'initialized the employee terminal')
                break
            case 10:
                if (current !== 'TERMINAL_INITIALIZED') return
                expect(link(screen, 'train'), 'started practical training')
                break
            case 11:
                if (current !== 'TRAINING_IN_PROGRESS') return
                expect(link(screen, 'pause'), 'paused training')
                break
            case 12:
                if (!snapshot.getBoolean('paused')) return
                expect(snapshot.getCompound('training').getString('structure_certify') !== 'PASSED' &&
                    Number(snapshot.getLong('trainedAt')) === 0, 'no field certification or graduation before practice')
                reconnect(mc, 14)
                return
            case 14:
                if (!personnel || !snapshot || current !== 'TRAINING_IN_PROGRESS') return
                expect(!isWelcome && snapshot.getBoolean('paused') &&
                    String(snapshot.getString('employeeId')) === employee &&
                    String(snapshot.getString('worldId')) === worldId, 'reconnect restored the same paused employee profile without replay')
                expect(button(screen, 'gt_shanhai.personnel.page.training'), 'opened the training center')
                expect(link(screen, 'pause'), 'resumed training')
                break
            case 15:
                if (snapshot.getBoolean('paused')) return
                screen.onClose()
                commands(mc, 'shpersonnel')
                break
            case 16:
                if (!personnel) return
                expect(button(screen, 'gt_shanhai.personnel.page.profile'), 'opened the employee profile')
                expect(button(screen, 'gt_shanhai.personnel.page.training'), 'switched from the profile to the training center')
                screen.onClose()
                break
            case 17:
                if (mc.screen != null || !snapshot) return
                var state = snapshot.getCompound('training')
                if (!['terminal_open','terminal_profile','terminal_switch','terminal_exit']
                    .every(id => String(state.getString(id)) === 'OBSERVED')) return
                expect(true, 'observed all four real terminal interactions')
                Personnel.INSTANCE.send('observe', 'industrial_craft')
                stage = 30
                next = Date.now() + 800
                return
            case 30:
                if (!assessmentSession && !resume) {
                    expect(String(snapshot.getCompound('training').getString('industrial_craft')) !== 'PASSED',
                        'client observation could not mark a server-side step passed')
                }
                try {
                    var target = String(snapshot.getString('trainingTarget'))
                    if (assessmentSession) expect(target === product, 'the independent exam uses the same live crafting target')
                    else product = target
                    recipe = null
                    for (var loaded of mc.level.getRecipeManager().getAllRecipesFor(Recipes.CRAFTING)) {
                        if (PreferFixtureRecipe && String(loaded.getId()) !== 'personnel_qa:industrial_assessment') continue
                        if (String(Items.ITEMS.getKey(loaded.getResultItem(mc.level.registryAccess()).getItem())) !== product) continue
                        if (loaded.getIngredients().size() > 0 && loaded.getIngredients().size() <= 9) { recipe = loaded; break }
                    }
                    if (recipe === null) throw new Error('Target recipe not visible in the client recipe manager')
                    var ingredients = {}
                    craftingGrid = []
                    triedManualPlacement = false
                    for (var ingredient of recipe.getIngredients()) {
                        var candidate = firstIngredientStack(ingredient)
                        if (!candidate || candidate.isEmpty()) { craftingGrid.push(''); continue }
                        var key = String(Items.ITEMS.getKey(candidate.getItem()))
                        craftingGrid.push(key)
                        ingredients[key] = (ingredients[key] || 0) + 1
                    }
                    for (var item in ingredients) commands(mc, 'give @s ' + item + ' ' + ingredients[item])
                    commands(mc, 'recipe give @s ' + recipe.getId())
                    toolAt = mc.player.blockPosition().offset(1,0,0)
                    commands(mc, 'setblock ' + toolAt.getX() + ' ' + toolAt.getY() + ' ' + toolAt.getZ() + ' minecraft:crafting_table')
                    craftSince = Date.now()
                    expect(Object.keys(ingredients).length > 0, 'prepared real ingredients for ' + recipe.getId())
                } catch (setup) {
                    if (resume) { continueWithRegistration(mc, setup); return }
                    if (assessmentSession) throw setup
                    console.info(tag + ' CRAFT UNVERIFIED ' + setup)
                    commands(mc, 'shpersonnel')
                    stage = 18
                    return
                }
                break
            case 31:
                mc.gameMode.useItemOn(mc.player, Hand.MAIN_HAND, new Hit(
                    new Vec(toolAt.getX() + 0.01, toolAt.getY() + .5, toolAt.getZ() + .5), Direction.WEST, toolAt, false))
                break
            case 32:
                if (!named(screen, 'CraftingScreen')) {
                    if (Date.now() - craftSince < 6000) return
                    if (resume) { continueWithRegistration(mc, 'Crafting table did not open'); return }
                    if (assessmentSession) throw new Error('Crafting table did not open')
                    console.info(tag + ' CRAFT UNVERIFIED table did not open')
                    commands(mc, 'shpersonnel')
                    stage = 18
                    return
                }
                mc.gameMode.handlePlaceRecipe(screen.getMenu().containerId, recipe, false)
                break
            case 33:
                var menu = screen.getMenu()
                if (String(Items.ITEMS.getKey(menu.getSlot(0).getItem().getItem())) === product) {
                    mc.gameMode.handleInventoryMouseClick(menu.containerId, 0, 0, Click.QUICK_MOVE, mc.player)
                    expect(true, 'took ' + product + ' from the actual crafting result slot')
                    next = Date.now() + 800
                } else if (!triedManualPlacement && Date.now() - craftSince >= 2800) {
                    triedManualPlacement = true
                    console.info(tag + ' recipe book produced no result; placed live recipe ingredients=' + placeCraftingGrid(mc, menu))
                    return
                } else if (Date.now() - craftSince < 7500) return
                else if (resume) { continueWithRegistration(mc, 'Crafting result never matched ' + product); return }
                else if (assessmentSession) throw new Error('Crafting result never matched ' + product)
                break
            case 34:
                if (assessmentSession) {
                    var examined = record(snapshot.getCompound('courses'), 'catalog', 'id', industrialCourse)
                    if (!examined || !String(examined.getString('certificateId'))) return
                    var certificate = examined.getCompound('certificate')
                    var proof = certificate.getCompound('receipts').getCompound('industrial_craft')
                    var exam = examined.getCompound('exam')
                    expect(String(examined.getString('status')) === 'PASSED' &&
                        String(exam.getUUID('session')) === assessmentSession && Number(exam.getLong('finishedAt')) > 0,
                        'real crafting completed the same independent assessment session')
                    expect(String(certificate.getString('id')) === String(examined.getString('certificateId')) &&
                        certificate.getInt('courseVersion') === examined.getInt('version') &&
                        certificate.getInt('credentialVersion') > 0 && Number(certificate.getLong('at')) > 0 &&
                        String(proof.getString('type')) === 'verified' && String(proof.getString('proof')) === product &&
                        String(proof.getString('role')) === 'direct', 'the versioned industrial certificate carries the real crafting proof')
                    var engineer = record(snapshot, 'honorArchive', 'id', 'independent_engineer')
                    expect(engineer && String(engineer.getString('type')) === 'certification_issued' &&
                        String(engineer.getString('subject')) === industrialCourse.toLowerCase() &&
                        String(engineer.getString('evidence')) === 'verified' && String(engineer.getString('evidenceId')),
                        'independent_engineer identifies the actual industrial certificate issuance')
                    if (screen) screen.onClose()
                    commands(mc, 'shpersonnel')
                    stage = 60
                    next = Date.now() + 900
                    return
                }
                if (resume) {
                    var resumedCraft = record(snapshot, 'honorArchive', 'id', 'first_craft')
                    if (!resumedCraft) {
                        if (Date.now() - craftSince < 10000) return
                        continueWithRegistration(mc, 'Crafting action did not return a persisted honor'); return
                    }
                    expect(String(resumedCraft.getString('subject')) === product &&
                        String(resumedCraft.getString('type')) === 'item_crafted', 'real crafting issued the completed employee a production receipt')
                    if (screen) screen.onClose()
                    commands(mc, 'shpersonnel')
                    stage = 40
                    next = Date.now() + 900
                    return
                }
                if (String(snapshot.getCompound('training').getString('industrial_craft')) === 'PASSED') {
                    expect(true, 'real survival crafting granted the server-side receipt for ' + product)
                } else console.info(tag + ' CRAFT UNVERIFIED no matching result receipt')
                if (screen) screen.onClose()
                commands(mc, 'shpersonnel')
                stage = 18
                next = Date.now() + 900
                return
            case 18:
                if (!personnel) return
                expect(button(screen, 'gt_shanhai.personnel.page.training'), 'returned to practice after interacting with the terminal')
                expect(link(screen, 'skip_all'), 'closed remaining steps as skipped')
                break
            case 19:
                if (current !== 'ONBOARDING_COMPLETED') return
                expect(String(snapshot.getCompound('training').getString('structure_certify')) === 'SKIPPED' &&
                    Number(snapshot.getLong('trainedAt')) === 0, 'skipped certification did not grant a pass')
                capture(mc, 'completed-with-skips')
                reconnect(mc, 21)
                return
            case 21:
                if (!snapshot || !mc.player || current !== 'ONBOARDING_COMPLETED' || mc.overlay != null) return
                if (screen != null) return
                expect(String(snapshot.getString('employeeId')) === employee && !personnel, 'completed employee returned without an automatic screen')
                if (dedicated) {
                    careerDeadline = Date.now() + 120000
                    commands(mc, 'shpersonnel')
                    stage = 40
                    next = Date.now() + 700
                    return
                }
                if (Mode !== 'fresh') { console.info(tag + ' COMPLETE'); stage = 71; mc.stop(); return }
                commands(mc, 'kill @s')
                break
            case 22:
                if (!named(screen, 'DeathScreen')) return
                mc.player.respawn()
                mc.setScreen(null)
                break
            case 23:
                if (!mc.player || !mc.player.isAlive() || mc.screen != null) return
                expect(String(snapshot.getString('employeeId')) === employee && current === 'ONBOARDING_COMPLETED', 'death and respawn kept the employee record')
                commands(mc, 'execute in minecraft:the_nether run tp @s 0 80 0')
                break
            case 24:
                if (!mc.level || String(mc.level.dimension().location()) !== 'minecraft:the_nether' || mc.screen != null) return
                expect(String(snapshot.getString('employeeId')) === employee && current === 'ONBOARDING_COMPLETED', 'dimension change kept the employee record')
                console.info(tag + ' COMPLETE')
                stage = 71
                mc.stop()
                return
            case 40:
                if (!personnel) return
                expect(button(screen, 'gt_shanhai.personnel.page.services'), 'opened the employee service center')
                break
            case 41:
                if (!page(screen, 'PersonnelScreen', 'SERVICES')) return
                expect(link(screen, 'career.honors'), 'opened Honors through the service center')
                break
            case 42:
                if (!page(screen, 'PersonnelCareerScreen', 'HONORS')) return
                var union = record(snapshot, 'honorArchive', 'id', 'first_union')
                var craft = record(snapshot, 'honorArchive', 'id', 'first_craft')
                expect(union && String(union.getString('type')) === 'personnel_registered' &&
                    String(union.getString('evidence')) === 'verified', 'first_union carries the committed registration receipt')
                unionEvidence = String(union.getString('evidenceId'))
                if (!archiveWithoutCraft) {
                    expect(craft && product && String(craft.getString('type')) === 'item_crafted' &&
                        String(craft.getString('subject')) === product && String(craft.getString('evidence')) === 'verified' &&
                        String(craft.getString('role')) === 'direct', 'first_craft carries the real survival crafting receipt for ' + product)
                    craftEvidence = String(craft.getString('evidenceId'))
                    expect(unionEvidence && craftEvidence && unionEvidence !== craftEvidence, 'honors have distinct source evidence IDs')
                }
                expect(link(screen, archiveWithoutCraft ? 'honor.first_union' : 'honor.first_craft'), 'opened the honor detail')
                break
            case 43:
                expect(String(value(screen, 'selection')) === (archiveWithoutCraft ? 'first_union' : 'first_craft'), 'selected the verified honor')
                capture(mc, 'career-honors')
                expect(button(screen, 'gui.back'), 'returned from Honors to the service center')
                break
            case 44:
                if (!page(screen, 'PersonnelScreen', 'SERVICES')) return
                expect(link(screen, 'career.reports'), 'opened Reports through the service center')
                break
            case 45:
                if (!page(screen, 'PersonnelCareerScreen', 'REPORTS')) return
                priorReportId = String(snapshot.getCompound('careerReport').getString('id'))
                expect(button(screen, 'gt_shanhai.personnel.career.generate'), 'submitted the annual report from the Generate button')
                break
            case 46:
                var report = snapshot.getCompound('careerReport')
                reportId = String(report.getString('id'))
                if (!reportId || reportId === priorReportId) return
                var crafted = record(report, 'events', 'id', craftEvidence)
                expect(String(report.getString('kind')) === 'annual' && !report.getBoolean('sealed'), 'generated an annual preview for the current year')
                if (archiveWithoutCraft) {
                    var registration = record(report, 'events', 'id', unionEvidence)
                    expect(Number(report.getCompound('counts').getString('personnel_registered')) === 1 && registration,
                        'annual report counts and timeline reference the verified registration event')
                } else {
                    expect(Number(report.getCompound('counts').getString('item_crafted')) > 0 && crafted &&
                        String(crafted.getString('subject')) === product && String(crafted.getString('evidence')) === 'verified',
                        'annual report counts and timeline reference the verified crafting event')
                }
                expect(record(snapshot, 'reportArchive', 'id', reportId) !== null, 'the generated report is present in the saved archive')
                var periods = report.getList('periodBreakdown', 10)
                var count = 0
                for (var index = 0; index < periods.size(); index++) count += Number(periods.getCompound(index).getInt('eventCount'))
                expect(periods.size() > 0 && count === Number(report.getLong('eventCount')), 'annual period totals include all eligible records')
                expect(link(screen, 'toc.history'), 'opened the period breakdown from the report contents')
                capture(mc, 'career-annual-report')
                expect(link(screen, 'export.JSON'), 'started a local JSON export through the report action')
                break
            case 47:
                var exportStatus = value(screen, 'status')
                if (!exportStatus) return
                var exportKey = String(exportStatus.getContents().getKey())
                if (exportKey === 'gt_shanhai.personnel.career.exporting') return
                expect(exportKey === 'gt_shanhai.personnel.career.exported', 'JSON export completed its file write')
                console.info(tag + ' EXPORT ' + exportStatus.getString())
                expect(button(screen, 'gt_shanhai.personnel.career.chronicle'), 'opened the personal chronicle')
                break
            case 48:
                if (!page(screen, 'PersonnelCareerScreen', 'CHRONICLE')) return
                expect(enterText(screen, memoryText), 'typed a private remembrance through the real field')
                expect(button(screen, 'gt_shanhai.personnel.career.chronicle_add'), 'submitted the private remembrance from the record button')
                break
            case 49:
                var memory = record(snapshot, 'chronicle', 'text', memoryText)
                if (!memory) return
                memoryId = String(memory.getString('id'))
                memoryWrittenAt = Number(memory.getLong('at'))
                expect(memoryId, 'private remembrance received its persistent ID')
                expect(record(snapshot, 'chronicleEvents', 'type', 'chronicle_saved') !== null, 'saving the private remembrance wrote the separate chronicle event')
                expect(link(screen, 'memory.' + memoryId + '.edit_date'), 'opened date editing on the new remembrance')
                stage = 65
                next = Date.now() + 350
                return
            case 65:
                expect(enterText(screen, memoryDate), 'entered a historical leap day in the date field')
                expect(button(screen, 'gt_shanhai.personnel.career.chronicle_date_save'), 'submitted the remembrance date')
                break
            case 66:
                var datedMemory = record(snapshot, 'chronicle', 'id', memoryId)
                if (!datedMemory || String(datedMemory.getString('memorialDate')) !== memoryDate) return
                expect(memoryWrittenAt > 0 && Number(datedMemory.getLong('at')) === memoryWrittenAt, 'the remembrance date preserved the actual write time')
                capture(mc, 'career-chronicle')
                reconnect(mc, 51)
                return
            case 51:
                if (!snapshot || !mc.player || mc.overlay != null || screen != null) return
                expect(String(snapshot.getString('employeeId')) === employee && String(snapshot.getString('worldId')) === worldId,
                    'reconnected to the same employee and world')
                var persistedUnion = record(snapshot, 'honorArchive', 'id', 'first_union')
                var persistedCraft = record(snapshot, 'honorArchive', 'id', 'first_craft')
                var persistedMemory = record(snapshot, 'chronicle', 'id', memoryId)
                expect(persistedUnion && String(persistedUnion.getString('evidenceId')) === unionEvidence,
                    'reconnection preserved the original registration honor receipt')
                if (!archiveWithoutCraft) expect(persistedCraft && String(persistedCraft.getString('evidenceId')) === craftEvidence,
                    'reconnection preserved the original crafting honor receipt')
                expect(persistedMemory && String(persistedMemory.getString('text')) === memoryText, 'reconnection preserved the private remembrance and its ID')
                expect(String(persistedMemory.getString('memorialDate')) === memoryDate, 'reconnection preserved the personal remembrance date')
                expect(record(snapshot, 'reportArchive', 'id', reportId) !== null, 'reconnection preserved the saved report ID')
                commands(mc, 'shpersonnel')
                break
            case 52:
                if (!personnel) return
                expect(button(screen, 'gt_shanhai.personnel.page.services'), 'reopened the employee service center after reconnecting')
                break
            case 53:
                if (!page(screen, 'PersonnelScreen', 'SERVICES')) return
                expect(link(screen, 'career.reports'), 'reopened Reports after reconnecting')
                break
            case 54:
                if (!page(screen, 'PersonnelCareerScreen', 'REPORTS')) return
                expect(button(screen, 'gt_shanhai.personnel.career.saved_reports'), 'opened the saved report list')
                break
            case 55:
                expect(enterText(screen, reportId), 'entered the report ID in the archive search field')
                expect(button(screen, 'gt_shanhai.personnel.career.report_search_submit'), 'submitted the report archive search')
                stage = 64
                next = Date.now() + 350
                return
            case 64:
                var archive = value(screen, 'archiveResult')
                if (!archive) return
                expect(Number(archive.getInt('total')) === 1 && record(archive, 'rows', 'id', reportId) !== null,
                    'the server returned exactly one saved report by ID')
                expect(link(screen, 'saved.' + reportId), 'selected the existing annual report without generating another one')
                stage = 56
                next = Date.now() + 350
                return
            case 56:
                if (value(screen, 'archiveOnly') == true) return
                expect(String(snapshot.getCompound('careerReport').getString('id')) === reportId,
                    'the original annual report reopened with the same ID')
                if (!RunIndustrialAssessment || archiveWithoutCraft) {
                    console.info(tag + ' COMPLETE')
                    stage = 71
                    mc.stop()
                    return
                }
                careerDeadline = Date.now() + 45000
                expect(button(screen, 'gt_shanhai.personnel.career.training'), 'opened Training for a separate independent assessment')
                break
            case 57:
                if (!page(screen, 'PersonnelCareerScreen', 'TRAINING')) return
                expect(link(screen, 'course.' + industrialCourse), 'opened the industrial training course')
                break
            case 58:
                var candidate = record(snapshot.getCompound('courses'), 'catalog', 'id', industrialCourse)
                expect(candidate && candidate.getBoolean('assessment') && !String(candidate.getString('certificateId')) &&
                    record(snapshot, 'honorArchive', 'id', 'independent_engineer') === null,
                    'initial onboarding crafting did not grant an independent certificate or honor')
                expect(link(screen, industrialCourse + '.assess'), 'enrolled in the independent assessment from the course control')
                break
            case 59:
                var activeCourse = snapshot.getCompound('courses')
                if (!activeCourse.getBoolean('running') || !activeCourse.getBoolean('assessing') ||
                    String(activeCourse.getString('active')) !== industrialCourse) return
                assessmentSession = String(activeCourse.getString('session'))
                expect(assessmentSession && String(activeCourse.getString('next')) === 'industrial_craft' &&
                    !activeCourse.getCompound('receipts').contains('industrial_craft'),
                    'the server started an independent session awaiting a fresh real craft')
                capture(mc, 'career-industrial-assessment')
                screen.onClose()
                if (named(mc.screen, 'PersonnelScreen')) mc.screen.onClose()
                stage = 30
                next = Date.now() + 800
                return
            case 60:
                if (!personnel) return
                expect(button(screen, 'gt_shanhai.personnel.page.services'), 'returned to the employee service center after assessment')
                break
            case 61:
                if (!page(screen, 'PersonnelScreen', 'SERVICES')) return
                expect(link(screen, 'career.training'), 'opened Training to view the issued certificate')
                break
            case 62:
                if (!page(screen, 'PersonnelCareerScreen', 'TRAINING')) return
                expect(link(screen, 'course.' + industrialCourse), 'reopened the certified industrial course')
                break
            case 63:
                expect(String(value(screen, 'selection')) === industrialCourse, 'displayed the certified industrial course detail')
                capture(mc, 'career-industrial-certificate')
                console.info(tag + ' COMPLETE')
                stage = 71
                mc.stop()
                return
            }
            stage++
            next = Date.now() + 700
        } catch (error) {
            console.error(tag + ' FAIL stage ' + stage + ': ' + error)
            if (mc.player) capture(mc, 'failure-' + stage)
            stage = 99
            mc.stop()
        }
    })
})()
