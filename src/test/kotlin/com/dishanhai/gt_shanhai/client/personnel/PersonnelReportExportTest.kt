// Author: dishanhai
package com.dishanhai.gt_shanhai.client.personnel

import com.google.gson.JsonParser
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.math.BigInteger

class PersonnelReportExportTest {
    @Test
    fun `default export omits personal metadata and measurements`() {
        val exported = PersonnelReportExport.privacyJson(snapshot(), PersonnelReportExport.Privacy())
        val json = JsonParser.parseString(exported).asJsonObject
        assertFalse(json.has("scope"))
        assertEquals(0, json.getAsJsonArray("timeline").size())
        assertEquals(0, json.getAsJsonArray("measurements").size())
        assertEquals("research_completed", json.getAsJsonArray("counts")[0].asJsonObject["type"].asString)
        assertFalse(exported.contains("item_crafted"))
        assertPrivate(exported)
    }

    @Test
    fun `quantity and precise time opt in independently and preserve exact integers`() {
        val withQuantity = PersonnelReportExport.privacyJson(snapshot(), PersonnelReportExport.Privacy(amounts = true))
        val quantity = JsonParser.parseString(withQuantity).asJsonObject
        assertFalse(quantity.has("scope"))
        assertTrue(quantity.getAsJsonArray("timeline").all { !it.asJsonObject.has("date") })
        assertEquals(amount.toString(), quantity.getAsJsonArray("measurements")[0].asJsonObject["quantity"].asString)
        assertPrivate(withQuantity)

        val withTime = PersonnelReportExport.privacyJson(snapshot(), PersonnelReportExport.Privacy(preciseDates = true))
        val time = JsonParser.parseString(withTime).asJsonObject
        assertTrue(time.has("scope"))
        assertTrue(time.getAsJsonArray("timeline")[0].asJsonObject["date"].asString.contains("Asia/Taipei"))
        assertEquals(0, time.getAsJsonArray("measurements").size())
        assertFalse(withTime.contains(amount.toString()))
        assertPrivate(withTime)
    }

    private fun assertPrivate(exported: String) {
        listOf("private-employee", "private-world", "private-note", "private-subject", "private-uuid",
            "coordinate-marker", "private-id").forEach { assertFalse(exported.contains(it), it) }
    }

    private fun snapshot() = CompoundTag().apply {
        putString("kind", "annual")
        putString("zone", "Asia/Taipei")
        putString("id", "private-id")
        putString("employeeId", "private-employee")
        putString("worldId", "private-world")
        putString("note", "private-note")
        putLong("from", timestamp)
        putLong("to", timestamp + 1)
        putLong("generatedAt", timestamp + 3)
        put("counts", CompoundTag().apply {
            putString("item_crafted", "1")
            putString("research_completed", "1")
        })
        put("amounts", CompoundTag().apply {
            put("item_crafted", CompoundTag().apply { putString("private-subject", amount.toString()) })
        })
        put("events", ListTag().apply {
            add(CompoundTag().apply {
                putString("type", "item_crafted")
                putString("subject", "private-subject")
                putString("uuid", "private-uuid")
                putString("position", "coordinate-marker")
                putString("amount", amount.toString())
                putLong("at", timestamp)
            })
            add(CompoundTag().apply {
                putString("type", "research_completed")
                putString("subject", "private-subject")
                putLong("at", timestamp)
            })
        })
    }

    private val timestamp = 1796054400000L
    private val amount = BigInteger.valueOf(Long.MAX_VALUE).pow(3)
}
