package org.intelehealth.cms.evidence.internal

import okio.ByteString.Companion.toByteString

/** SHA-256 of [bytes]: hex for records, Base64 for the S3 x-amz-checksum-sha256 header. */
internal class Sha256(
    bytes: ByteArray,
) {
    private val digest = bytes.toByteString().sha256()

    val hex: String = digest.hex()
    val base64: String = digest.base64()
}
