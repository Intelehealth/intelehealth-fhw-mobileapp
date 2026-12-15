package org.intelehealth.cms.grievance.internal

import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.CmsFunction
import org.intelehealth.cms.core.CmsJson
import org.intelehealth.cms.core.CmsResult
import org.intelehealth.cms.core.PrincipalId
import org.intelehealth.cms.core.toBase64
import org.intelehealth.cms.grievance.api.Attachment
import org.intelehealth.cms.grievance.api.NewGrievance
import org.intelehealth.cms.jurisdiction.india.DpdpIndia
import org.intelehealth.cms.testing.TestCoreDependencies
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultGrievanceModuleTest {
    private val deps = TestCoreDependencies(DpdpIndia)
    private val grievances = DefaultGrievanceModule(deps)
    private val principal = PrincipalId("10045-6")

    private val submit = CmsFunction("grievance", "grievances", "submit_grievance")
    private val get = CmsFunction("grievance", "grievances", "get_grievance")
    private val list = CmsFunction("grievance", "grievances", "list_user_grievances")
    private val upload = CmsFunction("grievance", "attachments", "upload_grievance_attachment")
    private val download = CmsFunction("grievance", "attachments", "get_grievance_attachment")

    private fun json(text: String): CmsResult<JsonElement> = CmsResult.Success(CmsJson.json.parseToJsonElement(text))

    @Test
    fun submittingReturnsTheGrievanceId() =
        runTest {
            deps.client.answer(submit, json("""{"grievance_id": "G-7", "status": "OPEN"}"""))

            val grievance = NewGrievance("CONSENT", "Audio", "Not deleted")
            val ref = (grievances.submit(principal, grievance) as CmsResult.Success)

            assertEquals("G-7", ref.value.id)
            assertEquals("OPEN", ref.value.status)
        }

    @Test
    fun aGrievanceWithItsMessagesAndAttachments() =
        runTest {
            val response =
                """{"grievance": {"id": "G-7", "status": "IN_PROGRESS", "subject": "Audio",
                   "communications": [{"sender": "DPO", "message": "Looking into it"}],
                   "attachments": [{"id": "A-1", "file_name": "letter.pdf", "content_type": "application/pdf"}]}}"""
            deps.client.answer(get, json(response))

            val grievance = (grievances.grievance(principal, "G-7") as CmsResult.Success).value

            assertEquals("IN_PROGRESS", grievance.status)
            assertEquals("Looking into it", grievance.messages.single().text)
            assertEquals("letter.pdf", grievance.attachments.single().fileName)
        }

    @Test
    fun attachmentsAreSentAsBase64() =
        runTest {
            deps.client.answer(upload, json("""{"attachment_id": "A-2"}"""))
            val bytes = byteArrayOf(1, 2, 3)

            val id = grievances.attach(principal, "G-7", Attachment("scan.png", "IMAGE/PNG", bytes))

            assertEquals("A-2", (id as CmsResult.Success).value)
            val body =
                deps.client.calls
                    .single()
                    .body as JsonObject
            assertEquals(bytes.toBase64(), body["content_base64"]!!.jsonPrimitive.content)
            assertEquals("image/png", body["content_type"]!!.jsonPrimitive.content)
        }

    @Test
    fun aTypeThePackDoesNotAllowIsRefusedOnThePhone() =
        runTest {
            val exe = Attachment("a.exe", "application/x-msdownload", byteArrayOf(1))
            val result = grievances.attach(principal, "G-7", exe)

            assertTrue((result as CmsResult.Failure).error is CmsError.PolicyViolation)
            assertTrue(deps.client.calls.isEmpty())
        }

    @Test
    fun aFileOverTheLimitIsRefusedOnThePhone() =
        runTest {
            val tooBig = ByteArray((deps.config.value.maxAttachmentBytes + 1).toInt())

            val result = grievances.attach(principal, "G-7", Attachment("big.pdf", "application/pdf", tooBig))

            assertSame(CmsError.AttachmentTooLarge, (result as CmsResult.Failure).error)
            assertTrue(deps.client.calls.isEmpty())
        }

    @Test
    fun aDownloadedAttachmentIsDecoded() =
        runTest {
            val bytes = "hello".toByteArray()
            val response =
                """{"file_name": "a.txt", "content_type": "text/plain", "content_base64": "${bytes.toBase64()}"}"""
            deps.client.answer(download, json(response))

            val file = (grievances.attachment(principal, "G-7", "A-1") as CmsResult.Success).value

            assertArrayEquals(bytes, file.bytes)
        }

    @Test
    fun aDownloadOverTheLimitIsRefusedBeforeDecoding() =
        runTest {
            val tooBig = ByteArray((deps.config.value.maxAttachmentBytes + 3).toInt()).toBase64()
            val response = """{"file_name": "a.pdf", "content_type": "application/pdf", "content_base64": "$tooBig"}"""
            deps.client.answer(download, json(response))

            val result = grievances.attachment(principal, "G-7", "A-1")

            assertSame(CmsError.AttachmentTooLarge, (result as CmsResult.Failure).error)
        }

    @Test
    fun aDownloadOfATypeThePackDoesNotAllowIsRefused() =
        runTest {
            val response =
                """{"file_name": "a.exe", "content_type": "application/x-msdownload", "content_base64": "AQ=="}"""
            deps.client.answer(download, json(response))

            val result = grievances.attachment(principal, "G-7", "A-1")

            assertTrue(result is CmsResult.Failure)
        }

    @Test
    fun feedbackRatingMustBeOneToFive() =
        runTest {
            assertTrue(grievances.feedback(principal, "G-7", 6, null) is CmsResult.Failure)
            assertTrue(grievances.feedback(principal, "G-7", 5, "Thanks") is CmsResult.Success)
        }

    @Test
    fun theListIsCachedPerPrincipal() =
        runTest {
            deps.client.answer(list, json("""{"data": [{"id": "G-7", "status": "OPEN", "subject": "Audio"}]}"""))

            val first = grievances.grievances(principal).toList().single()

            assertEquals("Audio", (first as CmsResult.Success).value.single().subject)
            assertTrue(deps.cache.read("grievance.list", principal) != null)
        }
}
