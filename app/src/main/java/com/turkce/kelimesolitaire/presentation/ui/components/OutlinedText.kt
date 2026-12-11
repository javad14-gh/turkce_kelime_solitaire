package com.turkce.kelimesolitaire.presentation.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp


import com.turkce.kelimesolitaire.presentation.util.rememberAppFont

@Composable
fun rememberNunitoFont(): FontFamily {
    return rememberAppFont()
}

@Composable
fun OutlinedText(
    text: String,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    outlineColor: Color = Color(0xFF1E1B4B),
    outlineWidth: Float = 6f,
    fontSize: TextUnit = 16.sp,
    fontWeight: FontWeight = FontWeight.Black,
    textAlign: TextAlign = TextAlign.Center,
    lineHeight: TextUnit = TextUnit.Unspecified,
    letterSpacing: TextUnit = TextUnit.Unspecified,
    shadowColor: Color = Color.Black.copy(alpha = 0.5f),
    shadowOffsetY: Float = 4f,
    textDirection: TextDirection = TextDirection.ContentOrRtl,
) {
    val nunitoFont = rememberNunitoFont()
    val fs = rememberFs()
    val scaledFontSize = if (fontSize.isSp) {
        fs(fontSize.value)
    } else {
        fontSize
    }
    val density = LocalDensity.current
    val s = LocalGameDims.current.s
    val k = density.density / 2f * s

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        // 1. Background Outline + Drop Shadow
        Text(
            text = text,
            color = outlineColor,
            fontSize = scaledFontSize,
            fontWeight = fontWeight,
            fontFamily = nunitoFont,
            textAlign = textAlign,
            lineHeight = lineHeight,
            letterSpacing = letterSpacing,
            style = TextStyle(
                drawStyle = Stroke(width = outlineWidth * k, join = StrokeJoin.Round),
                shadow =
                    Shadow(
                        color = shadowColor,
                        offset = Offset(0f, shadowOffsetY * k),
                        blurRadius = 6f * k
                    ),

                textDirection = textDirection
            )
        )
        // 2. Foreground Solid Text
        Text(
            text = text,
            color = textColor,
            fontSize = scaledFontSize,
            fontWeight = fontWeight,
            fontFamily = nunitoFont,
            textAlign = textAlign,
            lineHeight = lineHeight,
            letterSpacing = letterSpacing,
            style = TextStyle(
                textDirection = textDirection
            )
        )
    }
}
