package com.basil.grocyscanner.ui.more

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.Update
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.Chore
import com.basil.grocyscanner.domain.model.ChoreDue
import com.basil.grocyscanner.domain.model.ChoreGroup
import com.basil.grocyscanner.domain.model.ChoreLogEntry
import com.basil.grocyscanner.domain.model.ChorePerson
import com.basil.grocyscanner.domain.model.ChorePersonGroup
import com.basil.grocyscanner.domain.model.ChoreSchedule
import com.basil.grocyscanner.ui.components.FitText
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilScrim
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.basil.grocyscanner.ui.theme.AmberContainer
import com.basil.grocyscanner.ui.theme.AmberContent
import com.basil.grocyscanner.ui.theme.RedContainer
import com.basil.grocyscanner.ui.theme.RedContent

/**
 * Grocy's chores by when they're due, each marked done with a tap, and whose turn it is. Once
 * anyone is assigned a chore, By person groups them under each person instead, like Basil Web.
 */
@Composable
fun ChoresScreen(
    state: ChoresUiState,
    onRetry: () -> Unit,
    onOnlyMine: (Boolean) -> Unit,
    onByPerson: (Boolean) -> Unit,
    // Null hides the Done buttons: a user who can only view Chores (Basil Server)
    onDone: ((Int) -> Unit)?,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
    // Which chores get a Done button: with Mine (Basil Server), only those that are this user's turn
    canDone: (Chore) -> Boolean = { true },
    // Enable on the alerts card: turns overdue alerts on (only mine, when chores are assigned)
    onTurnOnAlerts: ((mineOnly: Boolean) -> Unit)? = null,
) {
    val now = LocalDateTime.now()
    val context = androidx.compose.ui.platform.LocalContext.current
    // Android hasn't let Basil notify yet: a card offers it, as on Shop
    var canNotify by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    val askPermission = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.RequestPermission(),
    ) { granted -> canNotify = granted }
    // Swiped away: gone, slot and all
    var alertsCardDismissed by com.basil.grocyscanner.ui.components.rememberAlertsCardDismissed("dismissed_chores")
    val byPerson = state.byPerson && state.hasAssignments
    val canMine = state.hasAssignments && state.myUserId != null
    // My turn works in both views: in By person it leaves just your own group
    val onlyMine = state.onlyMine && canMine
    val groups = remember(state.chores, state.soonDays, onlyMine, state.myUserId) {
        ChoreSchedule.grouped(state.chores, now, state.soonDays, if (onlyMine) state.myUserId else null)
    }
    val people = remember(state.chores, state.people, state.soonDays, state.myUserId, onlyMine) {
        ChoreSchedule.byPerson(state.chores, state.people, now, state.soonDays, state.myUserId)
            .let { all -> if (onlyMine) all.filter { it.me } else all }
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("chores_list"),
        // No way back to More here, for the room: system Back and the More tab both go there
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (!canNotify && !alertsCardDismissed && onTurnOnAlerts != null) {
            item(key = "chores_alerts_card") {
                com.basil.grocyscanner.ui.components.EnableAlertsCard(
                    text = "Basil can alert you when a chore is overdue.",
                    onEnable = {
                        onTurnOnAlerts(state.hasAssignments && state.myUserId != null)
                        askPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    },
                    testTag = "chores_enable_alerts",
                    dismissKey = "dismissed_chores",
                    onDismissed = { alertsCardDismissed = true },
                )
            }
        }
        // [By when | By person] and [Everyone's | My turn] on one row, like Basil Web; both only
        // mean something once chores are assigned to people
        if (state.hasAssignments) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    SegmentToggle(
                        options = listOf(false to "By when", true to "By person"),
                        selected = byPerson,
                        onSelect = onByPerson,
                        testTagPrefix = "chores_view",
                        modifier = Modifier.weight(1f),
                    )
                    if (canMine) {
                        SegmentToggle(
                            options = listOf(false to "Everyone's", true to "My turn"),
                            selected = onlyMine,
                            onSelect = onOnlyMine,
                            testTagPrefix = "chores_mine",
                            modifier = Modifier.weight(1f),
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
        state.error?.let { error -> item { MoreErrorCard(error, onRetry) } }
        when {
            byPerson && people.isEmpty() && state.loaded -> item {
                MoreEmpty(Icons.Default.CheckCircle, "Nothing is your turn", "Everyone's chores are under Everyone's.")
            }
            byPerson -> people.forEach { group ->
                if (group.shared && people.size > 1) item(key = "shared_divider") { SharedDivider() }
                item(key = "person_${group.person?.id ?: "anyone"}") {
                    PersonCard(
                        group = group,
                        now = now,
                        enabled = !state.isBusy,
                        onDone = onDone,
                        canDone = canDone,
                        onOpen = onOpen,
                        onMore = { onByPerson(false) },
                    )
                }
            }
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
                        onDone = onDone?.takeIf { canDone(chore) }?.let { done -> { done(chore.id) } },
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
                    "Add the jobs that come round again, like watering plants or changing the bed, in Basil Web, and Basil shows when each is due.",
                )
            }
        }
    }
}

