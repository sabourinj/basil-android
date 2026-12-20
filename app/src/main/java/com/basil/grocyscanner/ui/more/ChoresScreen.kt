package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreDue
import com.basil.grocyscanner.domain.model.ChoreGroup
import com.basil.grocyscanner.domain.model.ChoreSchedule
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Grocy's chores by when they're due, each marked done with a tap, and whose turn it is. */
@Composable
fun ChoresScreen(
    state: ChoresUiState,
    onRetry: () -> Unit,
    onOnlyMine: (Boolean) -> Unit,
    onDone: (Int) -> Unit,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val now = LocalDateTime.now()
    val onlyMine = state.onlyMine && state.hasAssignments && state.myUserId != null
    val groups = remember(state.chores, state.soonDays, onlyMine, state.myUserId) {
        ChoreSchedule.grouped(state.chores, now, state.soonDays, if (onlyMine) state.myUserId else null)
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("chores_list"),
        // No way back to More here, for the room: system Back and the More tab both go there
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (state.hasAssignments && state.myUserId != null) {
            item {
                ChoiceChips(
                    options = listOf(ChoiceChip(false, "Everyone's"), ChoiceChip(true, "My turn", Icons.Default.Person)),
                    selected = onlyMine,
                    onSelect = onOnlyMine,
                    testTagPrefix = "chores_mine",
                )
            }
        }
        state.error?.let { error -> item { MoreErrorCard(error, onRetry) } }
        when {
            groups.isNotEmpty() -> groups.forEach { (group, rows) ->
                item(key = "group_${group.name}") {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 8.dp, start = 4.dp)) {
                        Text(group.label, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "  ${rows.size}",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                        )
                    }
                }
                items(rows, key = { it.first.id }) { (chore, due) ->
                    ChoreCard(
                        chore = chore,
                        due = due,
                        mine = state.myUserId != null && chore.assigneeId == state.myUserId,
                        enabled = !state.isBusy,
                        onDone = { onDone(chore.id) },
                        onClick = { onOpen(chore.id) },
                    )
                }
            }
            !state.loaded && state.isLoading -> item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            state.chores.isNotEmpty() -> item {
                MoreEmpty(Icons.Default.CheckCircle, "Nothing is your turn", "Everyone's chores are under Everyone's.")
            }
            state.loaded -> item {
                MoreEmpty(
                    Icons.Default.Home,
                    "No chores yet",
                    "Add the jobs that come round again, like watering plants or changing the bed, in Basil Web or Grocy, and Basil shows when each is due.",
                )
            }
        }
    }
}

@Composable
private fun ChoreCard(chore: Chore, due: ChoreDue, mine: Boolean, enabled: Boolean, onDone: () -> Unit, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(
            1.dp,
            if (due.overdue) RedContent.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f),
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("chore_${chore.id}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DoneButton(enabled = enabled, onClick = onDone, testTag = "chore_done_${chore.id}")
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(chore.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                chore.listed?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Text(
                    listOf(chore.schedule, ChoreSchedule.agoText(chore.lastTracked, LocalDate.now())).joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                ChoreTags(chore, due, mine)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoreTags(chore: Chore, due: ChoreDue, mine: Boolean) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (due.group) {
            ChoreGroup.OVERDUE -> Tag(due.label, RedContainer, RedContent)
            ChoreGroup.TODAY, ChoreGroup.SOON -> Tag(due.label, AmberContainer, AmberContent)
            else -> Tag(due.label, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        chore.assigneeName?.let { name ->
            if (mine) {
                Tag("Your turn", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, Icons.Default.Person)
            } else {
                Tag("$name's turn", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Person)
            }
        }
    }
}

// The round tick that marks a chore done
@Composable
private fun DoneButton(enabled: Boolean, onClick: () -> Unit, testTag: String) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.secondary.copy(alpha = if (enabled) 0.8f else 0.3f)),
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, onClickLabel = "Mark done", onClick = onClick)
            .testTag(testTag),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(Icons.Default.Check, contentDescription = "Mark done", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(22.dp))
        }
    }
}

