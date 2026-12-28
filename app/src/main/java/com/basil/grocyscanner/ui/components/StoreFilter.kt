package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.ShopStore
import com.basil.grocyscanner.domain.model.ShopStoreFilter
import com.basil.grocyscanner.domain.model.ShoppingListItem

/**
 * Shop's store filter, as custom lists' filter chips look: "Store", lit with the stores picked,
 * opening a dialog of the stores on the list (and No store) to pick any of.
 */
@Composable
fun StoreFilterChip(
    items: List<ShoppingListItem>,
    stores: List<ShopStore>,
    picked: Set<String>,
    onChange: (Set<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var open by remember { mutableStateOf(false) }
    FilterChip(
        selected = picked.isNotEmpty(),
        onClick = { open = true },
        label = {
            Text(
                if (picked.isNotEmpty()) "Store: ${ShopStoreFilter.summary(picked, stores)}" else "Store",
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        },
        trailingIcon = { Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
        // Lines up with the buttons it sits between in Shop's row (Notes, Clear done): their height,
        // pill shape and outline, where a chip's own would sit it short and squarer (sabourinj/Basil#24)
        shape = ButtonDefaults.outlinedShape,
        border = FilterChipDefaults.filterChipBorder(
            enabled = true,
            selected = picked.isNotEmpty(),
            borderColor = MaterialTheme.colorScheme.outline,
        ),
        modifier = modifier.height(48.dp).testTag("shop_store_filter"),
    )
    if (open) {
        StoreFilterDialog(
            choices = ShopStoreFilter.choices(items, picked, stores),
            stores = stores,
            current = picked,
            onDismiss = { open = false },
            onApply = {
                open = false
                onChange(it)
            },
        )
    }
}

/** The stores to pick; Clear drops the filter. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun StoreFilterDialog(
    choices: List<String>,
    stores: List<ShopStore>,
    current: Set<String>,
    onDismiss: () -> Unit,
    onApply: (Set<String>) -> Unit,
) {
    var picked by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Filter by store") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Items from any of these, by each product's default store. Notes count as No store.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    choices.forEach { key ->
                        FilterChip(
                            selected = key in picked,
                            onClick = { picked = if (key in picked) picked - key else picked + key },
                            label = { Text(ShopStoreFilter.name(key, stores)) },
                            modifier = Modifier.testTag("shop_store_choice_$key"),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onApply(picked) }, modifier = Modifier.testTag("shop_store_show")) { Text("Show") } },
        dismissButton = { TextButton(onClick = { onApply(emptySet()) }) { Text("Clear") } },
    )
}
