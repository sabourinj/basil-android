package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.DatePreset
import com.basil.grocyscanner.domain.model.EntityFilter
import com.basil.grocyscanner.domain.model.EntityFilters
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

/**
 * A chip for each field of [entity] that can filter (choices from a list, yes or no, dates), lit
 * with what it's set to, and Clear while any is on. A chip opens its field's filter.
 */
@Composable
internal fun EntityFilterBar(
    entity: UserEntity,
    filters: Map<String, EntityFilter>,
    onChange: (Map<String, EntityFilter>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val fields = remember(entity) { entity.fields.filter { EntityFilters.filterable(it) } }
    if (fields.isEmpty()) return
    var open by remember { mutableStateOf<String?>(null) }
    Row(
        modifier = modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag("entity_filters"),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        fields.forEach { f ->
            val filter = filters[f.name]?.takeIf { EntityFilters.fits(f, it) }
            FilterChip(
                selected = filter != null,
                onClick = { open = f.name },
                label = {
                    Text(
                        if (filter != null) "${f.label}: ${EntityFilters.summary(filter, field = f)}" else f.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("entity_filter_${f.name}"),
            )
        }
        if (EntityFilters.active(entity, filters).isNotEmpty()) {
            FilterChip(
                selected = false,
                onClick = { onChange(emptyMap()) },
                label = { Text("Clear") },
                leadingIcon = { Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp)) },
                modifier = Modifier.testTag("entity_filters_clear"),
            )
        }
    }
    open?.let { name ->
        val f = fields.firstOrNull { it.name == name } ?: return@let
        FilterDialog(
            field = f,
            current = filters[f.name]?.takeIf { EntityFilters.fits(f, it) },
            onDismiss = { open = null },
            onApply = { v ->
                open = null
                onChange(if (v == null) filters - f.name else filters + (f.name to v))
            },
        )
    }
}

/** One field's filter: its choices to pick, yes or no, or a span of dates. Clear drops it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterDialog(field: UserField, current: EntityFilter?, onDismiss: () -> Unit, onApply: (EntityFilter?) -> Unit) {
    val isList = field.picks
    var picked by remember { mutableStateOf((current as? EntityFilter.Choices)?.values ?: emptySet()) }
    // null: any
    var yes by remember { mutableStateOf((current as? EntityFilter.YesNo)?.yes) }
    var preset by remember { mutableStateOf((current as? EntityFilter.Dates)?.preset) }
    var from by remember { mutableStateOf((current as? EntityFilter.Dates)?.from) }
    var to by remember { mutableStateOf((current as? EntityFilter.Dates)?.to) }
    var picking by remember { mutableStateOf<String?>(null) }
    val chosen: () -> EntityFilter? = {
        when {
            isList -> picked.takeIf { it.isNotEmpty() }?.let { EntityFilter.Choices(it) }
            field.type == UserField.CHECKBOX -> yes?.let { EntityFilter.YesNo(it) }
            preset == DatePreset.RANGE -> if (from != null || to != null) EntityFilter.Dates(DatePreset.RANGE, from, to) else null
            else -> preset?.let { EntityFilter.Dates(it) }
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filter by ${field.label.lowercase()}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                when {
                    isList -> {
                        Text(
                            if (field.picksMany) "Items with any of these" else "Items with one of these",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        // None, for items with nothing picked, set apart from the choices
                        val none = EntityFilters.NONE
                        FilterChip(
                            selected = none in picked,
                            onClick = { picked = if (none in picked) picked - none else picked + none },
                            label = { Text("None") },
                            modifier = Modifier.testTag("entity_filter_none"),
                        )
                        HorizontalDivider()
                        // Choices the field no longer offers stay while they're picked, so they can be unpicked
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            val offered = field.choices
                            (offered + picked.filter { p -> p != none && offered.none { it.first == p } }.map { it to field.choiceLabel(it) }).forEach { (c, shown) ->
                                FilterChip(
                                    selected = c in picked,
                                    onClick = { picked = if (c in picked) picked - c else picked + c },
                                    label = { Text(shown) },
                                    modifier = Modifier.testTag("entity_filter_choice_$c"),
                                )
                            }
                        }
                    }
                    field.type == UserField.CHECKBOX -> FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(null to "Any", true to "Yes", false to "No").forEach { (v, label) ->
                            FilterChip(selected = yes == v, onClick = { yes = v }, label = { Text(label) }, modifier = Modifier.testTag("entity_filter_yn_$label"))
                        }
                    }
                    else -> {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = preset == null, onClick = { preset = null }, label = { Text("Any") })
                            DatePreset.entries.forEach { p ->
                                FilterChip(selected = preset == p, onClick = { preset = p }, label = { Text(p.label) }, modifier = Modifier.testTag("entity_filter_date_${p.key}"))
                            }
                        }
                        if (preset == DatePreset.RANGE) {
                            val fmt = DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { picking = "from" }, modifier = Modifier.weight(1f)) {
                                    Text(from?.let { "From ${it.format(fmt)}" } ?: "From", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(onClick = { picking = "to" }, modifier = Modifier.weight(1f)) {
                                    Text(to?.let { "To ${it.format(fmt)}" } ?: "To", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(chosen()) }, modifier = Modifier.testTag("entity_filter_show")) { Text("Show") } },
        dismissButton = { TextButton(onClick = { onApply(null) }) { Text("Clear") } },
    )
    picking?.let { which ->
        DayPicker(
            initial = (if (which == "from") from else to) ?: LocalDate.now(),
            onPick = { day -> if (which == "from") from = day else to = day; picking = null },
            onDismiss = { picking = null },
        )
    }
}

/** A day picked from the calendar; Clear leaves that end open. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(initial: LocalDate, onPick: (LocalDate?) -> Unit, onDismiss: () -> Unit) {
    val state = rememberDatePickerState(initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { onPick(state.selectedDateMillis?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }) },
                enabled = state.selectedDateMillis != null,
            ) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = { onPick(null) }) { Text("Clear") } },
    ) { DatePicker(state = state) }
}
