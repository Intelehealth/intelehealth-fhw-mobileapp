package org.intelehealth.cms.directory.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Provisional shapes until the OpenAPI files arrive (open question B25).

@Serializable
internal class FiduciaryIdDto(
    @SerialName("fiduciary_id") val fiduciaryId: String,
)

@Serializable
internal class FiduciaryDto(
    @SerialName("fiduciary_id") val fiduciaryId: String? = null,
    val id: String? = null,
    val name: String = "",
    val description: String? = null,
)

@Serializable
internal class PersonaDto(
    @SerialName("persona_id") val personaId: String? = null,
    val id: String? = null,
    val name: String = "",
    val description: String? = null,
)
