// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.michi.data.repository.AppBackup
import com.example.michi.data.repository.ExpressionRepository
import com.example.michi.data.repository.LibraryRepository
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.data.repository.Stats
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Save to file, wipe as an uninstall would, load: everything the user has must be the same. Erases the app's data. */
@RunWith(AndroidJUnit4::class)
class BackupRoundTripTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val app get() = context.applicationContext as MichiApp

    private fun prefsNames() = File(context.applicationInfo.dataDir, "shared_prefs").listFiles().orEmpty()
        .map { it.name.removeSuffix(".xml") }.sorted()

    /** Everything the user would see again: settings files, word progress, profile, picture, fonts. */
    private fun snapshot(): Map<String, String> {
        val out = sortedMapOf<String, String>()
        val caches = setOf("michi_story_cache", "michi_dashboard_cache", "michi_dictionary_migration", "michi_widget", "settings_layout_cache")
        prefsNames().filter { it.startsWith("michi_") && it !in caches }.forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.forEach { (k, v) ->
                if (name == "michi_usage_time" && k == "session_started_elapsed") return@forEach
                out["$name/$k"] = v.toString()
            }
        }
        val progress = app.wordRepository.exportProgress()
        for (i in 0 until progress.length()) progress.getJSONObject(i).let { out["word/" + it.getString("id")] = it.toString() }
        val profile = ProfileRepository(context.applicationContext).profile.value
        out["profile"] = profile.copy(combo = 0).toString()
        out["picture"] = File(context.filesDir, "profile_images/profile.jpg").takeIf { it.isFile }?.readBytes()?.contentHashCode().toString()
        out["startDay"] = Stats.startDay().toString()
        File(context.filesDir, "japanese_fonts").listFiles().orEmpty().forEach { out["font/" + it.name] = it.readBytes().contentHashCode().toString() }
        out["musicHint"] = context.getSharedPreferences("app_once", Context.MODE_PRIVATE).getBoolean("music_hold_hint", false).toString()
        return out
    }

    private fun wipe() {
        app.wordRepository.clearAllProgress()
        prefsNames().forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
        File(context.filesDir, "profile_images").deleteRecursively()
    }

    // Two steps, with the app uninstalled and installed again in between (see tools/test_backup.sh).
    @Test
    fun step1Save() = runBlocking {
        val words = app.wordRepository
        words.ready.first { it }
        wipe()
        fun prefs(name: String) = context.getSharedPreferences(name, Context.MODE_PRIVATE)

        // Words: in review, mastered, ghosted, and one saved from a sentence.
        val ids = words.words.value.filter { it.jlptLevel != null }.take(5).map { it.id }
        words.setSrs(ids[0], 3); words.markAsMastered(ids[1]); words.toggleGhosted(ids[2]); words.setSrs(ids[3], 7)
        words.addContextEntryToReview("writing_test", "新宿", "しんじゅく", "Shinjuku")
        // Profile: name, colours, XP, own picture, a start date long ago.
        prefs("michi_profile").edit().putString("started", "2026-10-01").commit()
        val profile = ProfileRepository(context.applicationContext)
        profile.updateUsername("Tester"); profile.setCardBackgroundColor(0xFF112233L); profile.setCardDarkMode(true)
        profile.award(500, correct = true)
        profile.setProfileImageBytes(ByteArray(2048) { (it % 251).toByte() })
        Stats.learned(3); Stats.reviewed()
        // Grammar, expressions, stories, writing practice, music and a spread of settings of each type.
        app.grammarRepository.setSrs(app.grammarRepository.points[0].id, 4)
        ExpressionRepository(context.applicationContext).let { it.setSrs(it.lessons[0].id, 2) }
        LibraryRepository(context.applicationContext).addUserStory("My story", "今日はいい天気です。")
        prefs("michi_review_settings").edit().putInt("test_review_limit", 80).putBoolean("live_kana_input", false).commit()
        prefs("michi_grammar").edit().putBoolean("lesson_furigana", true).commit()
        prefs("michi_story_progress").edit().putStringSet("test_read", setOf("a", "b")).commit()
        prefs("michi_music").edit().putString("selected_uri", "content://media/external/audio/media/42").putFloat("test_volume", 0.4f).commit()
        prefs("michi_sentence_practice").edit().putString("saved", "[{\"ja\":\"私は学生です。\",\"en\":\"I am a student.\",\"seen\":2,\"good\":1}]").commit()
        prefs("michi_language").edit().putString("target", "fr").commit()
        prefs("michi_tutorials").edit().putBoolean("welcome_done", true).commit()
        prefs("michi_stats").edit().putString("h2026110509", "60000,1,2").commit()
        prefs("app_once").edit().putBoolean("music_hold_hint", true).commit()

        File(context.filesDir, "japanese_fonts").mkdirs()
        val font = context.assets.list("fonts")!!.first()
        context.assets.open("fonts/$font").use { input -> File(context.filesDir, "japanese_fonts/mine.ttf").outputStream().use { input.copyTo(it) } }

        val before = snapshot()
        val file = AppBackup.export(context, words, ProfileRepository(context.applicationContext)).toString(2)
        File(context.filesDir, "test_backup.json").writeText(file)
        File(context.filesDir, "test_before.json").writeText(JSONObject(before as Map<*, *>).toString())
    }

    @Test
    fun step2LoadAfterReinstall() = runBlocking {
        val words = app.wordRepository
        words.ready.first { it }
        val file = File(context.filesDir, "test_backup.json").readText()
        val saved = JSONObject(File(context.filesDir, "test_before.json").readText())
        val before = saved.keys().asSequence().associateWith { saved.getString(it) }
        AppBackup.restore(context, JSONObject(file), words, ProfileRepository(context.applicationContext))
        val after = snapshot()
        // Values the fresh install creates by itself and the file does not carry would show here too.
        val differences = (before.keys + after.keys).sorted().filter { before[it] != after[it] }
            .map { "$it: before=${before[it]?.take(80)} after=${after[it]?.take(80)}" }
        android.util.Log.i("BackupTest", "compared ${before.size} values after reinstall")
        assertEquals("", differences.joinToString("\n"))
        assertEquals("2026-10-01", after["startDay"])
    }
}
