package com.turkce.kelimesolitaire.update

import android.content.Context

object PlatformUpdater {
    fun checkForUpdate(context: Context, onResult: (Boolean) -> Unit) = onResult(false)
    fun startUpdate(context: Context) {}
}