/**
 * Pick one of two (or more), as Basil Web's segmented toggles: a sunken track with the chosen
 * segment raised. Labels shrink to fit, so two of these fit side by side on a phone.
 */
@Composable
private fun <T> SegmentToggle(
    options: List<Pair<T, String>>,
    selected: T,
    onSelect: (T) -> Unit,
    testTagPrefix: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .selectableGroup()
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        options.forEachIndexed { index, (value, label) ->
            val on = value == selected
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(if (on) MaterialTheme.colorScheme.surfaceContainerHighest else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab, onClick = { onSelect(value) })
                    .testTag("${testTagPrefix}_$index")
                    .padding(horizontal = 8.dp),
            ) {
                FitText(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ChoreCard(chore: Chore, due: ChoreDue, mine: Boolean, enabled: Boolean, onDone: (() -> Unit)?, onClick: () -> Unit) {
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
            onDone?.let { DoneButton(enabled = enabled, onClick = it, testTag = "chore_done_${chore.id}", key = chore.id to chore.nextDue) }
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
        val pause = ChoreSchedule.pauseText(chore)
        when {
            chore.paused && pause != null -> Tag(pause, MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Pause)
            due.group == ChoreGroup.OVERDUE -> Tag(due.label, RedContainer, RedContent)
            due.group == ChoreGroup.TODAY || due.group == ChoreGroup.SOON -> Tag(due.label, AmberContainer, AmberContent)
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

// By person: the line that sets the shared chores apart from the people above them
@Composable
private fun SharedDivider() {
    val line = MaterialTheme.colorScheme.outline
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, start = 4.dp).testTag("chores_shared_divider"),
    ) {
        Text(
            "SHARED · ANYONE CAN DO THESE",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(Modifier.weight(1f).height(1.dp)) {
            drawLine(
                color = line,
                start = Offset(0f, size.height / 2),
                end = Offset(size.width, size.height / 2),
                strokeWidth = 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx())),
            )
        }
    }
}

/**
 * One person's card in By person: what's late, due today and due soon, or All done. The shared
 * chores nobody is assigned to get a sunken card with a dashed edge and a group icon, so they read
 * as a pool anyone can take rather than as one more person.
 */
@Composable
private fun PersonCard(
    group: ChorePersonGroup,
    now: LocalDateTime,
    enabled: Boolean,
    onDone: ((Int) -> Unit)?,
    canDone: (Chore) -> Boolean,
    onOpen: (Int) -> Unit,
    onMore: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val hairline = MaterialTheme.colorScheme.outline
    val lateFrame = RedContent.copy(alpha = 0.6f)
    val (accent, accentContainer) = when {
        group.late > 0 -> RedContent to RedContainer
        group.dueNow > 0 -> AmberContent to AmberContainer
        else -> MaterialTheme.colorScheme.secondary to MaterialTheme.colorScheme.secondaryContainer
    }
    val frame = if (group.shared) {
        Modifier.drawBehind {
            val stroke = 1.dp.toPx()
            drawRoundRect(
                color = if (group.late > 0) lateFrame else hairline,
                topLeft = Offset(stroke / 2, stroke / 2),
                size = Size(size.width - stroke, size.height - stroke),
                cornerRadius = CornerRadius(18.dp.toPx()),
                style = Stroke(width = stroke, pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
            )
        }
    } else {
        Modifier
    }
    Card(
        shape = shape,
        colors = CardDefaults.cardColors(
            containerColor = if (group.shared) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
        ),
        border = if (group.shared) {
            null
        } else {
            BorderStroke(1.dp, if (group.late > 0) RedContent.copy(alpha = 0.5f) else hairline.copy(alpha = 0.35f))
        },
        modifier = Modifier.fillMaxWidth().then(frame).testTag(if (group.shared) "chores_anyone" else "chores_person_${group.person?.id}"),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 6.dp),
            ) {
                if (group.shared) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(32.dp).clip(RoundedCornerShape(10.dp)).background(MaterialTheme.colorScheme.surface),
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.size(32.dp).clip(CircleShape).background(accentContainer),
                    ) {
                        Text(group.person?.name?.take(1)?.uppercase().orEmpty(), fontWeight = FontWeight.Bold, color = accent)
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            group.person?.name ?: "Anyone",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (group.me) {
                            Text(" (you)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    if (group.shared) {
                        Text("Whoever gets to it first", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val status = when {
                    group.late > 0 -> "${group.late} late"
                    group.dueNow > 0 -> "${group.dueNow} today"
                    else -> null
                }
                status?.let { Text(it, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = accent) }
            }
            if (group.dueNow == 0) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp),
                ) {
                    // The ticked box, in the same column as the chores' boxes below
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(40.dp)) { ChoreBox(ticked = true, enabled = true) }
                    Text("All done!", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)
                }
            }
            group.rows.forEach { (chore, due) ->
                PersonChoreRow(chore, due, now, enabled, onDone = onDone?.takeIf { canDone(chore) }?.let { done -> { done(chore.id) } }, onClick = { onOpen(chore.id) })
            }
            if (group.notYet > 0) {
                TextButton(onClick = onMore, modifier = Modifier.testTag("chores_more_${group.person?.id ?: "anyone"}")) {
                    Text("+${group.notYet} more not due yet", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PersonChoreRow(chore: Chore, due: ChoreDue, now: LocalDateTime, enabled: Boolean, onDone: (() -> Unit)?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 6.dp)
            .testTag("chore_${chore.id}"),
    ) {
        onDone?.let { DoneButton(enabled = enabled, onClick = it, testTag = "chore_done_${chore.id}", key = chore.id to chore.nextDue) }
        Column(modifier = Modifier.weight(1f)) {
            Text(chore.name, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            chore.listed?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        val label = ChoreSchedule.shortDue(chore, due, now)
        when {
            chore.paused -> Tag("Paused", MaterialTheme.colorScheme.background.copy(alpha = 0.6f), MaterialTheme.colorScheme.onSurfaceVariant, Icons.Default.Pause)
            due.group == ChoreGroup.OVERDUE -> Tag(label, RedContainer, RedContent)
            due.group == ChoreGroup.TODAY -> Tag(label, AmberContainer, AmberContent)
            else -> Tag(label, MaterialTheme.colorScheme.background.copy(alpha = 0.6f), MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

// The box that marks a chore done, as on Basil Web: empty until tapped, then filled with a tick
// while Grocy records it (the chore then moves on to its next due date)
@Composable
private fun DoneButton(enabled: Boolean, onClick: () -> Unit, testTag: String, key: Any? = null) {
    var ticked by remember(key) { mutableStateOf(false) }
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled && !ticked, onClickLabel = "Mark done") {
                ticked = true
                onClick()
            }
            .semantics { contentDescription = "Mark done" }
            .testTag(testTag),
        contentAlignment = Alignment.Center,
    ) {
        ChoreBox(ticked = ticked, enabled = enabled)
    }
}

// Basil Web's .check: a rounded square, outlined while not done, filled with a tick once done
@Composable
private fun ChoreBox(ticked: Boolean, enabled: Boolean) {
    val fill = MaterialTheme.colorScheme.secondary
    val line = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = if (enabled) 1f else 0.4f)
    Box(
        modifier = Modifier
            .size(26.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (ticked) fill else Color.Transparent)
            .border(2.dp, if (ticked) fill else line, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (ticked) Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondary, modifier = Modifier.size(18.dp))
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
    // False for a user who can only view Chores (Basil Server): no Done, Skip or Undo
    canTrack: Boolean = true,
    // Mine on Chores (Basil Server): Done on their own turn, but no Skip, and Undo only what they did
    canSkip: Boolean = canTrack,
    canUndo: (ChoreLogEntry) -> Boolean = { canTrack },
    // Basil Server's chore_pause, for someone with Manage on Chores: from (null: now) and until; until null takes it off
    canPause: Boolean = false,
    onPause: (from: LocalDate?, until: LocalDate?) -> Unit = { _, _ -> },
    // Grocy's reschedule, for someone with Manage on Chores: the next time only, on [day] and [userId]'s turn
    canReschedule: Boolean = false,
    onReschedule: (day: LocalDate?, userId: Int?, backToUsual: Boolean) -> Unit = { _, _, _ -> },
) {
    val chore = state.open ?: return
    var pickDay by remember { mutableStateOf(false) }
    var pickPause by remember { mutableStateOf(false) }
    var reschedule by remember { mutableStateOf(false) }
    val now = LocalDateTime.now()
    val due = ChoreSchedule.dueOf(chore, now, state.soonDays)
    val mine = state.myUserId != null && chore.assigneeId == state.myUserId
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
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
            if (canTrack) {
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
                    if (chore.nextDue != null && canSkip) {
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
            }
            val showPause = canPause && (chore.nextDue != null || chore.pausedUntil != null)
            if (canReschedule || showPause) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (canReschedule) {
                        OutlinedButton(
                            onClick = { reschedule = true },
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("chore_sheet_reschedule"),
                        ) {
                            Icon(Icons.Default.Update, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text("Reschedule", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                        }
                    }
                    if (showPause) {
                        OutlinedButton(
                            onClick = { pickPause = true },
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("chore_sheet_pause"),
                        ) {
                            Icon(Icons.Default.Pause, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(if (chore.pausedUntil != null) "Change pause" else "Pause", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                        }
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
            ChoreSchedule.pauseText(chore)?.let { pause ->
                InfoRow(
                    icon = { Icon(Icons.Default.Pause, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp)) },
                    title = pause,
                    detail = "It isn't due while it's paused, and picks up on its usual schedule afterwards",
                    modifier = Modifier.testTag("chore_sheet_paused"),
                )
            }
            ChoreSchedule.onceText(chore, mine)?.let { once ->
                InfoRow(
                    icon = { Icon(Icons.Default.Update, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp)) },
                    title = once,
                    detail = "Just for the next time, then it's back to usual",
                    modifier = Modifier.testTag("chore_sheet_once"),
                )
            }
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
                        if (index == 0 && canUndo(entry)) {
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
    if (pickPause) {
        ChorePauseDialog(
            from = chore.pausedFrom,
            until = chore.pausedUntil,
            onPick = { from, until ->
                pickPause = false
                onPause(from, until)
            },
            onDismiss = { pickPause = false },
        )
    }
    if (reschedule) {
        ChoreRescheduleDialog(
            chore = chore,
            people = state.people,
            onPick = { day, userId, backToUsual ->
                reschedule = false
                onReschedule(day, userId, backToUsual)
            },
            onDismiss = { reschedule = false },
        )
    }
}

/**
 * Reschedule, as Grocy's: the next time only is due on another day, or is someone else's turn. Once it's
 * done or skipped, the chore is back to its usual schedule and turns. Back to usual shows while one lasts.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ChoreRescheduleDialog(
    chore: Chore,
    people: List<ChorePerson>,
    onPick: (day: LocalDate?, userId: Int?, backToUsual: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var day by remember { mutableStateOf(chore.nextDue?.toLocalDate()) }
    var who by remember { mutableStateOf(chore.assigneeId) }
    var picking by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Reschedule ${chore.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Just for the next time. Once it's done, it's back to its usual schedule and turns.")
                Text("Next due", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth().testTag("chore_reschedule_day")) {
                    Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        day?.format(DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.getDefault())) ?: "Pick a day",
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
                if (people.size > 1) {
                    Text("Whose turn", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        people.forEach { person ->
                            FilterChip(
                                selected = who == person.id,
                                onClick = { who = person.id },
                                label = { Text(person.name) },
                                leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                                modifier = Modifier.testTag("chore_reschedule_who_${person.id}"),
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onPick(day, who, false) }, modifier = Modifier.testTag("chore_reschedule_save")) { Text("Reschedule") }
        },
        dismissButton = {
            if (chore.rescheduled || chore.reassigned) {
                TextButton(onClick = { onPick(null, null, true) }, modifier = Modifier.testTag("chore_reschedule_off")) { Text("Back to usual") }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    )
    if (picking) {
        // The picker counts in UTC midnights; days gone by can't be picked
        val today = LocalDate.now()
        val todayMillis = today.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = day?.takeIf { !it.isBefore(today) }?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli() ?: todayMillis,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayMillis
                override fun isSelectableYear(year: Int): Boolean = year >= today.year
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        pickerState.selectedDateMillis?.let { day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                        picking = false
                    },
                    enabled = pickerState.selectedDateMillis != null,
                ) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) {
            DatePicker(
                state = pickerState,
                title = {
                    Text(
                        "Next due",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                    )
                },
            )
        }
    }
}

/**
 * The days a chore is paused, from today on: tap the first and the last. The first day alone pauses it
 * for just that day. Take off pause shows when it's already paused.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ChorePauseDialog(from: LocalDate?, until: LocalDate?, onPick: (LocalDate?, LocalDate?) -> Unit, onDismiss: () -> Unit) {
    // The picker counts in UTC midnights
    val today = LocalDate.now()
    fun millis(day: LocalDate) = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    fun day(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
    val todayMillis = millis(today)
    val state = rememberDateRangePickerState(
        initialSelectedStartDateMillis = until?.let { millis(maxOf(from ?: today, today)) },
        initialSelectedEndDateMillis = until?.let { millis(it) },
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= todayMillis
            override fun isSelectableYear(year: Int): Boolean = year >= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    val start = state.selectedStartDateMillis?.let(::day) ?: return@TextButton
                    onPick(start, state.selectedEndDateMillis?.let(::day) ?: start)
                },
                enabled = state.selectedStartDateMillis != null,
                modifier = Modifier.testTag("chore_pause_save"),
            ) { Text("Pause") }
        },
        dismissButton = {
            if (until != null) {
                TextButton(onClick = { onPick(null, null) }, modifier = Modifier.testTag("chore_pause_off")) { Text("Take off pause") }
            } else {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    ) {
        DateRangePicker(
            state = state,
            title = {
                Text(
                    "Pause from and until",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(start = 24.dp, end = 12.dp, top = 16.dp),
                )
            },
            modifier = Modifier.weight(1f),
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
