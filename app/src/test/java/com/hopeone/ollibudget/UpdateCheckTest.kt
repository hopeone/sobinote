package com.hopeone.ollibudget

import org.junit.Assert.*
import org.junit.Test

class UpdateCheckTest {
    @Test fun comparesNumericComponents() {
        assertTrue(newerRelease("v1.9", "v1.10"))
        assertTrue(newerRelease("1.10", "2.0"))
        assertTrue(newerRelease("2.0", "v2.0.1"))
        assertFalse(newerRelease("2.0", "2.0.0"))
        assertFalse(newerRelease("2.0", "1.99"))
        listOf("v2.1-beta", "", "2..1", "v2.x").forEach {
            assertTrue(runCatching { newerRelease("2.0", it) }.isFailure)
        }
    }

    @Test fun distinguishesApiFailures() {
        assertTrue(updateFailure(0).contains("비공개"))
        assertTrue(updateFailure(404).contains("릴리즈"))
        assertEquals(updateFailure(429), updateFailure(403, true))
        assertTrue(updateFailure(403).contains("접근"))
        assertTrue(updateFailure(500).contains("500"))
    }
}
