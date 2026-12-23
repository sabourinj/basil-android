package com.basil.grocyscanner.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.basil.grocyscanner.MainActivity
import com.basil.grocyscanner.R
import com.basil.grocyscanner.data.local.ChoreAlerts
import com.basil.grocyscanner.data.local.SettingsDataStore
import com.basil.grocyscanner.data.remote.ChoreMapper
import com.basil.grocyscanner.data.remote.GrocyClientFactory
import com.basil.grocyscanner.data.repository.GrocyHouseholdSource
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreGroup
import com.basil.grocyscanner.domain.model.ChoreSchedule
import kotlinx.coroutines.CancellationException
import java.time.LocalDateTime
import java.util.concurrent.TimeUnit

/**
 * Every hour while chore alerts are on (Settings › Chores): a notification when a chore goes
 * overdue, only the user's own (their turn) or everyone's. Each overdue chore alerts once, until
 * it's done and comes overdue again.
 */
class ChoreCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val settings = SettingsDataStore(applicationContext).getCurrentSettings()
        if (settings.choreAlerts == ChoreAlerts.OFF || !settings.isGrocyConfigured) return Result.success()
        // Your turn means yours: no chore alerts while acting as someone else (Act as)
        if (com.basil.grocyscanner.data.remote.ActAs.acting) return Result.success()
        return try {
            val api = GrocyClientFactory.create(settings.grocyServerUrl, settings.grocyApiKey)
            // Chores turned off for this user (or on the server): nothing to alert about
            val current = runCatching { api.getChores() }.getOrNull() ?: return Result.success()
            val definitions = api.getChoreDefinitions()
            val users = runCatching { api.getUsers() }.getOrDefault(emptyList())
            val me = runCatching { GrocyHouseholdSource.currentUserId(api.getCurrentUser().orThrow()) }.getOrNull()
            val chores = ChoreMapper.toChores(current, definitions, users)
            val late = overdue(chores, settings.choreAlerts, me, LocalDateTime.now())

            val keys = late.map { key(it) }.toSet()
            val prefs = applicationContext.getSharedPreferences(ALERT_PREFS, Context.MODE_PRIVATE)
            val previous = prefs.getStringSet(SENT_CHORES, emptySet()).orEmpty()
            if (late.isNotEmpty() && ExpiringAlertMemory.shouldAlert(previous, keys)) notify(late, settings.choreAlerts)
            // Done ones drop out, so they alert again when they're next late
            prefs.edit().putStringSet(SENT_CHORES, keys).apply()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            Result.retry()
        }
    }

    private fun notify(late: List<Chore>, alerts: ChoreAlerts) {
        if (ActivityCompat.checkSelfPermission(applicationContext, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val context = applicationContext
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Overdue chores", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "When a chore is overdue"
            },
        )
        val (title, text) = message(late, alerts)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_CHORES, true)
        }
        val pending = PendingIntent.getActivity(context, 302, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_basil)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
    }

    companion object {
        const val EXTRA_OPEN_CHORES = "extra_open_chores"
        private const val CHANNEL_ID = "basil_chores_overdue"
        private const val NOTIFICATION_ID = 4300
        private const val UNIQUE_WORK_NAME = "basil_chore_check"
        private const val ALERT_PREFS = "basil_alerts"
        private const val SENT_CHORES = "sent_chores"

        /** The overdue chores [alerts] covers: [me]'s turn only, or everyone's. */
        fun overdue(chores: List<Chore>, alerts: ChoreAlerts, me: Int?, now: LocalDateTime): List<Chore> =
            chores
                .filter { ChoreSchedule.dueOf(it, now, 0).group == ChoreGroup.OVERDUE }
                .filter {
                    when (alerts) {
                        ChoreAlerts.OFF -> false
                        ChoreAlerts.MINE -> me != null && it.assigneeId == me
                        ChoreAlerts.EVERYONE -> true
                    }
                }
                .sortedBy { it.nextDue }

        /** One chore at one due date: done and late again is a new alert. */
        fun key(chore: Chore): String = "${chore.id}|${chore.nextDue}"

        /** "Take out the trash is overdue", or "3 chores are overdue" with their names (and whose, for everyone's). */
        fun message(late: List<Chore>, alerts: ChoreAlerts): Pair<String, String> {
            fun line(c: Chore) = if (alerts == ChoreAlerts.EVERYONE && c.assigneeName != null) "${c.name} (${c.assigneeName})" else c.name
            return if (late.size == 1) {
                "${late[0].name} is overdue" to (late[0].assigneeName?.takeIf { alerts == ChoreAlerts.EVERYONE }?.let { "$it's turn" } ?: "Tap to open Chores")
            } else {
                "${late.size} chores are overdue" to late.joinToString(", ") { line(it) }
            }
        }

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ChoreCheckWorker>(1, TimeUnit.HOURS).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(UNIQUE_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
        }
    }
}
