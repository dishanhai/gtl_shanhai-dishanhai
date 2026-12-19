// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import net.minecraft.SharedConstants
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.NbtIo
import net.minecraft.nbt.StringTag
import net.minecraft.nbt.Tag
import net.minecraft.util.datafix.DataFixers
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.UUID

class PersonnelProfileTest {
    private val account = UUID.fromString("eae76368-5db3-5ebc-8934-9c6a016f7d1f")
    private val steps = listOf(TrainingRuntime.Step("observe_ui"), TrainingRuntime.Step("real_craft", true))

    @Test
    fun `receipts have a strict order and survive saving between stages`() {
        val registry = PersonnelRegistry()
        val profile = newProfile()
        registry.profiles[account] = profile
        assertFalse(profile.advance(OnboardingPhase.CREDENTIAL_ISSUED, 30))
        assertTrue(profile.advance(OnboardingPhase.IDENTITY_REGISTERED, 20))
        val credential = profile.snapshot(registry.worldId).getString("employeeId")
        val restored = PersonnelRegistry.load(registry.save(CompoundTag()))
        val employee = restored.profiles.getValue(account)
        assertEquals(OnboardingPhase.IDENTITY_REGISTERED, employee.phase)
        assertEquals(credential, employee.snapshot(restored.worldId).getString("employeeId"))
        assertFalse(employee.advance(OnboardingPhase.IDENTITY_REGISTERED, 25))
        assertEquals(20L, employee.history.getLong(OnboardingPhase.IDENTITY_REGISTERED.name))
        assertNotEquals(credential, employee.snapshot(PersonnelRegistry().worldId).getString("employeeId"))
        assertTrue(employee.advance(OnboardingPhase.DECLARATION_CONFIRMED, 28))
        assertTrue(employee.advance(OnboardingPhase.CREDENTIAL_ISSUED, 30))
    }

    @Test
    fun `observation and demonstration cannot replace a gameplay receipt`() {
        val profile = training()
        assertTrue(profile.recordTraining("observe_ui", "OBSERVED", 11))
        assertTrue(profile.recordTraining("real_craft", "DEMONSTRATED", 12))
        assertFalse(profile.finishTraining(steps, 12))
        profile.paused = true
        assertFalse(profile.recordTraining("real_craft", "PASSED", 13))
        profile.paused = false
        assertTrue(profile.recordTraining("real_craft", "PASSED", 14))
        assertTrue(profile.finishTraining(steps, 14))
        assertEquals(14L, profile.trainedAt)
        assertTrue(profile.resetTraining(15))
        assertEquals(14L, profile.trainedAt)
        assertEquals(14L, profile.completedAt)
        assertTrue(profile.training.isEmpty)
        assertEquals("PASSED", profile.trainingRuns.getCompound(0).getCompound("training").getString("real_craft"))
        assertFalse(profile.resetTraining(16))
        assertEquals(1, profile.trainingRuns.size)
    }

    @Test
    fun `skipped training closes onboarding without granting a pass`() {
        val profile = training()
        assertTrue(profile.recordTraining("observe_ui", "OBSERVED", 11))
        assertTrue(profile.skipTraining("real_craft", 12))
        assertFalse(profile.recordTraining("real_craft", "PASSED", 13))
        assertTrue(profile.finishTraining(steps, 12))
        assertEquals(OnboardingPhase.ONBOARDING_COMPLETED, profile.phase)
        assertEquals("SKIPPED", profile.training.getString("real_craft"))
        assertEquals(0L, profile.trainedAt)
    }

    @Test
    fun `legacy onboarding can finish without completing recipe lookup or crafting`() {
        val profile = training()
        assertTrue(profile.recordTraining("recipe_open", "OBSERVED", 11))
        val steps = TrainingRuntime.steps
        for (step in steps) {
            assertTrue(profile.recordTraining(step.id, if (step.authoritative) "PASSED" else "OBSERVED", 12))
        }

        assertTrue(profile.finishTraining(steps, 13))
        assertEquals(OnboardingPhase.ONBOARDING_COMPLETED, profile.phase)
        assertEquals(13L, profile.trainedAt)
        assertEquals("OBSERVED", profile.training.getString("recipe_open"))
        assertFalse(profile.training.contains("industrial_craft"))
    }

    @Test
    fun `older format recovers unsigned records and future format is read-only`() {
        val worldId = UUID.randomUUID()
        val legacy = CompoundTag().apply {
            putUUID("world", worldId)
            put("profiles", ListTag().apply {
                add(CompoundTag().apply {
                    putUUID("player", account)
                    putString("name", "FormerName")
                    putLong("firstEntry", 5)
                    putString("phase", "ONBOARDING_COMPLETED")
                })
            })
        }
        val registry = PersonnelRegistry.load(legacy)
        assertEquals(worldId, registry.worldId)
        assertEquals(5L, registry.profiles.getValue(account).completedAt)
        assertEquals(2, registry.save(CompoundTag()).getInt("schema"))
        val future = legacy.copy().apply { putInt("schema", 42) }
        val unsupported = PersonnelRegistry.load(future)
        assertFalse(unsupported.available)
        assertEquals(future, unsupported.save(CompoundTag()))
    }

