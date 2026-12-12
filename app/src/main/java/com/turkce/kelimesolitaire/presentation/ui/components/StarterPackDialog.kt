package com.turkce.kelimesolitaire.presentation.ui.components

import android.annotation.SuppressLint
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.turkce.kelimesolitaire.R
import com.turkce.kelimesolitaire.data.billing.MyketBillingConfig
import com.turkce.kelimesolitaire.presentation.ui.theme.DarkMain
import com.turkce.kelimesolitaire.presentation.ui.theme.PopupButtonBg
import com.turkce.kelimesolitaire.presentation.ui.theme.PopupTextSecondary
import com.turkce.kelimesolitaire.presentation.ui.theme.badgeColor
import com.turkce.kelimesolitaire.presentation.ui.theme.lighten
import com.turkce.kelimesolitaire.presentation.util.GameSettingsManager
import com.turkce.kelimesolitaire.presentation.util.LocaleHelper
import java.util.Locale

// Marketing numbers in one place (change here, not inside the UI)
private const val STARTER_DISCOUNT_PERCENT = 70
private const val STARTER_FAKE_OLD_PRICE_TOMANS = 330_000
private const val STARTER_TRY_PRICE = "₺99.99"
private const val STARTER_TRY_OLD_PRICE = "₺330"

@SuppressLint("SuspiciousIndentation")
@Composable
fun StarterPackDialog(
    onDismiss: () -> Unit,
    onBuy: () -> Unit
) {
    val context = LocalContext.current
    val isPersian = remember(context) { LocaleHelper.isPersian(context) }
    val font = rememberNunitoFont()

    val priceTomans = remember {
        MyketBillingConfig.ALL_PRODUCTS
            .first { it.sku == MyketBillingConfig.SKU_STARTER_PACK }.priceTomans
    }

    fun toman(v: Int) =
        LocaleHelper.formatNumber(String.format(Locale.US, "%,d", v), true) + " تومان"

    val priceText = if (isPersian) toman(priceTomans) else STARTER_TRY_PRICE
    val oldPriceText =
        if (isPersian) toman(STARTER_FAKE_OLD_PRICE_TOMANS) else STARTER_TRY_OLD_PRICE

    val pulse = rememberInfiniteTransition(label = "starterPulse")
    val fs = rememberFs()
    val buttonScale by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 1.035f,
        animationSpec = infiniteRepeatable(
            tween(850, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "starterPulseScale"
    )


        PopupFrame(
            title = if (isPersian) "بسته شروع" else "BAŞLANGIÇ PAKETİ",
            onDismiss = onDismiss,
            titleSize = if (isPersian) 28.sp else 22.sp
        ) {
            // Discount ribbon
            CompositionLocalProvider(
                LocalLayoutDirection provides if (isPersian)
                    LayoutDirection.Rtl
                else
                    LayoutDirection.Ltr
            ) {
            Box(
                modifier = Modifier
                    .shadow(6.dp, RoundedCornerShape(10.dp))
                    .clip(RoundedCornerShape(10.dp))
                    .background(badgeColor)
                    .border(1.5.dp, Color.White, RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (isPersian)
                        "٪${
                            LocaleHelper.formatNumber(
                                STARTER_DISCOUNT_PERCENT,
                                true
                            )
                        } تخفیف ویژه (فقط یک‌بار)"
                    else "%$STARTER_DISCOUNT_PERCENT ÖZEL İNDİRİM (TEK SEFERLİK)",
                    color = Color.White,
                    fontSize = fs(13f),
                    fontWeight = FontWeight.Black,
                    fontFamily = font
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = if (isPersian) "با خریداری این بسته، می‌توانید مراحل را راحت‌تر پشت سر بگذارید."
                else "Bu paketle seviyeleri çok daha kolay tamamlayın!",
                color = DarkMain,
                fontSize = fs(15f),
                fontWeight = FontWeight.Bold,
                fontFamily = font,
                textAlign = TextAlign.Center,
                lineHeight = 18.sp
            )

            Spacer(modifier = Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                StarterItemRow(R.drawable.coins, if (isPersian) "۲۰۰۰ سکه" else "2000 Altın", null)
                StarterItemRow(
                    R.drawable.no_ads,
                    if (isPersian) "حذف دائمی تبلیغات" else "Tüm Reklamları Kaldır",
                    if (isPersian) "دائمی" else "Kalıcı",
                    highlight = true
                )
                StarterItemRow(
                    R.drawable.hint,
                    if (isPersian) "کارت راهنما" else "İpucu Kartı",
                    LocaleHelper.formatNumber("3×", isPersian)
                )
                StarterItemRow(
                    R.drawable.undo,
                    if (isPersian) "بازگشت حرکت" else "Geri Alma Kartı",
                    LocaleHelper.formatNumber("3×", isPersian)
                )
                StarterItemRow(
                    R.drawable.joker,
                    if (isPersian) "کارت جوکر" else "Joker Kartı",
                    LocaleHelper.formatNumber("3×", isPersian)
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = (if (isPersian) "ارزش واقعی: " else "Değeri: ") + oldPriceText,
                color = PopupTextSecondary.copy(alpha = 0.7f),
                fontSize = fs(13f),
                fontWeight = FontWeight.Bold,
                textDecoration = TextDecoration.LineThrough,
                fontFamily = font
            )

            Spacer(modifier = Modifier.height(8.dp))

            CandyButton(
                onClick = {
                    GameSettingsManager.playButtonClickSound(context)
                    onBuy()
                },
                modifier = Modifier
                    .scale(buttonScale)
                    .fillMaxWidth(0.62f)
                    .heightIn(min = 60.dp),
                corner = 18.dp,
                elevation = 10.dp
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.gift),
                        contentDescription = null,
                        modifier = Modifier.size(26.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedText(
                        text = priceText,
                        textColor = Color.White,
                        outlineColor = DarkMain,
                        outlineWidth = 6f,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Black,
                        shadowColor = DarkMain.copy(alpha = 0.6f),
                        shadowOffsetY = 3f
                    )
                }
            }
        }
    }
}

@Composable
private fun StarterItemRow(
    iconRes: Int,
    title: String,
    badge: String?,
    highlight: Boolean = false
) {
    val font = rememberNunitoFont()
    val shape = RoundedCornerShape(12.dp)
    val fs = rememberFs()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (highlight) Color(0xFFb67de8).lighten(0.5f) else PopupButtonBg)
            .border(
                1.dp,
                if (highlight) Color(0xFF9440DD) else DarkMain,
                shape
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = iconRes),
            contentDescription = null,
            modifier = Modifier.size(30.dp)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = title,
            color = DarkMain,
            fontSize = fs(14f),
            fontWeight = FontWeight.Bold,
            fontFamily = font,
            modifier = Modifier.weight(1f)
        )
        if (badge != null) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (highlight) Color(0xFF9440DD) else DarkMain)
                    .candyGloss(8.dp, inset = 0.dp)
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(
                    badge,
                    color = Color.White,
                    fontSize = fs(11f),
                    fontWeight = FontWeight.Black,
                    fontFamily = font,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }
    }

}

@Preview(
    showBackground = true,
    backgroundColor = 0xFF303030,
    widthDp = 400,
    heightDp = 800
)
@Composable
private fun StarterPackDialogPreview() {
    StarterPackDialog(
        onDismiss = {},
        onBuy = {}
    )
}
