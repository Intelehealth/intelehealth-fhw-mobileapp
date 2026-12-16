package org.intelehealth.cms.core

import kotlinx.coroutines.flow.StateFlow
import org.intelehealth.cms.jurisdiction.JurisdictionPack
import kotlin.reflect.KClass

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

    /**
     * Another module's core interface (e.g. [EvidencePort]), or null when that module is
     * not installed or config switches it off.
     */
    @InternalCmsApi
    public fun <T : Any> capability(type: KClass<T>): T?

    /**
     * Like [capability], but also from a module config switches off. Only for erasure: a module
     * switched off may still hold the principal's files from before.
     */
    @InternalCmsApi
    public fun <T : Any> installedCapability(type: KClass<T>): T? = capability(type)

    /** Runs every installed module's [CmsModule.onPrincipalErased], enabled or not. */
    @InternalCmsApi
    public suspend fun eraseModuleData(principal: PrincipalId) {}

    /**
     * Sends [principal]'s queued withdrawals and revocations now (see
     * [CmsModuleFactory.isWithdrawal]), waiting for a sync already running. Called before an
     * erasure request, so the patient's earlier instructions reach the CMS; what is queued before
     * them is sent first, so a withdrawal never overtakes its consent. Null when none is left
     * waiting; otherwise why one waits (e.g. offline), and the erasure must not be requested yet.
     */
    @InternalCmsApi
    public suspend fun sendWithdrawals(principal: PrincipalId): CmsError? = null

    /** Raw HTTP, for calls outside the CMS such as S3 uploads; adds no credentials. */
    @InternalCmsApi
    public val http: HttpEngine
}
