package com.example.michi.sharing

import android.content.Context
import android.graphics.Bitmap

interface ShareCardManager {

    fun shareProfileCard(
        context: Context,
        bitmap: Bitmap
    )
}
