// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.database.sqlite.SQLiteDatabase

/**
 * Brings the dictionary of an existing installation up to date with the one bundled in a new version of the app.
 * The words, readings and meanings come from the bundled file; levels, due times and review counts stay the user's.
 */
internal object DictionaryUpdate {
    private const val UNTOUCHED =
        "srs = 0 AND in_review = 0 AND review_count = 0 AND raw_review_level = 'UNLEARNED' AND reading_level = 'UNLEARNED'"

    /** New words are added, changed ones corrected; words no longer bundled go, unless the user studied them. */
    private val WORDS = listOf(
        """
        INSERT OR REPLACE INTO main.words(id, sort_order, text, reading, kind, level, meaning_en, relevance,
            raw_review_level, reading_level, srs, review_timeout, in_review, review_count)
        SELECT n.id, n.sort_order, n.text, n.reading, n.kind, n.level, n.meaning_en, n.relevance,
            COALESCE(o.raw_review_level, 'UNLEARNED'), COALESCE(o.reading_level, 'UNLEARNED'), COALESCE(o.srs, 0),
            o.review_timeout, COALESCE(o.in_review, 0), COALESCE(o.review_count, 0)
        FROM bundled.words AS n LEFT JOIN main.words AS o ON o.id = n.id
        """,
        "DELETE FROM main.words WHERE $UNTOUCHED AND id NOT IN (SELECT id FROM bundled.words)"
    )

    /** The readings and meanings of studied words that are no longer bundled. */
    private val KEEP_READINGS = listOf(
        """
        CREATE TEMP TABLE kept_readings AS SELECT word_id, sort_order, reading FROM main.word_readings
        WHERE word_id IN (SELECT id FROM main.words) AND word_id NOT IN (SELECT id FROM bundled.words)
        """,
        """
        CREATE TEMP TABLE kept_meanings AS SELECT word_id, reading_order, sort_order, meaning FROM main.word_meanings
        WHERE word_id IN (SELECT id FROM main.words) AND word_id NOT IN (SELECT id FROM bundled.words)
        """
    )
    private val DROP_READINGS = listOf(
        "DROP TABLE IF EXISTS main.word_meanings",
        "DROP TABLE IF EXISTS main.word_readings"
    )
    private val FILL_READINGS = listOf(
        "INSERT INTO main.word_readings(word_id, sort_order, reading) SELECT word_id, sort_order, reading FROM bundled.word_readings",
        """
        INSERT INTO main.word_meanings(word_id, reading_order, sort_order, meaning)
        SELECT word_id, reading_order, sort_order, meaning FROM bundled.word_meanings
        """
    )
    private val RESTORE_READINGS = listOf(
        "INSERT INTO main.word_readings(word_id, sort_order, reading) SELECT word_id, sort_order, reading FROM kept_readings",
        """
        INSERT INTO main.word_meanings(word_id, reading_order, sort_order, meaning)
        SELECT word_id, reading_order, sort_order, meaning FROM kept_meanings
        """
    )

    /** The fingerprint of the bundled dictionary [db] was last updated from, or null. */
    fun fingerprint(db: SQLiteDatabase): String? {
        db.execSQL("CREATE TABLE IF NOT EXISTS metadata (key TEXT PRIMARY KEY, value TEXT NOT NULL)")
        return db.rawQuery("SELECT value FROM metadata WHERE key = 'bundle_fingerprint'", null)
            .use { if (it.moveToFirst()) it.getString(0) else null }
    }

    /** All or nothing: if anything fails, [db] stays exactly as it was. */
    fun run(db: SQLiteDatabase, bundledPath: String, fingerprint: String) {
        db.execSQL("ATTACH DATABASE ? AS bundled", arrayOf<Any>(bundledPath))
        try {
            db.beginTransaction()
            try {
                val hadReadings = db.rawQuery(
                    "SELECT COUNT(*) FROM main.sqlite_master WHERE type = 'table' AND name IN ('word_readings', 'word_meanings')", null
                ).use { it.moveToFirst() && it.getInt(0) == 2 }
                WORDS.forEach(db::execSQL)
                if (hadReadings) KEEP_READINGS.forEach(db::execSQL)
                DROP_READINGS.forEach(db::execSQL)
                // Recreated as the bundled file defines them: older versions had other constraints.
                listOf("word_readings", "word_meanings").forEach { table ->
                    db.execSQL(db.rawQuery("SELECT sql FROM bundled.sqlite_master WHERE type = 'table' AND name = ?", arrayOf(table))
                        .use { check(it.moveToFirst()) { "No $table in the bundled dictionary" }; it.getString(0) })
                }
                FILL_READINGS.forEach(db::execSQL)
                if (hadReadings) RESTORE_READINGS.forEach(db::execSQL)
                db.execSQL("INSERT OR REPLACE INTO metadata(key, value) VALUES ('bundle_fingerprint', ?)", arrayOf<Any>(fingerprint))
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        } finally {
            db.execSQL("DETACH DATABASE bundled")
        }
    }
}
