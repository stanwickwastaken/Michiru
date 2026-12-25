package com.example.michi.data.repository

import android.content.Context
import com.example.michi.data.model.UserProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import com.example.michi.data.model.ReviewRating
import java.time.LocalDate
import kotlin.math.roundToInt

class ProfileRepository(context: Context) {

    private val appContext = context.applicationContext
    private val prefs =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    private val firstLaunch = !prefs.contains(KEY_STARTED)
    private val _profile = MutableStateFlow(loadProfile())
    val profile: StateFlow<UserProfile> = _profile.asStateFlow()

    fun updateUsername(username: String) {
        update { it.copy(username = username) }
    }

    /** One of the suggested pictures, by its place in [SUGGESTED_PICTURES]. */
    fun setKoiImage(index: Int) {
        val bytes = koiBytes(index) ?: return
        setProfileImageBytes(bytes)
        avatarPrefs.edit().putInt("suggested", index).apply()
    }

    /** The user's own pictures used before. */
    val pictures = PictureHistory(appContext)

    private fun pictureBytes(): ByteArray? = _profile.value.profileImageUri
        ?.let { runCatching { File(java.net.URI(it)).readBytes() }.getOrNull() }?.takeIf { it.isNotEmpty() }

    /** The user's own picture in use, by its name in [pictures]; null when it is a suggested one or there is none. */
    fun pictureInUse(): String? {
        val own = if (hasOwnPicture()) pictureBytes() else null
        pictures.startWith(own)
        return own?.let(pictures::nameOf)
    }

    /** A new picture chosen and framed by the user. */
    fun chooseOwnPicture(bytes: ByteArray) {
        pictureInUse()   // the one being replaced is kept too, the first time
        if (pictures.saving) pictures.add(bytes)
        setProfileImageBytes(bytes)
    }

    fun usePreviousPicture(file: File) {
        val bytes = runCatching { file.readBytes() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return
        pictures.add(bytes)   // back to the top
        setProfileImageBytes(bytes)
    }

    /** True when changing the picture would lose it: it is the user's own and not among the previous ones. */
    fun wouldLosePicture(): Boolean {
        pictureInUse() ?: return false
        return pictureBytes()?.let { !pictures.contains(it) } ?: false
    }

    private fun koiBytes(index: Int): ByteArray? {
        val res = SUGGESTED_PICTURES.getOrNull(index) ?: return null
        val bitmap = android.graphics.BitmapFactory.decodeResource(appContext.resources, res) ?: return null
        return java.io.ByteArrayOutputStream().use { out ->
            bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 94, out); out.toByteArray()
        }
    }

    /** Which suggested picture is the profile picture: its place in the list, -1 for the user's own; absent = not known yet. */
    private val avatarPrefs get() = appContext.getSharedPreferences("michi_profile_avatar", android.content.Context.MODE_PRIVATE)

    /**
     * True when the profile picture is the user's own (not one of the suggested ones), so replacing it loses it.
     * A picture set before this was recorded is compared with the suggested ones.
     */
    fun hasOwnPicture(): Boolean {
        val uri = _profile.value.profileImageUri ?: return false
        val file = runCatching { File(java.net.URI(uri)) }.getOrNull()?.takeIf { it.isFile } ?: return false
        val known = avatarPrefs.getInt("suggested", Int.MIN_VALUE)
        if (known != Int.MIN_VALUE) return known < 0
        val current = runCatching { file.readBytes() }.getOrNull() ?: return true
        val suggested = SUGGESTED_PICTURES.indices.firstOrNull { koiBytes(it)?.contentEquals(current) == true }
        avatarPrefs.edit().putInt("suggested", suggested ?: -1).apply()
        return suggested == null
    }

    init {
        // The very first start: one of the two dressed-up koi at random until the user picks something else (never the ink drawing).
        if (firstLaunch && _profile.value.profileImageUri == null) {
            setKoiImage(kotlin.random.Random.nextInt(FIRST_START_PICTURES))
            save(_profile.value)
        }
    }

