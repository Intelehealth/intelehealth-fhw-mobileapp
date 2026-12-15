package org.intelehealth.cms.evidence.internal

import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.core.AuthState
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.EvidenceUploadStep
import org.intelehealth.cms.evidence.api.EvidenceState
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

class EvidenceUploadHandlerTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val store = EvidenceStore(deps.vault)
    private val handler = EvidenceUploadHandler(deps, store)
    private val uploadUrl = CmsFunction("evidence", "uploads", "upload_url")
    private val audio = byteArrayOf(1, 2, 3, 4)
    private val hash = Sha256(audio)

    private suspend fun stored(id: String = "e1") {
        store.create(
            EvidenceMeta(
                id = id,
                kind = "consent-audio",
                mimeType = "audio/wav",
                sha256Hex = hash.hex,
                sha256Base64 = hash.base64,
                sizeBytes = audio.size.toLong(),
                createdAtMillis = 0L,
                ticketId = "t1",
            ),
            audio,
        )
    }

    private fun step(id: String = "e1") =
        JsonObject(
            mapOf(
                EvidenceUploadStep.EVIDENCE_ID to JsonPrimitive(id),
                EvidenceUploadStep.OBJECT_KEY to JsonPrimitive("consent-audio-k"),
            ),
        )

    private fun signedUrl(url: String = "https://bucket.s3.ap-south-1.amazonaws.com/k?sig=1") =
        CmsResult.Success(
            JsonObject(
                mapOf(
                    "upload_url" to JsonPrimitive(url),
                    "headers" to JsonObject(mapOf("x-amz-acl" to JsonPrimitive("private"))),
                ),
            ),
        )

    @Test
    fun asksForAUrlThenPutsTheBytesWithTheChecksum() =
        runTest {
            stored()
            deps.client.answer(uploadUrl, signedUrl())

            assertTrue(handler.handle(step(), "t1") is CmsResult.Success)

            val ask =
                deps.client.calls
                    .single()
                    .body.jsonObject
            assertEquals("consent-audio-k", ask["object_key"]?.jsonPrimitive?.content)
            assertEquals(hash.base64, ask["checksum_sha256"]?.jsonPrimitive?.content)
            val put = deps.http.requests.single()
            assertEquals("PUT", put.method)
            assertArrayEquals(audio, put.body)
            assertEquals(hash.base64, put.headers["x-amz-checksum-sha256"])
            assertEquals("private", put.headers["x-amz-acl"])
            assertEquals(EvidenceState.UPLOADED, store.meta("e1")?.state)
        }

    @Test
    fun alreadyUploadedIsDoneWithoutCalls() =
        runTest {
            stored()
            store.update("e1") { it.uploaded = true }
            assertTrue(handler.handle(step(), "t1") is CmsResult.Success)
            assertTrue(deps.client.calls.isEmpty())
        }

    @Test
    fun linkedEvidenceIsDeletedRightAfterUpload() =
        runTest {
            stored()
            store.update("e1") { it.linked = true }
            deps.client.answer(uploadUrl, signedUrl())
            handler.handle(step(), "t1")
            assertEquals(setOf("evidence/e1.meta"), deps.vault.files.keys)
        }

    @Test
    fun networkAndExpiredUrlsAreRetried() =
        runTest {
            stored()
            deps.client.answer(uploadUrl, signedUrl())
            deps.http.fail(IOException("offline"))
            assertTrue((handler.handle(step(), "t1") as CmsResult.Failure).error.isRetryable)

            deps.client.answer(uploadUrl, signedUrl())
            deps.http.reply(403)
            assertTrue((handler.handle(step(), "t1") as CmsResult.Failure).error.isRetryable)
        }

    @Test
    fun aMissingOrGarbledUploadUrlIsRetried() =
        runTest {
            stored()
            deps.client.answer(uploadUrl, CmsResult.Success(JsonObject(emptyMap())))
            assertTrue((handler.handle(step(), "t1") as CmsResult.Failure).error.isRetryable)

            deps.client.answer(uploadUrl, CmsResult.Failure(CmsError.Other(200, CmsJson.UNPARSEABLE_RESPONSE)))
            assertTrue((handler.handle(step(), "t1") as CmsResult.Failure).error.isRetryable)
            assertTrue(deps.http.requests.isEmpty())
        }

    @Test
    fun badRequestFromS3IsNotRetried() =
        runTest {
            stored()
            deps.client.answer(uploadUrl, signedUrl())
            deps.http.reply(400)
            assertTrue(!(handler.handle(step(), "t1") as CmsResult.Failure).error.isRetryable)
        }

    @Test
    fun refusesWithoutGatewayMissingEvidenceOrAPlainHttpUrl() =
        runTest {
            assertTrue((handler.handle(step("gone"), "t1") as CmsResult.Failure).error is CmsError.PolicyViolation)

            stored()
            deps.auth.isGateway = false
            deps.auth.state.value = AuthState.SignedOut
            assertTrue((handler.handle(step(), "t1") as CmsResult.Failure).error is CmsError.PolicyViolation)

            deps.auth.isGateway = true
            deps.auth.state.value = AuthState.Delegated
            deps.client.answer(uploadUrl, signedUrl("http://insecure.example/k"))
            assertTrue((handler.handle(step(), "t1") as CmsResult.Failure).error is CmsError.Other)
            assertTrue(deps.http.requests.isEmpty())
        }

    @Test
    fun uploadUrlErrorsPassThrough() =
        runTest {
            stored()
            deps.client.answer(uploadUrl, CmsResult.Failure(CmsError.Forbidden))
            assertTrue((handler.handle(step(), "t1") as CmsResult.Failure).error is CmsError.Forbidden)
        }
}
