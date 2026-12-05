// Run in an isolated SHDT-TierRoundTrip Forge client with JEI.
;(function () {
    const Mc = Java.loadClass('net.minecraft.client.Minecraft')
    const Display = Java.loadClass('com.dishanhai.gt_shanhai.common.machine.starlifter.StarLifterTerminalDisplay')
    const Jei = Java.loadClass('com.lowdragmc.lowdraglib.jei.JEIPlugin')
    const Bookmarks = Java.loadClass('com.dishanhai.gt_shanhai.jei.JeiBookmarkBridge')
    const Lookup = Java.loadClass('com.dishanhai.sh_better_ui.client.jei.JeiIntegration')
    const Direction = Java.loadClass('com.dishanhai.sh_better_ui.client.jei.JeiIntegration$Direction')
    const Values = Java.loadClass('com.dishanhai.sh_better_ui.client.gui.selection.IngredientValues')
    const Pos = Java.loadClass('net.minecraft.core.BlockPos')
    const Vec = Java.loadClass('net.minecraft.world.phys.Vec3')
    const Face = Java.loadClass('net.minecraft.core.Direction')
    const Hit = Java.loadClass('net.minecraft.world.phys.BlockHitResult')
    const Hand = Java.loadClass('net.minecraft.world.InteractionHand')
    const Screenshot = Java.loadClass('net.minecraft.client.Screenshot')
    const GLFW = Java.loadClass('org.lwjgl.glfw.GLFW')
    const ArrayList = Java.loadClass('java.util.ArrayList')
    let stage = 0, next = 0, deadline = 0, screen, view, workbench, selected, item, before

    function field(object, name) {
        const member = object.getClass().getDeclaredField(name)
        member.setAccessible(true)
        return member.get(object)
    }
    function check(condition, message) {
        if (!condition) throw new Error(message)
        console.info('[CAPTURE-RICH] PASS ' + message)
    }
    function button(id) {
        for (const target of field(workbench, 'buttons')) {
            if (String(field(target, 'id')) === id && field(target, 'visible')) return field(target, 'area')
        }
        return null
    }
    function click(x, y) {
        screen.mouseClicked(x, y, 0)
        screen.mouseReleased(x, y, 0)
    }
    function hit(id) {
        const area = button(id)
        if (area == null) return false
        click(area.getX() + 8, area.getY() + area.getHeight() / 2)
        return true
    }
    function hover(client, id, inset) {
        const area = button(id)
        const window = client.getWindow()
        GLFW.glfwSetCursorPos(window.getWindow(), (area.getX() + (inset || 8)) * window.getScreenWidth() / window.getGuiScaledWidth(),
            (area.getY() + area.getHeight() / 2) * window.getScreenHeight() / window.getGuiScaledHeight())
    }
    function pointerOn(client, id) {
        const area = button(id)
        const window = client.getWindow()
        const mouse = client.mouseHandler
        return area != null && area.contains(mouse.xpos() * window.getGuiScaledWidth() / window.getScreenWidth(),
            mouse.ypos() * window.getGuiScaledHeight() / window.getScreenHeight())
    }
    function countBookmarks() {
        let count = 0
        for (const stack of Bookmarks.getBookmarkedItemStacks()) if (stack.is(item.getItem())) count++
        return count
    }
    function lookup(role) {
        const gui = Jei.jeiRuntime.getRecipesGui()
        check(gui.isOpen(), 'JEI recipe screen opens')
        check(gui.getParentScreen().orElse(null) === screen, 'JEI uses the same terminal as its parent')
        const focuses = new ArrayList(field(field(gui, 'logic'), 'state').getFocuses().getAllFocuses())
        let matches = false
        for (const focus of focuses) {
            const stack = focus.getTypedValue().getItemStack().orElse(null)
            if (String(focus.getRole()) === role && stack != null && stack.is(item.getItem())) matches = true
        }
        check(matches, 'JEI ' + role + ' focus uses the selected material')
    }
    function shot(client, name) {
        Screenshot.grab(client.gameDirectory, name + '.png', client.getMainRenderTarget(), () => {})
    }

    ClientEvents.tick(() => {
        var client = Mc.getInstance()
        if (stage < 0 || !client.player || !client.level || !Lookup.isAvailable()) return
        var now = Date.now()
        if (!next) { next = now + 2600; deadline = now + 95000 }
        if (now < next) return
        try {
            if (now > deadline) throw new Error('Timed out at stage ' + stage)
            switch (stage) {
                case 0:
                    if (client.screen != null) client.screen.onClose()
                    client.gameMode.useItemOn(client.player, Hand.MAIN_HAND,
                        new Hit(new Vec(603, 204.5, 514.5), Face.EAST, new Pos(602, 204, 514), false))
                    break
                case 1:
                    if (!client.screen || !client.screen.getMenu) return
                    screen = client.screen
                    for (var widget of screen.getMenu().getModularUI().getFlatWidgetCollection()) {
                        if (String(widget.getClass().getName()).endsWith('StarLifterTerminalView')) view = widget
                    }
                    if (!view) return
                    if (Display.bootLocked(screen)) screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)
                    break
                case 2:
                    if (Display.bootLocked(screen)) return
                    if (!Display.isActive(screen)) {
                        var origin = view.getPosition()
                        click(origin.x + 260, origin.y + 9)
                        return
                    }
                    workbench = Display.workbench(screen)
                    if (!hit('nav.star')) return
                    break
                case 3:
                    if (!hit('reserve')) return
                    break
                case 4:
                    for (var entry of field(workbench, 'materialTargets').entrySet()) {
                        var row = entry.getValue()
                        var stack = field(row, 'item')
                        var ingredient = Values.item(stack)
                        if (Lookup.recipes(ingredient, Direction.OBTAINING, 1).isEmpty() ||
                            Lookup.recipes(ingredient, Direction.USES, 1).isEmpty()) continue
                        item = stack
                        selected = String(entry.getKey())
                        break
                    }
                    check(selected != null, 'real material has both obtaining and usage recipes')
                    var block = field(field(workbench, 'materialTargets').get(selected), 'block')
                    check(String(block.layout().hitTest(8, 8).orElseThrow().node().content().item()) ===
                        String(Values.item(item).id()), 'UUK draws the registry item as a rich text object')
                    for (var line of new ArrayList(block.layout().lines())) {
                        for (var fragment of new ArrayList(line.fragments())) {
                            if (String(fragment.text()).includes('\u00a7')) throw new Error('Unresolved native item formatting')
                        }
                    }
                    shot(client, 'capture-rich-materials')
                    hover(client, selected, 10)
                    break
                case 5:
                    if (!pointerOn(client, selected)) { hover(client, selected, 10); return }
                    shot(client, 'capture-rich-item-tooltip')
                    before = countBookmarks()
                    screen.keyPressed(GLFW.GLFW_KEY_A, 0, 0)
                    check(countBookmarks() === Math.max(1, before), 'A adds the hovered item to the real JEI bookmark list')
                    screen.keyPressed(GLFW.GLFW_KEY_A, 0, 0)
                    check(countBookmarks() === Math.max(1, before), 'A is idempotent for an existing bookmark')
                    hit(selected)
                    break
                case 6:
                    lookup('OUTPUT')
                    client.screen.onClose()
                    break
                case 7:
                    check(client.screen === screen && Display.workbench(screen) === workbench && button(selected) != null,
                        'return from JEI restores the same fullscreen material modal')
                    hover(client, selected, 12)
                    break
                case 8:
                    if (!pointerOn(client, selected)) { hover(client, selected, 12); return }
                    screen.keyPressed(GLFW.GLFW_KEY_R, 0, 0)
                    lookup('OUTPUT')
                    client.screen.onClose()
                    break
                case 9:
                    hover(client, selected)
                    break
                case 10:
                    if (!pointerOn(client, selected)) { hover(client, selected, 8); return }
                    screen.keyPressed(GLFW.GLFW_KEY_U, 0, 0)
                    lookup('INPUT')
                    client.screen.onClose()
                    break
                case 11:
                    check(client.screen === screen && Display.workbench(screen) === workbench && button(selected) != null,
                        'return from uses keeps the fullscreen material modal open')
                    screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0)
                    check(field(workbench, 'confirmation') == null && Display.isActive(screen), 'Escape closes only the material modal')
                    screen.onClose()
                    break
                case 12:
                    check(!Display.isActive(screen), 'closing the real terminal releases the fullscreen workbench')
                    console.info('[CAPTURE-RICH] COMPLETE')
                    stage = -1
                    client.stop()
                    return
            }
            stage++
            next = now + 650
        } catch (error) {
            console.error('[CAPTURE-RICH] FAIL stage ' + stage + ' ' + error)
            stage = -1
            client.stop()
        }
    })
})()
