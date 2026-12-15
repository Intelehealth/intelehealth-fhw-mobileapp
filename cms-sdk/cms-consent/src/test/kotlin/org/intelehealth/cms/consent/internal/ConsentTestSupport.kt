package org.intelehealth.cms.consent.internal

import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.Binding
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.EvidenceInfo
import org.intelehealth.cms.core.EvidencePort
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId

val TREATMENT = PurposeId("treatment")
val RESEARCH = PurposeId("research")

fun policy(): ActivePolicy =
    ActivePolicy(
        policyId = "policy-1",
        version = "3",
        purposes =
            listOf(
                Purpose(TREATMENT, "Treatment", "Use my data for my treatment", required = true, dataPointId = "dp-1"),
                Purpose(RESEARCH, "Research", null, required = false, dataPointId = null),
            ),
    )

/** Stands in for cms-evidence: keeps evidence in memory and records what consent asked of it. */
const val WITNESS = "Asha Devi"

class FakeEvidencePort : EvidencePort {
    val evidence = mutableMapOf<String, String>()
    val queued = mutableListOf<Pair<String, Binding?>>()
    val linked = mutableListOf<String>()
    val discarded = mutableListOf<String>()

    fun add(
        id: String,
        kind: String = EvidenceInfo.AUDIO,
    ): String {
        evidence[id] = kind
        return id
    }

    override suspend fun describeEvidence(id: String): EvidenceInfo? =
        evidence[id]?.let {
            val gesture = it == EvidenceInfo.WITNESSED_GESTURE
            EvidenceInfo(id, it, hasFile = !gesture, witnessName = if (gesture) WITNESS else null)
        }

    override suspend fun queueEvidenceUpload(
        id: String,
        patientUuid: String,
        principal: PrincipalId?,
        binding: Binding?,
    ): CmsResult<String> {
        // Like cms-evidence: a gesture has no file to upload.
        if (evidence[id] == EvidenceInfo.WITNESSED_GESTURE) {
            return CmsResult.Failure(CmsError.PolicyViolation("no file"))
        }
        queued += id to binding
        return CmsResult.Success("${evidence.getValue(id)}-2026-12-11-$patientUuid-$id")
    }

    override suspend fun confirmEvidenceLinked(id: String): CmsResult<Unit> {
        linked += id
        return CmsResult.Success(Unit)
    }

    override suspend fun discardEvidence(id: String) {
        discarded += id
        evidence.remove(id)
    }

    /** Ignores [createdBefore]: the fake keeps no times. */
    override suspend fun unqueuedEvidence(createdBefore: Long): List<String> =
        evidence.keys.filter { id -> queued.none { it.first == id } }
}
