package org.intelehealth.cms.evidence.internal

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.FileVault
import org.intelehealth.cms.evidence.api.Evidence
import org.intelehealth.cms.evidence.api.EvidenceKind
import org.intelehealth.cms.evidence.api.EvidenceState

/** What the SDK keeps about one piece of evidence, sealed in the vault next to its file. */
@Suppress("LongParameterList") // one parameter per stored field
@Serializable
internal class EvidenceMeta(
    val id: String,
    val kind: String,
    val mimeType: String? = null,
    val sha256Hex: String? = null,
    val sha256Base64: String? = null,
    val sizeBytes: Long = 0,
    val durationMillis: Long? = null,
    val witnessName: String? = null,
    val createdAtMillis: Long,
    var objectKey: String? = null,
    var ticketId: String? = null,
    var uploaded: Boolean = false,
    var linked: Boolean = false,
) {
    val hasFile: Boolean get() = kind != EvidenceKind.WITNESSED_GESTURE.value

    val state: EvidenceState
        get() =
            when {
                linked && (uploaded || !hasFile) -> EvidenceState.RELEASED
                uploaded -> EvidenceState.UPLOADED
                ticketId != null -> EvidenceState.QUEUED
                else -> EvidenceState.STORED
            }

    /** What is kept once the evidence is uploaded and linked. */
    fun released(): EvidenceMeta =
        EvidenceMeta(
            id = id,
            kind = kind,
            createdAtMillis = createdAtMillis,
            uploaded = uploaded,
            linked = linked,
        )

    fun toEvidence(): Evidence =
        Evidence(
            id = id,
            kind = EvidenceKind(kind),
            state = state,
            mimeType = mimeType,
            sha256 = sha256Hex,
            sizeBytes = sizeBytes,
            durationMillis = durationMillis,
            witnessName = witnessName,
            objectKey = objectKey,
            createdAtMillis = createdAtMillis,
        )
}

/**
 * Evidence files and their metadata in the core [FileVault]. One process-wide lock, so
 * the module (UI side) and the upload step (sync worker) never overwrite each other.
 */
internal class EvidenceStore(
    private val vault: FileVault,
) {
    suspend fun create(
        meta: EvidenceMeta,
        data: ByteArray?,
    ) = lock.withLock {
        if (data != null) vault.write(dataName(meta.id), data)
        writeMeta(meta)
    }

    suspend fun meta(id: String): EvidenceMeta? = lock.withLock { readMeta(id) }

    /** Every stored item's metadata. */
    suspend fun all(): List<EvidenceMeta> =
        lock.withLock {
            vault
                .list(FOLDER)
                .filter { it.endsWith(META) }
                .mapNotNull { readMeta(it.removePrefix("$FOLDER/").removeSuffix(META)) }
        }

    suspend fun data(id: String): ByteArray? = vault.read(dataName(id))

    /**
     * Applies [change] to the stored metadata. Once released, the file is deleted and only a
     * marker is kept (id, kind, time, state): no witness name, object key (it holds the patient
     * UUID) or hash stays on the phone.
     */
    suspend fun update(
        id: String,
        change: (EvidenceMeta) -> Unit,
    ): EvidenceMeta? =
        lock.withLock {
            val meta = readMeta(id) ?: return@withLock null
            change(meta)
            val kept = if (meta.state == EvidenceState.RELEASED) meta.released() else meta
            if (kept !== meta) vault.delete(dataName(id))
            writeMeta(kept)
            kept
        }

    suspend fun delete(id: String) =
        lock.withLock {
            vault.delete(dataName(id))
            vault.delete(metaName(id))
        }

    private suspend fun readMeta(id: String): EvidenceMeta? {
        val bytes = vault.read(metaName(id)) ?: return null
        return try {
            CmsJson.json.decodeFromString(EvidenceMeta.serializer(), bytes.decodeToString())
        } catch (_: SerializationException) {
            null
        }
    }

    private suspend fun writeMeta(meta: EvidenceMeta) {
        vault.write(metaName(meta.id), CmsJson.json.encodeToString(EvidenceMeta.serializer(), meta).encodeToByteArray())
    }

    private companion object {
        val lock = Mutex()

        const val FOLDER = "evidence"
        const val META = ".meta"

        fun dataName(id: String) = "$FOLDER/$id.bin"

        fun metaName(id: String) = "$FOLDER/$id$META"
    }
}
