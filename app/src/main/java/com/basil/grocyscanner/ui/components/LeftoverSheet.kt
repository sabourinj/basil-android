package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.LeftoverMeal
import com.basil.grocyscanner.domain.model.Leftovers
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import androidx.compose.material3.Slider
import androidx.compose.ui.text.font.FontWeight
import kotlin.math.roundToInt
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// The Custom chip's value: no meal is called this
private const val CUSTOM = "\u0000custom"

/**
 * Asks what the leftover is and how long it keeps. [lastMeal] is what was planned for the
 * last two meals, offered as chips that fill in the name, then a Custom chip that opens the
 * text field; with nothing to offer, the field shows straight away. A leftover picked from a
 * meal takes the meal's picture, any other the takeout box. [onAdd] does the work
 * and calls back with null when it's done, or what went wrong; the sheet stays open until then.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeftoverSheet(
    lastMeal: List<LeftoverMeal>,
    onAdd: (name: String, days: Int, pictureUrl: String?, onDone: (String?) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var days by rememberSaveable { mutableStateOf(Leftovers.DEFAULT_DAYS) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    // Custom picked: type your own name in the field
    var custom by rememberSaveable { mutableStateOf(false) }
    // The field shows for Custom, with no chips, or for a name typed before the chips came
    val showField = custom || lastMeal.isEmpty() || (name.isNotBlank() && lastMeal.none { it.title.equals(name.trim(), ignoreCase = true) })
    val keyboard = LocalSoftwareKeyboardController.current
    val focus = remember { FocusRequester() }
    val today = remember { LocalDate.now() }
    val dayName = remember { DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()) }

    val submit = {
        if (name.isNotBlank() && !saving) {
            saving = true
            error = null
            onAdd(name.trim(), days, Leftovers.pictureFor(name, custom, lastMeal)) { problem ->
                saving = false
                if (problem == null) onDismiss() else error = problem
            }
        }
    }

    ModalBottomSheet(
        onDismissRequest = { if (!saving) onDismiss() },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier.sheetBelowHeader(),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
    ) {
        ForwardScannerKeys()
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding(),
        ) {
            // Everything but the buttons scrolls, so Add & print stays pinned in sight below it
            Column(
                modifier = Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text("Leftovers", style = MaterialTheme.typography.headlineSmall)
                if (lastMeal.isNotEmpty()) {
                    Text("What is it?", style = MaterialTheme.typography.titleSmall)
                    ChoiceChips(
                        options = lastMeal.map { ChoiceChip(it.title, it.title) } + ChoiceChip(CUSTOM, "Custom", Icons.Filled.Edit),
                        selected = if (custom) CUSTOM else lastMeal.firstOrNull { it.title.equals(name.trim(), ignoreCase = true) }?.title,
                        onSelect = { picked ->
                            if (!saving) {
                                if (picked == CUSTOM) {
                                    if (!custom) name = ""
                                    custom = true
                                } else {
                                    name = picked.take(100)
                                    custom = false
                                    keyboard?.hide()
                                }
                            }
                        },
                        testTagPrefix = "leftover_meal",
                    )
                }
                if (showField) OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(100) },
                    label = { Text(if (lastMeal.isEmpty()) "What is it?" else "Your own") },
                    placeholder = { Text("Chicken curry") },
                    singleLine = true,
                    enabled = !saving,
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focus)
                        .testTag("leftover_name"),
                )
                // A slider a day at a step, like Settings' result timer
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Good for", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Text(
                            if (days == 1) "1 day" else "$days days",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.secondary,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                    Slider(
                        value = days.toFloat(),
                        onValueChange = { if (!saving) days = it.roundToInt() },
                        valueRange = Leftovers.DAYS.first.toFloat()..Leftovers.DAYS.last.toFloat(),
                        steps = Leftovers.DAYS.last - Leftovers.DAYS.first - 1,
                        enabled = !saving,
                        modifier = Modifier.testTag("leftover_days"),
                    )
                }
                Text(
                    "Due ${today.plusDays(days.toLong()).format(dayName)}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                error?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
                }
            }
            PinnedFooter {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = onDismiss, enabled = !saving) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { submit() },
                        enabled = name.isNotBlank() && !saving,
                        modifier = Modifier.testTag("leftover_add"),
                    ) {
                        if (saving) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Add & print label")
                    }
                }
            }
        }
    }

    // The field takes the keyboard when it shows: at once with no chips, or on Custom
    LaunchedEffect(showField) { if (showField) runCatching { focus.requestFocus() } }
}
