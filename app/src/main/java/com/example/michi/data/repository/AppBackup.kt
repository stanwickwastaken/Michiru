// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Full backup of everything the user can change in Michiru.
 *
 * - Every `michi_*` preferences file is saved whole, value by value with its type. That covers
 *   all settings (voice, effects, speed, reviews, stories, kana choices and best times, music
 *   track IDs with their start/end/fade/volume, schedules ...), the profile and XP, story
 *   progress, story-word review entries, cram order and the review clock, and also any setting added
 *   to the app later, with no change needed here.
 * - Word progress lives in the dictionary database and is saved by word ID.
 * - The profile picture is saved as an image.
 * - The profile pictures used before (at most 20) are saved as images too.
 * - Imported Japanese fonts are saved, the chosen one first, up to 16 MB in total.
 * Music files themselves are not saved, only their IDs and settings. Caches (story cache,
 * waveforms) are rebuilt by the app and are left out.
 */
object AppBackup {
    const val FORMAT_VERSION = 2
    private const val PREFIX = "michi_"
    // Device-specific runtime values that must not travel with a backup.
    private val skippedKeys = mapOf("michi_usage_time" to setOf("session_started_elapsed"))

    // Caches the app rebuilds by itself: large or tied to this phone.
    // (michi_widget remembers which word each home-screen widget shows: the widgets themselves are not part of a backup.)
    private val cachePrefs = setOf("michi_story_cache", "michi_dashboard_cache", "michi_dictionary_migration", "michi_widget")

    /** The profile is read before anything else at every start. */
    private val PROFILE_TYPES = mapOf(
        "username" to "string", "profile_image_uri" to "string", "started" to "string", "last_study_date" to "string",
        "days_studied" to "int", "mastered_words" to "int", "level" to "int", "current_xp" to "int", "total_xp" to "int",
        "combo" to "int", "xp_version" to "int", "card_background_color" to "long", "card_text_color" to "long", "card_dark_mode" to "boolean"
    )

    private fun typeOf(value: Any): String? = when (value) {
        is String -> "string"
        is Int -> "int"
        is Long -> "long"
        is Float -> "float"
        is Boolean -> "boolean"
        is Set<*> -> "stringSet"
        else -> null
    }

    private fun prefsDir(context: Context) = File(context.applicationInfo.dataDir, "shared_prefs")

    private fun ownPrefsNames(context: Context): List<String> =
        prefsDir(context).listFiles().orEmpty()
            .map { it.name.removeSuffix(".xml") }
            .filter { it.startsWith(PREFIX) && it !in cachePrefs }
            .sorted()

    fun export(context: Context, wordRepository: WordRepository, profileRepository: ProfileRepository): JSONObject {
        val profile = profileRepository.profile.value
        val preferences = JSONObject()
        ownPrefsNames(context).forEach { name ->
            val values = JSONObject()
            val skipped = skippedKeys[name].orEmpty()
            context.getSharedPreferences(name, Context.MODE_PRIVATE).all.toSortedMap().forEach { (key, value) ->
                if (key in skipped || value == null) return@forEach
                val (type, json) = when (value) {
                    is String -> "string" to value
                    is Int -> "int" to value
                    is Long -> "long" to value
                    is Float -> "float" to value.toDouble()
                    is Boolean -> "boolean" to value
                    is Set<*> -> "stringSet" to JSONArray(value.map { it.toString() })
                    else -> return@forEach
                }
                values.put(key, JSONObject().put("type", type).put("value", json))
            }
            preferences.put(name, values)
        }
        val imageBytes = profile.profileImageUri?.let { uri ->
            runCatching { File(android.net.Uri.parse(uri).path ?: return@let null).takeIf { it.isFile }?.readBytes() }.getOrNull()
        }
        return JSONObject().apply {
            put("formatVersion", FORMAT_VERSION)
            put("exportedAt", java.time.Instant.now().toString())
            // Summary fields, also read by the restore dialog.
            put("username", profile.username)
            put("level", profile.level)
            put("totalXp", profile.totalXp)
            put("profileImageBase64", imageBytes?.let { Base64.encodeToString(it, Base64.NO_WRAP) } ?: JSONObject.NULL)
            put("previousPictures", JSONObject().apply {
                profileRepository.pictures.files().forEach { put(it.name, Base64.encodeToString(it.readBytes(), Base64.NO_WRAP)) }
            })
            put("japaneseFonts", com.example.michi.ui.theme.JapaneseFont.exportFiles(context))
            put("learnedWords", wordRepository.exportProgress())
            // Kept in "app_once", which also holds things about this install only and so is not saved whole.
            put("musicHintSeen", context.getSharedPreferences("app_once", Context.MODE_PRIVATE).getBoolean("music_hold_hint", false))
            put("storyVoiceHintSeen", context.getSharedPreferences("app_once", Context.MODE_PRIVATE).getBoolean("story_voice_hold_hint", false))
            put("preferences", preferences)
        }
    }

