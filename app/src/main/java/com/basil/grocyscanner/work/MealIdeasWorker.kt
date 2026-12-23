package com.basil.grocyscanner.work

import com.basil.grocyscanner.data.GeminiAccess
import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.basil.grocyscanner.data.GeminiConfig
import com.basil.grocyscanner.data.SecurePrefs
import com.basil.grocyscanner.data.GeminiImages
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.domain.model.MealSuggestions
import com.basil.grocyscanner.notifications.MealIdeasNotifier
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID

/**
 * Asks Gemini for meal ideas off the screen. Android freezes an app soon after it leaves
 * the screen, which used to stall the request until Basil came back; as work it keeps
 * going, and says so with a notification when Basil isn't open (when it is, the Plan tab
 * lights up instead). Each idea's dish is drawn before the ideas are called ready. The
 * prompt, Gemini's reply and the pictures go through files, since they outgrow
 * WorkManager's data limit.
 */
class MealIdeasWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val notifier = MealIdeasNotifier(applicationContext)
        fun fail(message: String): Result {
            if (!appInFront) notifier.ideasFailed(message)
            return Result.failure(workDataOf(KEY_ERROR to message))
        }

        val prefs = SecurePrefs.get(applicationContext)
        val key = GeminiAccess.resolve(prefs)
            ?: return fail("Turn on Gemini AI in Settings to get meal ideas.")
        val prompt = promptFile(applicationContext).takeIf { it.exists() }?.readText()
            ?: return fail("Couldn't get meal ideas: the request went missing. Try again.")

        return try {
            val reply = EnrichmentWorker.askGeminiJsonText(
                key, GeminiConfig.model(prefs), prompt, temperature = 0.7f, schema = MealSuggestions.SCHEMA,
            )
            val suggestions = MealSuggestions.parse(reply)
            if (suggestions.isEmpty()) return fail("Gemini didn't come up with anything. Try again.")
            replyFile(applicationContext).writeText(reply)
            // Each idea's dish, drawn now so the ideas show with their pictures. Pictures
            // are a nicety: one that fails or takes too long is just left out.
            setProgress(workDataOf(KEY_STAGE to STAGE_PICTURES))
            drawPictures(applicationContext, key, suggestions)
            if (!appInFront) notifier.ideasReady(suggestions.map { it.title })
            Result.success()
        } catch (ce: CancellationException) {
            throw ce
        } catch (e: Exception) {
            Log.w(TAG, "Meal ideas failed", e)
            // Through Basil Server, no answer is the server's, not Gemini's
            val reason = if (key is GeminiAccess.Server && com.basil.grocyscanner.data.remote.GrocyClientFactory.unreachable(e)) {
                com.basil.grocyscanner.data.remote.GrocyClientFactory.UNREACHABLE
            } else {
                e.localizedMessage ?: "Gemini didn't answer"
            }
            fail("Couldn't get meal ideas: $reason")
        }
    }

    private suspend fun drawPictures(context: Context, key: GeminiAccess, suggestions: List<MealSuggestion>) = coroutineScope {
        suggestions.mapIndexed { index, suggestion ->
            async {
                try {
                    withTimeoutOrNull(PICTURE_TIMEOUT_MS) {
                        GeminiImages.drawDish(key, suggestion.title, suggestion.summary)
                    }?.let { pictureFile(context, index).writeBytes(it) }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (e: Exception) {
                    Log.w(TAG, "Picture for ${suggestion.title} failed: ${e.message}")
                }
            }
        }.awaitAll()
    }

    companion object {
        const val KEY_ERROR = "error"
        // Progress: what the work is on now
        const val KEY_STAGE = "stage"
        const val STAGE_PICTURES = "pictures"
        private const val PICTURE_TIMEOUT_MS = 90_000L
        private const val TAG = "MealIdeasWorker"
        private const val UNIQUE_NAME = "basil-meal-ideas"

        /** Basil on screen: the news shows in the app (the Plan tab lights up), so no notification. */
        @Volatile var appInFront = false

        private fun promptFile(context: Context) = File(context.filesDir, "meal_ideas_prompt.txt")
        private fun replyFile(context: Context) = File(context.filesDir, "meal_ideas_reply.json")
        private fun pictureDir(context: Context) = File(context.filesDir, "meal_ideas_pictures")
        private fun pictureFile(context: Context, index: Int) =
            File(pictureDir(context).apply { mkdirs() }, "$index.jpg")

        /** The last reply's pictures, by suggestion: null where there's none. */
        fun pictures(context: Context, count: Int): List<File?> =
            (0 until count).map { i -> File(pictureDir(context), "$i.jpg").takeIf { it.exists() } }

        /** Starts asking Gemini [prompt], replacing any ask still going; returns the work's id. */
        fun enqueue(context: Context, prompt: String): UUID {
            promptFile(context).writeText(prompt)
            replyFile(context).delete()
            pictureDir(context).deleteRecursively()
            val work = OneTimeWorkRequestBuilder<MealIdeasWorker>()
                // Started by a tap and waited on: run now, not when the system gets round to it
                .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(UNIQUE_NAME, ExistingWorkPolicy.REPLACE, work)
            return work.id
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_NAME)
        }

        /** The latest ask's id while it's still going, e.g. after Basil was closed and reopened. */
        fun runningId(context: Context): UUID? =
            WorkManager.getInstance(context).getWorkInfosForUniqueWork(UNIQUE_NAME).get()
                .lastOrNull { !it.state.isFinished }?.id

        /** Gemini's last reply, if it came in within [maxAgeMillis]. */
        fun lastReply(context: Context, maxAgeMillis: Long = 6 * 60 * 60 * 1000L): String? {
            val file = replyFile(context)
            if (!file.exists() || System.currentTimeMillis() - file.lastModified() > maxAgeMillis) return null
            return file.readText()
        }
    }
}
