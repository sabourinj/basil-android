package com.basil.grocyscanner.work

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.workDataOf
import kotlinx.coroutines.flow.Flow
import java.util.UUID
import java.util.concurrent.TimeUnit

// What a shopping-mode purchase left unfinished, for the background job to fill in.
data class EnrichmentRequest(
    val productId: Int,
    val isNewProduct: Boolean,
    val needsPrice: Boolean,
    // The purchase was booked without a best-before date (no shelf life known yet)
    val needsBestBefore: Boolean,
    // The stock entry the purchase created, so price and date can be written onto it
    val stockId: String?,
    // The stock went into a freezer (Device location), so its date uses the frozen shelf life
    val inFreezer: Boolean = false
)

class EnrichmentScheduler(context: Context) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    private val networkConstraint = Constraints.Builder()
        .setRequiredNetworkType(NetworkType.CONNECTED)
        .build()

    // Jobs run one at a time, in scan order. Two new ketchups scanned back to
    // back must not both create a "Ketchup" parent.
    fun enqueue(request: EnrichmentRequest): UUID {
        val work = OneTimeWorkRequestBuilder<EnrichmentWorker>()
            .setInputData(
                workDataOf(
                    EnrichmentWorker.KEY_PRODUCT_ID to request.productId,
                    EnrichmentWorker.KEY_IS_NEW to request.isNewProduct,
                    EnrichmentWorker.KEY_NEEDS_PRICE to request.needsPrice,
                    EnrichmentWorker.KEY_NEEDS_BEST_BEFORE to request.needsBestBefore,
                    EnrichmentWorker.KEY_STOCK_ID to request.stockId,
                    EnrichmentWorker.KEY_IN_FREEZER to request.inFreezer
                )
            )
            .setConstraints(networkConstraint)
            // Run now, not whenever Android batches jobs: the open purchase
            // sheet is waiting on this. Falls back to normal work if the
            // app's expedited quota is used up.
            .setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        workManager.enqueueUniqueWork(ENRICHMENT_QUEUE, ExistingWorkPolicy.APPEND_OR_REPLACE, work)
        return work.id
    }

    fun observe(id: UUID): Flow<WorkInfo?> = workManager.getWorkInfoByIdFlow(id)

    /**
     * Gives [productId] its picture in the background: a photo taken on this phone
     * ([photoPath], deleted once it's up) or a barcode source's picture ([imageUrl]).
     */
    fun enqueueProductPicture(productId: Int, photoPath: String? = null, imageUrl: String? = null) {
        if (photoPath == null && imageUrl == null) return
        val work = OneTimeWorkRequestBuilder<ProductPictureWorker>()
            .setInputData(
                workDataOf(
                    ProductPictureWorker.KEY_PRODUCT_ID to productId,
                    ProductPictureWorker.KEY_FILE_PATH to photoPath,
                    ProductPictureWorker.KEY_IMAGE_URL to imageUrl,
                )
            )
            .setConstraints(networkConstraint)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // Its own queue: a picture shouldn't wait behind Gemini, nor hold it up
        workManager.enqueueUniqueWork("basil-picture-$productId", ExistingWorkPolicy.REPLACE, work)
    }

    /**
     * Gives [productId] [emoji] as its picture: drawn on white, the size of a product
     * photo, and sent like one. Returns the file it was drawn to (for showing until Grocy
     * has it), or null if it couldn't be drawn.
     */
    fun enqueueEmojiPicture(productId: Int, emoji: String): java.io.File? {
        val file = java.io.File(ProductPictureWorker.photoDir(appContext), "$productId-emoji-${System.currentTimeMillis()}.jpg")
        return try {
            file.outputStream().use { out -> drawEmoji(emoji).compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out) }
            enqueueProductPicture(productId, photoPath = file.absolutePath)
            file
        } catch (e: Exception) {
            file.delete()
            null
        }
    }

    /** Gives [productId] [bytes] (a picture fetched here) as its picture, through the same queue. */
    fun enqueuePictureBytes(productId: Int, bytes: ByteArray): Boolean = try {
        val file = java.io.File(ProductPictureWorker.photoDir(appContext), "$productId-copy-${System.currentTimeMillis()}.jpg")
        file.writeBytes(bytes)
        enqueueProductPicture(productId, photoPath = file.absolutePath)
        true
    } catch (e: Exception) {
        false
    }

    /**
     * Gives [productId] the takeout box as its picture, for a leftover with no picture of its
     * own: the icon in Basil's green on its purple, square, like Basil Web draws it.
     */
    fun enqueueTakeoutPicture(productId: Int) {
        val file = java.io.File(ProductPictureWorker.photoDir(appContext), "$productId-takeout-${System.currentTimeMillis()}.jpg")
        try {
            file.outputStream().use { out -> drawTakeout().compress(android.graphics.Bitmap.CompressFormat.JPEG, 92, out) }
            enqueueProductPicture(productId, photoPath = file.absolutePath)
        } catch (e: Exception) {
            file.delete()
        }
    }

    private fun drawTakeout(px: Int = 512): android.graphics.Bitmap {
        val bitmap = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(0xFF422939.toInt())
        val icon = androidx.core.content.ContextCompat.getDrawable(appContext, com.basil.grocyscanner.R.drawable.ic_takeout_dining)!!.mutate()
        icon.setTint(0xFFA5D6A7.toInt())
        val size = px * 300 / 512
        val inset = (px - size) / 2
        icon.setBounds(inset, inset, inset + size, inset + size)
        icon.draw(canvas)
        return bitmap
    }

    // Centred by the glyph's own bounds, not the font's line, so it sits in the middle
    private fun drawEmoji(emoji: String, px: Int = 512): android.graphics.Bitmap {
        val bitmap = android.graphics.Bitmap.createBitmap(px, px, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bitmap)
        canvas.drawColor(android.graphics.Color.WHITE)
        val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { textSize = px * 0.62f }
        val bounds = android.graphics.Rect()
        paint.getTextBounds(emoji, 0, emoji.length, bounds)
        canvas.drawText(emoji, px / 2f - bounds.exactCenterX(), px / 2f - bounds.exactCenterY(), paint)
        return bitmap
    }

    // Called on Undo: the stock entry is gone, so its pending fix has nothing to do.
    fun cancelStockEntryFix(stockId: String) {
        workManager.cancelUniqueWork(StockEntryFixWorker.uniqueName(stockId))
    }

    companion object {
        const val ENRICHMENT_QUEUE = "basil-enrichment"

        // Grocy refuses to undo a purchase whose stock entry was edited
        // afterwards, so the price/date edit waits until the Undo button is
        // long gone.
        const val STOCK_ENTRY_FIX_DELAY_SECONDS = 120L

        fun enqueueStockEntryFix(
            workManager: WorkManager,
            productId: Int,
            stockId: String,
            price: Double?,
            shelfLifeDays: Int?
        ) {
            val work = OneTimeWorkRequestBuilder<StockEntryFixWorker>()
                .setInputData(
                    workDataOf(
                        StockEntryFixWorker.KEY_PRODUCT_ID to productId,
                        StockEntryFixWorker.KEY_STOCK_ID to stockId,
                        StockEntryFixWorker.KEY_PRICE to (price ?: -1.0),
                        StockEntryFixWorker.KEY_SHELF_LIFE_DAYS to (shelfLifeDays ?: -1)
                    )
                )
                .setInitialDelay(STOCK_ENTRY_FIX_DELAY_SECONDS, TimeUnit.SECONDS)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()
                )
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            workManager.enqueueUniqueWork(
                StockEntryFixWorker.uniqueName(stockId),
                ExistingWorkPolicy.REPLACE,
                work
            )
        }
    }
}
