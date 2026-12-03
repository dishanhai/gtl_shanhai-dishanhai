// Author: dishanhai
package com.dishanhai.gt_shanhai.common.personnel

import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.Tag
import java.util.UUID

/** Lifecycle and evidence for courses recorded inside the existing employee profile. */
internal object TrainingCourses {
    data class Completion(val course: String, val session: UUID, val skipped: Boolean,
                          val evidence: String, val role: String)
    private const val FORMAT = 1
    private const val GUIDED = "guided"
    private const val ASSESSMENT = "assessment"
    private const val RESEARCH_VERIFIED = "research_verified"
    private const val RESEARCH = "UUG-IND-004"
    private const val RESEARCH_COMMITTED = "research_committed"
    private const val INDUSTRIAL = "UUG-IND-006"
    private const val STELLAR = "UUG-ADV-001"
    private const val GUIXU = "UUG-ADV-002"
    private const val STELLAR_CERTIFICATION = "stellar_training_certification"
    private const val STELLAR_WORK = "stellar_training_start"
    private const val STELLAR_HARVEST = "stellar_training_harvest"
    private val stellarSteps = listOf(STELLAR_CERTIFICATION, STELLAR_WORK, STELLAR_HARVEST)
    private val guixuSteps = listOf("guixu_nyarlathotep_linked", "guixu_engine_linked", "guixu_horizon_inverted")

    private data class Course(
        val id: String,
        val department: String,
        val guided: List<String>,
        val assessment: List<String> = emptyList(),
        val version: Int = 1,
        val credentialVersion: Int = 1
    ) {
        fun steps(stage: String) = if (stage == ASSESSMENT) assessment else guided
    }

    private val catalog = listOf(
        Course("UUG-IND-001", "employee_services",
            listOf("organization_open", "organization_department", "organization_values", "terminal_profile",
                "organization_credential", "organization_services")),
        Course("UUG-IND-002", "employee_services",
            listOf("terminal_open", "terminal_profile", "terminal_switch", "terminal_exit")),
        Course("UUG-IND-003", "employee_services",
            listOf("knowledge_search", "knowledge_expand", "knowledge_select", "knowledge_note", "knowledge_link")),
        Course(RESEARCH, "stellar_engineering",
            listOf("research_open", "research_zoom", "research_pan", "research_node", "research_dependency", RESEARCH_VERIFIED),
            listOf(RESEARCH_COMMITTED)),
        Course("UUG-IND-005", "heavy_industries",
            listOf("recipe_open", "recipe_input", "recipe_output", "recipe_source", "recipe_use")),
        Course(INDUSTRIAL, "heavy_industries", listOf("industrial_craft"), listOf("industrial_craft")),
        Course("UUG-IND-007", "stellar_engineering",
            listOf("structure_preview", "structure_scan", "structure_fault", "structure_certify"), listOf("structure_certify")),
        Course(STELLAR, "stellar_engineering", stellarSteps, stellarSteps),
        Course(GUIXU, "imagination_technology", guixuSteps)
    ).associateBy(Course::id)
    private val assistanceLevels = setOf("full", "standard", "light", "independent")
    private val recipeCourses = setOf("UUG-IND-005", INDUSTRIAL)

    private data class Session(val course: Course, val stage: String, val data: CompoundTag) {
        val steps get() = course.steps(stage)
        val finished get() = data.getLong("finishedAt") > 0L
        val running get() = !finished && !data.getBoolean("paused") && data.hasUUID("session")
        val receipts get() = data.getCompound("receipts")
        val next get() = if (finished) null else steps.firstOrNull { !receipts.contains(it) }

        fun record(step: String, type: String, now: Long, proof: String = "", project: String = "",
                   role: String = "", occurredAt: Long = 0L) {
            data.child("receipts").put(step, CompoundTag().apply {
                putString("type", type)
                putLong("at", now)
                if (proof.isNotEmpty()) putString("proof", proof)
                if (project.isNotEmpty()) putString("project", project)
                if (role.isNotEmpty()) putString("role", role)
                if (occurredAt > 0L) putLong("occurredAt", occurredAt)
            })
        }
    }

