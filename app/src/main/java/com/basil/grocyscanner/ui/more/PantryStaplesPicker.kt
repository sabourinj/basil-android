package com.basil.grocyscanner.ui.more

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.PantryStaples
import com.basil.grocyscanner.domain.model.Staples

/**
 * The household's pantry staples, as on Basil Web: "Pantry staples salt, pepper…" that opens to chips to tick
 * from common items, the household's own after them, and a box to add one. Shown on recipe import and on meal
 * ideas. Without Edit on Recipes ([canEdit] false) they show but can't be changed.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PantryStaplesPicker(state: PantryStaples, canEdit: Boolean, onChange: (List<String>) -> Unit, modifier: Modifier = Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf("") }
    Column(modifier = modifier.fillMaxWidth().testTag("pantry_staples")) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 6.dp),
        ) {
            Text("Pantry staples", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(
                state.staples.joinToString().ifEmpty { "none" },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            )
            Icon(if (open) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = if (open) "Hide" else "Show")
        }
        AnimatedVisibility(open) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Always at hand, for the whole household: meal ideas don't plan around them, and an imported recipe leaves them out." +
                        if (canEdit) "" else " Someone who can edit recipes can change them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Staples.shown(state).forEach { name ->
                        FilterChip(
                            selected = name in state.staples,
                            onClick = { onChange(Staples.toggle(state.staples, name)) },
                            enabled = canEdit,
                            label = { Text(name) },
                            modifier = Modifier.testTag("pantry_staple_$name"),
                        )
                    }
                }
                if (canEdit) {
                    val add = {
                        val next = Staples.add(state.staples, adding)
                        if (next != state.staples) onChange(next)
                        adding = ""
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = adding,
                            onValueChange = { adding = it.take(60) },
                            placeholder = { Text("Add your own") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { add() }),
                            modifier = Modifier.weight(1f).testTag("pantry_staple_new"),
                        )
                        TextButton(onClick = add) { Text("Add") }
                    }
                }
            }
        }
    }
}
