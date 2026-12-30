// SPDX-License-Identifier: GPL-3.0-or-later
// Copyright (C) 2026 the author of Michiru (ko-fi.com/stanwickpadidly). Additional terms (GPLv3 section 7): app/src/main/assets/licenses/NOTICE.txt
package com.example.michi.ui.screens.settings

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.michi.data.repository.ProfileRepository
import com.example.michi.translate.Text
import com.example.michi.translate.TextButton
import com.example.michi.translate.UiText
import com.example.michi.ui.components.MichiSwitch
import com.example.michi.ui.theme.AppColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** The profile pictures used before, the latest first: tap one to use it again (it goes back to the top), the cross removes it. */
@Composable
internal fun PreviousPicturesDialog(repository: ProfileRepository, onDismiss: () -> Unit) {
    val history = repository.pictures
    var files by remember { mutableStateOf(history.files()) }
    var inUse by remember { mutableStateOf(repository.pictureInUse()) }
    var saving by remember { mutableStateOf(history.saving) }
    var removing by remember { mutableStateOf<File?>(null) }

    Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().background(AppColors.CardBackground, RoundedCornerShape(20.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("Previous pictures", color = AppColors.TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            if (files.isEmpty()) {
                Text("Nothing here yet.", color = AppColors.TextSecondary, fontSize = 14.sp)
            } else {
                val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.5f).dp
                Column(Modifier.heightIn(max = maxHeight).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    files.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            row.forEach { file ->
                                androidx.compose.runtime.key(file.name) {
                                    Picture(
                                        file, current = file.name == inUse, modifier = Modifier.weight(1f),
                                        onUse = { repository.usePreviousPicture(file); files = history.files(); inUse = repository.pictureInUse() },
                                        onRemove = { removing = file }
                                    )
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Keep my new pictures", color = AppColors.TextPrimary, fontSize = 15.sp)
                    Text("When off, the pictures you choose are no longer added here.", color = AppColors.TextSecondary, fontSize = 12.sp, lineHeight = 16.sp)
                }
                MichiSwitch(checked = saving, onCheckedChange = { saving = it; history.saving = it })
            }
            TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("Close") }
        }
    }

    removing?.let { file ->
        AlertDialog(
            onDismissRequest = { removing = null },
            text = { Text("Remove this picture from the list?") },
            confirmButton = { TextButton(onClick = { history.remove(file); files = history.files(); removing = null }) { Text("Remove") } },
            dismissButton = { TextButton(onClick = { removing = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun Picture(file: File, current: Boolean, modifier: Modifier, onUse: () -> Unit, onRemove: () -> Unit) {
    val image by produceState<ImageBitmap?>(null, file) {
        value = withContext(Dispatchers.IO) {
            BitmapFactory.decodeFile(file.path, BitmapFactory.Options().apply { inSampleSize = 2 })?.asImageBitmap()
        }
    }
    Box(modifier.aspectRatio(1f)) {
        Box(
            Modifier.fillMaxSize().padding(4.dp).clip(CircleShape).background(AppColors.ButtonBackground)
                .border(if (current) 3.dp else 1.dp, if (current) AppColors.Accent else AppColors.CardBorder, CircleShape)
                .clickable(onClick = onUse)
        ) {
            image?.let {
                Image(it, contentDescription = UiText.of("Profile picture"), contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize().padding(if (current) 3.dp else 1.dp).clip(CircleShape))
            }
        }
        Box(
            Modifier.align(Alignment.TopEnd).size(28.dp).clip(CircleShape).background(AppColors.CardBackground)
                .border(1.dp, AppColors.CardBorder, CircleShape).clickable(onClick = onRemove),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.Close, contentDescription = UiText.of("Remove"), tint = AppColors.TextSecondary, modifier = Modifier.size(16.dp))
        }
    }
}
