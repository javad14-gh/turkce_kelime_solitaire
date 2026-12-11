package com.turkce.kelimesolitaire.presentation.util

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import com.turkce.kelimesolitaire.presentation.viewmodel.GameViewModel

object LocaleHelper {

    fun isPersian(context: Context): Boolean {
        return context.packageName.contains("persian", ignoreCase = true) ||
                (try {
                    val buildConfigClass = Class.forName("com.turkce.kelimesolitaire.BuildConfig")
                    val flavorField = buildConfigClass.getField("FLAVOR")
                    val flavor = flavorField.get(null) as? String
                    flavor == "bazaar" || flavor == "myket"
                } catch (e: Exception) {
                    false
                })
    }

    fun toPersianDigits(text: String): String =
        text.map { char ->
            when (char) {
                '0' -> '۰'
                '1' -> '۱'
                '2' -> '۲'
                '3' -> '۳'
                '4' -> '۴'
                '5' -> '۵'
                '6' -> '۶'
                '7' -> '۷'
                '8' -> '۸'
                '9' -> '۹'
                else -> char
            }
        }.joinToString("")

    fun formatNumber(number: Int, isPersian: Boolean): String =
        if (isPersian) toPersianDigits(number.toString()) else number.toString()

    fun formatNumber(text: String, isPersian: Boolean): String =
        if (isPersian) toPersianDigits(text) else text

    // Localized Strings
    fun playButton(isPersian: Boolean): String =
        if (isPersian) "شروع بازی" else "OYNA"

    fun levelTitle(level: Int, isPersian: Boolean): String =
        if (isPersian) "مرحله ${formatNumber(level, true)}" else "SEVİYE $level"

    fun difficulty(diff: String, isPersian: Boolean): String =
        if (!isPersian) diff else when (diff) {
            "Kolay" -> "آسان"
            "Orta" -> "متوسط"
            "Zor" -> "سخت"
            "CokZor" -> "خیلی سخت"
            else -> diff
        }

    fun remainingMovesTitle(isPersian: Boolean): String =
        if (isPersian) "حرکات باقی‌مانده" else "KALAN HAMLE"

    fun emptySlot(isPersian: Boolean): String =
        if (isPersian) "خالی" else "Boş"

    fun settingsTitle(isPersian: Boolean): String =
        if (isPersian) "تنظیمات" else "Ayarlar"

    fun privacyPolicy(isPersian: Boolean): String =
        if (isPersian) "حریم خصوصی" else "Gizlilik Politikası"

    fun storeTitle(isPersian: Boolean): String =
        if (isPersian) "فروشگاه" else "Mağaza"


    fun removeAdsTitle(isPersian: Boolean): String =
        if (isPersian) "حذف دائمی تبلیغات" else "REKLAMLARI KALDIR"

    fun restartHourlyPrompt(isPersian: Boolean): String =
        if (isPersian) "ریست رایگان ساعتی‌ات آماده‌ست! بعد از استفاده باید یک ساعت صبر کنی یا سکه بدی یا ویدیو ببینی."
        else "Saatlik ücretsiz yeniden başlatma hakkın hazır! Kullandıktan sonra 1 saat beklemen veya altın/video kullanman gerekir."

    fun restartNextFreeIn(time: String, isPersian: Boolean): String =
        if (isPersian) "ریست رایگان بعدی: ${formatNumber(time, true)}" else "Sonraki ücretsiz hak: $time"

    // Gameplay Dialogs
    fun outOfMovesTitle(isPersian: Boolean): String =
        if (isPersian) "فرصتی دوباره!\u200F" else "Hamleler Bitti!"

    fun outOfMovesPrompt(isPersian: Boolean): String =
        if (isPersian) "با دیدن ویدیو یا پرداخت سکه، ${formatNumber(GameViewModel.EXTRA_MOVES_FOR_COINS,true)} حرکت دریافت کنید."
        else "${GameViewModel.EXTRA_MOVES_COIN_COST} Altın harcayarak ${GameViewModel.EXTRA_MOVES_FOR_COINS} ek hamle almak ister misiniz?"
    fun giveUp(isPersian: Boolean): String =
        if (isPersian) "انصراف" else "Pes Et"

    fun mainMenu(isPersian: Boolean): String =
        if (isPersian) "منوی اصلی" else "Ana Menü"

    fun victoryTitle(isPersian: Boolean): String =
        if (isPersian) "عالی بود!\u200F" else "Tebrikler!"

    fun restartDialogTitle(isPersian: Boolean): String =
        if (isPersian) "شروع مجدد مرحله" else "Seviyeyi Yeniden Başlat"

    fun restartFreePrompt(isPersian: Boolean): String =
        if (isPersian) "استفاده از شروع مجدد برای بار اول در هر مرحله رایگان است."
        else "Her seviyede ilk yeniden başlatma ücretsizdir. Sonrakiler için altın ödemeniz veya video izlemeniz gerekir."

    fun restartFreeBtn(isPersian: Boolean): String =
        if (isPersian) "شروع مجدد" else "Yeniden Başlat"

    fun continueBtn(isPersian: Boolean): String =
        if (isPersian) "برگشت به بازی" else "Oyuna Devam Et"
    fun restartDialogPrompt(isPersian: Boolean): String =
        if (isPersian) "شروع مجدد اول رایگان بود! برای شروع دوباره این مرحله یکی از روش‌های زیر را انتخاب کنید:" else "İlk yeniden başlatma ücretsizdi! Bu seviyeyi tekrar başlatmak için bir yöntem seçin:"


    fun exitDialogTitle(isPersian: Boolean): String =
        if (isPersian) "خروج از مرحله" else "Seviyeden Çık"

    fun exitDialogPrompt(isPersian: Boolean): String =
        if (isPersian) "آیا می‌خواهید از این مرحله خارج شوید؟" else "Bu seviyeden çıkmak istiyor musunuz?"

    fun exitDialogDesc(isPersian: Boolean): String =
        if (isPersian) "پیشرفت کلی و سکه‌های شما ذخیره است." else "Genel ilerlemeniz ve altınlarınız kaydedilecektir."

    fun exitStayBtn(isPersian: Boolean): String =
        if (isPersian) "ادامه بازی" else "Devam Et"

    fun exitLeaveBtn(isPersian: Boolean): String =
        if (isPersian) "خروج" else "Çıkış"
}

@Composable
fun rememberAppFont(): FontFamily {
    val context = LocalContext.current
    val isPersian = remember(context) { LocaleHelper.isPersian(context) }
    return remember(isPersian) {
        com.turkce.kelimesolitaire.presentation.ui.theme.getAppFontFamily(isPersian)
    }
}
