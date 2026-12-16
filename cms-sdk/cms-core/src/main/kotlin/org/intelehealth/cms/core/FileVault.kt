package org.intelehealth.cms.core

/**
 * Encrypted files in app-private, no-backup storage (AES-256-GCM, key in the Android
 * Keystore). For consent audio, guardianship order photos and grievance attachments.
 * Names are relative paths such as "evidence/<id>.bin".
 */
@InternalCmsApi
public interface FileVault {
    public suspend fun write(
        name: String,
        bytes: ByteArray,
    )

    public suspend fun read(name: String): ByteArray?

    public suspend fun delete(name: String): Boolean

    public suspend fun exists(name: String): Boolean

    /** Names of the files directly in [folder] (e.g. "consent/sessions"), in no set order. */
    public suspend fun list(folder: String): List<String>
}
