// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import com.dishanhai.gt_shanhai.GTDishanhaiMod
import net.minecraft.resources.ResourceLocation
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.item.crafting.RecipeManager
import net.minecraft.world.item.crafting.RecipeType
import net.minecraftforge.event.OnDatapackSyncEvent
import net.minecraftforge.event.entity.player.PlayerEvent
import net.minecraftforge.eventbus.api.SubscribeEvent
import net.minecraftforge.fml.common.Mod
import net.minecraftforge.registries.ForgeRegistries
import java.util.WeakHashMap

@Mod.EventBusSubscriber(modid = GTDishanhaiMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE)
object TrainingRuntime {
    data class Step(val id: String, val authoritative: Boolean = false)

    const val KNOWLEDGE_DOCUMENT = "gt_shanhai:humanistic_declaration"

    val steps = listOf(
        Step("terminal_open"), Step("terminal_profile"), Step("terminal_switch"), Step("terminal_exit"),
        Step("knowledge_search"), Step("knowledge_expand"), Step("knowledge_select"), Step("knowledge_note"),
        Step("knowledge_link"),
        Step("research_open"), Step("research_zoom"), Step("research_pan"), Step("research_node"),
        Step("research_dependency"),
        Step("recipe_open"), Step("recipe_input"), Step("recipe_output"), Step("recipe_source"), Step("recipe_use"),
        Step("industrial_craft", true), Step("structure_preview"), Step("structure_scan", true),
        Step("structure_fault"), Step("structure_certify", true)
    )
    private val careerObservations = listOf("organization_open", "organization_department", "organization_values",
        "organization_credential", "organization_services").map(::Step)
    private val definitions = (steps + careerObservations).associateBy(Step::id)

    // Prefer the pack's early industrial route. A candidate becomes a target only if its output is loaded.
    private val earlyOutputs = listOf("gtceu:lv_machine_casing", "gtceu:lv_machine_hull", "gtceu:steam_machine_casing",
        "minecraft:furnace").map(::ResourceLocation)
    private val loadedTargets = WeakHashMap<RecipeManager, ResourceLocation?>()

    @JvmStatic
    fun acceptsObservation(stepId: String) = definitions[stepId]?.authoritative == false

    @JvmStatic
    fun target(player: ServerPlayer, stepId: String): String? = when (stepId) {
        "knowledge_search" -> KNOWLEDGE_DOCUMENT
        "recipe_open", "recipe_input", "recipe_output", "recipe_source", "recipe_use", "industrial_craft" ->
            activeOutput(player)?.toString()
        else -> null
    }

    private fun activeOutput(player: ServerPlayer): ResourceLocation? {
        val recipes = player.server.recipeManager
        if (!loadedTargets.containsKey(recipes)) {
            val registryAccess = player.level().registryAccess()
            val outputs = recipes.getAllRecipesFor(RecipeType.CRAFTING).asSequence()
                .map { ForgeRegistries.ITEMS.getKey(it.getResultItem(registryAccess).item) }.toSet()
            loadedTargets[recipes] = earlyOutputs.firstOrNull(outputs::contains)
        }
        return loadedTargets[recipes]
    }

    @JvmStatic
    @SubscribeEvent
    fun reload(event: OnDatapackSyncEvent) {
        if (event.player == null) loadedTargets.remove(event.playerList.server.recipeManager)
    }

    @JvmStatic
    @SubscribeEvent
    fun crafted(event: PlayerEvent.ItemCraftedEvent) {
        val player = event.entity as? ServerPlayer ?: return
        if (player.isCreative || player.isSpectator || event.crafting.isEmpty) return
        val output = activeOutput(player) ?: return
        if (ForgeRegistries.ITEMS.getKey(event.crafting.item) == output) {
            PersonnelService.record(player, "industrial_craft", true, output.toString())
        }
    }

    @JvmStatic
    fun scanned(player: ServerPlayer) = PersonnelService.record(player, "structure_scan", true)

    @JvmStatic @JvmOverloads
    fun certified(player: ServerPlayer, node: String = "") = PersonnelService.record(player, "structure_certify", true, node)
}
