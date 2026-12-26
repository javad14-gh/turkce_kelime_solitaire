package com.turkce.kelimesolitaire.presentation.ui.components

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turkce.kelimesolitaire.presentation.ui.theme.DarkMain
import com.turkce.kelimesolitaire.presentation.ui.theme.mainBg
import com.turkce.kelimesolitaire.presentation.util.AppLanguage
import com.turkce.kelimesolitaire.presentation.util.Lang

private fun Context.activity(): Activity? =
    generateSequence(this) { (it as? ContextWrapper)?.baseContext }
        .filterIsInstance<Activity>()
        .firstOrNull()

@Composable
private fun LanguageButton(lang: Lang, selected: Boolean, onClick: () -> Unit) {
    val colors = if (selected) listOf(Color(0xFF95FF0A), Color(0xFF61AA00))
    else listOf(Color(0xFFFFF6E6), Color(0xFFEADFC8))
    CandyButton(
        onClick = onClick,
        modifier = Modifier.width(118.dp).heightIn(min = 64.dp),
        face = Brush.verticalGradient(colors),
        corner = 18.dp,
        frame = 6.dp
    ) {
        OutlinedText(
            text = if (lang == Lang.FA) "فارسی" else "Türkçe",
            outlineColor = DarkMain,
            fontSize = 20.sp
        )
    }
}

@Composable
private fun LanguageRow(selected: Lang, onPick: (Lang) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        LanguageButton(Lang.TR, selected == Lang.TR) { onPick(Lang.TR) }
        LanguageButton(Lang.FA, selected == Lang.FA) { onPick(Lang.FA) }
    }
}

@Composable
private fun Label(text: String) {
    Text(
        text = text,
        color = DarkMain,
        fontSize = 15.sp,
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Spacer(Modifier.height(10.dp))
}

/** First launch, before anything else. */
@Composable
fun LanguageSelectScreen() {
    val context = LocalContext.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(mainBg)
            .clickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() }
            ) {},
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label("Dil seçin")
            Label("زبان را انتخاب کنید")
            LanguageRow(AppLanguage.deviceGuess()) {
                AppLanguage.choose(context, it)
                context.activity()?.recreate()
            }
        }
    }
}

/** Opened from the main menu settings. */
@Composable
fun LanguageDialog(isPersian: Boolean, onDismiss: () -> Unit) {
    val context = LocalContext.current
    var pendingWords by remember { mutableStateOf<Lang?>(null) }

    fun applyWords(lang: Lang) {
        AppLanguage.setWords(context, lang)
        context.activity()?.recreate()
    }

    PopupFrame(title = if (isPersian) "زبان" else "Dil", onDismiss = onDismiss) {
        Label(if (isPersian) "زبان منو" else "Menü dili")
        LanguageRow(AppLanguage.ui(context)) {
            if (it != AppLanguage.ui(context)) {
                AppLanguage.setUi(context, it)
                context.activity()?.recreate()
            }
        }
        Spacer(Modifier.height(18.dp))
        Label(if (isPersian) "زبان کلمات" else "Kelime dili")
        LanguageRow(pendingWords ?: AppLanguage.words(context)) {
            when {
                it == AppLanguage.words(context) -> pendingWords = null
                AppLanguage.hasSavedLevel(context) -> pendingWords = it
                else -> applyWords(it)
            }
        }
        pendingWords?.let { lang ->
            Spacer(Modifier.height(14.dp))
            Label(
                if (isPersian) "مرحله‌ی نیمه‌تمام پاک می‌شود."
                else "Yarım kalan seviye silinecek."
            )
            CandyButton(onClick = { applyWords(lang) }, modifier = Modifier.width(160.dp)) {
                OutlinedText(
                    text = if (isPersian) "تأیید" else "Onayla",
                    outlineColor = DarkMain,
                    fontSize = 18.sp
                )
            }
        }
    }
}
