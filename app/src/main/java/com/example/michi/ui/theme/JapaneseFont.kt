// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.util.Base64
import androidx.annotation.RequiresApi
import androidx.compose.material3.Typography
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.AndroidFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontLoadingStrategy
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import org.json.JSONObject
import java.io.File
import java.io.RandomAccessFile

/**
 * The font for Japanese text: the default one, one bundled in assets/fonts, or one the user imported.
 *
 * A typeface is built with Roboto first and the imported font as the first fallback: Latin letters and digits
 * keep coming from Roboto, and every character Roboto lacks (kana, kanji, Japanese punctuation) comes from the
 * chosen font, then from the system. So screens need no per-character work. Needs Android 10 (API 29).
 */
object JapaneseFont {
    private const val PREFS = "michi_japanese_font"
    private const val KEY = "selected"
    private const val BACKUP_LIMIT = 16L * 1024 * 1024

    /** A font shipped with the app (SIL Open Font License, licence texts next to the files). */
    class Bundled(val id: String, val label: String, file: String) {
        val path = "fonts/$file"
    }

    // An id has no .ttf / .otf ending, so it can never be the name of an imported file.
    val bundled = listOf(
        Bundled("bundled:zen-old-mincho", "Mincho (books, newspapers)", "ZenOldMincho-Regular.ttf"),
        Bundled("bundled:klee-one", "Textbook (school handwriting)", "KleeOne-Regular.ttf"),
        Bundled("bundled:yomogi", "Casual handwriting (notes)", "Yomogi-Regular.ttf"),
        Bundled("bundled:yuji-syuku", "Brush (signs, menus)", "YujiSyuku-Regular.ttf"),
        Bundled("bundled:dotgothic", "Pixel (games)", "DotGothic16-Regular.ttf"),
        Bundled("bundled:reggae-one", "Manga and posters", "ReggaeOne-Regular.ttf")
    )

    val supported: Boolean get() = Build.VERSION.SDK_INT >= 29

    private var appContext: Context? = null

    /** Id of a bundled font or file name of an imported one; blank = the default font. */
    var selected by mutableStateOf("")
        private set

    /** File names of the imported fonts. */
    var installed by mutableStateOf<List<String>>(emptyList())
        private set

    private val families = HashMap<String, FontFamily>()
    private val typefaces = HashMap<String, Typeface>()

    private fun dir(context: Context) = File(context.filesDir, "japanese_fonts")

