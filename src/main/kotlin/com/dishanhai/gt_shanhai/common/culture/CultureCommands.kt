package com.dishanhai.gt_shanhai.common.culture

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import com.mojang.brigadier.arguments.IntegerArgumentType
import com.mojang.brigadier.arguments.StringArgumentType
import com.mojang.brigadier.builder.RequiredArgumentBuilder
import com.mojang.brigadier.context.CommandContext
import com.mojang.logging.LogUtils
import net.minecraft.commands.CommandSourceStack
import net.minecraft.commands.Commands
import net.minecraft.commands.SharedSuggestionProvider
import net.minecraft.commands.arguments.ResourceLocationArgument
import net.minecraft.commands.arguments.coordinates.BlockPosArgument
import net.minecraft.core.BlockPos
import net.minecraft.network.chat.Component
import net.minecraft.resources.ResourceLocation
import net.minecraft.world.level.storage.LevelResource
import net.minecraftforge.event.RegisterCommandsEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.fml.loading.FMLEnvironment
import java.io.IOException
import java.nio.file.Files
import java.util.Random

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID)
object CultureCommands {
    private const val PAGE_SIZE = 15
    private val LOGGER = LogUtils.getLogger()

    @JvmStatic
    @SubscribeEvent
    fun register(event: RegisterCommandsEvent) {
        if (FMLEnvironment.production || !java.lang.Boolean.getBoolean("gt_shanhai.eecc.dev")) return
        event.dispatcher.register(Commands.literal("gtsh_culture")
            .requires { it.hasPermission(2) && CultureServerConfig.ADMIN_DIAGNOSTICS.get() }
            .then(Commands.literal("list").executes { list(it.source, 1) }
                .then(Commands.argument("page", IntegerArgumentType.integer(1))
                    .executes { list(it.source, IntegerArgumentType.getInteger(it, "page")) }))
            .then(Commands.literal("show").then(idArgument().executes { withEntry(it, ::show) }))
            .then(Commands.literal("why").then(idArgument()
                .executes { withEntry(it) { source, entry -> why(source, entry, null) } }
                .then(Commands.argument("device", BlockPosArgument.blockPos()).executes { context ->
                    withEntry(context) { source, entry ->
                        why(source, entry, BlockPosArgument.getBlockPos(context, "device"))
                    }
                })))
            .then(Commands.literal("preview").then(idArgument().executes { withEntry(it, ::preview) }))
            .then(Commands.literal("preview_rarity")
                .then(Commands.argument("rarity", StringArgumentType.word())
                    .suggests { _, builder -> SharedSuggestionProvider.suggest(CultureRarity.entries.map { it.name.lowercase() }, builder) }
                    .executes { context ->
                        val name = StringArgumentType.getString(context, "rarity")
                        val entry = CultureReload.current.byId.values.firstOrNull { it.rarity.name.equals(name, ignoreCase = true) }
                        if (entry != null) preview(context.source, entry) else unknown(context.source, name)
                    }))
            .then(Commands.literal("roll").then(idArgument()
                .then(Commands.argument("trials", IntegerArgumentType.integer(1, 100_000))
                    .executes { context ->
                        withEntry(context) { source, entry -> roll(source, entry, IntegerArgumentType.getInteger(context, "trials")) }
                    })))
            .then(Commands.literal("history").executes { history(it.source) })
            .then(Commands.literal("export").executes { export(it.source) }))
    }

    private fun idArgument(): RequiredArgumentBuilder<CommandSourceStack, ResourceLocation> =
        Commands.argument("id", ResourceLocationArgument.id()).suggests { _, builder ->
            SharedSuggestionProvider.suggestResource(CultureReload.current.byId.keys, builder)
        }

    private fun withEntry(context: CommandContext<CommandSourceStack>, action: (CommandSourceStack, CultureEntry) -> Int): Int {
        val id = ResourceLocationArgument.getId(context, "id")
        val entry = CultureReload.current.byId[id] ?: return unknown(context.source, id.toString())
        return action(context.source, entry)
    }

    private fun list(source: CommandSourceStack, requestedPage: Int): Int {
        val ids = CultureReload.current.byId.keys.sorted()
        val pages = ((ids.size + PAGE_SIZE - 1) / PAGE_SIZE).coerceAtLeast(1)
        val page = requestedPage.coerceAtMost(pages)
        success(source, "list", page, pages, ids.size)
        ids.drop((page - 1) * PAGE_SIZE).take(PAGE_SIZE).forEach { id ->
            source.sendSuccess({ Component.literal(id.toString()) }, false)
        }
        return ids.size
    }

    private fun show(source: CommandSourceStack, entry: CultureEntry): Int {
        success(source, "show", entry.id.toString(), entry.rarity.name.lowercase(),
            CultureSelection.chance(entry, CultureServerConfig.PROBABILITY_MULTIPLIER.get()), entry.scope.name.lowercase())
        source.sendSuccess({ Component.literal(definition(entry)) }, false)
        return 1
    }

