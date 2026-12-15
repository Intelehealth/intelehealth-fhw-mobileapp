package org.intelehealth.cms.consent.internal

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.FileVault

/**
 * What is kept about an accepted session until its consent is linked in OpenMRS. No
 * answers or personal details: those are already sealed in the parked outbox items.
 */
@Suppress("LongParameterList") // one parameter per stored field
@Serializable
internal class SessionRecord(
    val sessionId: String,
    val routeId: String,
    val policyVersion: String,
    val evidenceIds: List<String>,
    val acceptedAtMillis: Long,
    var ageAtConsent: Int? = null,
    var openmrsId: String? = null,
    var consentId: String? = null,
    var parentConsentId: String? = null,
) {
    val bindingKey: String get() = bindingKey(sessionId)

    companion object {
        fun bindingKey(sessionId: String): String = "consent-session:$sessionId"
    }
}

/** Session records in the vault, with an index from CMS consent id to session. */
internal class SessionStore(
    private val vault: FileVault,
) {
    suspend fun save(record: SessionRecord) = lock.withLock { write(record) }

    suspend fun get(sessionId: String): SessionRecord? = lock.withLock { readFile(recordName(sessionId)) }

    suspend fun update(
        sessionId: String,
        change: (SessionRecord) -> Unit,
    ): SessionRecord? =
        lock.withLock {
            val record = readFile(recordName(sessionId)) ?: return@withLock null
            change(record)
            write(record)
            record.consentId?.let { vault.write(indexName(it), sessionId.encodeToByteArray()) }
            record
        }

    /** Every stored record; skips any that cannot be read. */
    suspend fun all(): List<SessionRecord> =
        lock.withLock {
            vault
                .list(SESSIONS)
                .filter { it.endsWith(".json") }
                .mapNotNull { name -> readFile(name) }
        }

    /** True while the record file exists, even if it cannot be read (unlike [get]). */
    suspend fun exists(sessionId: String): Boolean = lock.withLock { vault.exists(recordName(sessionId)) }

    suspend fun sessionFor(consentId: String): String? = vault.read(indexName(consentId))?.decodeToString()

    suspend fun delete(record: SessionRecord) =
        lock.withLock {
            vault.delete(recordName(record.sessionId))
            record.consentId?.let { vault.delete(indexName(it)) }
        }

    /**
     * Sending a consent and discarding a session never overlap: a discard waits for a send
     * in flight and then sees its consent id, and a send waiting for a discard finds the
     * session gone. Not the file lock: a send calls [update] while it holds this one.
     */
    suspend fun <T> exclusive(block: suspend () -> T): T = sendLock.withLock { block() }

    private suspend fun readFile(name: String): SessionRecord? {
        val bytes = vault.read(name) ?: return null
        return try {
            CmsJson.json.decodeFromString(SessionRecord.serializer(), bytes.decodeToString())
        } catch (_: SerializationException) {
            null
        }
    }

    private suspend fun write(record: SessionRecord) {
        val json = CmsJson.json.encodeToString(SessionRecord.serializer(), record)
        vault.write(recordName(record.sessionId), json.encodeToByteArray())
    }

    private companion object {
        val lock = Mutex()
        val sendLock = Mutex()

        /** Ids are SDK-generated UUIDs or CMS ids; keep only safe file-name characters. */
        fun safe(id: String) = id.replace(Regex("[^A-Za-z0-9_-]"), "_")

        const val SESSIONS = "consent/sessions"

        fun recordName(sessionId: String) = "$SESSIONS/${safe(sessionId)}.json"

        fun indexName(consentId: String) = "consent/index/${safe(consentId)}"
    }
}
