// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import java.io.File
import java.security.MessageDigest

/**
 * The profile pictures the user has used, the latest first, to go back to one quickly. Only their own pictures: the
 * suggested koi are always offered next to them. The files are in files/profile_images/history, the order in
 * "michi_picture_history" (both part of the save file).
 */
class PictureHistory(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val directory = File(context.applicationContext.filesDir, "profile_images/history")

    /** Whether newly chosen pictures are added. */
    var saving: Boolean
        get() = prefs.getBoolean("saving", true)
        set(value) = prefs.edit().putBoolean("saving", value).apply()

    fun files(): List<File> = names().map { File(directory, it) }.filter { it.isFile }

    private fun names(): List<String> = prefs.getString("order", null).orEmpty().split('\n').filter { it.isNotBlank() }
    private fun setNames(names: List<String>) = prefs.edit().putString("order", names.joinToString("\n")).apply()

    /** The same picture always has the same name, so it is never listed twice. */
    fun nameOf(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-1").digest(bytes).joinToString("") { "%02x".format(it) }.take(20) + ".jpg"

    fun contains(bytes: ByteArray): Boolean = File(directory, nameOf(bytes)).isFile && nameOf(bytes) in names()

    /** Puts a picture at the top; the oldest ones go beyond [MAX]. */
    @Synchronized
    fun add(bytes: ByteArray) {
        val name = nameOf(bytes)
        val stored = runCatching { directory.mkdirs(); File(directory, name).writeBytes(bytes) }.isSuccess
        if (!stored) return
        val order = listOf(name) + (names() - name)
        order.drop(MAX).forEach { File(directory, it).delete() }
        setNames(order.take(MAX))
    }

    @Synchronized
    fun remove(file: File) {
        setNames(names() - file.name)
        file.delete()
    }

    /** The picture in use when this list first appeared is its first entry. Once only: removing it must not bring it back. */
    fun startWith(current: ByteArray?) {
        if (prefs.getBoolean("started", false)) return
        prefs.edit().putBoolean("started", true).apply()
        if (current != null && saving) add(current)
    }

    fun clear() {
        directory.deleteRecursively()
        prefs.edit().clear().commit()
    }

    /** Only the files (restoring a save file): the order comes back with the preferences. */
    fun replaceFiles(pictures: Map<String, ByteArray>) {
        directory.deleteRecursively()
        directory.mkdirs()
        pictures.forEach { (name, bytes) -> if (NAME.matches(name)) File(directory, name).writeBytes(bytes) }
    }

    companion object {
        const val PREFS = "michi_picture_history"
        const val MAX = 20
        private val NAME = Regex("[0-9a-f]{20}\\.jpg")
    }
}
