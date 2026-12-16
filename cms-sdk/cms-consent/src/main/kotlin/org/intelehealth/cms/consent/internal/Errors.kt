package org.intelehealth.cms.consent.internal

import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.FieldProblem
import org.intelehealth.cms.core.ModuleId

internal fun refused(reason: String): CmsResult.Failure = CmsResult.Failure(CmsError.PolicyViolation(reason))

internal fun invalid(
    field: String,
    message: String,
): CmsResult.Failure = CmsResult.Failure(CmsError.Validation(listOf(FieldProblem(field, message))))

internal fun evidenceUnavailable(): CmsResult.Failure = CmsResult.Failure(CmsError.ModuleUnavailable(ModuleId.EVIDENCE))

internal val ok: CmsResult<Unit> = CmsResult.Success(Unit)

private val OPENMRS_ID = Regex("^[A-Za-z0-9-]{1,64}$")

internal fun isValidOpenmrsId(value: String): Boolean = OPENMRS_ID.matches(value)
