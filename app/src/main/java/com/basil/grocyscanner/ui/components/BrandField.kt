package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.basil.grocyscanner.domain.model.ManualProduct

/**
 * A product's Brand, suggesting the brands other products have as it's typed
 * ([ManualProduct.brandSuggestions]); picking one fills it in. As Basil Web's and iOS's.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandField(
    value: String,
    onValueChange: (String) -> Unit,
    brands: List<String>,
    modifier: Modifier = Modifier,
    label: String = "Brand",
    enabled: Boolean = true,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    // Open only as it's typed: not for the brand it opened with, nor once one's picked
    var dismissed by remember { mutableStateOf(true) }
    val suggestions = remember(value, brands) { ManualProduct.brandSuggestions(value, brands) }
    val open = enabled && !dismissed && suggestions.isNotEmpty()
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { if (!it) dismissed = true }) {
        OutlinedTextField(
            value = value,
            onValueChange = {
                dismissed = false
                onValueChange(it)
            },
            label = { Text(label) },
            singleLine = true,
            enabled = enabled,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
            // [modifier] (its test tag too) is the field's
            modifier = modifier.fillMaxWidth().menuAnchor(MenuAnchorType.PrimaryEditable),
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { dismissed = true }) {
            suggestions.forEach { brand ->
                DropdownMenuItem(
                    text = { Text(brand) },
                    onClick = {
                        onValueChange(brand)
                        dismissed = true
                    },
                    contentPadding = ExposedDropdownMenuDefaults.ItemContentPadding,
                )
            }
        }
    }
}
