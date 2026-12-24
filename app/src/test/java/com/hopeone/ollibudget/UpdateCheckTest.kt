package com.hopeone.ollibudget

import org.junit.Assert.*
import org.junit.Test

class UpdateCheckTest {
    @Test fun onlyHigherVersionCodeTriggersUpdate() {
        assertTrue(newerRelease(11, 12))
        assertFalse(newerRelease(11, 11))
        assertFalse(newerRelease(12, 11))
        assertTrue(runCatching { newerRelease(11, 0) }.isFailure)
        assertEquals("https://github.com/hopeone/sobinote/releases/latest", RELEASE_PAGE)
    }
}
