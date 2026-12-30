// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.data.repository

import android.content.Context
import org.json.JSONObject

/**
 * How a character sounds on top of the engine's voice: [pitch] as it is heard, [size] of the speaker (above 1 a small body and a
 * bright voice, below 1 a big one: the sound is played faster or slower and the speech synthesized slower or faster to match, so
 * the pace stays the same), and an [effect] of the app's own player.
 */
internal data class VoiceMask(val pitch: Float = 1f, val size: Float = 1f, val effect: String? = null)

/**
 * Which voice each character of a book gets. The characters of one gender are ranked by how much they say (assets/story_cast.json):
 * the first two have the two real voices of that gender, the next ones take them in turn with another pitch. The rank depends only
 * on the book, so a character sounds the same in every part of it.
 */
internal object VoiceCast {
    @Volatile private var books: JSONObject? = null

    private fun books(context: Context): JSONObject = books ?: synchronized(this) {
        books ?: runCatching {
            JSONObject(context.assets.open("story_cast.json").bufferedReader().use { it.readText() })
        }.getOrDefault(JSONObject()).also { books = it }
    }

    fun role(gender: String?): String = when (gender?.lowercase()) { "male" -> "male"; "female" -> "female"; else -> "unknown" }

    /** The character's place among those of the same gender in [book], the one who speaks most being 0. */
    fun rank(context: Context, book: String?, speaker: String?, gender: String?): Int {
        if (speaker.isNullOrBlank() || book.isNullOrBlank()) return 0
        val names = books(context).optJSONObject(book)?.optJSONArray(role(gender))
        for (i in 0 until (names?.length() ?: 0)) if (names!!.optString(i) == speaker) return i
        return Math.floorMod("$book|$speaker".hashCode(), 4)   // a story the user brought in
    }

    private val male = listOf(VoiceMask(1.00f, 0.97f), VoiceMask(0.88f, 0.88f), VoiceMask(1.18f, 1.10f), VoiceMask(0.76f, 0.80f),
        VoiceMask(1.38f, 1.24f), VoiceMask(0.95f, 0.93f, "muffled"), VoiceMask(1.08f, 1.04f, "radio"), VoiceMask(0.84f, 0.90f, "wobble"))
    private val female = listOf(VoiceMask(1.00f, 1.03f), VoiceMask(1.18f, 1.13f), VoiceMask(0.86f, 0.90f), VoiceMask(1.34f, 1.22f),
        VoiceMask(0.74f, 0.82f), VoiceMask(1.06f, 1.05f, "muffled"), VoiceMask(0.94f, 0.96f, "radio"), VoiceMask(1.12f, 1.08f, "wobble"))
    private val unknown = listOf(VoiceMask(1.30f, 1.20f), VoiceMask(0.72f, 0.80f), VoiceMask(1.48f, 1.32f), VoiceMask(0.92f, 0.90f, "radio"),
        VoiceMask(1.15f, 1.10f, "wobble"), VoiceMask(1.00f, 0.95f, "muffled"))

    private val young = Regex("""\b(child|boy|girl|kid|baby|little|chick|kitten|puppy|cub)\b""", RegexOption.IGNORE_CASE)
    private val aged = Regex("""\b(grandpa|grandma|grandfather|grandmother|old|elder|elderly|granny)\b""", RegexOption.IGNORE_CASE)

    /** The character's own colour. [ownVoices]: the genders already have different real voices, no need to imitate them. */
    fun mask(rank: Int, speaker: String?, gender: String?, ownVoices: Boolean): VoiceMask {
        val role = role(gender)
        val name = speaker.orEmpty()
        // Two children, or two grandparents, still differ a little from each other.
        val step = (rank % 3) * 0.07f
        var mask = when {
            young.containsMatchIn(name) -> VoiceMask(1.36f + step, 1.24f + step / 2)
            aged.containsMatchIn(name) -> if (role == "female") VoiceMask(0.90f - step, 0.93f - step / 2, "aged") else VoiceMask(0.80f - step, 0.86f - step / 2, "aged")
            else -> when (role) { "male" -> male; "female" -> female; else -> unknown }.let { it[rank % it.size] }
        }
        // One voice for everybody: men lower and women higher than the narrator.
        if (!ownVoices && role == "male") mask = mask.copy(pitch = mask.pitch * 0.82f, size = mask.size * 0.90f)
        if (!ownVoices && role == "female") mask = mask.copy(pitch = mask.pitch * 1.12f, size = mask.size * 1.06f)
        return mask
    }

    /** Without the effects: only what tells the third character of a gender from the first, who has the same real voice. */
    fun plainPitch(rank: Int): Float = when (rank) { 0, 1 -> 1f; 2 -> 1.14f; 3 -> 0.88f; 4 -> 1.24f; else -> 0.80f }

    /** [lead]'s voice for the first character, the other ones in turn for the next. */
    fun <T> voiceFor(rank: Int, lead: T?, all: List<T>): T? {
        val order = listOfNotNull(lead) + all.filter { it != lead }
        return if (order.isEmpty()) null else order[rank % order.size]
    }
}
