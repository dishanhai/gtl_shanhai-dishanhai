package com.dishanhai.gt_shanhai.client.gui.millennium

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.gui.TooltipNumberDetails
import com.dishanhai.gt_shanhai.common.machine.millennium.MillenniumControllerMachine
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

/** LDLib routes widget packets through the current screen. Never replace that screen or its menu. */
@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
internal object MillenniumTerminal {
    private var shell: MillenniumShell? = null

    // LDLib assigns player.containerMenu after setScreen; only bind identity here.
    @JvmStatic @SubscribeEvent
    fun init(event: ScreenEvent.Init.Post) {
        val host = event.screen as? ModularUIGuiContainer ?: return
        val machine = host.modularUI.holder as? MillenniumControllerMachine ?: return
        val previous = shell
        if (previous != null && previous.host === host) previous.resize()
        else {
            previous?.cancel()
            shell = MillenniumShell(machine, host)
        }
    }

    private fun attached(s: MillenniumShell, screen: Screen?): Boolean {
        val client = Minecraft.getInstance()
        val level = client.level ?: return false
        val machine = s.machine
        val pos = machine.pos
        return s.host === screen && client.screen === screen &&
            client.player?.containerMenu === s.host.menu &&
            s.host.modularUI.holder === machine && !machine.isInValid && machine.level === level &&
            level.chunkSource.hasChunk(pos.x shr 4, pos.z shr 4) && MetaMachine.getMachine(level, pos) === machine
    }

    private fun valid(s: MillenniumShell, screen: Screen?) = attached(s, screen) && !TooltipNumberDetails.isActive(s.host)

    fun active(screen: Screen?) = shell?.let { it.shown && valid(it, screen) } == true

    @JvmStatic @SubscribeEvent
    fun tick(event: TickEvent.ClientTickEvent) {
        val s = shell ?: return
        if (event.phase != TickEvent.Phase.END) return
        val client = Minecraft.getInstance()
        if (!attached(s, client.screen)) detach(s)
        else if (s.shown && (!client.isWindowActive || client.overlay != null || TooltipNumberDetails.isActive(s.host))) s.blur()
    }

    private fun detach(s: MillenniumShell) {
        shell = null
        s.cancel()
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.HIGHEST)
    fun screen(event: ScreenEvent) {
        val s = shell ?: return
        if (event.screen !== s.host || event is ScreenEvent.Render.Post) return
        if (event is ScreenEvent.Closing) return detach(s)
        val client = Minecraft.getInstance()
        val ready = client.isWindowActive && client.overlay == null
        if (!s.shown) {
            // Only an unhandled, unmodified key on the original panel may re-enter.
            if (event is ScreenEvent.KeyPressed.Post && event.keyCode == GLFW_KEY_F6 &&
                event.modifiers == 0 && ready && valid(s, event.screen) && s.reopen()) event.isCanceled = true
            return
        }
        if (!valid(s, event.screen)) return
        if (!ready) s.blur()
        val consume = when (event) {
            is ScreenEvent.Render.Pre -> true
            is ScreenEvent.MouseButtonPressed.Pre -> s.press(event.mouseX, event.mouseY, event.button)
            is ScreenEvent.MouseButtonReleased.Pre -> s.release(event.mouseX, event.mouseY, event.button)
            is ScreenEvent.MouseDragged.Pre -> s.drag(event.mouseX, event.mouseY, event.mouseButton)
            is ScreenEvent.MouseScrolled.Pre -> s.scroll(event.mouseX, event.mouseY, event.scrollDelta)
            is ScreenEvent.KeyPressed.Pre -> {
                s.key(event.keyCode, event.scanCode, event.modifiers)
                true
            }
            is ScreenEvent.KeyReleased.Pre -> {
                s.keyUp(event.keyCode)
                true
            }
            is ScreenEvent.CharacterTyped.Pre -> true
            else -> false
        }
        if (consume) event.isCanceled = true
    }

    // Forge posts this even after a cancelled Render.Pre. Paint above JEI, not below its tooltips.
    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun draw(event: ScreenEvent.Render.Post) {
        val s = shell ?: return
        if (active(event.screen) && Minecraft.getInstance().overlay == null) s.draw(event.guiGraphics, event.mouseX, event.mouseY, event.partialTick)
    }
}
