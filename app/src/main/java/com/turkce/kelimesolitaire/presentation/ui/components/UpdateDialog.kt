package com.turkce.kelimesolitaire.presentation.ui.components

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turkce.kelimesolitaire.R
import com.turkce.kelimesolitaire.presentation.ui.theme.DarkMain
import com.turkce.kelimesolitaire.presentation.util.GameSettingsManager

@Composable
fun UpdateDialog(
    isPersian: Boolean,
    onUpdate: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val font = rememberNunitoFont()

    PopupFrame(
        title = if (isPersian) "نسخه‌ی جدید" else "Yeni Sürüm",
        onDismiss = onDismiss,
        titleSize = if (isPersian) 28.sp else 24.sp
    ) {
        Text(
            text = if (isPersian)
                "نسخه‌ی جدید بازی آماده است! برای دریافت بهبودها و رفع مشکلات، به‌روزرسانی کن."
            else
                "Oyunun yeni sürümü hazır! İyileştirmeler için güncelle.",
            color = DarkMain,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = font,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp
        )
        Spacer(modifier = Modifier.height(18.dp))
        MenuWideButton(
            text = if (isPersian) "به‌روزرسانی" else "Güncelle",
            isPersian = isPersian,
            onClick = {
                GameSettingsManager.playButtonClickSound(context)
                onUpdate()
            },
            icon = { MenuIcon(R.drawable.play, "update") }
        )
        Spacer(modifier = Modifier.height(12.dp))
        MenuWideButton(
            text = if (isPersian) "بعداً" else "Sonra",
            isPersian = isPersian,
            onClick = onDismiss,
            icon = { MenuIcon(R.drawable.undo, "later") }
        )
    }
}