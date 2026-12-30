// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.sharing

import android.content.Context
import android.graphics.Bitmap

interface ShareCardManager {

    fun shareProfileCard(
        context: Context,
        bitmap: Bitmap
    )
}
