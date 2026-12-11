package com.turkce.kelimesolitaire.notifications

import android.content.Context
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.time.Duration
import java.time.LocalDateTime

object ReminderScheduler {
    private const val HOUR = 19                 // ساعت نمایش، به وقت گوشی کاربر
    private val DAYS = listOf(1L, 3L, 7L)       // چند روز بعد از آخرین بازدید

    /** وقتی کاربر از بازی خارج می‌شود */
    fun schedule(context: Context) {
        val manager = WorkManager.getInstance(context)
        val now = LocalDateTime.now()
        DAYS.forEach { day ->
            val target = now.toLocalDate().plusDays(day).atTime(HOUR, 0)
            val request = OneTimeWorkRequestBuilder<ReminderWorker>()
                .setInitialDelay(Duration.between(now, target))
                .setInputData(workDataOf(ReminderWorker.KEY_DAY to day))
                .build()
            manager.enqueueUniqueWork("reminder_$day", ExistingWorkPolicy.REPLACE, request)
        }
    }

    /** وقتی کاربر برمی‌گردد */
    fun cancel(context: Context) {
        val manager = WorkManager.getInstance(context)
        DAYS.forEach { manager.cancelUniqueWork("reminder_$it") }
    }
}
