package org.intelehealth.cms.policy.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.intelehealth.cms.core.ActivePolicy
import org.intelehealth.cms.core.Purpose
import org.intelehealth.cms.core.PurposeId

/**
 * get_active_policy response. Provisional: the response schema is not published yet
 * (open questions B2, B17); unknown fields are ignored. Parsing fails closed: `purposes` and each
 * purpose's `required` must be present, so a renamed field is an error, not an empty or optional policy.
 */
@Serializable
internal class ActivePolicyDto(
    @SerialName("policy_id") val policyId: String,
    @SerialName("policy_version") val policyVersion: String,
    val purposes: List<PurposeDto>,
) {
    fun toModel(): ActivePolicy = ActivePolicy(policyId, policyVersion, purposes.map(PurposeDto::toModel))

    companion object {
        fun from(policy: ActivePolicy): ActivePolicyDto =
            ActivePolicyDto(
                policy.policyId,
                policy.version,
                policy.purposes.map { PurposeDto(it.id.value, it.name, it.description, it.required, it.dataPointId) },
            )
    }
}

@Serializable
internal class PurposeDto(
    @SerialName("purpose_id") val purposeId: String,
    val name: String,
    val description: String? = null,
    val required: Boolean,
    @SerialName("data_point_id") val dataPointId: String? = null,
) {
    fun toModel(): Purpose = Purpose(PurposeId(purposeId), name, description, required, dataPointId)
}
