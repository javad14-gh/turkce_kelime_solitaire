package com.turkce.kelimesolitaire.presentation.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.unit.dp

class GameDims(val s: Float) {
    val cardW = 85.dp * s
    val cardH = 110.dp * s
}
val LocalGameDims = compositionLocalOf { GameDims(1f) }