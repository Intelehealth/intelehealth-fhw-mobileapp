package org.intelehealth.cms.core.internal.store

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.intelehealth.cms.core.FileVault
import org.intelehealth.cms.core.internal.auth.KeystoreCipher
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException

/**
 * [FileVault] in noBackupFilesDir: never in cloud backups, removed with the app.
 * Each file is sealed whole with AES-256-GCM; writes go to a temp file first so a
 * crash never leaves a half-written file.
 */
internal class KeystoreFileVault(
    private val root: File,
    private val cipher: KeystoreCipher = KeystoreCipher(ALIAS),
) : FileVault {
    override suspend fun write(
        name: String,
        bytes: ByteArray,
    ): Unit =
        withContext(Dispatchers.IO) {
            val target = fileFor(name)
            target.parentFile?.mkdirs()
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeBytes(cipher.encrypt(bytes))
            if (!temp.renameTo(target)) {
                temp.delete()
                throw IOException("Could not store $name")
            }
        }

    override suspend fun read(name: String): ByteArray? =
        withContext(Dispatchers.IO) {
            val file = fileFor(name)
            if (!file.exists()) {
                null
            } else {
                try {
                    cipher.decrypt(file.readBytes())
                } catch (_: GeneralSecurityException) {
                    null
                }
            }
        }

    override suspend fun delete(name: String): Boolean = withContext(Dispatchers.IO) { fileFor(name).delete() }

    override suspend fun exists(name: String): Boolean = withContext(Dispatchers.IO) { fileFor(name).exists() }

    override suspend fun list(folder: String): List<String> =
        withContext(Dispatchers.IO) {
            fileFor(folder)
                .listFiles { file -> file.isFile && !file.name.endsWith(".tmp") }
                .orEmpty()
                .map { "$folder/${it.name}" }
        }

    private fun fileFor(name: String): File {
        require(SAFE_NAME.matches(name) && ".." !in name) { "Invalid vault name: $name" }
        return File(root, name)
    }

    private companion object {
        const val ALIAS = "org.intelehealth.cms.vault"
        val SAFE_NAME = Regex("^[A-Za-z0-9._-]+(/[A-Za-z0-9._-]+)*$")
    }
}
