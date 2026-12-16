package org.intelehealth.cms.core.internal.network

import org.intelehealth.cms.core.AuthManager
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.SessionProvider

/** Where a call goes and with which credential headers. */
internal class Target(
    val url: String,
    val headers: Map<String, String>,
)

internal interface Transport {
    suspend fun target(function: CmsFunction): CmsResult<Target>
}

/** Calls the CMS directly with the principal's bearer token (patient apps). */
internal class DirectTransport(
    baseUrl: String,
    private val auth: AuthManager,
) : Transport {
    private val base = baseUrl.trimEnd('/')

    override suspend fun target(function: CmsFunction): CmsResult<Target> {
        if (function.isPublic) return CmsResult.Success(Target(base + function.path, emptyMap()))
        val token = auth.bearerToken() ?: return CmsResult.Failure(CmsError.Unauthenticated)
        return CmsResult.Success(Target(base + function.path, mapOf("Authorization" to "Bearer $token")))
    }
}

/**
 * Calls the fiduciary's backend with the host app's session; the backend adds
 * X-API-Key / X-API-Secret and forwards to the CMS. The key never ships in the APK.
 */
internal class GatewayTransport(
    baseUrl: String,
    private val sessionProvider: SessionProvider,
) : Transport {
    private val base = baseUrl.trimEnd('/')

    override suspend fun target(function: CmsFunction): CmsResult<Target> =
        CmsResult.Success(Target(base + function.path, sessionProvider.sessionHeaders()))
}
