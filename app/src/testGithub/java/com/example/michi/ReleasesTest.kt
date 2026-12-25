package com.example.michi

import com.example.michi.update.Releases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReleasesTest {
    @Test fun versionsCompareByNumber() {
        assertTrue(Releases.compare("1.10", "1.9") > 0)
        assertTrue(Releases.compare("1.0.1", "1.0") > 0)
        assertEquals(0, Releases.compare("1.0", "1.0.0"))
    }
}