/** One chore: done now, on another day or skipped, its schedule, and its last few times with undo. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoreSheet(
    state: ChoresUiState,
    onDone: (LocalDate?) -> Unit,
    onSkip: () -> Unit,
    onUndo: (logId: Int) -> Unit,
    onDismiss: () -> Unit,
) {
    val chore = state.open ?: return
    var pickDay by remember { mutableStateOf(false) }
    val now = LocalDateTime.now()
    val due = ChoreSchedule.dueOf(chore, now, state.soonDays)
    val mine = state.myUserId != null && chore.assigneeId == state.myUserId
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, end = 20.dp, bottom = 24.dp)
                .testTag("chore_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(chore.name, style = MaterialTheme.typography.titleLarge)
            ChoreTags(chore, due, mine)
            Button(
                onClick = { onDone(null) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth().height(48.dp).testTag("chore_sheet_done"),
            ) {
                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Done now", modifier = Modifier.padding(start = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = { pickDay = true },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("chore_sheet_done_at"),
                ) {
                    Icon(Icons.Default.EditCalendar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Another day", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                }
                if (chore.nextDue != null) {
                    OutlinedButton(
                        onClick = onSkip,
                        enabled = !state.isBusy,
                        modifier = Modifier.weight(1f).height(48.dp).testTag("chore_sheet_skip"),
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Skip this time", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                }
            }
            if (chore.description.isNotBlank()) {
                Text(chore.description, style = MaterialTheme.typography.bodyMedium)
            }
            Text("Schedule", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            InfoRow(
                icon = { Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp)) },
                title = chore.schedule,
                detail = chore.nextDue?.let { "Next: " + it.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault())) },
            )
            InfoRow(
                icon = { Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp)) },
                title = ChoreSchedule.agoText(chore.lastTracked, now.toLocalDate()),
                detail = if (chore.consumesProduct) "Takes its product out of stock each time it's done" else null,
            )
            val log = state.log
            if (!log.isNullOrEmpty()) {
                Text("Recently", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                log.forEachIndexed { index, entry ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        InfoRow(
                            icon = {
                                Icon(
                                    if (entry.skipped) Icons.Default.SkipNext else Icons.Default.Check,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            title = entry.at.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault())) +
                                if (entry.at.toLocalTime() == java.time.LocalTime.MIDNIGHT) "" else " · " + ChoreSchedule.timeText(entry.at),
                            detail = listOfNotNull(if (entry.skipped) "Skipped" else "Done", entry.doneBy).joinToString(" by "),
                            modifier = Modifier.weight(1f),
                        )
                        // Only the latest can be undone: Grocy works out the next due date from it
                        if (index == 0) {
                            TextButton(onClick = { onUndo(entry.id) }, enabled = !state.isBusy, modifier = Modifier.testTag("chore_sheet_undo")) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null, modifier = Modifier.size(16.dp))
                                Text("Undo", modifier = Modifier.padding(start = 4.dp))
                            }
                        }
                    }
                }
            }
        }
    }

    if (pickDay) {
        ChoreDayDialog(
            onPick = { day ->
                pickDay = false
                onDone(day)
            },
            onDismiss = { pickDay = false },
        )
    }
}

@Composable
private fun InfoRow(icon: @Composable () -> Unit, title: String, detail: String?, modifier: Modifier = Modifier) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = modifier) {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f)),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Column {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            detail?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** When was it done: today or a day before; days still to come can't be picked. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChoreDayDialog(onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // The picker counts in UTC midnights
    val today = LocalDate.now()
    val todayMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = todayMillis,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis <= todayMillis
            override fun isSelectableYear(year: Int): Boolean = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    pickerState.selectedDateMillis?.let { millis -> onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()) }
                },
                enabled = pickerState.selectedDateMillis != null,
                modifier = Modifier.testTag("chore_day_save"),
            ) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        DatePicker(
            state = pickerState,
            title = {
                Text(
                    "When was it done?",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
        )
    }
}
