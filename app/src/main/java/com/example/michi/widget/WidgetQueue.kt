// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.widget

import android.content.Context
import org.json.JSONArray

/**
 * The home-screen widget's own order of words, shared with nothing else in the app: the words answered "Again" in the app
 * come first, the latest on top; a word that has been shown goes to the bottom until it is failed again.
 */
object WidgetQueue {
    private const val FAILED = "queue_failed"   // to show first, the latest first
    private const val SHOWN = "queue_shown"     // already shown, the oldest first
    private const val MAX = 2_000

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("michi_widget", Context.MODE_PRIVATE)

    private fun read(context: Context, key: String): List<String>? = prefs(context).getString(key, null)?.let { text ->
        runCatching { JSONArray(text).let { a -> List(a.length()) { a.getString(it) } } }.getOrNull()
    }

    private fun write(context: Context, failed: List<String>, shown: List<String>) =
        prefs(context).edit().putString(FAILED, JSONArray(failed.take(MAX)).toString()).putString(SHOWN, JSONArray(shown.takeLast(MAX)).toString()).apply()

    /** The first time: the words the app already knows as failed, the latest first. */
    private fun failed(context: Context): List<String> = read(context, FAILED) ?: runCatching {
        JSONArray(context.applicationContext.getSharedPreferences("michi_cram_priority", Context.MODE_PRIVATE).getString("failed_ids", "[]"))
            .let { a -> List(a.length()) { a.getString(it) } }
    }.getOrDefault(emptyList())

    /** "Again" on a word, in the reviews or in cram. */
    @Synchronized
    fun again(context: Context, id: String) =
        write(context, listOf(id) + failed(context).filter { it != id }, read(context, SHOWN).orEmpty().filter { it != id })

    /** The next word among [eligible] (never [current] while there is another), which goes to the bottom. */
    @Synchronized
    fun next(context: Context, eligible: Set<String>, current: String?): String? {
        val failed = failed(context); val shown = read(context, SHOWN).orEmpty()
        val seen = shown.toHashSet()
        val id = failed.firstOrNull { it in eligible && it != current }
            ?: eligible.filter { it !in seen && it != current }.randomOrNull()
            ?: shown.firstOrNull { it in eligible && it != current }
            ?: current?.takeIf { it in eligible } ?: return null
        write(context, failed.filter { it != id }, shown.filter { it != id } + id)
        return id
    }
}