    fun handle(profile: PersonnelProfile, action: String, value: String, now: Long,
               craftingAvailable: Boolean = true): Boolean {
        val root = profile.courses
        if (!supported(root) || profile.phase < OnboardingPhase.CREDENTIAL_ISSUED) return false
        val current = active(root)
        val changed = when (action) {
            "course_observe", "course_demonstrate" -> {
                val session = current?.takeIf { it.running && it.stage == GUIDED } ?: return false
                if (unavailable(profile, session.course, craftingAvailable).isNotEmpty()) return false
                val step = value.substringAfter('/', "")
                if (value.substringBefore('/') != session.data.getUUID("session").toString() || step !in session.steps)
                    return false
                if (action == "course_observe") {
                    if (session.next != step || !TrainingRuntime.acceptsObservation(step)) return false
                    session.record(step, "observed", now)
                } else {
                    val demos = session.data.child("demonstrations")
                    if (demos.contains(step)) return false
                    demos.putLong(step, now)
                }
                true
            }
            "course_assistance" -> {
                if (value !in assistanceLevels || value == assistance(root)) return false
                root.putString("assistance", value)
                current?.takeIf { it.stage == GUIDED && !it.finished }?.data?.child("assistance")?.putBoolean(value, true)
                true
            }
            else -> {
                val course = catalog[value] ?: return false
                if (!visible(profile, course)) return false
                val reason = unavailable(profile, course, craftingAvailable)
                when (action) {
                    "course_start", "course_assess" -> {
                        val stage = if (action == "course_assess") ASSESSMENT else GUIDED
                        if (reason.isNotEmpty() || course.steps(stage).isEmpty()) return false
                        start(root, course, stage, now)
                    }
                    "course_favorite" -> {
                        val favorites = root.child("favorites")
                        if (favorites.getBoolean(course.id)) favorites.remove(course.id) else favorites.putBoolean(course.id, true)
                        true
                    }
                    "course_pause" -> {
                        if (current == null || current.course != course || !current.running) return false
                        current.data.putBoolean("paused", true)
                        true
                    }
                    "course_resume" -> {
                        if (reason.isNotEmpty()) return false
                        val previous = selected(root, course)?.takeIf { !it.finished && it.data.getBoolean("paused") }
                            ?: return false
                        select(root, previous.course, previous.stage)
                        previous.data.putBoolean("paused", false)
                        previous.data.child("assistance").putBoolean(
                            if (previous.stage == ASSESSMENT) "independent" else assistance(root), true)
                        true
                    }
                    "course_skip", "course_skip_step" -> {
                        val session = current?.takeIf { it.course == course && !it.finished } ?: return false
                        val remaining = session.steps.filterNot(session.receipts::contains)
                        val skipped = if (action == "course_skip_step") remaining.take(1) else remaining
                        if (skipped.isEmpty()) return false
                        skipped.forEach { session.record(it, "skipped", now) }
                        true
                    }
                    else -> false
                }
            }
        }
        if (changed) root.putInt("format", FORMAT)
        return changed
    }

    /** Game callbacks may close only the current matching step. Client observations use their session ID. */
    fun record(profile: PersonnelProfile, step: TrainingRuntime.Step, now: Long, proof: String = "",
               role: String = "direct"): Boolean {
        val root = profile.courses
        if (!supported(root) || !step.authoritative) return false
        val session = active(root)?.takeIf { it.running && it.next == step.id } ?: return false
        session.record(step.id, "verified", now, proof, role = role)
        return true
    }

    /** Accepts post-commit engineering callbacks during a running attempt. */
    fun recordContribution(profile: PersonnelProfile, type: String, subject: String, source: String,
                           role: String, project: String, now: Long, committedReceipt: String = ""): Boolean {
        val root = profile.courses
        if (!supported(root)) return false
        val session = active(root)?.takeIf(Session::running) ?: return false
        if (session.course.id == RESEARCH && session.next == RESEARCH_COMMITTED) {
            if (type != "research_completed" || source != "stellar_research" || role != "direct" ||
                committedReceipt.isEmpty() || !project.startsWith("stellar_site_")) return false
            session.record(RESEARCH_COMMITTED, "verified", now, committedReceipt, project, role)
            return true
        }
        if (session.course.id != STELLAR) return false
        val step = when {
            type == "structure_certified" && source == "stellar_certification" && role in setOf("direct", "creative") ->
                STELLAR_CERTIFICATION
            type == "engineering_work_enabled" && source == "stellar_control" && role in setOf("direct", "creative") ->
                STELLAR_WORK
            type == "stellar_harvest_completed" && source == "stellar_harvest" && role == "owner" ->
                STELLAR_HARVEST
            else -> return false
        }
        if (session.next != step || !project.startsWith("stellar_site_")) return false
        val knownProject = session.steps.asSequence().map { session.receipts.getCompound(it).getString("project") }
            .firstOrNull(String::isNotEmpty)
        if (knownProject != null && knownProject != project) return false
        session.record(step, "verified", now, subject, project, role)
        return true
    }

    fun activeAttempt(profile: PersonnelProfile): Pair<String, UUID>? = active(profile.courses)?.let {
        it.course.id to it.data.getUUID("session")
    }

