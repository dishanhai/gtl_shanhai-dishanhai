package com.dishanhai.uge.neoforge

import com.dishanhai.uge.*
import com.dishanhai.sh_better_ui.client.gui.scaled.UiPreferences
import com.dishanhai.sh_better_ui.client.gui.tooltip.TooltipSurface
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTheme
import com.dishanhai.sh_better_ui.kernel.api.tooltip.TooltipTypes.Density
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.logging.LogUtils
import net.minecraft.client.Minecraft
import net.minecraft.commands.Commands
import net.minecraft.network.chat.Component
import net.minecraft.server.packs.resources.ResourceManager
import net.minecraft.server.packs.resources.SimplePreparableReloadListener
import net.minecraft.util.profiling.ProfilerFiller
import net.neoforged.api.distmarker.Dist
import net.neoforged.bus.api.IEventBus
import net.neoforged.fml.common.Mod
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent
import net.neoforged.neoforge.client.event.RenderTooltipEvent
import net.neoforged.neoforge.common.NeoForge
import net.neoforged.bus.api.EventPriority
import java.io.IOException
import java.util.Locale

/** NeoForge owns pack and command entry points. Document compilation is shared with Forge. */
@Mod(value = "uge_guide", dist = [Dist.CLIENT])
class GuideNeoForge(bus: IEventBus) {
    init {
        bus.addListener(::registerReload)
        NeoForge.EVENT_BUS.addListener(::registerCommands)
        NeoForge.EVENT_BUS.addListener(EventPriority.LOWEST, ::tooltip)
    }

    private fun tooltip(event: RenderTooltipEvent.Pre) {
        val screen = Minecraft.getInstance().screen ?: return
        if (!screen.javaClass.name.startsWith("com.dishanhai.uge.neoforge.")) return
        val theme = TooltipTheme.material(Density.LIGHT, TooltipSurface.NEUTRAL_ACCENT,
            UiPreferences.configured().highContrast())
        if (TooltipSurface.renderNative(event.graphics, event.font, event.components, event.screenWidth,
                event.screenHeight, event.x, event.y, event.tooltipPositioner, theme, emptyList())) {
            event.isCanceled = true
        }
    }

    private fun registerReload(event: RegisterClientReloadListenersEvent) {
        event.registerReloadListener(Resources)
    }

    private fun registerCommands(event: RegisterClientCommandsEvent) {
        event.dispatcher.register(Commands.literal("ukn")
            .executes { open(it.source::sendFailure, null) }
            .then(Commands.argument("document", StringArgumentType.greedyString()).executes {
                open(it.source::sendFailure, StringArgumentType.getString(it, "document"))
            }))
        event.dispatcher.register(Commands.literal("ugs").then(Commands.literal("inspect")
            .executes { inspect(""); 1 }.then(Commands.argument("resource", StringArgumentType.greedyString())
                .executes { inspect(StringArgumentType.getString(it, "resource")); 1 })))
    }

    private fun open(failure: (Component) -> Unit, value: String?): Int {
        val destination = value?.let {
            val id = runCatching { GuideId.parse(value.substringBefore('#')) }.getOrElse {
                failure(Component.translatable("gt_shanhai.ukn.invalid_id", value))
                return 0
            }
            GuideDestination(id, value.substringAfter('#', "").ifBlank { null })
        }
        val library = Resources.build?.library
        if (library == null) {
            failure(Component.translatable("gt_shanhai.ukn.unavailable"))
            return 0
        }
        if (destination != null && !library.canOpen(destination)) {
            failure(Component.translatable("gt_shanhai.ukn.missing", value))
            return 0
        }
        val route = destination?.let(NexusRoute::Archive) ?: NexusRoute.Home
        val client = Minecraft.getInstance()
        client.execute { client.setScreen(NeoGuideScreen(client.screen, library, route)) }
        return 1
    }

    private fun inspect(query: String) {
        val client = Minecraft.getInstance()
        client.execute { client.setScreen(NeoInspectionScreen(client.screen, query)) }
    }

    internal object Resources : SimplePreparableReloadListener<GuideBuild>() {
        private val log = LogUtils.getLogger()
        val compiler = GuideCompiler(GuideComponents.standard())
        private val workspace = GuideWorkspace(compiler)
        @Volatile var build: GuideBuild? = null
            private set

        override fun prepare(manager: ResourceManager, profiler: ProfilerFiller): GuideBuild {
            val language = Minecraft.getInstance().languageManager.selected.lowercase(Locale.ROOT)
            val resources = arrayListOf<GuideResource>()
            val stacks = mutableMapOf<GuideId, List<String>>()
            for ((location, stack) in manager.listResourceStacks("guide") {
                it.path.substringAfterLast('.') in GuideResourceResolver.documentExtensions || it.path.endsWith(".svg")
            }) {
                val file = stack.lastOrNull() ?: continue
                val id = GuideId(location.namespace, location.path)
                try {
                    resources += GuideResource(id, file.sourcePackId(), file.open().use { it.readNBytes(GuideResource.MAX_BYTES + 1) })
                    stacks[id] = stack.map { it.sourcePackId() }
                } catch (error: IOException) {
                    log.warn("Cannot read guide {}", id, error)
                } catch (error: IllegalArgumentException) {
                    log.warn("Invalid guide {}", id, error)
                }
            }
            return workspace.reload(resources, language).copy(overrides = stacks)
        }

        override fun apply(build: GuideBuild, manager: ResourceManager, profiler: ProfilerFiller) {
            this.build = build
            for (issue in build.diagnostics) log.warn("Guide {}:{}:{} {} [{}]", issue.origin?.resource, issue.line,
                issue.column, issue.message, issue.resolution?.code)
        }
    }
}
