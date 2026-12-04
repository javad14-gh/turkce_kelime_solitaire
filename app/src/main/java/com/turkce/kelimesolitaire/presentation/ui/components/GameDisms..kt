package com.turkce.kelimesolitaire.presentation.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.TextUnit

class GameDims(val s: Float) {
    val cardW = 85.dp * s
    val cardH = 110.dp * s
}
val LocalGameDims = compositionLocalOf { GameDims(1f) }



@Composable
fun rememberFs(): (Float) -> TextUnit {
    val density = LocalDensity.current
    val s = LocalGameDims.current.s
    return remember(density, s) {
        { v: Float -> with(density) { (v * s).dp.toSp() } }
    }
}