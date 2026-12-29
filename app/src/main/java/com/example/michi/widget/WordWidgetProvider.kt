package com.example.michi.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.view.View
import android.widget.RemoteViews
import com.example.michi.MainActivity
import com.example.michi.R
import java.io.File

/**
 * A small home-screen window to review a random word: tap it to reveal the meaning, tap again (or press Next) for another word.
 * It only reads the dictionary; it never changes your review progress.
 */
class WordWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { render(context, manager, it) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val edit = prefs(context).edit()
        ids.forEach { edit.remove("word_$it").remove("revealed_$it") }
        edit.apply()
    }

    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        when (intent.action) {
            ACTION_TAP -> if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                val p = prefs(context)
                if (p.getBoolean("revealed_$id", false) || !p.contains("word_$id")) pickNext(context, id)
                else p.edit().putBoolean("revealed_$id", true).apply()
                render(context, AppWidgetManager.getInstance(context), id)
            }
            ACTION_NEXT -> if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                pickNext(context, id)
                render(context, AppWidgetManager.getInstance(context), id)
            }
            else -> super.onReceive(context, intent)
        }
    }

    private class Entry(val id: String, val text: String, val reading: String, val meaning: String, val level: String)

    private fun prefs(context: Context) = context.getSharedPreferences("michi_widget", Context.MODE_PRIVATE)

    private fun openDictionary(context: Context): SQLiteDatabase? {
        val file = File(context.filesDir, "michi_words.db")
        if (!file.exists() || file.length() == 0L) return null
        return runCatching { SQLiteDatabase.openDatabase(file.absolutePath, null, SQLiteDatabase.OPEN_READONLY) }.getOrNull()
    }

    /** The next word: from your review list, in the widget's own order ([WidgetQueue]); without one, any N5–N1 word that is not ghosted. */
    private fun nextWord(context: Context, exclude: String?): Entry? {
        val db = openDictionary(context) ?: return null
        val mine = runCatching {
            db.rawQuery("SELECT id FROM words WHERE in_review = 1 AND raw_review_level != 'GHOSTED' AND kind IN ('vocab', 'kanji') " +
                "AND meaning_en IS NOT NULL AND meaning_en != ''", null).use { c -> buildSet { while (c.moveToNext()) add(c.getString(0)) } }
        }.getOrDefault(emptySet())
        WidgetQueue.next(context, mine, exclude)?.let { id -> db.close(); return load(context, id) }
        return db.use {
            fun query(where: String): Entry? = it.rawQuery(
                "SELECT id, text, reading, meaning_en, level FROM words WHERE kind = 'vocab' AND meaning_en IS NOT NULL AND meaning_en != '' " +
                    "AND raw_review_level != 'GHOSTED' AND $where ${if (exclude != null) "AND id != ?" else ""} ORDER BY RANDOM() LIMIT 1",
                if (exclude != null) arrayOf(exclude) else null
            ).use { c ->
                if (c.moveToFirst()) Entry(c.getString(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "") else null
            }
            runCatching { query("level IN ('N5','N4','N3','N2','N1')") }.getOrNull()
        }
    }

    private fun load(context: Context, id: String): Entry? {
        val db = openDictionary(context) ?: return null
        return runCatching { db.use {
            it.rawQuery("SELECT id, text, reading, meaning_en, level FROM words WHERE id = ?", arrayOf(id)).use { c ->
                if (c.moveToFirst()) Entry(c.getString(0), c.getString(1), c.getString(2) ?: "", c.getString(3) ?: "", c.getString(4) ?: "") else null
            }
        } }.getOrNull()
    }

    private fun pickNext(context: Context, widgetId: Int) {
        val p = prefs(context)
        val next = nextWord(context, p.getString("word_$widgetId", null))
        p.edit().apply {
            if (next != null) putString("word_$widgetId", next.id)
            putBoolean("revealed_$widgetId", false)
        }.apply()
    }

    private fun render(context: Context, manager: AppWidgetManager, widgetId: Int) {
        val p = prefs(context)
        if (!p.contains("word_$widgetId")) pickNext(context, widgetId)
        val entry = p.getString("word_$widgetId", null)?.let { load(context, it) }
        val revealed = p.getBoolean("revealed_$widgetId", false)
        val views = RemoteViews(context.packageName, R.layout.widget_word)
        if (entry == null) {
            views.setTextViewText(R.id.widget_word, "Michiru")
            views.setTextViewText(R.id.widget_reading, "")
            views.setTextViewText(R.id.widget_meaning, com.example.michi.translate.UiText.of("Open the app once so the words are ready."))
            views.setTextViewText(R.id.widget_hint, "")
            views.setOnClickPendingIntent(R.id.widget_card, PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
        } else {
            views.setTextViewText(R.id.widget_word, entry.text)
            // The kana reading, like the meaning, only shows once you tap.
            val showReading = revealed && entry.reading.isNotBlank() && entry.reading != entry.text
            views.setTextViewText(R.id.widget_reading, if (showReading) entry.reading else "")
            views.setViewVisibility(R.id.widget_reading, if (showReading) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.widget_meaning, if (revealed) com.example.michi.translate.MeaningText.of(entry.id, entry.meaning) else "")
            views.setViewVisibility(R.id.widget_meaning, if (revealed) View.VISIBLE else View.GONE)
            views.setTextViewText(R.id.widget_hint, com.example.michi.translate.UiText.of(if (revealed) "${entry.level} · tap: next" else "${entry.level} · tap to reveal"))
            views.setOnClickPendingIntent(R.id.widget_card, action(context, widgetId, ACTION_TAP))
        }
        manager.updateAppWidget(widgetId, views)
    }

    private fun action(context: Context, widgetId: Int, action: String): PendingIntent {
        val intent = Intent(context, WordWidgetProvider::class.java).setAction(action).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
        return PendingIntent.getBroadcast(context, widgetId * 2 + if (action == ACTION_NEXT) 1 else 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    companion object {
        private const val ACTION_TAP = "com.example.michi.widget.TAP"
        private const val ACTION_NEXT = "com.example.michi.widget.NEXT"
    }
}
