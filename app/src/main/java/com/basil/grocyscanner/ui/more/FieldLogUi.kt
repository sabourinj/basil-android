package com.basil.grocyscanner.ui.more

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.EntityItem
import com.basil.grocyscanner.domain.model.EntityValues
import com.basil.grocyscanner.domain.model.FieldLogData
import com.basil.grocyscanner.domain.model.FieldLogs
import com.basil.grocyscanner.domain.model.LogEntry
import com.basil.grocyscanner.domain.model.LogPeriod
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/** Basil Server's Log fields (field_log): reading an entity's log, logging on an item, deleting an entry. */
class FieldLogActions(
    val load: suspend (entityId: Int, itemId: Int?) -> Result<FieldLogData>,
    val add: suspend (entityId: Int, fieldId: Int, itemId: Int, userId: Int?, amount: Double) -> Result<Pair<LogEntry, Double>>,
    val delete: suspend (entityId: Int, entryId: Int) -> Result<Double>,
)

// Who a tap logs for, kept per field on this device: on a wall tablet everyone shares one sign-in
private fun whoPrefs(context: Context) = context.getSharedPreferences("basil_log_who", Context.MODE_PRIVATE)

private fun savedWho(context: Context, field: UserField): Int? =
    whoPrefs(context).getInt("field_${field.id}", -1).takeIf { it >= 0 }

private fun numberText(n: Double): String = if (n % 1.0 == 0.0) n.toLong().toString() else n.toString()

private fun whenText(at: String): String =
    runCatching { LocalDateTime.parse(at.replace(' ', 'T')).format(DateTimeFormatter.ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT)) }.getOrDefault(at)

