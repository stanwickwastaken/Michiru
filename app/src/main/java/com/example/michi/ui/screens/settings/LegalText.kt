// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.settings

// License wording, shown in English in every language: only the English text is binding, so it is never translated,
// neither from the bundled interface translations nor by the on-device translator. It is drawn with material3 Text
// (not the app's translating Text), and tools/ui_i18n/extract.py skips this file.

/** The FAQ answer about reusing the project. */
internal const val REUSE_ANSWER =
        "Michiru is free software under the GNU GPL v3. Borrow ideas, pieces of code or whole features (the story analysis, the kana practice, the loop editor...), or build your own app on top of it.\n\n" +
        "A few rules come with it (full text in Licenses and credits, at the end of this page):\n" +
        "• Anything you release that uses its code must also be under the GPL v3, with its source code public.\n" +
        "• Say that it is a modified version of Michiru, show \"Based on Michiru\" with the link to support me directly on your settings screen, keep the other credits, and don't present it as the original or as made by me.\n" +
        "• Your version needs a name and an icon of its own. You may keep the name Michiru and its icon only if every donation link in it leads to my Ko-fi, and the name says it's a fork, like \"Michiru (fork by ...)\".\n\n" +
        "Re-uploading the app with a few small changes to collect donations is not the spirit of it. If you improved something, send it my way and it will reach everyone.\n\n" +
        "Some of what the app ships with has its own rules, which still apply to your version:\n" +
        "• Pitch and speed in the music player use Signalsmith Stretch (MIT license: keep its copyright notice).\n" +
        "• On-device translation uses Google's ML Kit, under Google's own terms. Michiru's license allows combining it with ML Kit.\n" +
        "• The dictionary data comes from JMdict, JMnedict and KANJIDIC2 (CC BY-SA 4.0: credit the EDRDG and share it under the same license).\n" +
        "• The JLPT levels come from Jonathan Waller's JLPT Resources (CC BY 4.0, word list under CC BY-SA 4.0: keep the credit).\n" +
        "• The fonts are under the SIL Open Font License."

/** The plain-language summary at the top of the Licenses and credits screen. */
internal const val LICENSE_SUMMARY = "Michiru is free software under the GNU GPL v3. In short: you may reuse and change it, as long as your version stays under the GPL with its source code public, keeps these credits with the link to support the original author, and has its own name and icon (it may keep the name Michiru only if all its donation links lead to the original author). The exact terms are below."

/** Texts the FAQ shows untranslated. */
internal val LEGAL_TEXTS = setOf(REUSE_ANSWER)