    fun synchronize(profile: PersonnelProfile, now: Long, completed: (Completion) -> Unit = {}): List<String> {
        val root = profile.courses
        if (!supported(root)) return emptyList()
        val session = active(root)?.takeUnless(Session::finished) ?: return emptyList()
        if (session.running) synchronizeHistorical(profile, session, now)
        if (session.next != null) return emptyList()
        session.data.putLong("finishedAt", now)
        session.data.putBoolean("paused", false)
        root.remove("active")
        val course = session.course
        val evidence = session.steps.map { session.receipts.getCompound(it) }
        val roles = if (evidence.any { it.getString("role") == "creative" }) "creative" else "direct"
        val status = evidence.map { it.getString("type") }
        val authority = when {
            "observed" in status -> "observed"
            "historical" in status -> "historical"
            else -> "verified"
        }
        completed(Completion(course.id, session.data.getUUID("session"), "skipped" in status, authority, roles))
        if (session.stage != ASSESSMENT || session.steps.any { session.receipts.getCompound(it).getString("type") != "verified" })
            return emptyList()
        val certificates = root.child("certificates").child(course.id)
        val credentialKey = course.credentialVersion.toString()
        if (certificates.contains(credentialKey)) return emptyList()
        certificates.put(credentialKey, CompoundTag().apply {
            putString("id", UUID.randomUUID().toString())
            putInt("courseVersion", course.version)
            putInt("credentialVersion", course.credentialVersion)
            putString("department", course.department)
            putString("role", roles)
            putLong("at", now)
            put("receipts", session.receipts.copy())
        })
        return listOf(course.id)
    }

    private fun synchronizeHistorical(profile: PersonnelProfile, session: Session, now: Long) {
        if (session.next == RESEARCH_VERIFIED) {
            val technology = profile.qualifications.asSequence().filter { it.startsWith("research.") }
                .minOrNull()?.substringAfter('.') ?: return
            session.record(RESEARCH_VERIFIED, "historical", now, technology)
        }
        if (session.course.id != GUIXU) return
        for (step in session.steps) {
            if (step != session.next) continue
            if (!profile.milestones.contains(step, Tag.TAG_LONG.toInt())) return
            session.record(step, "historical", now, step, occurredAt = profile.milestones.getLong(step))
        }
    }

    fun snapshot(profile: PersonnelProfile, craftingAvailable: Boolean = true): CompoundTag {
        val root = profile.courses
        if (!supported(root)) return CompoundTag()
        val current = active(root)
        val running = current != null && current.running && unavailable(profile, current.course, craftingAvailable).isEmpty()
        return CompoundTag().apply {
            putString("active", current?.course?.id.orEmpty())
            putString("assistance", assistance(root))
            putBoolean("running", running)
            putBoolean("assessing", current?.stage == ASSESSMENT)
            if (current != null) {
                putString("session", current.data.getUUID("session").toString())
                putString("next", current.next.orEmpty())
                put("receipts", current.receipts.copy())
                put("demonstrations", current.data.getCompound("demonstrations").copy())
            }
            put("catalog", ListTag().apply {
                catalog.values.filter { visible(profile, it) }.forEach { add(courseView(profile, root, it, craftingAvailable)) }
            })
        }
    }

    private fun courseView(profile: PersonnelProfile, root: CompoundTag, course: Course,
                           craftingAvailable: Boolean): CompoundTag {
        val versions = root.getCompound("progress").getCompound(course.id)
        val session = selected(root, course)
        val certificate = root.getCompound("certificates").getCompound(course.id)
            .getCompound(course.credentialVersion.toString())
        val receipts = session?.receipts ?: CompoundTag()
        val count = receipts.allKeys.groupingBy { receipts.getCompound(it).getString("type") }.eachCount()
        val observed = count.getOrDefault("observed", 0)
        val passed = count.getOrDefault("verified", 0) + count.getOrDefault("historical", 0)
        val skipped = count.getOrDefault("skipped", 0)
        val lock = unavailable(profile, course, craftingAvailable)
        val certifiedAt = certificate.getLong("at")
        val status = when {
            lock.isNotEmpty() && certifiedAt == 0L -> "LOCKED"
            session?.data?.getBoolean("paused") == true -> "PAUSED"
            session?.running == true -> "IN_PROGRESS"
            session?.finished == true && skipped > 0 -> if (passed + observed > 0) "PARTIAL" else "SKIPPED"
            session?.finished == true && course.id == GUIXU -> "PRACTICE_COMPLETE"
            session?.finished == true && session.stage == GUIDED && course.assessment.isEmpty() -> "OBSERVATION_COMPLETE"
            session?.finished == true && session.stage == GUIDED && certifiedAt == 0L -> "AWAITING_ASSESSMENT"
            certifiedAt > 0L && certificate.getInt("courseVersion") < course.version -> "UPDATED"
            certifiedAt > 0L -> "PASSED"
            versions.allKeys.any { it.toIntOrNull()?.let { version -> version < course.version } == true } -> "UPDATED"
            else -> "AVAILABLE"
        }
        return CompoundTag().apply {
            putString("id", course.id)
            putString("department", course.department)
            putInt("version", course.version)
            putString("status", status)
            putString("lockReason", lock)
            putBoolean("assessment", course.assessment.isNotEmpty())
            putBoolean("assessing", session?.stage == ASSESSMENT)
            putBoolean("favorite", root.getCompound("favorites").getBoolean(course.id))
            putInt("observed", observed)
            putInt("passed", passed)
            putInt("skipped", skipped)
            putInt("total", session?.steps?.size ?: course.guided.size)
            putString("next", session?.next.orEmpty())
            putLong("certifiedAt", certifiedAt)
            putString("certificateId", certificate.getString("id"))
            put("certificate", certificate.copy())
            putInt("legacyEvidence", course.guided.count { profile.trainingEvidence.getLong(it) > 0L &&
                profile.training.getString(it) in setOf("OBSERVED", "PASSED") })
            versionData(root, course)?.let { progress ->
                put("guided", progress.getCompound(GUIDED).copy())
                put("exam", progress.getCompound(ASSESSMENT).copy())
                put("history", progress.getList("history", Tag.TAG_COMPOUND.toInt()).copy())
            }
        }
    }

