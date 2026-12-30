// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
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
