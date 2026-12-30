// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.kana

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView

/**
 * The romaji field of the kana games: a native [EditText], so that the keyboard can be left completely alone.
 * No suggestions, no password autofill; a finished answer is removed from the text in place,
 * which never restarts the keyboard (no new view, input type or focus change).
 *
 * [onText] receives the field's content after each change and returns true to empty it. While [locked] the text
 * cannot change. A new [clearKey] empties the field. [onDone] is the keyboard's action key.
 */
@Composable
internal fun KanaInputField(
    onText: (String) -> Boolean,
    modifier: Modifier = Modifier,
    clearKey: Any? = null,
    locked: Boolean = false,
    onDone: () -> Unit = {},
    hideKeyboard: Boolean = false,      // puts the keyboard away (answer shown); it comes back when false again
    style: EditText.() -> Unit = {}
) {
    val text by rememberUpdatedState(onText)
    val done by rememberUpdatedState(onDone)
    val host = LocalView.current
    // The keyboard goes away with the field (end of a game, leaving the screen).
    DisposableEffect(Unit) {
        onDispose { keyboard(host.context).hideSoftInputFromWindow(host.windowToken, 0) }
    }
    AndroidView(
        modifier = modifier,
        factory = { context ->
            KanaEditText(context).apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or
                    // A "filter" field, not a password one: a password type makes the keyboard offer saved passwords.
                    InputType.TYPE_TEXT_VARIATION_FILTER
                imeOptions = EditorInfo.IME_ACTION_DONE or
                    EditorInfo.IME_FLAG_NO_EXTRACT_UI
                if (Build.VERSION.SDK_INT >= 26) importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
                gravity = Gravity.CENTER
                setBackgroundColor(Color.TRANSPARENT)
                style()
                addTextChangedListener(object : TextWatcher {
                    override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                    override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                    override fun afterTextChanged(s: Editable) {
                        if (editing) return
                        val held = frozen
                        if (held != null) {
                            if (s.toString() != held) edit { s.replace(0, s.length, held) }
                        } else if (text(s.toString())) empty()
                    }
                })
                // Handled here so that the action key does not close the keyboard.
                setOnEditorActionListener { _, _, event ->
                    if (event == null || event.action == KeyEvent.ACTION_DOWN) done()
                    true
                }
                post {
                    requestFocus()
                    keyboard(context).showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
                }
            }
        },
        update = { view ->
            if (view.clearKey != clearKey) {
                view.clearKey = clearKey
                view.frozen = null
                view.empty()
            }
            view.frozen = if (locked) view.frozen ?: view.text.toString() else null
            if (view.keyboardHidden != hideKeyboard) {
                view.keyboardHidden = hideKeyboard
                if (hideKeyboard) keyboard(view.context).hideSoftInputFromWindow(view.windowToken, 0)
                else view.post { view.openKeyboard() }
            }
        }
    )
}

private fun keyboard(context: Context) = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

private class KanaEditText(context: Context) : EditText(context) {
    var editing = false
    var clearKey: Any? = null
    var frozen: String? = null
    var keyboardHidden = false
    private var openWhenFocused = false

    init {
        isSingleLine = true
    }

    /** Behind a dialog that is still closing, the keyboard can only open once this window has the focus again. */
    fun openKeyboard() {
        requestFocus()
        openWhenFocused = !hasWindowFocus()
        if (!openWhenFocused) keyboard(context).showSoftInput(this, InputMethodManager.SHOW_IMPLICIT)
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (hasWindowFocus && openWhenFocused && !keyboardHidden) post { openKeyboard() }
    }

    fun edit(change: () -> Unit) {
        editing = true
        change()
        editing = false
    }

    fun empty() = edit {
        val content = text ?: return@edit
        if (content.isEmpty()) return@edit
        BaseInputConnection.removeComposingSpans(content)
        content.clear()
        // Drops the word the keyboard still holds, so answers do not pile up in its suggestions.
        // The keyboard stays open: the view and its input type are unchanged.
        keyboard(context).restartInput(this)
    }
}
