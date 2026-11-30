package com.turkce.kelimesolitaire.update

import android.content.Context
import android.util.Log
import com.farsitel.bazaar.updater.BazaarUpdater
import com.farsitel.bazaar.updater.UpdateResult

// ایمپورت BazaarUpdater و UpdateResult رو با Alt+Enter بگیر (README اسم پکیج رو نشون نمی‌ده)

object PlatformUpdater {
    fun checkForUpdate(context: Context, onResult: (Boolean) -> Unit) {
        try {
            BazaarUpdater.getLastUpdateState(context = context) { result ->
                when (result) {
                    UpdateResult.AlreadyUpdated -> onResult(false)
                    is UpdateResult.Error -> {
                        Log.w("PlatformUpdater", "update check failed: ${result.getError()?.message}")
                        onResult(false)
                    }
                    is UpdateResult.NeedUpdate -> onResult(true)
                }
            }
        } catch (e: Throwable) {
            onResult(false)   // آپدیت‌چک هرگز نباید بازی رو کرش کنه
        }
    }

    fun startUpdate(context: Context) {
        try {
            BazaarUpdater.updateApplication(context = context)
        } catch (e: Throwable) {
            Log.w("PlatformUpdater", "startUpdate failed: ${e.message}")
        }
    }
}