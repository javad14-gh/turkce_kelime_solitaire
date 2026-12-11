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
import com.turkce.kelimesolitaire.presentation.util.LocaleHelper

@Composable
fun InsufficientCoinsDialog(
    cost: Int,
    coins: Int,
    forText: String,
    isPersian: Boolean,
    onWatchAd: () -> Unit,
    onOpenStore: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val font = rememberNunitoFont()
    val costText = LocaleHelper.formatNumber(cost, isPersian)
    val coinsText = LocaleHelper.formatNumber(coins, isPersian)

    PopupFrame(
        title = if (isPersian) "سکه کافی نیست" else "Yetersiz Altın",
        onDismiss = onDismiss,
        titleSize = if (isPersian) 26.sp else 24.sp
    ) {
        Text(
            text = if (isPersian)
                "$coinsText سکه دارید، برای $forText $costText سکه نیاز است. "
            else
                "$forText için $costText Altın gerekiyor, şu an $coinsText Altının var.",
            color = DarkMain,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = font,
            textAlign = TextAlign.Center,
            lineHeight = 22.sp
        )
        Spacer(modifier = Modifier.height(18.dp))
        MenuWideButton(
            text = if (isPersian) "تماشای ویدیو (+۵۰ سکه)" else "Video İzle",
            isPersian = isPersian,
            onClick = {
                GameSettingsManager.playButtonClickSound(context)
                onWatchAd()
            },
            icon = { MenuIcon(R.drawable.tv, "video") }
        )
        Spacer(modifier = Modifier.height(12.dp))
        MenuWideButton(
            text = if (isPersian) "خرید بسته‌های موجود" else "",
            isPersian = isPersian,
            onClick = {
                GameSettingsManager.playButtonClickSound(context)
                onOpenStore()
            },
            icon = { MenuIcon(R.drawable.buy, "store") }
        )
    }
}
