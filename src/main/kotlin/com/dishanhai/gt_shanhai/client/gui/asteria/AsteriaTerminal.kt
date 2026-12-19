package com.dishanhai.gt_shanhai.client.gui.asteria

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.gui.TooltipNumberDetails
import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaFirmament
import com.dishanhai.gt_shanhai.client.renderer.asteria.AsteriaPreview
import com.dishanhai.gt_shanhai.common.machine.asteria.AsteriaMachine
import com.gregtechceu.gtceu.api.machine.MetaMachine
import com.lowdragmc.lowdraglib.gui.modular.ModularUIGuiContainer
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ScreenEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import org.lwjgl.glfw.GLFW.GLFW_KEY_F6

/** The GT menu stays open. Only consume input while this specific menu owns the foreground. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
internal object AsteriaTerminal {
    private var view: MiningConsole? = null
    private val client get() = Minecraft.getInstance()

    @JvmStatic @SubscribeEvent
    fun init(event: ScreenEvent.Init.Post) {
        val host = event.screen as? ModularUIGuiContainer ?: return
        val machine = host.modularUI.holder as? AsteriaMachine ?: return
        val previous = view
        if (previous?.host === host && previous.machine === machine && validMenu(previous)) {
            previous.resumeMenu()
        } else {
            detach()
            view = MiningConsole(host, machine)
        }
    }

    private fun validMenu(s: MiningConsole): Boolean {
        val level = client.level ?: return false
        val pos = s.machine.pos
        return client.player?.containerMenu === s.host.menu &&
            s.host.modularUI.holder === s.machine && !s.machine.isInValid && s.machine.level === level &&
            level.chunkSource.hasChunk(pos.x shr 4, pos.z shr 4) && MetaMachine.getMachine(level, pos) === s.machine
    }

    private fun attached(s: MiningConsole) = client.screen === s.host && validMenu(s)

    fun active(screen: Screen?) = view?.let { it.host === screen && it.shown && attached(it) } == true

    @JvmStatic fun hidesRecipeOverlays(screen: Screen) = view?.host === screen && coversWorld()

    // MiningConsole fills the entire host with an opaque base even if the sky shader fails.
    // F6, recipe handoffs and number details must restore the world before the next GUI pass.
    fun coversWorld(): Boolean {
        val s = view ?: return false
        return s.shown && !s.production.visible && client.overlay == null && client.isWindowActive &&
            attached(s) && !TooltipNumberDetails.isActive(s.host) &&
            s.host.width == client.window.guiScaledWidth && s.host.height == client.window.guiScaledHeight
    }

    private fun detach() {
        if (view == null) return
        view = null
        AsteriaPreview.release()
        AsteriaFirmament.release()
    }

    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val s = view ?: return
        // Only an explicit handoff to this JEI screen can keep the original menu alive.
        if (s.viewingRecipes(client.screen) && validMenu(s)) return
        if (!attached(s)) {
            detach()
            if (client.screen === s.host && client.player?.containerMenu === s.host.menu) s.host.onClose()
        } else if (!client.isWindowActive || client.overlay != null || TooltipNumberDetails.isActive(s.host)) s.blur()
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.HIGHEST)
    fun intercept(event: ScreenEvent) {
        val s = view ?: return
        if (event.screen !== s.host) return
        if (event is ScreenEvent.Closing) {
            if (s.recipeViewer == null) detach() else s.blur()
            return
        }
        if (event is ScreenEvent.Init || !event.isCancelable || !attached(s)) return
        if (TooltipNumberDetails.isActive(s.host)) {
            if (s.shown && event is ScreenEvent.Render.Pre) event.isCanceled = true
            return
        }
        if (!s.shown) {
            if (event is ScreenEvent.KeyPressed.Pre && event.keyCode == GLFW_KEY_F6) {
                s.shown = true
                event.isCanceled = true
            }
            return
        }
        val ready = client.isWindowActive && client.overlay == null
        if (s.production.intercept(event, ready)) {
            event.isCanceled = true
            return
        }
        when (event) {
            is ScreenEvent.Render.Pre, is ScreenEvent.CharacterTyped.Pre -> Unit
            is ScreenEvent.KeyReleased.Pre -> s.keyUp(event.keyCode)
            is ScreenEvent.MouseButtonPressed.Pre -> if (ready) s.press(event.mouseX, event.mouseY, event.button)
            is ScreenEvent.MouseButtonReleased.Pre -> if (ready) s.release(event.mouseX, event.mouseY, event.button)
            is ScreenEvent.MouseDragged.Pre -> if (ready) s.drag(event.mouseX, event.mouseY, event.mouseButton)
            is ScreenEvent.MouseScrolled.Pre -> if (ready) s.scroll(event.mouseX, event.mouseY, event.scrollDelta)
            is ScreenEvent.KeyPressed.Pre -> if (ready) s.key(event.keyCode, event.modifiers)
            else -> return
        }
        event.isCanceled = true
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun draw(event: ScreenEvent.Render.Post) {
        val s = view ?: return
        if (active(event.screen) && client.overlay == null && !TooltipNumberDetails.isActive(s.host)) {
            val desk = s.production
            if (desk.visible) desk.draw(event.guiGraphics, event.mouseX, event.mouseY, s.frozen, s.contrast)
            else s.draw(event.guiGraphics, event.mouseX, event.mouseY)
        }
    }
}
