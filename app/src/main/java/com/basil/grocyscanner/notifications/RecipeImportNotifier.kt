package com.basil.grocyscanner.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.basil.grocyscanner.MainActivity
import com.basil.grocyscanner.R

/**
 * A recipe import keeps going while you're in another app, as meal ideas do. When it's done and Basil
 * isn't in front, this says so; tapping it opens Recipes, where the new recipe opens.
 */
class RecipeImportNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_ID = "basil_recipe_import"
        const val EXTRA_OPEN_RECIPES = "extra_open_recipes"
        private const val NOTIFICATION_ID = 3101
    }

    fun imported(name: String, detail: String) = post("Recipe imported", if (detail.isEmpty()) name else "$name$detail")

    fun failed(message: String) = post("Couldn't import the recipe", message)

    /** On Recipes: the news is on screen, so the notification goes. */
    fun clear() = NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)

    private fun post(title: String, text: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        ensureChannel()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_RECIPES, true)
        }
        val pending = PendingIntent.getActivity(
            context,
            311,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_basil)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Recipe import", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    description = "When a recipe you're importing is ready"
                },
            )
        }
    }
}