    fun setProfileImageBytes(bytes: ByteArray?) {
        avatarPrefs.edit().putInt("suggested", -1).apply()   // a koi marks itself just after (setKoiImage)
        val directory = File(appContext.filesDir, "profile_images")
        directory.mkdirs()
        val target = File(directory, "profile.jpg")
        if (bytes == null || bytes.isEmpty()) {
            target.delete()
            update { it.copy(profileImageUri = null) }
            return
        }
        runCatching {
            target.writeBytes(bytes)
            update { it.copy(profileImageUri = target.toURI().toString()) }
        }
    }

    fun resetAll() {
        File(appContext.filesDir, "profile_images/profile.jpg").delete()
        pictures.clear()
        avatarPrefs.edit().clear().apply()
        save(UserProfile(username = KoiNames.random()))
    }

    fun restoreBackup(username: String, level: Int, currentXp: Int, totalXp: Int) {
        // Levels follow the lifetime total, so only totalXp matters (older backups too).
        val (newLevel, inLevel, needed) = XpRules.levelFromTotal(totalXp)
        val updated = _profile.value.copy(
            username = username.ifBlank { KoiNames.random() },
            level = newLevel,
            currentXp = inLevel,
            xpForNextLevel = needed,
            totalXp = totalXp.coerceAtLeast(0)
        )
        save(updated)
    }

    /** Result of an XP award, for small feedback in the UI. */
    data class XpGain(val xp: Int, val leveledUp: Boolean, val newRank: XpRules.Rank?)

    @Volatile var lastGain: XpGain? = null
        private set

    /** A review answer: rated XP, and the combo follows right/wrong. */
    fun recordReview(rating: ReviewRating = ReviewRating.GOOD): UserProfile =
        award(XpRules.reviewXp(rating), correct = rating != ReviewRating.AGAIN)

    /**
     * Give [baseXp] for a study action. [correct] = true continues the combo, false resets
     * it, null leaves it alone (actions that are not answers, like adding words).
     */
    fun award(baseXp: Int, correct: Boolean? = null): UserProfile {
        val today = LocalDate.now()
        val before = _profile.value
        val newDay = before.lastStudyDate != today
        val combo = when (correct) {
            true -> before.combo + 1
            false -> 0
            null -> before.combo
        }
        val gained = if (baseXp <= 0) 0 else (
            baseXp * XpRules.comboMultiplier(if (correct == true) before.combo else 0)
            ).roundToInt().coerceAtLeast(1)

        val total = before.totalXp + gained
        val (level, inLevel, needed) = XpRules.levelFromTotal(total)
        val oldRank = XpRules.rankFor(before.level)
        val newRank = XpRules.rankFor(level).takeIf { it != oldRank && level > before.level }

        val updated = before.copy(
            level = level,
            currentXp = inLevel,
            xpForNextLevel = needed,
            totalXp = total,
            totalDaysStudied = if (newDay) before.totalDaysStudied + 1 else before.totalDaysStudied,
            lastStudyDate = today,
            combo = combo
        )
        lastGain = XpGain(gained, level > before.level, newRank)
        save(updated)
        return updated
    }

    /** Start of a session: the combo does not carry over between sessions. */
    fun resetCombo() {
        if (_profile.value.combo != 0) update { it.copy(combo = 0) }
    }

    fun restore(snapshot: UserProfile) {
        save(snapshot)
    }

    private fun update(transform: (UserProfile) -> UserProfile) {
        save(transform(_profile.value))
    }

