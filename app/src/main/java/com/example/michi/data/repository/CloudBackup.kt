// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.app.backup.BackupManager
import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * Backup to the user's Google account through Android's own backup service: the app keeps a copy of the Settings
 * backup (AppBackup) in files/cloud_backup.json, and the backup rules (res/xml) let Android save only that file.
 * After a reinstall or on a new phone Android puts the file back before the first launch, and the app offers to
 * restore it. No sign-in and no server: it works when the user has Google backup turned on in the phone's settings.
 *
 * A file whose date differs from the one this install last wrote came from a restore: it is "pending" until the
 * user answers, and is never overwritten before that.
 */
object CloudBackup {
    private const val FILE = "cloud_backup.json"
    private const val WRITTEN_KEY = "cloud_backup_written"

    private fun file(context: Context) = File(context.filesDir, FILE)
    // app_once is left out of every backup, so it always describes this install.
    private fun prefs(context: Context) = context.getSharedPreferences("app_once", Context.MODE_PRIVATE)

    /**
     * Quick check, cheap enough for app start: whether the saved copy's date (written near the start of the file)
     * differs from the one this install last wrote. Reads a few hundred bytes, not the whole backup.
     */
    fun hasPending(context: Context): Boolean {
        val f = file(context)
        if (!f.isFile) return false
        val head = runCatching { f.inputStream().use { String(it.readNBytesCompat(512)) } }.getOrNull() ?: return false
        val date = Regex("\"exportedAt\"\\s*:\\s*\"([^\"]+)\"").find(head)?.groupValues?.get(1) ?: return false
        return date != prefs(context).getString(WRITTEN_KEY, null)
    }

    private fun java.io.InputStream.readNBytesCompat(n: Int): ByteArray {
        val buf = ByteArray(n); var read = 0
        while (read < n) { val k = read(buf, read, n - read); if (k < 0) break; read += k }
        return buf.copyOf(read)
    }

    /** A backup put back by Android that the user has not answered yet, or null. */
    fun pending(context: Context): JSONObject? {
        if (!hasPending(context)) return null
        val f = file(context)
        val data = runCatching { JSONObject(f.readText()) }.getOrNull() ?: return null
        if (data.optInt("formatVersion") != AppBackup.FORMAT_VERSION) return null
        val date = data.optString("exportedAt")
        return data.takeIf { date.isNotBlank() && date != prefs(context).getString(WRITTEN_KEY, null) }
    }

    /** Refreshes the saved copy (call off the main thread). Does nothing while a restored backup awaits an answer. */
    fun save(context: Context, wordRepository: WordRepository, profileRepository: ProfileRepository) {
        if (!wordRepository.ready.value) return
        if (hasPending(context)) {
            if (pending(context) != null) return
            // Damaged, or made by another version: it can never be offered, and must not stop the backups for good. It is set aside.
            file(context).renameTo(File(context.filesDir, "cloud_backup_unreadable.json"))
        }
        // Not before the first-launch questions are answered: a restored backup then skips them, since it carries the answers.
        if (!context.getSharedPreferences("michi_tutorials", Context.MODE_PRIVATE).getBoolean("welcome_done", false)) return
        val data = AppBackup.export(context, wordRepository, profileRepository)
        val tmp = File(context.filesDir, "$FILE.tmp")
        tmp.writeText(data.toString())
        if (!tmp.renameTo(file(context))) { tmp.delete(); return }
        prefs(context).edit().putString(WRITTEN_KEY, data.optString("exportedAt")).commit()
        BackupManager(context).dataChanged()
    }

    /** The user chose to start fresh: the restored copy will be replaced by this install's own data. */
    fun decline(context: Context, backup: JSONObject) {
        prefs(context).edit().putString(WRITTEN_KEY, backup.optString("exportedAt")).commit()
    }

    /** Restores [backup] and restarts the app. */
    fun accept(context: Context, backup: JSONObject, wordRepository: WordRepository, profileRepository: ProfileRepository) {
        AppBackup.restore(context, backup, wordRepository, profileRepository)
        decline(context, backup)   // answered only once it is all back: if the restore fails, it is offered again
        AppBackup.restartApp(context)
    }
}