    private fun start(root: CompoundTag, course: Course, stage: String, now: Long): Boolean {
        val previous = session(root, course, stage)
        if (previous != null && !previous.finished) {
            if (active(root)?.data === previous.data && previous.running) return false
            select(root, course, stage)
            previous.data.putBoolean("paused", false)
            previous.data.child("assistance").putBoolean(if (stage == ASSESSMENT) "independent" else assistance(root), true)
            return true
        }
        select(root, course, stage)
        val version = versionData(root, course, create = true)!!
        if (previous != null) {
            val attempts = version.getList("history", Tag.TAG_COMPOUND.toInt())
            if (attempts.size >= 12) attempts.removeAt(0)
            attempts.add(previous.data.copy().apply { putString("stage", stage) })
            version.put("history", attempts)
        }
        version.put(stage, CompoundTag().apply {
            putUUID("session", UUID.randomUUID())
            putLong("beganAt", now)
            child("assistance").putBoolean(if (stage == ASSESSMENT) "independent" else assistance(root), true)
        })
        return true
    }

    private fun select(root: CompoundTag, course: Course, stage: String) {
        val previous = active(root)
        if (previous?.running == true && (previous.course != course || previous.stage != stage)) {
            previous.data.putBoolean("paused", true)
        }
        versionData(root, course, create = true)!!.putString("selected", stage)
        root.putString("active", course.id)
    }

    private fun active(root: CompoundTag) = catalog[root.getString("active")]?.let { selected(root, it) }

    private fun selected(root: CompoundTag, course: Course) =
        versionData(root, course)?.getString("selected")?.let { session(root, course, it) }

    private fun session(root: CompoundTag, course: Course, stage: String): Session? {
        if (stage != GUIDED && stage != ASSESSMENT || course.steps(stage).isEmpty()) return null
        val data = versionData(root, course)?.getCompound(stage)?.takeIf { it.hasUUID("session") } ?: return null
        return Session(course, stage, data)
    }

    private fun versionData(root: CompoundTag, course: Course, create: Boolean = false): CompoundTag? {
        val version = course.version.toString()
        if (create) return root.child("progress").child(course.id).child(version)
        return root.getCompound("progress").getCompound(course.id).getCompound(version).takeUnless(CompoundTag::isEmpty)
    }

    private fun unavailable(profile: PersonnelProfile, course: Course, craftingAvailable: Boolean) = when {
        profile.phase < OnboardingPhase.CREDENTIAL_ISSUED -> "identity"
        !craftingAvailable && course.id in recipeCourses -> "recipe_target"
        else -> ""
    }

    private fun visible(profile: PersonnelProfile, course: Course) = when (course.id) {
        STELLAR -> profile.milestones.contains("stellar_site") ||
            profile.courses.getCompound("progress").contains(STELLAR)
        GUIXU -> guixuSteps.any(profile.milestones::contains) ||
            profile.courses.getCompound("progress").contains(GUIXU)
        else -> true
    }

    private fun assistance(root: CompoundTag) = root.getString("assistance").takeIf(assistanceLevels::contains) ?: "standard"

    private fun supported(root: CompoundTag) = root.getInt("format") in 0..FORMAT

    private fun CompoundTag.child(key: String) = if (contains(key, Tag.TAG_COMPOUND.toInt())) getCompound(key)
        else CompoundTag().also { put(key, it) }
}
