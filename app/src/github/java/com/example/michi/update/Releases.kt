// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.update

import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL

/** One published version: its number, what changed, its APK (or its page when no file is attached). */
data class Release(val version: String, val notes: String, val download: String, val date: String)

object Releases {
    const val PAGE = "https://github.com/stanwickwastaken/Michiru"
    private const val API = "https://api.github.com/repos/stanwickwastaken/Michiru/releases?per_page=50"

    /** The published releases, newest version first. Call off the main thread; throws when GitHub cannot be reached. */
    fun fetch(): List<Release> {
        val connection = URL(API).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 10_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "Michiru")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            return parse(connection.inputStream.bufferedReader().use { it.readText() })
        } finally {
            connection.disconnect()
        }
    }

    fun parse(json: String): List<Release> {
        val array = JSONArray(json)
        return (0 until array.length()).mapNotNull { i ->
            val release = array.getJSONObject(i)
            if (release.optBoolean("draft") || release.optBoolean("prerelease")) return@mapNotNull null
            val version = release.optString("tag_name").removePrefix("v").removePrefix("V")
            if (numbers(version).isEmpty()) return@mapNotNull null
            val assets = release.optJSONArray("assets") ?: JSONArray()
            val apk = (0 until assets.length()).map { assets.getJSONObject(it) }
                .firstOrNull { it.optString("name").endsWith(".apk", ignoreCase = true) }?.optString("browser_download_url")
            val link = apk?.takeIf { it.startsWith("https://github.com/") } ?: "$PAGE/releases"
            Release(version, readable(if (release.isNull("body")) "" else release.optString("body")), link,
                release.optString("published_at").take(10))
        }.sortedWith { a, b -> compare(b.version, a.version) }
    }

    private fun numbers(version: String): List<Int> =
        Regex("\\d+").findAll(version.substringBefore('-')).map { it.value.toIntOrNull() ?: 0 }.toList()

    /** Compares version numbers part by part: 1.10 comes after 1.9, and 1.0 equals 1.0.0. */
    fun compare(a: String, b: String): Int {
        val x = numbers(a)
        val y = numbers(b)
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    /** The release text without the Markdown marks. */
    private fun readable(markdown: String): String = markdown.replace("\r", "").lines().joinToString("\n") { line ->
        line.replace(Regex("^\\s*#{1,6}\\s*"), "").replace(Regex("^(\\s*)[-*]\\s+"), "$1•  ").replace("**", "").replace("`", "")
    }.trim()
}
