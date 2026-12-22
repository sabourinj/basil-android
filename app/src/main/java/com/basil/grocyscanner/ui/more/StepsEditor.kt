package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.RecipeSteps
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilGreenDarkText
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
import com.basil.grocyscanner.ui.theme.SuccessGreen

/**
 * A recipe's steps to edit: one box each, moved up or down, removed or added. Instructions pasted
 * into a box are split into steps, as Basil Web does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepsEditor(
    recipeName: String,
    steps: List<String>,
    busy: Boolean,
    onSave: (List<String>) -> Unit,
    onDismiss: () -> Unit,
) {
    // Each step with a key of its own, so a box keeps its place and focus as others move
    val rows = remember {
        mutableStateListOf<Pair<Long, String>>().apply { addAll(steps.ifEmpty { listOf("") }.mapIndexed { i, s -> i.toLong() to s }) }
    }
    val nextKey = remember { longArrayOf(steps.size.toLong() + 1) }
    fun newRow(text: String) = (nextKey[0]++) to text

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
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 16.dp, end = 16.dp, bottom = 24.dp)
                .testTag("steps_editor"),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text("Steps of $recipeName", style = MaterialTheme.typography.titleLarge)
            Text(
                "One action each. Paste a whole method into a box and it's split into steps.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            rows.forEachIndexed { index, (rowKey, text) ->
                key(rowKey) { Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        modifier = Modifier.padding(top = 14.dp).size(28.dp).clip(CircleShape).background(SuccessGreen),
                        contentAlignment = Alignment.Center,
                    ) { Text("${index + 1}", color = BasilGreenDarkText, fontWeight = FontWeight.Bold) }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { value ->
                            val pasted = value.length - text.length > 1 && '\n' in value
                            val split = if (pasted) RecipeSteps.split(value) else emptyList()
                            if (split.size > 1) {
                                rows.removeAt(index)
                                rows.addAll(index, split.map { newRow(it) })
                            } else {
                                rows[index] = rowKey to value
                            }
                        },
                        placeholder = { Text("What to do") },
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        minLines = 2,
                        modifier = Modifier.weight(1f).testTag("step_text_$index"),
                    )
                    Column {
                        IconButton(onClick = { rows.add(index - 1, rows.removeAt(index)) }, enabled = index > 0, modifier = Modifier.size(36.dp)) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Move step ${index + 1} up")
                        }
                        IconButton(
                            onClick = { rows.add(index + 1, rows.removeAt(index)) },
                            enabled = index < rows.size - 1,
                            modifier = Modifier.size(36.dp),
                        ) { Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Move step ${index + 1} down") }
                        IconButton(onClick = { rows.removeAt(index) }, modifier = Modifier.size(36.dp).testTag("step_remove_$index")) {
                            Icon(Icons.Default.Delete, contentDescription = "Remove step ${index + 1}")
                        }
                    }
                } }
            }
            OutlinedButton(onClick = { rows.add(newRow("")) }, modifier = Modifier.testTag("step_add")) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Add step", modifier = Modifier.padding(start = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 8.dp)) {
                OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(48.dp)) { Text("Cancel") }
                Button(
                    onClick = { onSave(rows.map { it.second }) },
                    enabled = !busy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("steps_save"),
                ) { Text("Save steps") }
            }
        }
    }
}