    private fun save(profile: UserProfile) {
        _profile.value = profile

        prefs.edit()
            .putString(KEY_USERNAME, profile.username)
            .putString(KEY_IMAGE_URI, profile.profileImageUri)
            .putString(KEY_STARTED, profile.started.toString())
            .putInt(KEY_DAYS_STUDIED, profile.totalDaysStudied)
            .putInt(KEY_MASTERED_WORDS, profile.masteredWords)
            .putInt(KEY_LEVEL, profile.level)
            .putInt(KEY_CURRENT_XP, profile.currentXp)
            .putInt(KEY_TOTAL_XP, profile.totalXp)
            .putLong(KEY_CARD_BACKGROUND, profile.cardBackgroundColor)
            .putLong(KEY_CARD_TEXT, profile.cardTextColor)
            .putBoolean(KEY_CARD_DARK, profile.cardDarkMode)
            .putString(KEY_LAST_STUDY, profile.lastStudyDate?.toString())
            .putInt(KEY_COMBO, profile.combo)
            .putInt(KEY_XP_VERSION, XP_VERSION)
            .apply()
    }

    private fun loadProfile(): UserProfile {
        val started = prefs.getString(KEY_STARTED, null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
            ?: LocalDate.now()

        val lastStudyDate = prefs.getString(KEY_LAST_STUDY, null)
            ?.let { runCatching { LocalDate.parse(it) }.getOrNull() }

        val totalXp = prefs.getInt(KEY_TOTAL_XP, 0).coerceAtLeast(0)
        // Level is always derived from the lifetime total with the current curve; this
        // also migrates profiles made with the old flat 100-XP-per-level system.
        val (level, currentXp, xpForNextLevel) = XpRules.levelFromTotal(totalXp)

        return UserProfile(
            // A first launch (or a profile never named) gets a random koi name, kept from then on.
            username = prefs.getString(KEY_USERNAME, null)?.takeIf { it.isNotBlank() && it != "username" }
                ?: KoiNames.random().also { prefs.edit().putString(KEY_USERNAME, it).apply() },
            profileImageUri = prefs.getString(KEY_IMAGE_URI, null),
            started = started,
            totalDaysStudied = prefs.getInt(KEY_DAYS_STUDIED, 0),
            masteredWords = prefs.getInt(KEY_MASTERED_WORDS, 0),
            level = level,
            currentXp = currentXp,
            xpForNextLevel = xpForNextLevel,
            totalXp = totalXp,
            cardBackgroundColor = prefs.getLong(
                KEY_CARD_BACKGROUND,
                0xFFFFFFFFL
            ),
            cardTextColor = prefs.getLong(
                KEY_CARD_TEXT,
                0xFF2E3338L
            ),
            cardDarkMode = prefs.getBoolean(KEY_CARD_DARK, false),
            lastStudyDate = lastStudyDate,
            combo = 0
        )
    }

    companion object {
        /** Orange with a bowler hat, cream with a top hat, two koi drawn in ink. Add new ones at the end: the place is saved. */
        val SUGGESTED_PICTURES = listOf(com.example.michi.R.drawable.koi_profile_a, com.example.michi.R.drawable.koi_profile_b, com.example.michi.R.drawable.koi_profile_c)
        /** Only the first ones can be given at random on the first start. */
        private const val FIRST_START_PICTURES = 2
        private const val PREFS_NAME = "michi_profile"
        private const val KEY_USERNAME = "username"
        private const val KEY_IMAGE_URI = "profile_image_uri"
        private const val KEY_STARTED = "started"
        private const val KEY_DAYS_STUDIED = "days_studied"
        private const val KEY_MASTERED_WORDS = "mastered_words"
        private const val KEY_LEVEL = "level"
        private const val KEY_CURRENT_XP = "current_xp"
        private const val KEY_TOTAL_XP = "total_xp"
        private const val KEY_CARD_BACKGROUND = "card_background_color"
        private const val KEY_CARD_TEXT = "card_text_color"
        private const val KEY_CARD_DARK = "card_dark_mode"
        private const val KEY_LAST_STUDY = "last_study_date"
        private const val KEY_COMBO = "combo"
        private const val KEY_XP_VERSION = "xp_version"
        private const val XP_VERSION = 2
    }
}
