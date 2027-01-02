package com.basil.grocyscanner.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.util.Size
import androidx.annotation.OptIn
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.basil.grocyscanner.data.GeminiAccess
import com.basil.grocyscanner.data.GeminiAttachment
import com.basil.grocyscanner.data.GeminiClient
import com.basil.grocyscanner.data.GeminiConfig
import com.basil.grocyscanner.data.SecurePrefs
import com.basil.grocyscanner.domain.model.DueDateGemini
import com.basil.grocyscanner.domain.model.DueDateReader
import com.basil.grocyscanner.ui.components.rememberBasilMessage
import com.basil.grocyscanner.ui.theme.BasilBackground
import com.basil.grocyscanner.ui.theme.BasilInk
import com.basil.grocyscanner.ui.theme.BasilInkMuted
import com.basil.grocyscanner.ui.theme.SuccessGreen
import com.basil.grocyscanner.work.ProductPictureWorker
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.time.LocalDate
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

// With nothing read after this long, "Ask Gemini" is offered
private const val OFFER_GEMINI_AFTER_MS = 4_000L

// As the barcode viewfinders: an open camera that reads nothing turns itself off
private const val DUE_DATE_CAMERA_TIMEOUT_MS = 45_000L

/**
 * The date prompt's first question, where the camera can read the date: Read the date ([onRead],
 * the camera below) or Type it ([onType], the date entry). Asked as Create product asks
 * Identify with Gemini or Enter manually (CreateProductChoiceDialog), in the same shape.
 */
@Composable
fun DueDateChoiceDialog(productName: String, onRead: () -> Unit, onType: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Set Expiration", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(64.dp)
                        .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f), RoundedCornerShape(20.dp)),
                ) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(34.dp))
                }
                Text(
                    "Point the camera at the date printed on the package and Basil reads it. You check it before it's saved.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Text(
                    productName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.padding(bottom = 6.dp),
                )
                Button(onClick = onRead, modifier = Modifier.fillMaxWidth().height(50.dp).testTag("due_date_read")) {
                    Icon(Icons.Filled.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Read the date")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onType, modifier = Modifier.testTag("due_date_type")) { Text("Type it") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/**
 * The date prompt's camera: a live view that reads the package's printed due date on the phone
 * (ML Kit text recognition and [DueDateReader]; nothing leaves the phone). The first date read,
 * the same in two frames in a row, goes to [onFound]. When nothing clear is read after a few
 * seconds and Gemini is available, "Ask Gemini" sends it one photo instead ([DueDateGemini]).
 * It has the screen to itself: the date prompt's sheet appears only once it's done. Type it
 * ([onType]) sets the date by hand instead, and a camera that reads nothing for a while gives up
 * ([onTimeout]); Cancel is [onDismiss].
 */
@Composable
fun DueDateCameraDialog(
    onFound: (date: LocalDate, byGemini: Boolean) -> Unit,
    onType: () -> Unit,
    onTimeout: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val showMessage = rememberBasilMessage()
    val scope = rememberCoroutineScope()
    // Read once the camera opens: null while AI is off or there's no way to reach Gemini
    val gemini = remember { geminiForDueDates(context) }
    val capture = remember { mutableStateOf<ImageCapture?>(null) }
    var offerGemini by remember { mutableStateOf(false) }
    var asking by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        delay(OFFER_GEMINI_AFTER_MS)
        offerGemini = true
    }
    LaunchedEffect(asking) {
        if (asking) return@LaunchedEffect
        delay(DUE_DATE_CAMERA_TIMEOUT_MS)
        onTimeout()
    }

    fun askGemini() {
        val (access, model) = gemini ?: return
        val imageCapture = capture.value ?: return
        asking = true
        problem = null
        scope.launch {
            val today = LocalDate.now()
            val date = runCatching {
                val jpeg = takeJpeg(context, imageCapture)
                val reply = GeminiClient.shared.generateText(
                    access,
                    model,
                    DueDateGemini.buildPrompt(today),
                    schema = DueDateGemini.SCHEMA,
                    attachments = listOf(GeminiAttachment.Inline("image/jpeg", jpeg)),
                )
                DueDateGemini.parse(reply, today)
            }.getOrElse { e ->
                asking = false
                showMessage(e.message ?: "Gemini couldn't read it", true)
                return@launch
            }
            asking = false
            if (date != null) onFound(date, true) else problem = "Gemini found no due date. Try again closer, or set it by hand."
        }
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.88f)
                .background(BasilBackground, RoundedCornerShape(16.dp))
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1.55f)
                    .clip(RoundedCornerShape(4.dp))
                    .background(CameraBoxColor)
                    .scanCornerBrackets(280.dp),
            ) {
                DueDateViewfinder(
                    onRead = { onFound(it, false) },
                    onCapture = { capture.value = it },
                    paused = asking,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Point the camera at the due date",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = BasilInk,
                textAlign = TextAlign.Center,
            )
            problem?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
            }
            if (gemini != null && capture.value != null && (offerGemini || asking)) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(onClick = ::askGemini, enabled = !asking, modifier = Modifier.height(44.dp)) {
                    if (asking) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Asking Gemini…")
                    } else {
                        Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Ask Gemini")
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.Center) {
                TextButton(onClick = onDismiss) { Text("Cancel", color = BasilInkMuted) }
                TextButton(onClick = onType, modifier = Modifier.testTag("due_date_camera_type")) { Text("Type it") }
            }
        }
    }
}

