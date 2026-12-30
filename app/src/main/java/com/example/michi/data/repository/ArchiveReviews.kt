// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context

/**
 * How many times each ghosted / mastered word has been looked back over. A word that leaves its list (unghosted or unmastered)
 * starts again from zero, and the least-reviewed words always come first.
 */
class ArchiveReviews(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("michi_archive_reviews", Context.MODE_PRIVATE)

    fun count(id: String): Int = prefs.getInt(id, 0)

    fun increment(id: String) { prefs.edit().putInt(id, count(id) + 1).apply() }

    fun set(id: String, value: Int) { if (value <= 0) reset(id) else prefs.edit().putInt(id, value).apply() }

    fun reset(id: String) { prefs.edit().remove(id).apply() }

    /** Forgets the words that are in no list any more (taken out some other way): they will count from zero if they come back. */
    fun prune(inLists: Set<String>) {
        val stale = prefs.all.keys.filter { it !in inLists }
        if (stale.isNotEmpty()) prefs.edit().apply { stale.forEach { remove(it) } }.apply()
    }

    /** The ids in the order to review them: fewest reviews first, then the oldest [archivedAt], in random order among equals. */
    fun order(ids: List<String>, archivedAt: (String) -> Long): List<String> {
        val dates = ids.associateWith(archivedAt)
        return ids.shuffled().sortedWith(compareBy({ count(it) }, { dates.getValue(it) }))
    }
}