    private fun why(source: CommandSourceStack, entry: CultureEntry, device: BlockPos?): Int {
        if (!CultureEvents.enabled(entry.trigger)) {
            source.sendFailure(message("disabled"))
            return 0
        }
        val player = source.playerOrException
        val history = CultureHistory.get(source.server)
        val signal = CultureEvents.signal(entry.trigger, entry.target.orEmpty())
        val before = history.signalCount(player.uuid, signal)
        val count = if (before < Long.MAX_VALUE) before + 1 else before
        val context = CultureEvents.context(player, device, emptyMap<String, Any>(), history, count)
        val exclusions = CultureSelection.exclusions(entry, context).toMutableList()
        if (!history.writable) exclusions.add("save_read_only")
        if (history.signalUntil(player.uuid, signal, CultureServerConfig.MINIMUM_INTERVAL_TICKS.get()) > context.tick) {
            exclusions.add("signal_cooldown")
        }
        if (CultureSelection.chance(entry, CultureServerConfig.PROBABILITY_MULTIPLIER.get()) == 0.0) {
            exclusions.add("probability_zero")
        }
        if (exclusions.isNotEmpty()) {
            source.sendFailure(message("blocked", entry.id.toString(), exclusions.joinToString(", ")))
            return 0
        }
        success(source, "eligible", entry.id.toString())
        return 1
    }

    private fun preview(source: CommandSourceStack, entry: CultureEntry): Int {
        val player = source.playerOrException
        if (!CultureNetwork.supported(player.connection.connection)) {
            source.sendFailure(message("unsupported"))
            return 0
        }
        CultureNetwork.publish(player, entry.notice(null, preview = true), emptySet(), emptySet())
        success(source, "preview", entry.id.toString())
        return 1
    }

    private fun roll(source: CommandSourceStack, entry: CultureEntry, trials: Int): Int {
        val random = Random(20261201L)
        val chance = CultureSelection.chance(entry, CultureServerConfig.PROBABILITY_MULTIPLIER.get())
        var hits = 0
        repeat(trials) { if (random.nextDouble() < chance) hits++ }
        success(source, "roll", entry.id.toString(), trials, hits, chance)
        return hits
    }

    private fun history(source: CommandSourceStack): Int {
        val player = source.playerOrException
        val history = CultureHistory.get(source.server)
        val discoveries = history.discoveries(player.uuid)
        val awards = history.awards(player.uuid)
        success(source, "history", discoveries.size, awards.archives.size, awards.achievements.size)
        for ((id, stamp) in discoveries.entries.sortedByDescending { it.value.last }.take(PAGE_SIZE)) {
            success(source, "receipt", id.toString(), stamp.count, stamp.first, stamp.last)
        }
        return discoveries.size
    }

    private fun export(source: CommandSourceStack): Int {
        val definitions = CultureReload.current.byId
        val world = source.server.getWorldPath(LevelResource.ROOT)
        val report = buildString {
            appendLine("enabled=${CultureServerConfig.ENABLED.get()}")
            appendLine("definitions=${definitions.size}")
            val history = CultureHistory.get(source.server)
            appendLine("save_writable=${history.writable}")
            source.player?.let { player ->
                val awards = history.awards(player.uuid)
                appendLine("archives=${awards.archives}")
                appendLine("achievements=${awards.achievements}")
                history.discoveries(player.uuid).forEach { (id, stamp) -> appendLine("$id $stamp") }
            }
            definitions.values.forEach { appendLine("${it.id}: ${definition(it)}") }
        }
        try {
            val destination = Files.createTempFile(world, "gt_shanhai-culture-", ".txt")
            Files.writeString(destination, report)
            success(source, "exported", destination.fileName.toString())
            return 1
        } catch (error: IOException) {
            LOGGER.warn("Unable to write the culture diagnostics report", error)
            source.sendFailure(message("export_failed"))
            return 0
        }
    }

    private fun definition(entry: CultureEntry) =
        "${entry.trigger}/${entry.target ?: "*"} pool=${entry.pool} priority=${entry.priority} " +
            "weight=${entry.weight} probability=${entry.probability} once=${entry.once} cooldown=${entry.cooldown} " +
            "conditions=${entry.conditions.map { it.diagnostic }} archives=${entry.archives} achievements=${entry.achievements}"

    private fun unknown(source: CommandSourceStack, id: String): Int {
        source.sendFailure(message("unknown", id))
        return 0
    }

    private fun message(key: String, vararg args: Any) = Component.translatable("gt_shanhai.culture.command.$key", *args)

    private fun success(source: CommandSourceStack, key: String, vararg args: Any) {
        source.sendSuccess({ message(key, *args) }, false)
    }
}
