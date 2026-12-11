package com.turkce.kelimesolitaire.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import com.turkce.kelimesolitaire.MainActivity
import com.turkce.kelimesolitaire.R
import com.turkce.kelimesolitaire.presentation.util.LocaleHelper

class ReminderWorker(context: Context, params: WorkerParameters) : Worker(context, params) {

    companion object {
        const val KEY_DAY = "day"
        private const val CHANNEL_ID = "reminders"
        private const val NOTIFICATION_ID = 1001
    }

    override fun doWork(): Result {
        val context = applicationContext
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return Result.success()

        val isPersian = LocaleHelper.isPersian(context)
        val (title, text) = when (inputData.getLong(KEY_DAY, 1L)) {
            1L -> if (isPersian) "جایزه روزانه‌ات آماده‌ست 🎁" to "بیا سکه‌هات رو بگیر تا زنجیره‌ات قطع نشه."
            else "Günlük ödülün hazır 🎁" to "Serin bozulmadan altınlarını al."
            3L -> if (isPersian) "کارت‌ها منتظرتن 🃏" to "یه مرحله بازی کنیم؟"
            else "Kartlar seni bekliyor 🃏" to "Bir seviye oynamaya ne dersin?"
            else -> if (isPersian) "دلمون برات تنگ شده 👋" to "برگرد و مرحله بعد رو باز کن."
            else "Seni özledik 👋" to "Geri dön ve sıradaki seviyeyi aç."
        }

        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                if (isPersian) "یادآوری‌ها" else "Hatırlatmalar",
                NotificationManager.IMPORTANCE_DEFAULT
            )
        )

        val openApp = PendingIntent.getActivity(
            context, 0,
            Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(openApp)
            .setAutoCancel(true)
            .build()

        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
        return Result.success()
    }
}