// Gemini as the date prompt reaches it (on Basil Server, through the server's key), with its model
private fun geminiForDueDates(context: Context): Pair<GeminiAccess, String>? = runCatching {
    val prefs = SecurePrefs.get(context)
    GeminiAccess.resolve(prefs)?.let { it to GeminiConfig.model(prefs) }
}.getOrNull()

/**
 * Live back-camera feed that reads text and hands the due date it finds to [onRead], once.
 * [onCapture] gets the photo taker ("Ask Gemini"), or null where this camera can't take photos
 * alongside the live view. While [paused], it reads nothing.
 */
@OptIn(ExperimentalGetImage::class)
@Composable
private fun DueDateViewfinder(
    onRead: (LocalDate) -> Unit,
    onCapture: (ImageCapture?) -> Unit,
    paused: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val showMessage = rememberBasilMessage()
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnRead by rememberUpdatedState(onRead)
    val currentOnCapture by rememberUpdatedState(onCapture)
    val currentPaused by rememberUpdatedState(paused)
    var camera by remember { mutableStateOf<Camera?>(null) }
    var torchOn by remember { mutableStateOf(false) }
    val previewView = rememberCameraPreviewView()

    DisposableEffect(lifecycleOwner) {
        val executor = Executors.newSingleThreadExecutor()
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val delivered = AtomicBoolean(false)
        var lastDate: LocalDate? = null
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val locale = Locale.getDefault()

        val preview = Preview.Builder().build().also { it.setSurfaceProvider(previewView.surfaceProvider) }
        val analysis = ImageAnalysis.Builder()
            // Small print needs more pixels than ImageAnalysis's 640x480 default
            .setResolutionSelector(
                ResolutionSelector.Builder()
                    .setResolutionStrategy(ResolutionStrategy(Size(1280, 720), ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER))
                    .build()
            )
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
            .build()
        val imageCapture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()

        analysis.setAnalyzer(executor) { proxy ->
            val mediaImage = proxy.image
            if (mediaImage == null || delivered.get() || currentPaused) {
                proxy.close()
                return@setAnalyzer
            }
            recognizer.process(InputImage.fromMediaImage(mediaImage, proxy.imageInfo.rotationDegrees))
                .addOnSuccessListener { text ->
                    val date = DueDateReader.find(text.text, locale, LocalDate.now())?.date
                    // The same date in two frames in a row, to rule out a misread
                    val confirmed = date != null && date == lastDate
                    lastDate = date
                    if (confirmed && delivered.compareAndSet(false, true)) {
                        mainExecutor.execute { currentOnRead(date!!) }
                    }
                }
                .addOnCompleteListener { proxy.close() }
        }

        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var disposed = false
        providerFuture.addListener({
            if (disposed) return@addListener
            try {
                provider = providerFuture.get().also {
                    camera = try {
                        it.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis, imageCapture)
                            .also { currentOnCapture(imageCapture) }
                    } catch (e: IllegalArgumentException) {
                        // A camera that can't also take photos while it reads: reading still works
                        it.unbind(preview, analysis, imageCapture)
                        it.bindToLifecycle(lifecycleOwner, CameraSelector.DEFAULT_BACK_CAMERA, preview, analysis)
                    }
                }
            } catch (e: Exception) {
                showMessage("Couldn't open the camera", true)
            }
        }, mainExecutor)

        onDispose {
            disposed = true
            delivered.set(true)
            provider?.unbind(preview, analysis, imageCapture)
            analysis.clearAnalyzer()
            recognizer.close()
            executor.shutdown()
            currentOnCapture(null)
        }
    }

    Box(modifier = modifier) {
        CameraFeed(previewView, modifier = Modifier.fillMaxSize())
        if (camera?.cameraInfo?.hasFlashUnit() == true) {
            TorchButton(
                on = torchOn,
                onToggle = {
                    torchOn = !torchOn
                    camera?.cameraControl?.enableTorch(torchOn)
                },
                accentColor = SuccessGreen,
                modifier = Modifier.align(Alignment.TopEnd),
            )
        }
    }
}

// One photo from the live camera, upright, as the JPEG Gemini reads
private suspend fun takeJpeg(context: Context, capture: ImageCapture): ByteArray {
    val (bitmap, rotation) = suspendCancellableCoroutine { cont ->
        capture.takePicture(ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageCapturedCallback() {
            override fun onCaptureSuccess(image: ImageProxy) {
                val result = runCatching { image.toBitmap() to image.imageInfo.rotationDegrees }
                image.close()
                result.fold({ cont.resume(it) }, { cont.resumeWithException(IOException("The photo couldn't be read")) })
            }

            override fun onError(exception: ImageCaptureException) {
                cont.resumeWithException(IOException("Couldn't take the photo"))
            }
        })
    }
    return withContext(Dispatchers.Default) {
        val upright = if (rotation == 0) bitmap else {
            Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(rotation.toFloat()) }, true)
        }
        val full = ByteArrayOutputStream().use { out ->
            upright.compress(Bitmap.CompressFormat.JPEG, 95, out)
            out.toByteArray()
        }
        ProductPictureWorker.shrink(full, DueDateGemini.MAX_PHOTO_EDGE) ?: throw IOException("The photo couldn't be read")
    }
}
