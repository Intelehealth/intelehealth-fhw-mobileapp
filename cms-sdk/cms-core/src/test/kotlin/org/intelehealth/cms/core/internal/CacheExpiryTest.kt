package org.intelehealth.cms.core.internal

import org.intelehealth.cms.core.internal.store.expiryCutoff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CacheExpiryTest {
    private val day = 24L * 60 * 60 * 1000

    @Test
    fun noLimitMeansNothingExpires() {
        assertNull(expiryCutoff(nowMillis = 10 * day, maxAgeDays = null))
    }

    @Test
    fun entriesOlderThanTheLimitExpire() {
        assertEquals(3 * day, expiryCutoff(nowMillis = 10 * day, maxAgeDays = 7))
    }
}
