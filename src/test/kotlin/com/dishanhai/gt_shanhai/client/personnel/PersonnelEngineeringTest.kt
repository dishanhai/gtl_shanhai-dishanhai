package com.dishanhai.gt_shanhai.client.personnel

import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarEngineeringCertification
import com.dishanhai.gt_shanhai.common.machine.starlifter.StellarStructureTiers
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import net.minecraft.network.chat.Component
import net.minecraft.network.chat.contents.TranslatableContents
import java.util.Locale
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test

class PersonnelEngineeringTest {
    @Test
    fun `role labels recognize existing certification definitions`() {
        for (role in StellarStructureTiers.Role.entries) {
            val id = StellarEngineeringCertification.roleId(0, role)
            assertEquals("role", PersonnelEngineering.certificationKind(id), id)
            val text = PersonnelEngineering.stellarName(id, PersonnelEngineering.Category.CERTIFICATION).contents as TranslatableContents
            val prefix = "gt_shanhai.star_lifter.terminal.evolution."
            assertEquals(prefix + "cert.role", text.key)
            val name = (text.args[0] as Component).contents as TranslatableContents
            assertEquals(prefix + "engineering.role." + role.name.lowercase(Locale.ROOT), name.key)
            assertEquals("T0", text.args[1])
        }
        assertEquals("stage", PersonnelEngineering.certificationKind("certification_0"))
        assertNull(PersonnelEngineering.certificationKind("cert_unused_0"))
        assertNull(PersonnelEngineering.certificationKind("cert_energy_999"))
        assertNull(PersonnelEngineering.certificationKind("cert_power"))
    }

    @Test
    fun `site history stays distinct from employee and migration evidence`() {
        val node = StellarEngineeringCertification.roleId(0, StellarStructureTiers.Role.ENERGY)
        val profile = CompoundTag().apply {
            put("qualifications", ListTag().apply { add(StringTag.valueOf("certification.$node")) })
            put("chronicleEvents", ListTag().apply {
                add(event("personal", node, 240L, "verified"))
                add(event("migration", node, 0L, "historical"))
            })
        }
        val records = PersonnelEngineering.records(profile)
        assertEquals(listOf("journal.personal", "journal.migration", "qualifications.certification.$node"), records.map { it.id })
        assertTrue(records.none { it.category != PersonnelEngineering.Category.CERTIFICATION })
        assertEquals(240L, records[0].at)
        assertTrue(records[1].historical)
        assertTrue(records[2].siteHistory)
        assertEquals(0L, records[2].at)
        profile.putBoolean("archiveWritePending", true)
        assertTrue(PersonnelEngineering.records(profile).isEmpty())
    }

    private fun event(id: String, subject: String, at: Long, evidence: String) = CompoundTag().apply {
        putString("id", id)
        putString("type", "structure_certified")
        putString("subject", subject)
        putString("source", "stellar_certification")
        putString("evidence", evidence)
        putLong("at", at)
    }
}