    fun load(context: Context) {
        val app = context.applicationContext
        appContext = app
        refresh(app)
        val saved = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, "").orEmpty()
        selected = if (saved in installed || bundled.any { it.id == saved }) saved else ""
    }

    private fun refresh(context: Context) {
        installed = dir(context).listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }.map { it.name }.sorted()
    }

    fun select(name: String) {
        selected = name
        appContext?.getSharedPreferences(PREFS, Context.MODE_PRIVATE)?.edit()?.putString(KEY, name)?.apply()
    }

    /** Copies the picked .ttf / .otf into the app and chooses it. Returns an error message, or null. */
    fun import(context: Context, uri: Uri): String? {
        if (Build.VERSION.SDK_INT < 29) return "Custom fonts need Android 10 or newer."
        val shown = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull() ?: uri.lastPathSegment.orEmpty()
        val name = shown.substringAfterLast('/').trim().trimStart('.')
        if (!name.endsWith(".ttf", true) && !name.endsWith(".otf", true)) return "Choose a .ttf or .otf file."
        val folder = dir(context).apply { mkdirs() }
        val temp = File(folder, ".importing")
        return try {
            requireNotNull(context.contentResolver.openInputStream(uri)).use { input -> temp.outputStream().use { input.copyTo(it) } }
            android.graphics.fonts.Font.Builder(temp).build()   // throws if it is not a font
            // Never over an existing file: a font already loaded under that name would stay on screen.
            var saved = name
            var n = 2
            while (File(folder, saved).exists()) saved = "${name.substringBeforeLast('.')} (${n++}).${name.substringAfterLast('.')}"
            check(temp.renameTo(File(folder, saved)))
            refresh(context)
            select(saved)
            null
        } catch (e: Exception) {
            "This file could not be read as a font."
        } finally {
            temp.delete()
        }
    }

    fun remove(context: Context, name: String) {
        if (selected == name) select("")
        File(dir(context), name).delete()
        forget(name)
        refresh(context)
    }

    fun removeAll(context: Context) {
        dir(context).deleteRecursively()
        families.clear()
        typefaces.clear()
        installed = emptyList()
        selected = ""
    }

    private fun forget(name: String) {
        families.keys.removeAll { it.startsWith("$name/") }
        typefaces.keys.removeAll { it.startsWith("$name/") }
    }

    /** For text styles: null when the default font is in use. Reading it recomposes on a change of font. */
    val family: FontFamily? get() = familyFor(selected, serif = false)

    /** For text that is drawn in the serif face. */
    val serif: FontFamily get() = familyFor(selected, serif = true) ?: FontFamily.Serif

    /** The same font for text drawn on a Canvas. */
    fun typeface(weight: Int = 400): Typeface {
        val name = selected
        val context = appContext
        if (Build.VERSION.SDK_INT >= 29 && name.isNotEmpty() && context != null) {
            build(context, name, weight, serif = false)?.let { return it }
        }
        return if (Build.VERSION.SDK_INT >= 28) Typeface.create(Typeface.DEFAULT, weight, false)
            else Typeface.create(Typeface.DEFAULT, if (weight >= 600) Typeface.BOLD else Typeface.NORMAL)
    }

    /** The family showing one bundled or imported font, whichever is chosen (used for the previews in Settings). */
    fun familyFor(name: String, serif: Boolean = false): FontFamily? {
        if (Build.VERSION.SDK_INT < 29 || name.isEmpty()) return null
        return families.getOrPut("$name/$serif") {
            FontFamily((1..9).map { FallbackFont(name, FontWeight(it * 100), serif) })
        }
    }

    @RequiresApi(29)
    private fun build(context: Context, name: String, weight: Int, serif: Boolean): Typeface? =
        typefaces["$name/$serif/$weight"] ?: runCatching {
            val shipped = bundled.firstOrNull { it.id == name }
            val baseFile = listOf(if (serif) "NotoSerif-Regular.ttf" else "Roboto-Regular.ttf", "DroidSans.ttf")
                .map { File("/system/fonts", it) }.first { it.isFile }
            fun font(file: File): android.graphics.fonts.Font {
                val builder = android.graphics.fonts.Font.Builder(file)
                // A variable font is set to the wanted weight; a static one keeps its own and is emboldened by Android.
                if (isVariable(file)) builder.setFontVariationSettings("'wght' $weight").setWeight(weight)
                return builder.build()
            }
            fun familyOf(file: File) = android.graphics.fonts.FontFamily.Builder(font(file)).build()
            Typeface.CustomFallbackBuilder(familyOf(baseFile))
                .addCustomFallback(
                    if (shipped == null) familyOf(File(dir(context), name))
                    else android.graphics.fonts.FontFamily.Builder(
                        android.graphics.fonts.Font.Builder(context.assets, shipped.path).build()
                    ).build()
                )
                .setStyle(android.graphics.fonts.FontStyle(weight, android.graphics.fonts.FontStyle.FONT_SLANT_UPRIGHT))
                .setSystemFallback(if (serif) "serif" else "sans-serif")
                .build()
        }.getOrNull()?.also { typefaces["$name/$serif/$weight"] = it }

    /** A variable font has an "fvar" table in its table directory. */
    private fun isVariable(file: File): Boolean = runCatching {
        RandomAccessFile(file, "r").use { f ->
            f.seek(4)
            val tables = f.readUnsignedShort()
            (0 until tables).any { f.seek(12L + it * 16); f.readInt() == 0x66766172 }
        }
    }.getOrDefault(false)

    @OptIn(ExperimentalTextApi::class)
    private class FallbackFont(val name: String, override val weight: FontWeight, val serif: Boolean) :
        AndroidFont(FontLoadingStrategy.Blocking, Loader, FontVariation.Settings()) {
        override val style: FontStyle = FontStyle.Normal
        override fun equals(other: Any?) = other is FallbackFont && other.name == name && other.weight == weight && other.serif == serif
        override fun hashCode() = (name.hashCode() * 31 + weight.weight) * 31 + serif.hashCode()

        private object Loader : TypefaceLoader {
            override fun loadBlocking(context: Context, font: AndroidFont): Typeface? {
                val f = font as FallbackFont
                return if (Build.VERSION.SDK_INT >= 29) build(context, f.name, f.weight.weight, f.serif) ?: Typeface.DEFAULT else null
            }

            override suspend fun awaitLoad(context: Context, font: AndroidFont): Typeface? = loadBlocking(context, font)
        }
    }

    /** Font files for the backup, the chosen one first, as long as they stay reasonably small in total. */
    fun exportFiles(context: Context): JSONObject {
        val out = JSONObject()
        var total = 0L
        // Read from the folder, not the in-memory list, so nothing is missed whenever the backup is made.
        dir(context).listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }.map { it.name }.sortedBy { it != selected }.forEach { name ->
            val file = File(dir(context), name)
            if (total + file.length() <= BACKUP_LIMIT) {
                out.put(name, Base64.encodeToString(file.readBytes(), Base64.NO_WRAP))
                total += file.length()
            }
        }
        return out
    }

    /** Writes the fonts of a backup next to the ones already here. */
    fun restoreFiles(context: Context, fonts: JSONObject) {
        val folder = dir(context).apply { mkdirs() }
        fonts.keys().forEach { key ->
            val name = File(key).name.trimStart('.')
            if (name.isNotEmpty()) File(folder, name).writeBytes(Base64.decode(fonts.getString(key), Base64.DEFAULT))
        }
    }
}

/** Every Material text style, in the Japanese font. */
fun Typography.withFamily(family: FontFamily): Typography = copy(
    displayLarge = displayLarge.copy(fontFamily = family), displayMedium = displayMedium.copy(fontFamily = family),
    displaySmall = displaySmall.copy(fontFamily = family), headlineLarge = headlineLarge.copy(fontFamily = family),
    headlineMedium = headlineMedium.copy(fontFamily = family), headlineSmall = headlineSmall.copy(fontFamily = family),
    titleLarge = titleLarge.copy(fontFamily = family), titleMedium = titleMedium.copy(fontFamily = family),
    titleSmall = titleSmall.copy(fontFamily = family), bodyLarge = bodyLarge.copy(fontFamily = family),
    bodyMedium = bodyMedium.copy(fontFamily = family), bodySmall = bodySmall.copy(fontFamily = family),
    labelLarge = labelLarge.copy(fontFamily = family), labelMedium = labelMedium.copy(fontFamily = family),
    labelSmall = labelSmall.copy(fontFamily = family)
)
