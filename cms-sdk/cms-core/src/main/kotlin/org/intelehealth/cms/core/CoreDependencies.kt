package org.intelehealth.cms.core

import kotlinx.coroutines.flow.StateFlow
import org.intelehealth.cms.jurisdiction.JurisdictionPack

/** What core hands to every module factory. */
public interface CoreDependencies {
    public val fiduciaryId: String
    public val pack: JurisdictionPack
    public val config: StateFlow<ResolvedConfig>
    public val clock: Clock
    public val ids: IdGenerator

    @InternalCmsApi
    public val client: CmsFunctionClient

    @InternalCmsApi
    public val outbox: Outbox

    @InternalCmsApi
    public val cache: LocalCache

    @InternalCmsApi
    public val auth: AuthManager

    @InternalCmsApi
    public val events: EventBus

    @InternalCmsApi
    public val vault: FileVault

    /** Raw HTTP, for calls outside the CMS such as S3 uploads; adds no credentials. */
    @InternalCmsApi
    public val http: HttpEngine
}
