package com.dishanhai.gt_shanhai.client.gui.starfall

import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallOrder.Program
import com.dishanhai.gt_shanhai.common.machine.starfall.StarfallView.*
import com.google.gson.JsonParser
import java.nio.file.Files
import java.nio.file.Path
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class StarfallLanguageTest {
    @Test fun threeLocalesCoverOrderEffectsReceiptsAndEveryCrisisRoute() {
        val dir = Path.of("src/main/resources/assets/gt_shanhai/lang")
        val prefix = "gt_shanhai.starfall.ui."
        val token = Regex("""%[0-9]+[$][sdf]""")
        val resources = listOf("zh_cn", "zh_tw", "en_us").map { locale ->
            val table = JsonParser.parseString(Files.readString(dir.resolve("$locale.json"))).asJsonObject
            val keys = table.keySet().filter { it.startsWith(prefix) }.toMutableSet()
            for (p in Program.values()) keys.addAll(listOf(p.key(), p.key() + ".desc"))
            for (t in Tech.values()) keys.addAll(listOf(t.key(), t.key() + ".desc"))
            for (r in Reward.values()) keys.addAll(listOf(r.key(), r.key() + ".tooltip"))
            for (v in Notice.values()) keys.add(v.key())
            for (v in Phase.values()) keys.add(v.key())
            for (v in Fate.values()) keys.add(v.key())
            val signature = keys.associateWith { key ->
                assertTrue(table.has(key), "$locale / $key")
                val text = table[key].asString
                assertTrue(text.isNotBlank(), "$locale / $key")
                token.findAll(text).map { it.value }.sorted().toList()
            }
            for ((name, count) in mapOf("archive.busy" to 0, "archive.survey" to 1, "crisis.help" to 3,
                "crisis.system" to 2, "impact.count" to 2, "flight.info" to 0, "claim.hint" to 1,
                "prediction" to 0, "fire.info" to 0, "abort.info" to 0, "crisis.shock" to 1,
                "recall" to 0, "recall.hint" to 0, "recall.confirm" to 0, "recall.info" to 0,
                "recall.changed" to 0, "recall.done" to 0, "recall.systems" to 1)) {
                assertEquals((1..count).map { "%$it\$s" }, signature[prefix + name], "$locale / $name")
            }
            signature
        }
        assertEquals(resources.first(), resources[1])
        assertEquals(resources.first(), resources[2])
    }
}
