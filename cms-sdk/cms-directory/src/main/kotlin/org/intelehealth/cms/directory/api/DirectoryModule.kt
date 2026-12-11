package org.intelehealth.cms.directory.api

import kotlinx.coroutines.flow.Flow
import org.intelehealth.cms.core.CmsModule
import org.intelehealth.cms.core.CmsResult

/**
 * Public lists, no sign-in needed: the fiduciaries active on the CMS and the personas each
 * one offers (for example patient, caregiver). Cache first, then refreshed.
 */
public interface DirectoryModule : CmsModule {
    public fun fiduciaries(): Flow<CmsResult<List<Fiduciary>>>

    public fun personas(fiduciaryId: String): Flow<CmsResult<List<Persona>>>
}

public class Fiduciary(
    public val id: String,
    public val name: String,
    public val description: String?,
) {
    override fun toString(): String = "Fiduciary($id)"
}

public class Persona(
    public val id: String,
    public val name: String,
    public val description: String?,
) {
    override fun toString(): String = "Persona($id)"
}
