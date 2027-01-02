package com.basil.grocyscanner.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.TakeoutDining
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.data.remote.MealPlanMapper
import com.basil.grocyscanner.domain.model.InventoryItem
import com.basil.grocyscanner.domain.model.MealPlanAddition
import com.basil.grocyscanner.domain.model.PlanAddChoices
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.StockGroup
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.components.PinnedFooter
import com.basil.grocyscanner.ui.components.StockIcons
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilScrim

/** What the plan's Add sheet adds. */
internal enum class AddKind(val label: String) { RECIPE("Recipe"), PRODUCT("Product"), LEFTOVER("Leftovers"), NOTE("Note") }

/**
 * Adding to the meal plan, as Grocy could: a recipe or a product picked from a quick search
 * (with their pictures, products in stock first) and how much, or a plain note. [where] names
 * the meal it goes in ("Tomorrow · Dinner"); without one, the meal is picked next. With Stock,
 * leftovers still good on [day] can be picked too, planned as a note as the leftovers card does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun AddMealSheet(
    where: String?,
    recipes: List<Recipe>,
    recipesLoading: Boolean,
    // Recipes people asked for (Basil Server): they come first, saying who asked
    requests: List<com.basil.grocyscanner.domain.model.RecipeRequest> = emptyList(),
    stock: List<InventoryItem>,
    // Stock amounts are known (the user has Stock): products say what's in stock
    showStock: Boolean,
    // The day the meal is on (today when it's picked next), for which leftovers are still good
    day: java.time.LocalDate = java.time.LocalDate.now(),
    onAdd: (MealPlanAddition) -> Unit,
    onDismiss: () -> Unit,
) {
    var kind by rememberSaveable { mutableStateOf(AddKind.RECIPE) }
    var query by rememberSaveable { mutableStateOf("") }
    var pickedId by rememberSaveable { mutableStateOf<Int?>(null) }
    var amount by rememberSaveable { mutableDoubleStateOf(1.0) }
    var note by rememberSaveable { mutableStateOf("") }

    val recipeChoices = remember(recipes, query, requests) { PlanAddChoices.recipes(recipes, query, requests) }
    val productChoices = remember(stock, query) { PlanAddChoices.products(stock, query) }
    val leftoverChoices = remember(stock, day, query) {
        com.basil.grocyscanner.domain.model.Leftovers.stillGood(stock, day)
            .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
    }
    val pickedLeftover = leftoverChoices.firstOrNull { it.productKey == pickedId?.toString() }.takeIf { kind == AddKind.LEFTOVER }
    val pickedRecipe = recipes.firstOrNull { it.id == pickedId }.takeIf { kind == AddKind.RECIPE }
    val allProducts = remember(stock) { StockGroup.of(stock) }
    val picked = allProducts.firstOrNull { it.productKey == pickedId?.toString() }.takeIf { kind == AddKind.PRODUCT }

    val addition: MealPlanAddition? = when (kind) {
        AddKind.RECIPE -> pickedRecipe?.let { MealPlanAddition.Recipe(it.id, amount, it.name) }
        AddKind.PRODUCT -> picked?.let { group ->
            group.productKey.toIntOrNull()?.let { MealPlanAddition.Product(it, amount, group.primary.name) }
        }
        AddKind.LEFTOVER -> pickedLeftover?.let { MealPlanAddition.Note(it.name, it.productKey.toIntOrNull()) }
        AddKind.NOTE -> note.trim().takeIf { it.isNotEmpty() }?.let { MealPlanAddition.Note(it) }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.fillMaxWidth().imePadding()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .padding(start = 20.dp, end = 20.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    where?.let { "Add to $it" } ?: "Add to the meal plan",
                    style = MaterialTheme.typography.titleLarge,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                ChoiceChips(
                    options = listOfNotNull(
                        ChoiceChip(AddKind.RECIPE, AddKind.RECIPE.label, Icons.AutoMirrored.Filled.MenuBook),
                        ChoiceChip(AddKind.PRODUCT, AddKind.PRODUCT.label, StockIcons.Filled),
                        // Leftovers are only known with Stock
                        ChoiceChip(AddKind.LEFTOVER, AddKind.LEFTOVER.label, Icons.Outlined.TakeoutDining).takeIf { showStock },
                        ChoiceChip(AddKind.NOTE, AddKind.NOTE.label, Icons.AutoMirrored.Filled.StickyNote2),
                    ),
                    selected = kind,
                    onSelect = {
                        if (it != kind) {
                            kind = it
                            query = ""
                            pickedId = null
                            amount = 1.0
                        }
                    },
                    testTagPrefix = "plan_add_kind",
                )
                if (kind == AddKind.NOTE) {
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it.take(500) },
                        label = { Text("Note") },
                        placeholder = { Text("Eat out, leftovers, pizza night…") },
                        minLines = 3,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("plan_add_note"),
                    )
                } else {
                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it },
                        placeholder = {
                            Text(
                                when (kind) {
                                    AddKind.RECIPE -> "Search recipes"
                                    AddKind.LEFTOVER -> "Search leftovers"
                                    else -> "Search products"
                                },
                                maxLines = 1,
                            )
                        },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) { Icon(Icons.Default.Close, contentDescription = "Clear") }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        ),
                        modifier = Modifier.fillMaxWidth().testTag("plan_add_search"),
                    )
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 340.dp)
                            .testTag("plan_add_list"),
                    ) {
                        if (kind == AddKind.RECIPE) {
                            if (recipeChoices.isEmpty()) {
                                item(key = "none") {
                                    if (recipesLoading) {
                                        Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                                    } else {
                                        NoChoice(if (recipes.isEmpty()) "No recipes yet" else "No recipe matches")
                                    }
                                }
                            }
                            items(recipeChoices, key = { "r_${it.id}" }) { recipe ->
                                val q = requests.firstOrNull { it.recipeId == recipe.id }
                                val stockText = when {
                                    recipe.missingCount == 0 -> "In stock"
                                    (recipe.missingCount ?: 0) > 0 -> "Missing ${recipe.missingCount}"
                                    else -> null
                                }
                                ChoiceRow(
                                    title = recipe.name,
                                    sub = listOfNotNull(q?.let { "Requested by ${it.who}" }, stockText).joinToString(" · ").ifEmpty { null },
                                    subIcon = q?.let { if (q.mine) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp },
                                    imageUrl = recipe.pictureUrl,
                                    icon = Icons.Default.Restaurant,
                                    selected = recipe.id == pickedId,
                                    dim = false,
                                    onClick = {
                                        pickedId = recipe.id
                                        amount = recipe.servings.takeIf { it > 0 } ?: 1.0
                                    },
                                    tag = "plan_add_recipe_${recipe.id}",
                                )
                            }
                        } else if (kind == AddKind.LEFTOVER) {
                            if (leftoverChoices.isEmpty()) item(key = "none") { NoChoice(if (query.isBlank()) "No leftovers in stock" else "No leftovers match") }
                            items(leftoverChoices, key = { "l_${it.productKey}" }) { item ->
                                ChoiceRow(
                                    title = item.name,
                                    sub = com.basil.grocyscanner.domain.model.Leftovers.dueDate(item)?.let { goodUntil(it, java.time.LocalDate.now()) } ?: "Good to eat",
                                    imageUrl = item.imageUrl,
                                    icon = Icons.Outlined.TakeoutDining,
                                    selected = item.productKey == pickedId?.toString(),
                                    dim = false,
                                    onClick = { pickedId = item.productKey.toIntOrNull() },
                                    tag = "plan_add_leftover_${item.productKey}",
                                )
                            }
                        } else {
                            if (productChoices.isEmpty()) item(key = "none") { NoChoice("No product matches") }
                            items(productChoices, key = { "p_${it.productKey}" }) { group ->
                                ChoiceRow(
                                    title = group.primary.name,
                                    sub = listOfNotNull(
                                        group.primary.brand?.takeIf { it.isNotBlank() },
                                        if (!showStock) null else if (group.isOutOfStock) "Out of stock" else "${group.quantity} ${group.unit}".trim() + " in stock",
                                    ).joinToString(" \u00B7 ").ifEmpty { null },
                                    imageUrl = group.primary.imageUrl,
                                    icon = StockIcons.Filled,
                                    selected = group.productKey == pickedId?.toString(),
                                    dim = showStock && group.isOutOfStock,
                                    onClick = {
                                        pickedId = group.productKey.toIntOrNull()
                                        amount = 1.0
                                    },
                                    tag = "plan_add_product_${group.productKey}",
                                )
                            }
                        }
                    }
                    val name = when (kind) {
                        AddKind.RECIPE -> pickedRecipe?.name
                        AddKind.PRODUCT -> picked?.primary?.name
                        else -> null // a leftover is planned whole
                    }
                    if (name != null) {
                        val unit = if (kind == AddKind.RECIPE) {
                            if (amount == 1.0) "serving" else "servings"
                        } else {
                            picked?.primary?.unitFor(if (amount == 1.0) 1 else 2).orEmpty()
                        }
                        AmountStepper(
                            name = name,
                            amount = amount,
                            unit = unit,
                            min = if (kind == AddKind.RECIPE) 1.0 else 0.25,
                            onChange = { amount = it },
                        )
                    }
                }
            }
            PinnedFooter {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                    Button(
                        onClick = { addition?.let(onAdd) },
                        enabled = addition != null,
                        modifier = Modifier.weight(1f).height(52.dp).testTag("plan_add_save"),
                    ) { Text(if (where != null) "Plan it" else "Next") }
                }
            }
        }
    }
}

@Composable
private fun NoChoice(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
    )
}

@Composable
private fun ChoiceRow(
    title: String,
    sub: String?,
    // Before [sub]: a request's thumb, as on Basil Web
    subIcon: ImageVector? = null,
    imageUrl: String?,
    icon: ImageVector,
    selected: Boolean,
    dim: Boolean,
    onClick: () -> Unit,
    tag: String,
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val fallback: @Composable () -> Unit = {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp)) }
        }
        Box(modifier = Modifier.size(44.dp)) {
            if (imageUrl.isNullOrBlank()) {
                fallback()
            } else {
                SubcomposeAsyncImage(
                    model = imageUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    loading = { fallback() },
                    error = { fallback() },
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    alpha = if (dim) 0.55f else 1f,
                )
            }
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else null,
                color = if (selected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            sub?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    subIcon?.let { ic ->
                        Icon(ic, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(4.dp))
                    }
                    Text(
                        it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

/** The picked recipe's servings or product's amount, with − and +. */
@Composable
private fun AmountStepper(name: String, amount: Double, unit: String, min: Double, onChange: (Double) -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth().testTag("plan_add_amount"),
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FilledTonalIconButton(
                    onClick = { onChange(PlanAddChoices.step(amount, up = false, min = min)) },
                    enabled = amount > min,
                    modifier = Modifier.testTag("plan_add_less"),
                ) { Icon(Icons.Default.Remove, contentDescription = "Less") }
                Text(
                    MealPlanMapper.formatAmount(amount),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("plan_add_amount_value"),
                )
                Text(unit, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                FilledTonalIconButton(
                    onClick = { onChange(PlanAddChoices.step(amount, up = true, min = min)) },
                    modifier = Modifier.testTag("plan_add_more"),
                ) { Icon(Icons.Default.Add, contentDescription = "More") }
            }
        }
    }
}
