package com.example.michi.ui.tutorial

import android.content.Context
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.example.michi.translate.Text
import kotlinx.coroutines.delay

/**
 * Tells once, ever, that a sentence can be held to see its analysis: to someone who has opened more than [AFTER] pages with
 * sentences and never held one. Kept with the tutorials' state, so it is part of the backup.
 */
object SentenceTip {
    private const val AFTER = 10
    private const val PAGES = "sentence_pages"
    private const val DONE = "sentence_hold_known"   // held one, or was told

    var pending by mutableStateOf(false)
        private set

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences("michi_tutorials", Context.MODE_PRIVATE)

    fun pageShown(context: Context) {
        val p = prefs(context)
        if (p.getBoolean(DONE, false)) return
        val pages = p.getInt(PAGES, 0) + 1
        p.edit().putInt(PAGES, pages).apply()
        if (pages > AFTER) { p.edit().putBoolean(DONE, true).apply(); pending = true }
    }

    /** A sentence was held: nothing to tell any more. */
    fun held(context: Context) {
        if (!prefs(context).getBoolean(DONE, false)) prefs(context).edit().putBoolean(DONE, true).apply()
    }

    fun close() { pending = false }
}

/** Put on a page with sentences: counts it once for each [key] (its lesson, word, story...). */
@Composable
fun SentencePage(key: Any?) {
    val context = LocalContext.current
    LaunchedEffect(key) { SentenceTip.pageShown(context) }
}

/** Same look and delay as the tip about unreviewed words (Learn): only its button closes it, and only after a second. */
@Composable
internal fun SentenceTipDialog() {
    var closable by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { delay(1_000); closable = true }
    AlertDialog(
        onDismissRequest = { },
        text = { Text("Remember: you can hold a sentence to see its analysis, with every word and how the sentence is built.") },
        confirmButton = { TextButton(onClick = SentenceTip::close, enabled = closable) { Text("Got it") } }
    )
}