    /**
     * Replace the current data with [data]. All `michi_*` preference files are replaced (files
     * missing from the backup are cleared), then words and the picture. The app must restart
     * afterwards so every screen and repository reloads.
     */
    fun restore(context: Context, data: JSONObject, wordRepository: WordRepository, profileRepository: ProfileRepository) {
        require(data.optInt("formatVersion") == FORMAT_VERSION) { "Unsupported backup format" }
        val image = if (data.isNull("profileImageBase64")) null
            else Base64.decode(data.getString("profileImageBase64"), Base64.DEFAULT)
        // The whole file is checked before anything is replaced: a damaged one must leave the current data as it is.
        val preferences = requireNotNull(data.optJSONObject("preferences")) { "The backup is incomplete" }
        val words = requireNotNull(data.optJSONArray("learnedWords")) { "The backup is incomplete" }
        val fonts = data.optJSONObject("japaneseFonts")
        fonts?.keys()?.forEach { Base64.decode(fonts.getString(it), Base64.DEFAULT) }
        val pictures = data.optJSONObject("previousPictures")?.let { saved ->
            saved.keys().asSequence().associateWith { Base64.decode(saved.getString(it), Base64.DEFAULT) }
        }
        // Writes the picture file (and a profile entry that the preferences below overwrite).
        profileRepository.setProfileImageBytes(image)

        wordRepository.importProgress(words, replaceExisting = true)

        fonts?.let { com.example.michi.ui.theme.JapaneseFont.restoreFiles(context, it) }
        pictures?.let(profileRepository.pictures::replaceFiles)

        val names = (ownPrefsNames(context) + preferences.keys().asSequence().toList())
            .filter { it.startsWith(PREFIX) && it !in cachePrefs }
            // A save file from before the previous pictures existed leaves the ones of this phone alone.
            .filter { pictures != null || it != PictureHistory.PREFS }
            .distinct()
        names.forEach { name ->
            val current = context.getSharedPreferences(name, Context.MODE_PRIVATE)
            val before = current.all
            val editor = current.edit().clear()
            val values = preferences.optJSONObject(name)
            values?.keys()?.forEach { key ->
                val entry = values.optJSONObject(key) ?: return@forEach
                // A value of the wrong type (edited file) would crash the app at every start when it is read.
                val expected = before[key]?.let(::typeOf) ?: PROFILE_TYPES[key].takeIf { name == "michi_profile" }
                if (expected != null && expected != entry.optString("type")) return@forEach
                when (entry.optString("type")) {
                    "string" -> editor.putString(key, entry.optString("value"))
                    "int" -> editor.putInt(key, entry.optInt("value"))
                    "long" -> editor.putLong(key, entry.optLong("value"))
                    "float" -> editor.putFloat(key, entry.optDouble("value").toFloat())
                    "boolean" -> editor.putBoolean(key, entry.optBoolean("value"))
                    "stringSet" -> {
                        val array = entry.optJSONArray("value") ?: JSONArray()
                        editor.putStringSet(key, (0 until array.length()).map { array.optString(it) }.toSet())
                    }
                }
            }
            // The saved path of the picture belongs to the app that made the backup (another app ID or phone): the
            // picture was just written to this app's own folder.
            if (name == "michi_profile") {
                val picture = File(context.filesDir, "profile_images/profile.jpg")
                if (image != null && picture.isFile) editor.putString("profile_image_uri", picture.toURI().toString()) else editor.remove("profile_image_uri")
            }
            editor.commit()
        }
        if (data.optBoolean("musicHintSeen")) context.getSharedPreferences("app_once", Context.MODE_PRIVATE).edit().putBoolean("music_hold_hint", true).commit()
        if (data.optBoolean("storyVoiceHintSeen")) context.getSharedPreferences("app_once", Context.MODE_PRIVATE).edit().putBoolean("story_voice_hold_hint", true).commit()
        // What the home screen remembers from before the restore is no longer true.
        context.getSharedPreferences("michi_dashboard_cache", Context.MODE_PRIVATE).edit().clear().commit()
    }

    /** "Clear all data": empties every preference file of the app, including ones added later. */
    fun clearPreferences(context: Context) {
        ownPrefsNames(context).forEach { context.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }
    }

    /** Relaunch the app so everything is read again from the restored data. */
    fun restartApp(context: Context) {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TASK)
        context.startActivity(intent)
        Runtime.getRuntime().exit(0)
    }
}
