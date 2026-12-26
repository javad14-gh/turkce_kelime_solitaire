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

/** UI language and word language, chosen by the user; default follows the market. */
object AppLanguage {
    private const val PREFS = "kelime_solitaire_prefs"
    private const val KEY_UI = "ui_language"
    private const val KEY_WORDS = "word_language"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun read(context: Context, key: String): Lang? {
        val name = prefs(context).getString(key, null)
        return Lang.values().find { it.name == name }
    }

    fun ui(context: Context): Lang = read(context, KEY_UI) ?: if (Market.isIran) Lang.FA else Lang.TR

    fun words(context: Context): Lang = read(context, KEY_WORDS) ?: ui(context)

    /** Only the international build asks on first launch. */
    fun needsChoice(context: Context): Boolean = !Market.isIran && read(context, KEY_UI) == null

    fun deviceGuess(): Lang = if (Locale.getDefault().language == "fa") Lang.FA else Lang.TR

    fun choose(context: Context, lang: Lang) {
        prefs(context).edit().putString(KEY_UI, lang.name).putString(KEY_WORDS, lang.name).apply()
    }

    fun setUi(context: Context, lang: Lang) {
        // pin the word language so that it does not follow the menu
        val words = words(context)
        prefs(context).edit().putString(KEY_UI, lang.name).putString(KEY_WORDS, words.name).apply()
    }

    fun hasSavedLevel(context: Context): Boolean =
        prefs(context).all.keys.any { it.startsWith("active_game_session_") }

    /** Saved levels hold words of the old language, so they are dropped. */
    fun setWords(context: Context, lang: Lang) {
        val editor = prefs(context).edit().putString(KEY_WORDS, lang.name)
        prefs(context).all.keys
            .filter { it.startsWith("active_game_session_") }
            .forEach { editor.remove(it) }
        editor.apply()
    }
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