    @Test
    fun `archive validation preserves malformed world and employee records`() {
        val root = PersonnelRegistry().save(CompoundTag())
        val employee = newProfile().save(UUID.randomUUID())
        val malformed = listOf(
            root.copy().apply { putString("world", "unknown") },
            root.copy().apply { putString("schema", "future") },
            root.copy().apply { put("profiles", ListTag().apply { add(StringTag.valueOf("unexpected")) }) },
            root.copy().apply { put("profiles", ListTag().apply { add(CompoundTag()) }) },
            root.copy().apply {
                put("profiles", ListTag().apply {
                    add(employee)
                    add(employee.copy().apply { putString("name", "Different archive for the same account") })
                })
            }
        )
        for (saved in malformed) {
            val registry = PersonnelRegistry.load(saved)
            assertFalse(registry.available)
            assertFalse(registry.isDirty)
            assertEquals(saved, registry.save(CompoundTag()))
        }
    }

    @Test
    fun `startup reader distinguishes new archives and damaged archives without altering the file`(@TempDir directory: Path) {
        SharedConstants.tryDetectVersion()
        val version = SharedConstants.getCurrentVersion().dataVersion.version
        val fixer = DataFixers.getDataFixer()
        val archive = directory.resolve("gt_shanhai_personnel.dat")
        val empty = PersonnelRegistry.readArchive(archive.toFile(), fixer, version, createIfMissing = true)
        assertTrue(empty.available)
        assertTrue(empty.profiles.isEmpty())
        assertFalse(Files.exists(archive))

        val registry = PersonnelRegistry()
        registry.profiles[account] = newProfile().apply { advance(OnboardingPhase.IDENTITY_REGISTERED, 12L) }
        registry.setDirty()
        registry.save(archive.toFile())
        val loaded = PersonnelRegistry.readArchive(archive.toFile(), fixer, version, createIfMissing = true)
        assertEquals(registry.worldId, loaded.worldId)
        assertEquals(OnboardingPhase.IDENTITY_REGISTERED, loaded.profiles.getValue(account).phase)

        val damaged = byteArrayOf(0x1f, 0x8b.toByte(), 0)
        Files.write(archive, damaged)
        val unavailable = PersonnelRegistry.readArchive(archive.toFile(), fixer, version, createIfMissing = true)
        assertFalse(unavailable.available)
        assertArrayEquals(damaged, Files.readAllBytes(archive))
    }

    @Test
    fun `failed archive write keeps dirty data and succeeds on retry`(@TempDir directory: Path) {
        SharedConstants.tryDetectVersion()
        val registry = PersonnelRegistry()
        val profile = newProfile().apply { advance(OnboardingPhase.IDENTITY_REGISTERED, 12) }
        registry.profiles[account] = profile
        registry.setDirty()
        val blockedDirectory = directory.resolve("blocked.dat")
        Files.createDirectory(blockedDirectory)
        val sentinel = Files.writeString(blockedDirectory.resolve("keep"), "unchanged")

        registry.save(blockedDirectory.toFile())
        assertFalse(registry.archiveDurable)
        assertTrue(registry.isDirty)
        assertEquals("unchanged", Files.readString(sentinel))

        val destination = directory.resolve("restored.dat").toFile()
        registry.save(destination)
        assertTrue(registry.archiveDurable)
        assertFalse(registry.isDirty)
        val restored = PersonnelRegistry.load(NbtIo.readCompressed(destination).getCompound("data"))
        assertEquals(registry.worldId, restored.worldId)
        assertEquals(12L, restored.profiles.getValue(account).history.getLong(OnboardingPhase.IDENTITY_REGISTERED.name))
    }

    @Test
    fun `incremental snapshots carry changes and removals against their exact baseline`() {
        val sync = PersonnelSnapshotSync()
        val before = CompoundTag().apply {
            putString("name", "Employee")
            putString("phase", "WELCOME_PENDING")
            putString("temporary", "previous value")
        }
        val full = sync.encode(before, full = false, needsPacket = false)!!
        assertEquals(1L, full.getLong("syncRevision"))
        assertFalse(full.contains("syncBaseRevision"))
        full.putString("linkError", "link_denied")
        assertNull(sync.encode(before, full = false, needsPacket = false))

        val current = before.copy().apply {
            putString("phase", "IDENTITY_REGISTERED")
            remove("temporary")
        }
        val changed = sync.encode(current, full = false, needsPacket = false)!!
        assertEquals(1L, changed.getLong("syncBaseRevision"))
        assertEquals(2L, changed.getLong("syncRevision"))
        assertEquals(setOf("phase"), changed.getCompound("syncChanges").allKeys)
        assertEquals("temporary", changed.getList("syncRemoved", Tag.TAG_STRING.toInt()).getString(0))

        val receiptOnly = sync.encode(current, full = false, needsPacket = true)!!
        assertEquals(2L, receiptOnly.getLong("syncBaseRevision"))
        assertEquals(3L, receiptOnly.getLong("syncRevision"))
        assertTrue(receiptOnly.getCompound("syncChanges").isEmpty)
        val refreshed = sync.encode(current, full = true, needsPacket = false)!!
        assertEquals(4L, refreshed.getLong("syncRevision"))
        assertEquals(current, refreshed.apply { remove("syncRevision") })
    }

    private fun newProfile() = PersonnelProfile(account, "Employee", 10L, "new_world", false)

    private fun training() = newProfile().apply {
        OnboardingPhase.entries.drop(1).takeWhile { it != OnboardingPhase.ONBOARDING_COMPLETED }
            .forEach { advance(it, 10) }
    }
}
