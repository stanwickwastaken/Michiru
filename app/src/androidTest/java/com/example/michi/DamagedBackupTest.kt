// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.michi.data.repository.AppBackup
import com.example.michi.data.repository.CloudBackup
import com.example.michi.data.repository.LibraryRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** A damaged or edited backup must change nothing, or at least never make the app unable to start. Emulator only. */
@RunWith(AndroidJUnit4::class)
class DamagedBackupTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app get() = context.applicationContext as MichiApp
    private fun profile() = context.getSharedPreferences("michi_profile", Context.MODE_PRIVATE)
    private fun restore(data: JSONObject) = runCatching { AppBackup.restore(context, data, app.wordRepository, app.profileRepository) }

    @Test fun incompleteOrBrokenFilesChangeNothing() {
        runBlocking { app.wordRepository.ready.first { it } }
        profile().edit().putInt("total_xp", 1234).commit()
        val good = AppBackup.export(context, app.wordRepository, app.profileRepository)
        assertTrue(restore(JSONObject().put("formatVersion", 2)).isFailure)
        assertTrue(restore(JSONObject(good.toString()).put("japaneseFonts", JSONObject().put("a.ttf", "%%%not base64"))).isFailure)
        assertEquals(1234, profile().getInt("total_xp", 0))
    }

    @Test fun wrongTypesAreLeftOut() {
        runBlocking { app.wordRepository.ready.first { it } }
        val data = AppBackup.export(context, app.wordRepository, app.profileRepository)
        data.getJSONObject("preferences").getJSONObject("michi_profile").put("total_xp", JSONObject().put("type", "string").put("value", "x"))
        assertTrue(restore(data).isSuccess)
        assertEquals(0, profile().getInt("total_xp", 0))
    }

    @Test fun unreadableCloudCopyDoesNotStopBackups() {
        runBlocking { app.wordRepository.ready.first { it } }
        context.getSharedPreferences("michi_tutorials", Context.MODE_PRIVATE).edit().putBoolean("welcome_done", true).commit()
        val file = File(context.filesDir, "cloud_backup.json")
        file.writeText("{\"exportedAt\":\"2020-01-01T00:00:00Z\", broken")
        assertTrue(CloudBackup.hasPending(context))
        CloudBackup.save(context, app.wordRepository, app.profileRepository)
        assertFalse(CloudBackup.hasPending(context))
        assertEquals(2, JSONObject(file.readText()).getInt("formatVersion"))
    }

    @Test fun longImportsAreSplitWithoutLosingText() {
        val library = LibraryRepository(context)
        val before = library.userStories().size
        val text = "今日はとても良い天気です。".repeat(800)
        library.addUserStory("長い話", text)
        val parts = library.userStories().drop(before)
        assertTrue(parts.size > 1 && parts.all { it.text.length <= 3_000 })
        assertEquals(text, parts.joinToString("") { it.text })
        assertEquals(parts.size, parts.map { it.id }.toSet().size)
    }
}
