// Run in an isolated copy of the SHDT-TierRoundTrip Forge save.
;(function () {
    const Minecraft = Java.loadClass('net.minecraft.client.Minecraft')
    const Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    const ItemStack = Java.loadClass('net.minecraft.world.item.ItemStack')
    const Level = Java.loadClass('net.minecraft.world.level.Level')
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    const Direction = Java.loadClass('net.minecraft.core.Direction')
    const Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    const Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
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
                    if (Display.bootLocked(screen) || !Display.isActive(screen) || !snapshot.getCompound('evolution').contains('stage')) return
                    if (!workbench) {
                        workbench = Display.workbench(screen)
                        check(!field(workbench, 'expanded') && control('size', true), 'the terminal starts in a window')
                        next = now + 650
                        return
                    }
                    check(Display.workbench(screen) === workbench && field(workbench, 'expanded'),
                        'the same workbench expands to fullscreen')
                    if (!control('nav.star', true)) return
                    break
                case 3:
                    check(String(field(workbench, 'page')) === 'STAR' && !control('reserve', false),
                        'stellar engineering no longer duplicates the material action')
                    if (!control('nav.power', true)) return
                    break
                case 4:
                    if (!control('control.reactivate', true)) return
                    break
                case 5:
                    shot(client, 'fullscreen-materials')
                    check(control('modal.network', false) != null, 'fullscreen material dialog offers the Stellar Source Network')
                    check(!control('modal.confirm', false), 'fullscreen evolution panel offers no classic payment')
                    screen.keyPressed(256, 0, 0)
                    check(field(workbench, 'confirmation') == null && String(field(workbench, 'page')) === 'POWER',
                        'Escape closes only the material dialog and keeps the controls page')
                    break
                case 6:
                    if (!control('control.reactivate', true)) return
                    break
                case 7:
                    check(control('modal.network', true) != null, 'fullscreen Controls opens the same material dialog')
                    check(String(field(workbench, 'page')) === 'NETWORK', 'material dialog opens the Stellar Source Network')
                    break
                case 8:
                    seedClassic(client, true, false)
                    break
                case 9:
                    if (!fixtureReady || snapshot.getCompound('evolution').contains('stage')
                        || !snapshot.getCompound('reserve').getBoolean('depleted')) return
                    if (!control('nav.power', true)) return
                    break
                case 10:
                    if (!control('control.reactivate', true)) return
                    break
                case 11:
                    if (!control('modal.confirm', false)) return
                    check(field(control('modal.confirm', false), 'action') == null, 'classic full screen disables payment while materials are missing')
                    shot(client, 'fullscreen-classic-missing')
                    seedClassic(client, false, true)
                    break
                case 12:
                    if (!fixtureReady || !control('modal.confirm', false)
                        || field(control('modal.confirm', false), 'action') == null) return
                    shot(client, 'fullscreen-classic-ready')
                    control('modal.confirm', true)
                    break
                case 13:
                    if (reactivationReceipt() !== 'capture.restored' || snapshot.getCompound('reserve').getBoolean('depleted')) return
                    check(!snapshot.getCompound('reserve').getBoolean('depleted'), 'classic fullscreen payment restores reserve on the server')
                    const held = client.player.getInventory()
                    check(held.getItem(2).isEmpty() && held.getItem(3).isEmpty() && held.getItem(4).isEmpty(),
                        'classic payment consumes each of the three supplied materials')
                    check(field(control('modal.confirm', false), 'action') == null, 'a restored reserve cannot be charged a second time')
                    screen.keyPressed(256, 0, 0)
                    break
                case 14:
                    check(client.screen === screen && Display.workbench(screen) === workbench &&
                        field(workbench, 'expanded') && String(field(workbench, 'focus')) === 'control.reactivate',
                        'closing payment returns to the original fullscreen action')
                    screen.keyPressed(256, 0, 0)
                    break
                case 15:
                    check(client.screen === screen && Display.workbench(screen) === workbench &&
                        !field(workbench, 'expanded') && String(field(workbench, 'page')) === 'POWER',
                        'Escape restores the windowed controls page')
                    screen.keyPressed(256, 0, 0)
                    break
                case 16:
                    check(client.screen !== screen && !Display.isActive(screen), 'root Escape closes the terminal')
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
