package org.intelehealth.cms.core.internal

import org.intelehealth.cms.core.CmsError
import org.intelehealth.cms.core.internal.network.ErrorMapper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ErrorMapperTest {
    private fun map(
        status: Int,
        body: String = "",
        headers: Map<String, String> = emptyMap(),
    ) = ErrorMapper.fromResponse(status, body, headers, nowMillis = 10_000L, fallbackLockSeconds = 900)

    @Test
    fun mapsEachStatusToItsError() {
        assertSame(CmsError.Unauthenticated, map(401))
        assertSame(CmsError.Forbidden, map(403))
        assertSame(CmsError.NotFound, map(404))
        assertSame(CmsError.AttachmentGone, map(410))
        assertSame(CmsError.AttachmentTooLarge, map(413))
        assertTrue(map(503) is CmsError.Server)
        assertTrue(map(418) is CmsError.Other)
    }

    @Test
    fun splitsValidationMessageIntoFieldProblems() {
        val error =
            map(400, """{"status":400,"error":"Bad Request","message":"user_id: is required; purpose_ids: empty"}""")
        val problems = (error as CmsError.Validation).problems
        assertEquals(listOf("user_id", "purpose_ids"), problems.map { it.field })
        assertEquals("is required", problems[0].developerMessage)
    }

    @Test
    fun keepsConflictCode() {
        assertEquals("DUPLICATE", (map(409, """{"error":"DUPLICATE"}""") as CmsError.Conflict).code)
    }

    @Test
    fun lockoutUsesRetryAfterThenFallback() {
        assertEquals(
            10_000L + 120_000L,
            (map(429, headers = mapOf("retry-after" to "120")) as CmsError.LockedOut).untilEpochMillis,
        )
        assertEquals(10_000L + 900_000L, (map(429) as CmsError.LockedOut).untilEpochMillis)
    }

    @Test
    fun ignoresBodiesThatAreNotTheErrorShape() {
        assertTrue((map(400, "<html>oops</html>") as CmsError.Validation).problems.isEmpty())
    }

    @Test
    fun storedFormRoundTrips() {
        val (key, status) = ErrorMapper.toStored(CmsError.Server(502))
        assertEquals(502, (ErrorMapper.fromStored(key, status) as CmsError.Server).status)
        assertSame(CmsError.Forbidden, ErrorMapper.fromStored("forbidden", null))
    }
}
