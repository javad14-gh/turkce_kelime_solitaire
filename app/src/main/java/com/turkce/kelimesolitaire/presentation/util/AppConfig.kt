package com.turkce.kelimesolitaire.presentation.util

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import com.turkce.kelimesolitaire.BuildConfig
import com.turkce.kelimesolitaire.presentation.ui.theme.getAppFontFamily
import java.util.Locale

/** Which store this build is for: billing, ads, prices. Fixed per flavor. */
object Market {
    val isIran: Boolean = BuildConfig.IRAN_MARKET
}

enum class Lang { FA, TR }

/** Step 1: both still follow the market. Step 2 will read the user's choice. */
object AppLanguage {
    private fun marketDefault() = if (Market.isIran) Lang.FA else Lang.TR

    @Suppress("UNUSED_PARAMETER")
    fun ui(context: Context): Lang = marketDefault()

    @Suppress("UNUSED_PARAMETER")
    fun words(context: Context): Lang = marketDefault()
}

/** Font for card and category words. */
@Composable
fun rememberWordFont(): FontFamily {
    val context = LocalContext.current
    val lang = AppLanguage.words(context)
    return remember(lang) { getAppFontFamily(lang == Lang.FA) }
}

/** Amount and currency follow the market, the text around them follows the UI language. */
fun marketPrice(toman: Int, lira: String, persianUi: Boolean): String {
    if (!Market.isIran) return lira
    val amount = String.format(Locale.US, "%,d", toman)
    return if (persianUi) "${LocaleHelper.toPersianDigits(amount)} تومان" else "$amount Tümen"
}
