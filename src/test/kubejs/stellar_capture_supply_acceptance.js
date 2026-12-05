// Run in an isolated copy of the SHDT-TierRoundTrip Forge save.
;(function () {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    const Component = Java.loadClass('net.minecraft.network.chat.Component')
    const ItemStack = Java.loadClass('net.minecraft.world.item.ItemStack')
    const Level = Java.loadClass('net.minecraft.world.level.Level')
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    const Direction = Java.loadClass('net.minecraft.core.Direction')
    const Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    const Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    const baseline = false
    let step = 0, next = 0, deadline = 0, screen, view, workbench, snapshot
    let fixtureReady = false, fixtureError

    function member(instance, name) {
        const member = instance.getClass().getDeclaredField(name)
        member.setAccessible(true)
        return member
    }
    function field(instance, name) { return member(instance, name).get(instance) }
    function check(condition, message) {
        if (!condition) throw new Error(message)
        console.info('[CAPTURE-SUPPLY] PASS ' + message)
    }
    function click(x, y) {
        screen.mouseClicked(x, y, 0)
        screen.mouseReleased(x, y, 0)
    }
    function compact(x, y) {
        const pos = view.getPosition()
        click(pos.x + x, pos.y + y)
    }
    function labelExists(key) {
        return compactAction(key) != null
    }
    function compactAction(key) {
        const expected = Component.translatable('gt_shanhai.star_lifter.terminal.capture.' + key)
        for (const action of field(view, 'actions')) {
            if (expected.equals(field(action, 'text'))) return action
        }
        return null
    }
    function control(id, perform) {
        for (const button of field(workbench, 'buttons')) {
            if (String(field(button, 'id')) !== id || !field(button, 'visible')) continue
            if (perform) {
                const area = field(button, 'area')
                click(area.getX() + area.getWidth() / 2, area.getY() + area.getHeight() / 2)
            }
            return button
        }
        return null
    }
    function shot(client, name) {
        Screenshot.grab(client.gameDirectory, 'capture-' + name + '.png', client.getMainRenderTarget(), () => {})
    }
    function reactivationReceipt() {
        for (const receipt of field(field(view, 'sync'), 'responses').values()) {
            if (String(receipt.command()) === 'REACTIVATE') return String(receipt.message())
        }
        return ''
    }
    function interact(client) {
        client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
            new Hit(new Vec(603, 204.5, 514.5), Direction.EAST, new Pos(602, 204, 514), false))
    }
    function seedClassic(client, detachSite, stock) {
        const server = client.getSingleplayerServer()
        const MetaMachine = Java.loadClass('com.gregtechceu.gtceu.api.machine.MetaMachine')
        const GlobalPos = Java.loadClass('net.minecraft.core.GlobalPos')
        const capacity = snapshot.getCompound('cost').getLong('capacity')
        fixtureReady = false
        server.execute(function () {
            try {
                var fixtureLevel = server.overworld()
                var fixturePos = new Pos(602, 204, 514)
                var fixtureMachine = MetaMachine.getMachine(fixtureLevel, fixturePos)
                if (detachSite) {
                    var type = view.getClass().getClassLoader().loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEvolutionSavedData')
                    var get = type.getDeclaredMethod('get', server.getClass().getSuperclass())
                    get.setAccessible(true)
                    var data = get.invoke(null, server)
                    var position = GlobalPos.of(Level.OVERWORLD, fixturePos)
                    var owners = field(data, 'sites').remove(position)
                    if (owners == null) throw new Error('fixture must start with an evolved site')
                    for (var owner of owners.keySet()) field(data, 'sitesByOwner').get(owner).remove(position)
                    fixtureMachine.setWorkingEnabled(false)
                }
                var getReserve = fixtureMachine.getClass().getDeclaredMethod('captureReserve')
                getReserve.setAccessible(true)
                var reserve = getReserve.invoke(fixtureMachine)
                member(reserve, 'spent').setLong(reserve, capacity)
                member(reserve, 'blockedCost').setInt(reserve, 0)
                field(reserve, 'data').setDirty()
                var inventory = server.getPlayerList().getPlayers().get(0).getInventory()
                inventory.setItem(2, stock ? Item.of('gtlcore:max_field_generator', 8) : ItemStack.EMPTY)
                inventory.setItem(3, stock ? Item.of('gtlcore:max_emitter', 4) : ItemStack.EMPTY)
                inventory.setItem(4, stock ? Item.of('gtlcore:max_sensor', 4) : ItemStack.EMPTY)
                inventory.setChanged()
                fixtureReady = true
            } catch (error) {
                fixtureError = String(error)
            }
        })
    }

    ClientEvents.tick(() => {
        const client = Minecraft.getInstance()
        if (step < 0 || !client.player || !client.level) return
        const now = Date.now()
        if (!next) { next = now + 2800; deadline = now + 120000 }
        if (now < next) return
        try {
            if (now > deadline) throw new Error('Timed out at step ' + step)
            if (fixtureError) throw new Error(fixtureError)
            switch (step) {
                case 0:
                    if (client.screen != null) client.screen.onClose()
                    interact(client)
                    break
                case 1:
                    if (!client.screen || !client.screen.getMenu) return
                    screen = client.screen
                    for (const widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                        if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
                    }
                    if (!view) return
                    if (Display.bootLocked(screen)) screen.keyPressed(256, 0, 0)
                    snapshot = field(field(view, 'sync'), 'state')
                    break
                case 2:
                    if (Display.bootLocked(screen) || !snapshot.getCompound('evolution').contains('stage')) return
                    compact(61, 35)
                    break
                case 3:
                    shot(client, 'compact-stellar')
                    check(labelExists('supply') !== baseline, 'compact evolved Star tab entry matches artifact')
                    if (!baseline) compact(110, 63)
                    break
                case 4:
                    if (!baseline) {
                        check(labelExists('supply') === false, 'compact entry opened the dedicated material panel')
                        check(!labelExists('pay'), 'compact evolution panel offers no classic payment')
                        shot(client, 'compact-materials')
                        screen.keyPressed(256, 0, 0)
                        check(Number(field(view, 'page')) === 1, 'compact Escape returns to Star')
                    }
                    break
                case 5:
                    if (!Display.isActive(screen)) {
                        compact(260, 9)
                        return
                    }
                    workbench = Display.workbench(screen)
                    if (!control('nav.star', true)) return
                    break
                case 6:
                    if (!control('reserve', true)) return
                    break
                case 7:
                    shot(client, baseline ? 'fullscreen-redirect' : 'fullscreen-materials')
                    if (baseline) {
                        check(String(field(workbench, 'page')) === 'POWER', 'baseline redirects to controls without a material dialog')
                        break
                    }
                    check(control('modal.network', false) != null, 'fullscreen material dialog offers the Stellar Source Network')
                    check(!control('modal.confirm', false), 'fullscreen evolution panel offers no classic payment')
                    screen.keyPressed(256, 0, 0)
                    check(String(field(workbench, 'page')) === 'STAR', 'fullscreen Escape keeps the Star page')
                    break
                case 8:
                    if (baseline) { step = 21; return }
                    if (!control('nav.power', true)) return
                    break
                case 9:
                    if (!control('control.reactivate', true)) return
                    break
                case 10:
                    check(control('modal.network', true) != null, 'fullscreen Controls opens the same material dialog')
                    check(String(field(workbench, 'page')) === 'NETWORK', 'material dialog opens the Stellar Source Network')
                    break
                case 11:
                    seedClassic(client, true, false)
                    break
                case 12:
                    if (!fixtureReady || snapshot.getCompound('evolution').contains('stage')
                        || !snapshot.getCompound('reserve').getBoolean('depleted')) return
                    if (!control('nav.power', true)) return
                    break
                case 13:
                    if (!control('control.reactivate', true)) return
                    break
                case 14:
                    if (!control('modal.confirm', false)) return
                    check(field(control('modal.confirm', false), 'action') == null, 'classic full screen disables payment while materials are missing')
                    shot(client, 'fullscreen-classic-missing')
                    seedClassic(client, false, true)
                    break
                case 15:
                    if (!fixtureReady || !control('modal.confirm', false)
                        || field(control('modal.confirm', false), 'action') == null) return
                    control('modal.confirm', true)
                    break
                case 16:
                    if (reactivationReceipt() !== 'capture.restored' || snapshot.getCompound('reserve').getBoolean('depleted')) return
                    check(!snapshot.getCompound('reserve').getBoolean('depleted'), 'classic fullscreen payment restores reserve on the server')
                    check(client.player.getInventory().getItem(2).isEmpty(), 'classic fullscreen payment consumes materials')
                    screen.keyPressed(256, 0, 0)
                    break
                case 17:
                    if (Display.isActive(screen)) {
                        control('return', true)
                        return
                    }
                    seedClassic(client, false, true)
                    compact(61, 35)
                    break
                case 18:
                    if (!fixtureReady || !snapshot.getCompound('reserve').getBoolean('depleted')) return
                    compact(214, 104)
                    break
                case 19:
                    if (!labelExists('pay') || !field(compactAction('pay'), 'enabled')) return
                    shot(client, 'compact-classic-ready')
                    compact(180, 104)
                    break
                case 20:
                    if (reactivationReceipt() !== 'capture.restored' || snapshot.getCompound('reserve').getBoolean('depleted')) return
                    check(client.player.getInventory().getItem(2).isEmpty(), 'classic compact payment restores reserve and consumes materials')
                    break
                case 21:
                    console.info('[CAPTURE-SUPPLY] COMPLETE')
                    step = -1
                    client.stop()
                    return
            }
            step++
            next = now + 650
        } catch (error) {
            console.error('[CAPTURE-SUPPLY] FAIL step ' + step + ' ' + error)
            step = -1
            client.stop()
        }
    })
})()
