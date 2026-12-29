package com.dishanhai.gt_shanhai.common.machine.starfall

import com.dishanhai.gt_shanhai.common.machine.MachineSaveFiles
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import com.mojang.logging.LogUtils
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import net.minecraft.server.level.ServerPlayer
import net.minecraft.world.entity.player.Player
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.storage.LevelResource
import java.nio.file.Path
import java.util.UUID

/**
 * The chart saves a debit first. The player saves a receipt in the very same NBT as the inventory.
 * An interrupted handoff is settled against the player that actually loaded, never by copying a stale
 * player snapshot back over newer progress. At most one outstanding transfer exists per operator.
 */
internal data class StarfallTransfer(
    val id: UUID, val previous: UUID?, val reward: Reward?, val amount: Int
) {
    fun reserved(r: Reward) = if (reward == r) amount else 0

    /** Build a detached copy. A failed write must never expose a claim to other players or to automation. */
    fun stagePlayer(image: CompoundTag, replacements: Map<Int, CompoundTag?>): CompoundTag {
        require(replacements.isNotEmpty() && replacements.keys.all { it in 0..35 })
        val after = image.copy()
        val old = after.get("Inventory") as? ListTag ?: error("Missing player inventory")
        val next = ListTag()
        val seen = hashSetOf<Int>()
        for (entry in old) {
            require(entry is CompoundTag && entry.contains("Slot", Tag.TAG_BYTE.toInt()))
            val slot = entry.getByte("Slot").toInt()
            require(seen.add(slot))
            if (slot !in replacements) next.add(entry)
        }
        for ((slot, item) in replacements) if (item != null) {
            require(item.getString("id").isNotEmpty() && item.getByte("Count").toInt() in 1..64)
            next.add(item.copy().apply { putByte("Slot", slot.toByte()) })
        }
        after.put("Inventory", next)
        fun child(root: CompoundTag, key: String): CompoundTag {
            require(!root.contains(key) || root.contains(key, Tag.TAG_COMPOUND.toInt()))
            return root.getCompound(key).also { root.put(key, it) }
        }
        val saved = child(child(after, "ForgeData"), Player.PERSISTED_NBT_TAG)
        require(receipt(saved) == previous)
        saved.putUUID(KEY, id)
        return after
    }

    fun save() = CompoundTag().apply {
        putUUID("id", this@StarfallTransfer.id)
        previous?.let { putUUID("previous", it) }
        putString("kind", reward?.name ?: Tech.RANGE.name)
        putInt("amount", amount)
    }

    /** Only reverse our own delta. Another station could have landed during the interruption. */
    fun resolve(c: StarfallCampaign, receipt: UUID?): Boolean {
        if (c.pending != this || receipt != id && receipt != previous) return false
        if (receipt == previous) {
            if (reward != null) c.loot[reward.ordinal] = Math.addExact(c.loot[reward.ordinal], amount)
            else {
                check(c.level(Tech.RANGE) == amount)
                c.tech[Tech.RANGE.ordinal]--
                c.points = Math.addExact(c.points, amount)
            }
        }
        c.pending = null
        return true
    }

    /** The inventory update is staged, so a failed first write never changes a single player slot. */
    fun commit(c: StarfallCampaign, checkpoint: () -> Unit, writePlayer: () -> Unit): Notice {
        check(c.pending == null)
        c.pending = this
        try {
            checkpoint()
        } catch (e: Exception) {
            check(resolve(c, previous))
            c.revision--
            log.error("Could not checkpoint Starfall debit. No inventory changes were applied.", e)
            return Notice.STORAGE
        }
        try {
            writePlayer()
        } catch (e: Exception) {
            // A write can fail between playerdata and level.dat. No more transfers before reconciliation.
            log.error("Starfall inventory receipt remains pending. Check the save before retrying.", e)
            return Notice.PENDING
        }
        check(resolve(c, id))
        return if (reward != null) Notice.CLAIMED else Notice.LEARNED
    }

    companion object {
        private const val KEY = "gt_shanhai:starfall_receipt"
        private val log = LogUtils.getLogger()

        fun load(t: CompoundTag, c: StarfallCampaign): StarfallTransfer {
            val kind = t.getString("kind")
            val r = if (kind == Tech.RANGE.name) null else Reward.valueOf(kind)
            val count = t.getInt("amount")
            if (r == null) require(count in 1..Tech.RANGE.max() && c.level(Tech.RANGE) == count &&
                c.points <= Int.MAX_VALUE - count && c.stations.values.none { it.reserving() })
            else require(count in 1..64 && c.loot[r.ordinal] <= Int.MAX_VALUE - count)
            val previous = if (t.contains("previous")) t.getUUID("previous") else null
            val id = t.getUUID("id")
            require(id != previous && c.revision > 0)
            return StarfallTransfer(id, previous, r, count)
        }

        private fun persisted(player: ServerPlayer): CompoundTag {
            val parent = player.persistentData
            val key = Player.PERSISTED_NBT_TAG
            check(!parent.contains(key) || parent.contains(key, Tag.TAG_COMPOUND.toInt()))
            return parent.getCompound(key)
        }

        private fun receipt(saved: CompoundTag) = if (saved.contains(KEY)) saved.getUUID(KEY) else null

        private fun writePlayer(player: ServerPlayer, snapshot: CompoundTag) {
            val server = player.serverLevel().server
            check(snapshot.getUUID("UUID") == player.uuid)
            val files = linkedMapOf<Path, CompoundTag>()
            val image = CompoundTag().apply {
                putUUID("Player", player.uuid)
                put("PlayerData", snapshot)
                putBoolean("SingleplayerOwner", server.isSingleplayerOwner(player.gameProfile))
            }
            MachineSaveFiles.preparePlayerAfterImages(server.getWorldPath(LevelResource.ROOT), image, files)
            files.forEach { (path, tag) -> MachineSaveFiles.writeAtomic(path, tag) }
        }

        /** Called only for an authenticated owner on opening a console, before any mutable actions. */
        fun reconcile(data: StarfallData, player: ServerPlayer): Boolean {
            val c = data.campaigns[player.uuid] ?: return true
            val transfer = c.pending ?: return true
            return try {
                val seen = receipt(persisted(player))
                if (seen != transfer.id && seen != transfer.previous) return false
                // A partial write can leave playerdata and the integrated host's tag disagreeing.
                // Synchronize both from the authoritative live player, not a captured before-image.
                writePlayer(player, player.saveWithoutId(CompoundTag()))
                if (!transfer.resolve(c, seen)) return false
                c.revision++
                data.setDirty()
                true
            } catch (failure: Exception) {
                log.error("Could not reconcile Starfall transfer. Retaining the pending receipt.", failure)
                false
            }
        }

        fun settle(data: StarfallData, c: StarfallCampaign, player: ServerPlayer, reward: Reward?,
                   stage: (MutableMap<Int, ItemStack>) -> Notice): Notice {
            check(c.owner == player.uuid && data.campaigns[c.owner] === c && c.pending == null)
            val saved = try { persisted(player) } catch (_: IllegalStateException) { return Notice.CORRUPT }
            if (saved.contains(KEY) && !saved.hasUUID(KEY)) return Notice.CORRUPT
            val before = reward?.let { c.loot[it.ordinal] } ?: c.points
            val slots = linkedMapOf<Int, ItemStack>()
            val result = stage(slots)
            if (result != Notice.CLAIMED && result != Notice.LEARNED) return result
            val after = reward?.let { c.loot[it.ordinal] } ?: c.points
            check(slots.isNotEmpty() && before > after)
            val transfer = StarfallTransfer(UUID.randomUUID(), receipt(saved), reward, before - after)
            val status = transfer.commit(c, { data.checkpoint(StarfallData.file(player.serverLevel().server)) }) {
                val image = transfer.stagePlayer(player.saveWithoutId(CompoundTag()), slots.mapValues { (_, stack) ->
                    if (stack.isEmpty) null else stack.save(CompoundTag())
                })
                writePlayer(player, image)
                slots.forEach { (i, replacement) -> player.inventory.setItem(i, replacement) }
                saved.putUUID(KEY, transfer.id)
                player.persistentData.put(Player.PERSISTED_NBT_TAG, saved)
                player.inventory.setChanged()
            }
            if (status != Notice.STORAGE) {
                data.setDirty() // The next world save compacts the receipt after a successful delivery.
                player.inventoryMenu.broadcastChanges()
            }
            return status
        }
    }
}
