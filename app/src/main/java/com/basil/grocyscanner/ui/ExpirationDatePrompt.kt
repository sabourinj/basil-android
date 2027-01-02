package com.basil.grocyscanner.ui

import com.basil.grocyscanner.ui.components.PinnedFooterDefaults
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.basil.grocyscanner.data.ProductDetails
import com.basil.grocyscanner.ui.components.ShortcutPills
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.util.Calendar
import java.util.Locale

@Composable
fun ExpirationDatePrompt(
    product: ProductDetails,
    estimatedPrice: Double?,
    scanErrorTrigger: Long = 0L,
    // Where the date starts: the product's shelf life, or its frozen one going into a freezer
    defaultDays: Int = product.default_best_before_days,
    // The date camera is opening: a live camera behind the prompt (Scan's) must let go of it
    onReadingDate: () -> Unit = {},
    // A date to start on instead (ISO): the one a scanned GS1 code carried
    startDate: String? = null,
    onSubmit: (String) -> Unit,
    onCancel: () -> Unit
) {
    var selectedCalendar by remember {
        mutableStateOf(Calendar.getInstance().apply {
            val start = startDate?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
            if (start != null) {
                set(start.year, start.monthValue - 1, start.dayOfMonth)
            } else if (defaultDays > 0) {
                add(Calendar.DAY_OF_YEAR, defaultDays)
            }
        })
    }

    // First, where the camera can read it: read the date, or type it. The camera reads the
    // package's printed date with the screen to itself; only then does the sheet below appear,
    // on the date read (or the usual date, when nothing was read), and Save confirms it
    val context = LocalContext.current
    val inPreview = LocalInspectionMode.current
    val canReadDate = remember { !inPreview && CameraScanning.hasCamera(context) }
    // Correcting a date the code carried opens on that date, not the read-or-type choice
    var choosing by remember { mutableStateOf(canReadDate && startDate == null) }
    var readingDate by remember { mutableStateOf(false) }
    var triedCamera by remember { mutableStateOf(false) }
    var readNote by remember { mutableStateOf<String?>(null) }
    // The camera opened from the Read-or-Type question, not the sheet's Read it again: its Cancel
    // cancels the prompt, as the question's does, since there's no sheet yet to go back to
    var firstRead by remember { mutableStateOf(false) }
    val openCamera = rememberCameraPermission {
        onReadingDate()
        firstRead = choosing
        choosing = false
        triedCamera = true
        readingDate = true
    }
    if (readingDate) {
        // Alone on screen: the sheet isn't shown while the camera reads, so it can't cover it
        DueDateCameraDialog(
            onFound = { date, byGemini ->
                readingDate = false
                selectedCalendar = date.toCalendar()
                readNote = if (byGemini) "Gemini read this date: check it, then Save" else "Read from the package: check it, then Save"
            },
            onType = {
                readingDate = false
                readNote = null
            },
            onTimeout = {
                readingDate = false
                readNote = "No date read: set it by hand"
            },
            onDismiss = {
                readingDate = false
                if (firstRead) onCancel()
            },
        )
        return
    }
    if (choosing) {
        DueDateChoiceDialog(productName = product.name, onRead = openCamera, onType = { choosing = false }, onDismiss = onCancel)
        return
    }

    // A scan that can't be used here flashes the sheet's handle
    var isFlashing by remember { mutableStateOf(false) }

    LaunchedEffect(scanErrorTrigger) {
        if (scanErrorTrigger > 0) {
            repeat(10) {
                isFlashing = true
                delay(300)
                isFlashing = false
                delay(200)
            }
        }
    }

    val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
    val monthSdf = SimpleDateFormat("MMMM", Locale.getDefault())
    val yearSdf = SimpleDateFormat("yyyy", Locale.getDefault())

    PromptDialog(onDismissRequest = onCancel, padding = 20.dp, highlight = if (isFlashing) MaterialTheme.colorScheme.error else null, top = {
        Text(
            text = "Set Expiration",
            style = MaterialTheme.typography.headlineSmall
        )
        Text(
            text = product.name,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            maxLines = 1
        )

        Spacer(modifier = Modifier.height(16.dp))

        // Precise Date Selector
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Month
            DatePartSelector(
                value = monthSdf.format(selectedCalendar.time).take(3),
                onIncrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.MONTH, 1) } },
                onDecrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.MONTH, -1) } }
            )
            // Day
            DatePartSelector(
                value = selectedCalendar.get(Calendar.DAY_OF_MONTH).toString(),
                onIncrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, 1) } },
                onDecrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.DAY_OF_MONTH, -1) } }
            )
            // Year
            DatePartSelector(
                value = yearSdf.format(selectedCalendar.time),
                onIncrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.YEAR, 1) } },
                onDecrement = { selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(Calendar.YEAR, -1) } }
            )
        }

        // After the camera: what it read, and another go
        if (triedCamera) {
            readNote?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                )
            }
            TextButton(onClick = openCamera, modifier = Modifier.testTag("read_due_date")) {
                Icon(Icons.Default.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.size(8.dp))
                Text("Read it again")
            }
        }

    }, bottom = { sideBySide ->
        if (!sideBySide) {
            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))
        }

        // Quick adjustments, as wide as the sheet
        val steps = listOf(Calendar.DAY_OF_YEAR, Calendar.WEEK_OF_YEAR, Calendar.MONTH, Calendar.YEAR)
        ShortcutPills(
            labels = listOf("+1 day", "+1 week", "+1 month", "+1 year"),
            onClick = { index ->
                selectedCalendar = (selectedCalendar.clone() as Calendar).apply { add(steps[index], 1) }
            },
            columns = if (sideBySide) 2 else 4,
            testTagPrefix = "date_shortcut",
        )

    }, footer = {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            OutlinedButton(
                colors = PinnedFooterDefaults.outlinedButtonColors(),
                onClick = onCancel,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Cancel")
            }
            Button(
                onClick = { onSubmit(sdf.format(selectedCalendar.time)) },
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Text("Save")
            }
        }
    })
}

private fun LocalDate.toCalendar(): Calendar = Calendar.getInstance().apply {
    clear()
    set(year, monthValue - 1, dayOfMonth)
}

@Composable
fun DatePartSelector(value: String, onIncrement: () -> Unit, onDecrement: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(
            onClick = onIncrement,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp)
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge.copy(fontSize = 22.sp),
            fontWeight = FontWeight.Bold
        )
        IconButton(
            onClick = onDecrement,
            modifier = Modifier.size(44.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Remove,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(28.dp)
            )
        }
    }
}
