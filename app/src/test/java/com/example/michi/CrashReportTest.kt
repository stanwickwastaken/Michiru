// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import com.example.michi.data.repository.CrashReport
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Date

class CrashReportTest {
    @Test fun saysWhatHappenedAndWhere() {
        val text = CrashReport.describe("1.5 (8)", "writing", "main", IllegalStateException("outer", IndexOutOfBoundsException("Index: 3, Size: 1")), Date(0))
        for (part in listOf("Crash in Michiru 1.5 (8)", "Page: writing", "Thread: main", "Caused by: java.lang.IndexOutOfBoundsException: Index: 3, Size: 1", "CrashReportTest.kt"))
            assertTrue(part, part in text)
    }
}