/**
 * A Log on an item's sheet: its total and History, then who's logging, how much and Log. A new item
 * logs once it's added. [data] is null while the log loads.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LogInput(
    entity: UserEntity,
    field: UserField,
    itemId: Int?,
    total: String,
    data: FieldLogData?,
    canEdit: Boolean,
    actions: FieldLogActions,
    onLogged: (entry: LogEntry, total: Double) -> Unit,
    onDeleted: (entryId: Int, total: Double) -> Unit,
    onMessage: (String, Boolean) -> Unit,
) {
    val log = field.log ?: return
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var history by remember { mutableStateOf(false) }
    var who by remember(data) { mutableStateOf(data?.let { FieldLogs.who(it, savedWho(context, field)) }) }
    var amount by remember(field.id) { mutableStateOf(numberText(log.step)) }
    var busy by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().testTag("entity_log_${field.name}")) {
        Text(field.label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (itemId == null) {
            Text("Log ${log.unit.ifBlank { "entries" }} here once it's added.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.weight(1f)) {
                Text(
                    EntityValues.shown(field.copy(log = null, type = UserField.NUMBER), total.ifBlank { "0" }),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.testTag("entity_log_total_${field.name}"),
                )
                if (log.unit.isNotBlank()) {
                    Text(log.unit, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(start = 6.dp, bottom = 5.dp))
                }
            }
            if (data != null) {
                val week = FieldLogs.entries(data, field.id, FieldLogs.since(LogPeriod.WEEK), withoutStart = true).filter { it.objectId == itemId }
                OutlinedButton(onClick = { history = true }, modifier = Modifier.testTag("entity_log_history_${field.name}")) {
                    Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text(
                        "History" + if (week.isNotEmpty()) " · ${FieldLogs.amount(week.sumOf { it.amount }, log.unit)} this week" else "",
                        modifier = Modifier.padding(start = 6.dp),
                        maxLines = 1,
                    )
                }
            }
        }
        when {
            data == null -> Text("Loading the log…", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            canEdit -> {
                if (!data.manage) {
                    Text(
                        "Logging as ${FieldLogs.personName(data, who)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("entity_log_as_${field.name}"),
                    )
                } else FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    data.people.forEach { person ->
                        FilterChip(
                            selected = person.id == who,
                            onClick = {
                                who = person.id
                                whoPrefs(context).edit().putInt("field_${field.id}", person.id).apply()
                            },
                            label = { Text(person.name) },
                            modifier = Modifier.testTag("entity_log_who_${field.name}_${person.id}"),
                        )
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = if (log.whole) KeyboardType.Number else KeyboardType.Decimal),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.width(110.dp).testTag("entity_log_amount_${field.name}"),
                    )
                    if (log.unit.isNotBlank()) Text(log.unit, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.weight(1f))
                    Button(
                        onClick = {
                            val n = amount.trim().replace(',', '.').toDoubleOrNull()
                            if (n == null || n == 0.0) {
                                onMessage("Give how much to log.", true)
                                return@Button
                            }
                            busy = true
                            scope.launch {
                                actions.add(entity.id, field.id, itemId, who, n)
                                    .onSuccess { (entry, newTotal) ->
                                        onLogged(entry, newTotal)
                                        amount = numberText(log.step)
                                        onMessage("Logged ${FieldLogs.amount(n, log.unit)} for ${FieldLogs.personName(data, who)}", false)
                                    }
                                    .onFailure { e -> onMessage(e.message ?: "Couldn't log it.", true) }
                                busy = false
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.height(48.dp).testTag("entity_log_add_${field.name}"),
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text("Log", modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
    if (history && data != null) {
        LogHistoryDialog(
            field = field,
            entries = data.entries.filter { it.fieldId == field.id && it.objectId == itemId },
            data = data,
            canEdit = canEdit,
            onDelete = { entry ->
                scope.launch {
                    actions.delete(entity.id, entry.id)
                        .onSuccess { newTotal -> onDeleted(entry.id, newTotal) }
                        .onFailure { e -> onMessage(e.message ?: "Couldn't delete it.", true) }
                }
            },
            onDismiss = { history = false },
        )
    }
}

/** Everything logged on an item's field, newest first, with who and when; one logged by mistake can be deleted. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun LogHistoryDialog(
    field: UserField,
    entries: List<LogEntry>,
    data: FieldLogData,
    canEdit: Boolean,
    onDelete: (LogEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val unit = field.log?.unit.orEmpty()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(field.label) },
        text = {
            if (entries.isEmpty()) {
                Text("Nothing logged yet.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        FieldLogs.totals(entries) { it.userId }.forEach { (id, n) ->
                            Text(
                                "${FieldLogs.personName(data, id)} · ${FieldLogs.amount(n, unit)}",
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.secondaryContainer)
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 360.dp).testTag("entity_log_history")) {
                        items(entries, key = { it.id }) { entry ->
                            HorizontalDivider()
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 6.dp)) {
                                Column(Modifier.weight(1f)) {
                                    Text("${FieldLogs.personName(data, entry.userId)} · ${FieldLogs.amount(entry.amount, unit)}", fontWeight = FontWeight.SemiBold)
                                    Text(
                                        whenText(entry.at) + if (!entry.note.isNullOrBlank() && entry.userId != null) " · ${entry.note}" else "",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (canEdit && data.owns(entry)) {
                                    IconButton(onClick = { onDelete(entry) }, modifier = Modifier.testTag("entity_log_delete_${entry.id}")) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/** The list's Report: each log field added up by person and by item, for this week, month or year, or all time. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FieldLogReportDialog(
    entity: UserEntity,
    items: List<EntityItem>,
    load: suspend (entityId: Int, itemId: Int?) -> Result<FieldLogData>,
    onDismiss: () -> Unit,
) {
    var data by remember { mutableStateOf<FieldLogData?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var period by remember { mutableStateOf(LogPeriod.WEEK) }
    LaunchedEffect(entity.id) {
        load(entity.id, null).onSuccess { data = it }.onFailure { error = it.message ?: "Couldn't read the log." }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(entity.label) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.verticalScroll(rememberScrollState()).testTag("entity_log_report")) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    LogPeriod.entries.forEach { p ->
                        FilterChip(selected = p == period, onClick = { period = p }, label = { Text(p.label) }, modifier = Modifier.testTag("entity_log_period_${p.name}"))
                    }
                }
                val d = data
                when {
                    error != null -> Text(error.orEmpty(), color = MaterialTheme.colorScheme.error)
                    d == null -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else -> entity.fields.filter { it.log != null }.forEach { field ->
                        val unit = field.log?.unit.orEmpty()
                        val entries = FieldLogs.entries(d, field.id, FieldLogs.since(period), withoutStart = true)
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(field.label, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            if (entries.isNotEmpty()) {
                                Text(
                                    "${FieldLogs.amount(entries.sumOf { it.amount }, unit)} in all",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                        if (entries.isEmpty()) {
                            Text(
                                if (period == LogPeriod.ALL) "Nothing logged yet." else "Nothing logged ${period.label.lowercase()}.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        } else {
                            Bars(FieldLogs.totals(entries) { it.userId }.map { (id, n) -> FieldLogs.personName(d, id) to n }, unit)
                            val byItem = FieldLogs.totals(entries) { it.objectId }
                            if (byItem.size > 1) {
                                Text("By item", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Bars(
                                    byItem.take(8).map { (id, n) ->
                                        (items.firstOrNull { it.id == id }?.let { EntityValues.titleOf(entity, it) } ?: "#$id") to n
                                    },
                                    unit,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

@Composable
private fun Bars(rows: List<Pair<String, Double>>, unit: String) {
    val max = rows.maxOfOrNull { it.second } ?: 0.0
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { (name, n) ->
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(name, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.width(76.dp))
                Box(
                    Modifier
                        .weight(1f)
                        .height(12.dp)
                        .clip(RoundedCornerShape(50))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(if (max > 0) (n / max).toFloat().coerceIn(0.03f, 1f) else 0f)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Text(FieldLogs.amount(n, unit), style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}
