package org.intelehealth.cms.core

import okio.ByteString.Companion.decodeBase64
import okio.ByteString.Companion.toByteString

/** Standard Base64, for attachments sent as content_base64 (works on API 24, unlike java.util.Base64). */
@InternalCmsApi
public fun ByteArray.toBase64(): String = toByteString().base64()

/** Null when [text] is not valid Base64. */
@InternalCmsApi
public fun base64ToBytes(text: String): ByteArray? = text.decodeBase64()?.toByteArray()
