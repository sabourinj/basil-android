package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.CountLabel
import com.basil.grocyscanner.domain.model.ImportProduct
import com.basil.grocyscanner.domain.model.RecipeIngredient
import com.basil.grocyscanner.domain.model.TextIngredient

/**
 * What a recipe can do with its text-only ingredients (Basil Server's recipe_text_ingredients) and its counts'
 * words, for someone with Edit on Recipes. Android has no ingredient editor, so these sit on the recipe's rows.
 */
class RecipeIngredientEdits(
    val products: List<ImportProduct>?,
    val loadProducts: () -> Unit,
    val link: (TextIngredient, String) -> Unit,
    val remove: (TextIngredient) -> Unit,
    // The ingredient row, and its whole amount as it should read: "6 nuggets"
    val countLabel: (Int, String) -> Unit,
)

/**
 * An ingredient linked to no product, after the others: what the recipe says, marked Not linked to stock, with no
 * stock status. With [edits], its menu links it to a product or removes it.
 */
@Composable
fun TextIngredientRow(ingredient: TextIngredient, enabled: Boolean, edits: RecipeIngredientEdits?) {
    var menu by remember { mutableStateOf(false) }
    var linking by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.testTag("text_ingredient"),
    ) {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(muted.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.LinkOff, contentDescription = null, tint = muted, modifier = Modifier.size(16.dp)) }
        Column(modifier = Modifier.weight(1f)) {
            Text(ingredient.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            ingredient.note?.takeIf { it.isNotBlank() }?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
            Text(TextIngredient.NOT_LINKED, style = MaterialTheme.typography.bodySmall, color = muted)
        }
        if (ingredient.amount.isNotEmpty()) Text(ingredient.amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        if (edits != null) Box {
            IconButton(onClick = { menu = true }, enabled = enabled, modifier = Modifier.testTag("text_ingredient_menu")) {
                Icon(Icons.Default.MoreVert, contentDescription = "Change ${ingredient.name}")
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(text = { Text("Link to a product…") }, onClick = {
                    menu = false
                    edits.loadProducts()
                    linking = true
                }, modifier = Modifier.testTag("text_ingredient_link"))
                DropdownMenuItem(text = { Text("Remove") }, onClick = {
                    menu = false
                    edits.remove(ingredient)
                }, modifier = Modifier.testTag("text_ingredient_remove"))
            }
        }
    }
    if (linking && edits != null) {
        ProductLinkDialog(
            ingredient = ingredient,
            products = edits.products,
            onPick = { name ->
                linking = false
                edits.link(ingredient, name)
            },
            onDismiss = { linking = false },
        )
    }
}

/** Picks the product a text-only ingredient stands for: search by name, generic products first. */
@Composable
private fun ProductLinkDialog(ingredient: TextIngredient, products: List<ImportProduct>?, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf(ingredient.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Link ${ingredient.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "It becomes an ingredient checked against stock: that some is in stock, as the recipe writes it.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(120) },
                    label = { Text("Product") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("text_ingredient_search"),
                )
                if (products == null) {
                    Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                } else {
                    val shown = ProductSearch.matches(products, query)
                    if (shown.isEmpty()) {
                        Text("No product matches.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                        items(shown, key = { it.name }) { p ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth().clickable { onPick(p.name) }.padding(vertical = 10.dp).testTag("text_ingredient_product"),
                            ) {
                                Text(p.name, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                                if (p.generic) Text("Generic", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The products a search shows when linking an ingredient: every word in the name, generic ones first. */
object ProductSearch {
    fun matches(products: List<ImportProduct>, query: String, limit: Int = 50): List<ImportProduct> {
        val words = tokens(query)
        // A word of the name that starts with it, or is it in the singular ("egg" for "eggs")
        fun has(name: List<String>, w: String) = name.any { it.startsWith(w) || it.trimEnd('s') == w.trimEnd('s') }
        val hits = products.filter { p -> tokens(p.name).let { name -> words.all { has(name, it) } } }
        // A search that finds nothing with every word lists what has any of them
        val found = hits.ifEmpty { products.filter { p -> tokens(p.name).let { name -> words.any { it.length > 2 && has(name, it) } } } }
        return found.distinctBy { it.name.lowercase() }.sortedWith(compareBy<ImportProduct>({ !it.generic }, { it.name.length }, { it.name.lowercase() })).take(limit)
    }

    private fun tokens(text: String): List<String> = text.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
}

/**
 * The word a count reads with ("6 chicken nuggets"): each word, and the whole phrase, as chips. Picking one makes
 * it "6 nuggets"; stock is still checked as before.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CountLabelDialog(ingredient: RecipeIngredient, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val chips = ingredient.countChips
    val now = CountLabel.current(ingredient.amount)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("How it reads") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "${ingredient.name}: ${ingredient.amount}. Pick the word its count goes with. Basil still only checks that some is in stock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    chips.forEach { chip ->
                        FilterChip(
                            selected = chip.equals(now, ignoreCase = true),
                            onClick = { onPick(CountLabel.apply(ingredient.amount, chip)) },
                            label = { Text(chip) },
                            modifier = Modifier.testTag("count_chip"),
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}
