// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.util.Date
import java.util.Locale

/**
 * Notices that the app closed by an error. The report is written on the phone at that moment and nothing leaves the phone: at the
 * next start a box offers to put it into a feedback e-mail, which the user sends (or not). It holds the error, the app's version
 * and the page that was open: nothing the user wrote, and no phone model (the feedback page has its own switch for that).
 */
object CrashReport {
    private const val MAX_CHARS = 60_000

    /** The page on screen, for the report. */
    @Volatile var page: String? = null

    /** A report waits for the user's answer. */
    var pending by mutableStateOf(false)
        private set

    /** The user chose "Report": the feedback page opens with it. */
    var opening by mutableStateOf(false)
        private set

    // Not in the phone's backups: an error of the old phone means nothing on a new one.
    private fun file(context: Context) = File(context.noBackupFilesDir, "crash_report.txt")
    private fun seenFile(context: Context) = File(context.noBackupFilesDir, "crash_seen")

    /** First thing at the start of the app. The system's own handler still runs after ours: the app closes as usual. */
    fun install(context: Context) {
        val app = context.applicationContext ?: context
        val system = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // An error here must never hide the real one.
            runCatching { file(app).writeText(describe(version(app), page, thread.name, error, Date())) }
            system?.uncaughtException(thread, error)
        }
    }

    internal fun describe(version: String, page: String?, thread: String, error: Throwable, at: Date): String {
        val trace = StringWriter().also { error.printStackTrace(PrintWriter(it)) }.toString()
        return header("Crash", version, page, at) + "Thread: $thread\n\n" + trace.take(MAX_CHARS)
    }

    private fun header(kind: String, version: String, page: String?, at: Date) =
        "$kind in Michiru $version\nTime: ${java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss Z", Locale.ROOT).format(at)}\nPage: ${page ?: "starting"}\n"

    private fun version(context: Context): String = runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        "${info.versionName} (${androidx.core.content.pm.PackageInfoCompat.getLongVersionCode(info)})"
    }.getOrDefault("?")

    /** Reads files: off the main thread. */
    fun lookForOne(context: Context) {
        if (!file(context).isFile && Build.VERSION.SDK_INT >= 30) runCatching { fromSystem(context) }
        if (file(context).isFile) pending = true
    }

    /** Android 11 and later also remember what our handler cannot see: a crash in native code, and an app that stopped answering. */
    @androidx.annotation.RequiresApi(30)
    private fun fromSystem(context: Context) {
        val seen = seenFile(context)
        val last = seen.takeIf { it.isFile }?.readText()?.trim()?.toLongOrNull()
        val exits = (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getHistoricalProcessExitReasons(null, 0, 5)
        seen.writeText((exits.maxOfOrNull { it.timestamp } ?: System.currentTimeMillis()).toString())
        if (last == null) return   // the first time: what happened before is not reported
        val exit = exits.firstOrNull { it.timestamp > last && (it.reason == ApplicationExitInfo.REASON_CRASH_NATIVE || it.reason == ApplicationExitInfo.REASON_ANR) } ?: return
        val anr = exit.reason == ApplicationExitInfo.REASON_ANR
        // The trace of a native crash is a binary file: its description says what there is to say.
        val trace = if (anr) runCatching { exit.traceInputStream?.bufferedReader()?.use { r -> CharArray(MAX_CHARS).let { b -> val n = r.read(b); if (n > 0) String(b, 0, n) else "" } } }.getOrNull() else null
        file(context).writeText(header(if (anr) "App not responding" else "Native crash", version(context), "unknown", Date(exit.timestamp)) +
            "Reason: ${exit.description.orEmpty()}\n\n" + trace.orEmpty())
    }

    fun dismiss(context: Context) { pending = false; file(context).delete() }

    fun report() { pending = false; opening = true }

    /** For the feedback page, once: the report, moved to where the mail app may read it. Null when the page was opened by hand. */
    fun take(context: Context): File? {
        if (!opening) return null
        opening = false
        return runCatching {
            val target = File(File(context.cacheDir, "feedback_attachments").apply { mkdirs() }, "crash_report.txt")
            file(context).copyTo(target, overwrite = true)
            file(context).delete()
            target
        }.getOrNull()
    }
}
