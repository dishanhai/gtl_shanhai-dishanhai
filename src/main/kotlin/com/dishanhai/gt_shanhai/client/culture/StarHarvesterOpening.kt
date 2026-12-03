// Author: dishanhai
package com.dishanhai.gt_shanhai.client.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.dishanhai.gt_shanhai.client.guide.KnowledgeScreens
import com.dishanhai.gt_shanhai.client.loading.ShanhaiLoadingClient
import com.dishanhai.gt_shanhai.client.personnel.PersonnelClient
import com.dishanhai.gt_shanhai.config.CultureDisplayConfig
import net.minecraft.client.Minecraft
import net.minecraft.commands.Commands
import com.dishanhai.gt_shanhai.api.easteregg.EasterEggFormat.Event
import net.minecraft.nbt.CompoundTag
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.saveddata.SavedData
import net.minecraftforge.api.distmarker.Dist
import net.minecraftforge.client.event.ClientPlayerNetworkEvent
import net.minecraftforge.client.event.InputEvent
import net.minecraftforge.client.event.RegisterClientCommandsEvent
import net.minecraftforge.event.TickEvent
import net.minecraftforge.eventbus.api.EventPriority
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.loading.FMLEnvironment
import org.lwjgl.glfw.GLFW
import java.util.UUID
import java.util.concurrent.ThreadLocalRandom

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, value = [Dist.CLIENT])
internal object StarHarvesterOpening {
    private var rolled = false
    private var active: SkeletonOpeningScreen? = null
    var mousePress = 0L
        private set

    fun text(key: String): Component = EasterEggClient.component("gt_shanhai.culture.skeleton.$key")
    fun id(path: String): ResourceLocation = requireNotNull(ResourceLocation.tryBuild(GTDishanhaiMod.MOD_ID, path))
    fun enabled(): Boolean = CultureDisplayConfig.get().let { it.skeletonOpening() && it.humor() }

    @JvmStatic @SubscribeEvent
    fun command(event: RegisterClientCommandsEvent) {
        if (FMLEnvironment.production || !java.lang.Boolean.getBoolean("gt_shanhai.eecc.dev")) return
        event.dispatcher.register(Commands.literal("shstarharvester").then(Commands.literal("preview").executes {
            val client = Minecraft.getInstance()
            client.tell {
                if (!open(client) && active == null) client.player?.displayClientMessage(text("unavailable"), false)
            }
            1
        }))
    }

    fun fromLogo() {
        val client = Minecraft.getInstance()
        val parent = client.screen ?: return
        client.tell { if (client.screen === parent) open(client) }
    }

    private fun open(client: Minecraft): Boolean {
        if (!enabled() || client.player == null || client.overlay != null || active != null) return false
        val script = SkeletonOpeningScript.compiled() ?: return false
        val screen = SkeletonOpeningScreen(script)
        active = screen
        if (KnowledgeScreens.open(client, screen)) return true
        screen.release()
        return false
    }

    fun released(screen: SkeletonOpeningScreen) {
        if (active === screen) active = null
    }

    @JvmStatic @SubscribeEvent
    fun mouse(event: InputEvent.MouseButton.Pre) {
        if (event.action == GLFW.GLFW_PRESS) mousePress++
    }

    @JvmStatic @SubscribeEvent(priority = EventPriority.LOWEST)
    fun tick(event: TickEvent.ClientTickEvent) {
        if (event.phase != TickEvent.Phase.END) return
        val client = Minecraft.getInstance()
        active?.takeIf { client.screen !== it || client.player == null }?.release()
        if (rolled || client.player?.isAlive != true) return
        val personnel = PersonnelClient.snapshot ?: return
        if (personnel.getBoolean("unavailable")) return
        if (personnel.getString("phase") != "ONBOARDING_COMPLETED" && !personnel.getBoolean("deferred")) {
            rolled = true
            return
        }
        if (client.screen != null || client.overlay != null || !ShanhaiLoadingClient.entryPresentationReady()) return
        rolled = true
        val config = CultureDisplayConfig.get()
        if (active != null || EasterEggClient.dispatch(Event.OPENING_READY)?.opening != true ||
            ThreadLocalRandom.current().nextDouble() >= config.skeletonProbability()) return
        val server = client.singleplayerServer
        if (server == null) {
            // The personnel snapshot provides a stable world ID without a new packet or a server write.
            val world = runCatching { UUID.fromString(personnel.getString("worldId")).toString() }.getOrNull() ?: return
            if (!config.skeletonSeenServer(world) && open(client)) config.recordSkeletonServer(world)
            return
        }
        server.execute {
            val storage = server.overworld().dataStorage
            if (storage.get(::SkeletonOpeningSeen, SkeletonOpeningSeen.ID)?.seen == true) return@execute
            client.tell {
                if (client.singleplayerServer === server && client.screen == null && open(client)) {
                    server.execute {
                        storage.computeIfAbsent(::SkeletonOpeningSeen, { SkeletonOpeningSeen(CompoundTag()) },
                            SkeletonOpeningSeen.ID).mark()
                    }
                }
            }
        }
    }

    @JvmStatic @SubscribeEvent
    fun logout(event: ClientPlayerNetworkEvent.LoggingOut) {
        rolled = false
        active?.release()
    }

    private class SkeletonOpeningSeen(tag: CompoundTag) : SavedData() {
        var seen = tag.getBoolean("seen")
            private set

        fun mark() {
            seen = true
            setDirty()
        }

        override fun save(tag: CompoundTag): CompoundTag = tag.apply { putBoolean("seen", seen) }

        companion object {
            const val ID = "gt_shanhai_skeleton_opening"
        }
    }
}
