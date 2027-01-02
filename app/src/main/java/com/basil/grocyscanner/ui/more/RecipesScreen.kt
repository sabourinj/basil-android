package com.basil.grocyscanner.ui.more

import com.basil.grocyscanner.domain.model.RecipeRequest
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.foundation.layout.RowScope
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.filled.ThumbUp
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
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.domain.model.AmountCheck
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.RecipeFilter
import com.basil.grocyscanner.domain.model.RecipeIngredient
import com.basil.grocyscanner.domain.model.RecipeList
import com.basil.grocyscanner.domain.model.RecipeReadiness
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.components.ZoomablePhoto
import com.basil.grocyscanner.ui.components.largerPicture
import com.basil.grocyscanner.ui.screens.MealSlotSheet
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilOnAccent
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilAccent
import com.basil.grocyscanner.ui.theme.BasilScrim
import java.text.NumberFormat
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import com.basil.grocyscanner.ui.theme.AmberContainer
import com.basil.grocyscanner.ui.theme.AmberContent
import com.basil.grocyscanner.ui.theme.RedContainer
import com.basil.grocyscanner.ui.theme.RedContent

/** Grocy's recipes: search, ready or missing, and each one's ingredients, cooking and shopping. */
@Composable
fun RecipesScreen(
    state: RecipesUiState,
    onRetry: () -> Unit,
    onQueryChange: (String) -> Unit,
    onFilterChange: (RecipeFilter) -> Unit,
    onOpen: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val focusManager = LocalFocusManager.current
    LazyColumn(
        modifier = modifier.fillMaxSize().testTag("recipes_list"),
        // No way back to More here, for the room: system Back and the More tab both go there
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            OutlinedTextField(
                value = state.query,
                onValueChange = onQueryChange,
                placeholder = { Text("Search recipes or ingredients", maxLines = 1) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                trailingIcon = {
                    if (state.query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) { Icon(Icons.Default.Close, contentDescription = "Clear search") }
                    }
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                shape = RoundedCornerShape(16.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surface,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                ),
                modifier = Modifier.fillMaxWidth().testTag("recipes_search"),
            )
        }
        item {
            ChoiceChips(
                options = RecipeFilter.entries
                    .filter { it != RecipeFilter.REQUESTED || state.requestsOn }
                    .map {
                        ChoiceChip(
                            it,
                            "${it.label} (${RecipeList.count(state.recipes, it, state.requests)})",
                            icon = if (it == RecipeFilter.REQUESTED) Icons.Filled.ThumbUp else null,
                        )
                    },
                selected = if (!state.requestsOn && state.filter == RecipeFilter.REQUESTED) RecipeFilter.ALL else state.filter,
                onSelect = onFilterChange,
                testTagPrefix = "recipes_filter",
                // One row, off the screen's edges when it needs to, like Stock's filters
                oneRow = true,
            )
        }
        state.error?.let { error -> item { MoreErrorCard(error, onRetry) } }
        val shown = state.shown
        when {
            shown.isNotEmpty() -> items(shown, key = { it.id }) { recipe -> RecipeCard(recipe, state.requestOf(recipe.id), onPlan = recipe.id in state.planned, onClick = { onOpen(recipe.id) }) }
            !state.loaded && state.isLoading -> item {
                Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            }
            state.filter == RecipeFilter.REQUESTED && state.requestsOn && state.query.isBlank() && state.recipes.isNotEmpty() -> item {
                MoreEmpty(
                    Icons.Outlined.ThumbUp,
                    "Nothing requested",
                    "Open a recipe and tap Request to ask for it. Requests stay until it's marked done on the meal plan.",
                )
            }
            state.recipes.isNotEmpty() -> item { MoreEmpty(Icons.Default.Search, "No recipes match", "Try other words, or All.") }
            state.loaded -> item {
                MoreEmpty(
                    Icons.AutoMirrored.Filled.MenuBook,
                    "No recipes yet",
                    "Add recipes with their ingredients in Basil Web, and Basil shows when you have everything to cook them.",
                )
            }
        }
    }
}

// How many asked for a recipe, in green when this user is one of them, as on Basil Web
@Composable
private fun RequestTag(request: RecipeRequest) {
    if (request.mine) Tag(request.label.uppercase(), MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer, icon = Icons.Filled.ThumbUp)
    else Tag(request.label.uppercase(), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, icon = Icons.Outlined.ThumbUp)
}

// On the meal plan from today on, as on Basil Web
@Composable
private fun OnPlanTag() {
    Tag("ON PLAN", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, icon = Icons.Default.CalendarMonth)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecipeCard(recipe: Recipe, request: RecipeRequest?, onPlan: Boolean, onClick: () -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag("recipe_${recipe.id}"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            RecipePicture(recipe, 52.dp)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(recipe.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                // Wraps when the tags don't fit one line
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        RecipeList.servingsText(recipe.servings),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                    if (onPlan) OnPlanTag()
                    ReadinessTag(recipe)
                    request?.let { RequestTag(it) }
                    if (recipe.checkAmounts) Tag("CHECK AMOUNTS", AmberContainer, AmberContent)
                }
            }
        }
    }
}

@Composable
private fun ReadinessTag(recipe: Recipe) {
    when (recipe.readiness) {
        RecipeReadiness.READY -> Tag("READY TO COOK", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
        // What's missing is already on the shopping list, as Basil Web says it
        RecipeReadiness.ON_LIST -> Tag(
            recipe.missingCount?.takeIf { it > 0 }?.let { "MISSING $it, ON YOUR LIST" } ?: "MISSING ITEMS ON YOUR LIST",
            AmberContainer,
            AmberContent,
        )
        RecipeReadiness.MISSING -> Tag(
            recipe.missingCount?.takeIf { it > 0 }?.let { "MISSING $it" } ?: "MISSING SOME",
            RedContainer,
            RedContent,
        )
        RecipeReadiness.UNKNOWN -> Unit
    }
}

@Composable
private fun RecipePicture(recipe: Recipe, size: Dp, zoom: Boolean = true) {
    val fallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(size / 2))
        }
    }
    val url = recipe.pictureUrl ?: return fallback()
    val box = Modifier
        .size(size)
        .clip(RoundedCornerShape(12.dp))
        .background(MaterialTheme.colorScheme.surfaceVariant)
    // In a sheet the large photo would open behind it, so there it's just the picture
    if (!zoom) {
        SubcomposeAsyncImage(
            model = url,
            contentDescription = recipe.name,
            contentScale = ContentScale.Crop,
            loading = { fallback() },
            error = { fallback() },
            modifier = box,
        )
        return
    }
    ZoomablePhoto(
        key = "recipe_photo_${recipe.id}_$size",
        model = url,
        fullModel = largerPicture(url),
        description = recipe.name,
        modifier = box,
    ) { imageModifier ->
        SubcomposeAsyncImage(
            model = url,
            contentDescription = recipe.name,
            contentScale = ContentScale.Crop,
            loading = { fallback() },
            error = { fallback() },
            modifier = imageModifier,
        )
    }
}

/**
 * One recipe: its ingredients against stock at the servings it's cooked for, cooking it,
 * missing ones to the shopping list, putting it on the plan, and its instructions.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RecipeSheet(
    state: RecipesUiState,
    // Grocy's meal plan sections, for Plan it; null when the meal plan is off
    mealSections: List<MealPlanSection>?,
    onServings: (Int) -> Unit,
    // Takes the ingredients out of stock, from cooking mode's last page: the recipe's card has no
    // button for it, since a tap there too easily took out what wasn't cooked. Null: no Edit on Recipes
    onCook: (() -> Unit)?,
    // Null hides Missing to list (no Edit on the shopping list)
    onShopMissing: (() -> Unit)?,
    onPlan: (LocalDate, Int?, String) -> Unit,
    onCookingMode: (Boolean) -> Unit,
    onEditSteps: (Boolean) -> Unit,
    onSaveSteps: (List<String>) -> Unit,
    onDismiss: () -> Unit,
    // An ingredient's amount check, by its row: fixed (true) or kept as it is; null asks without the buttons
    onAmountCheck: ((Int, Boolean) -> Unit)? = { _, _ -> },
    // False hides Add steps and the pencil by the name (no Edit on Recipes)
    canEditSteps: Boolean = true,
    // Request / Requested: asks for the recipe, or takes it back; null without Basil Server's requests
    onRequest: (() -> Unit)? = null,
    // Share / Shared: the recipe's public link, which [send] hands to the share sheet; null without Basil Server's
    // recipe_share or Edit on Recipes
    onShare: ((send: (name: String, link: String) -> Unit) -> Unit)? = null,
    onStopSharing: () -> Unit = {},
    onCloseShare: () -> Unit = {},
    onLinkCopied: () -> Unit = {},
    // Text-only ingredients linked or removed, and counts' words (recipe_text_ingredients); null without Edit on Recipes
    edits: RecipeIngredientEdits? = null,
) {
    val recipe = state.open ?: return
    var planning by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val send = remember(context) { { name: String, link: String -> sendRecipeLink(context, name, link) } }
    val ingredients = state.ingredients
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
                .testTag("recipe_sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                RecipePicture(recipe, 72.dp, zoom = false)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    // Edit, as a pencil right after the name (as on Basil Web, and as a custom list's Edit fields)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            recipe.name,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        if (state.steps != null && canEditSteps) {
                            IconButton(
                                onClick = { onEditSteps(true) },
                                enabled = !state.isBusy,
                                modifier = Modifier.size(40.dp).testTag("recipe_edit_steps"),
                            ) {
                                Icon(
                                    Icons.Default.Edit,
                                    contentDescription = "Edit ${recipe.name}",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp),
                                )
                            }
                        }
                    }
                    ReadinessTag(recipe)
                    state.planned[recipe.id]?.let { planned ->
                        val section = mealSections?.firstOrNull { it.id == planned.sectionId }?.name
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("recipe_on_plan")) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(14.dp))
                            Text(
                                "On the plan for ${RecipeList.planText(planned, LocalDate.now(), section)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 4.dp),
                            )
                        }
                    }
                }
            }
            // Cooking mode leads, where Use ingredients was; a recipe without steps offers to add them
            val hasSteps = !state.steps.isNullOrEmpty()
            if (hasSteps) {
                Button(
                    onClick = { onCookingMode(true) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("recipe_cooking_mode"),
                ) {
                    Icon(Icons.Default.Restaurant, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Cook step by step", modifier = Modifier.padding(start = 6.dp))
                }
            } else if (state.steps != null && canEditSteps) {
                Button(
                    onClick = { onEditSteps(true) },
                    enabled = !state.isBusy,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("recipe_add_steps"),
                ) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Add steps", modifier = Modifier.padding(start = 6.dp))
                }
            }
            if (onShopMissing != null || mealSections != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onShopMissing != null) OutlinedButton(
                    onClick = onShopMissing,
                    enabled = !state.isBusy && (ingredients?.shortCount ?: 0) > 0,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("recipe_shop"),
                ) {
                    Icon(Icons.Default.ShoppingCart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Missing to list", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                }
                if (mealSections != null) OutlinedButton(
                    onClick = { planning = true },
                    enabled = !state.isBusy,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("recipe_plan"),
                ) {
                    Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                    Text("Plan it", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                }
            }
            // Request and Share side by side; either fills the row alone
            val q = if (onRequest != null) state.requestOf(recipe.id) else null
            if (onRequest != null || onShare != null) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (onRequest != null) {
                    val mine = q?.mine == true
                    val content: @Composable RowScope.() -> Unit = {
                        Icon(if (mine) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(if (mine) "Requested" else "Request", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                    val tag = Modifier.weight(1f).height(48.dp).testTag("recipe_request")
                    if (mine) FilledTonalButton(onClick = onRequest, enabled = state.requesting == null, modifier = tag, content = content)
                    else OutlinedButton(onClick = onRequest, enabled = state.requesting == null, modifier = tag, content = content)
                }
                if (onShare != null) {
                    val shared = state.share?.shared == true
                    val content: @Composable RowScope.() -> Unit = {
                        Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(18.dp))
                        Text(if (shared) "Shared" else "Share", modifier = Modifier.padding(start = 6.dp), maxLines = 1)
                    }
                    val tag = Modifier.weight(1f).height(48.dp).testTag("recipe_share")
                    if (shared) FilledTonalButton(onClick = { onShare(send) }, enabled = !state.sharing, modifier = tag, content = content)
                    else OutlinedButton(onClick = { onShare(send) }, enabled = !state.sharing, modifier = tag, content = content)
                }
            }
            q?.let {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Filled.ThumbUp, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(14.dp))
                    Text("Requested by ${it.who}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                }
            }
            ServingsStepper(recipe, enabled = !state.isBusy, onServings = onServings)
            Text("Ingredients", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                state.ingredientsError != null -> Text(state.ingredientsError, color = MaterialTheme.colorScheme.error)
                ingredients == null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                ingredients.isEmpty -> Text(
                    "No ingredients yet. Add them in Basil Web, and Basil checks them against your stock.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    ingredients.groups.forEach { (group, rows) ->
                        group?.let { Text(it, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 4.dp)) }
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { IngredientRow(it, enabled = !state.isBusy, onAmountCheck = onAmountCheck, onCountLabel = edits?.countLabel) }
                        }
                    }
                    // Those linked to no product, after the rest
                    if (ingredients.text.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ingredients.text.forEach { TextIngredientRow(it, enabled = !state.isBusy, edits = edits) }
                    }
                }
            }
            recipe.costs?.let { costs ->
                Text(
                    "About ${NumberFormat.getCurrencyInstance().format(costs)} at last prices",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            // Editing them is the pencil by the name, or Add steps when there are none
            Text("Steps", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            when {
                state.steps == null -> Box(Modifier.fillMaxWidth().padding(16.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.steps.isEmpty() -> Text(
                    if (canEditSteps) "No steps yet. Add them, one action each, and cook it step by step." else "No steps yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        state.steps.forEachIndexed { i, step -> StepRow(i + 1, step) }
                    }
                }
            }
        }
    }

    if (state.cooking && !state.steps.isNullOrEmpty()) {
        CookingMode(
            recipe = recipe,
            steps = state.steps,
            ingredients = ingredients,
            busy = state.isBusy,
            onCook = onCook,
            onClose = { onCookingMode(false) },
        )
    }

    if (state.editingSteps && state.steps != null) {
        StepsEditor(
            recipeName = recipe.name,
            steps = state.steps,
            busy = state.isBusy,
            onSave = onSaveSteps,
            onDismiss = { onEditSteps(false) },
        )
    }

    if (planning && mealSections != null) {
        val today = LocalDate.now()
        MealSlotSheet(
            title = "Plan ${recipe.name}",
            startDay = today,
            startSectionId = null,
            sections = mealSections,
            today = today,
            actionLabel = "Plan it",
            onPick = { day, sectionId ->
                planning = false
                val dayText = when (day) {
                    today -> "today"
                    today.plusDays(1) -> "tomorrow"
                    else -> day.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
                }
                val section = mealSections.firstOrNull { it.id == sectionId }?.name?.lowercase()
                onPlan(day, sectionId, listOfNotNull(dayText, section).joinToString(" "))
            },
            onDismiss = { planning = false },
        )
    }

    if (state.shareOpen && state.share?.shared == true) {
        RecipeShareDialog(
            name = recipe.name,
            link = state.shareLink,
            path = state.share.path,
            onSend = { link -> onCloseShare(); send(recipe.name, link) },
            onStop = onStopSharing,
            onCopied = { onCloseShare(); onLinkCopied() },
            onDismiss = onCloseShare,
        )
    }
}

/** Android's share sheet with a recipe's public link, as Basil Web's Send…. */
private fun sendRecipeLink(context: Context, name: String, link: String) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, name)
        putExtra(Intent.EXTRA_TITLE, name)
        putExtra(Intent.EXTRA_TEXT, "$name, from Basil\n$link")
    }
    context.startActivity(Intent.createChooser(intent, name))
}

/**
 * A shared recipe, as Basil Web's dialog: what anyone with the link sees, the link, and Stop sharing (which asks
 * first), Send and Copy link. Without a link to give, it says to set the server's Public address.
 */
@Composable
private fun RecipeShareDialog(
    name: String,
    link: String?,
    path: String?,
    onSend: (String) -> Unit,
    onStop: () -> Unit,
    onCopied: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirmStop by remember { mutableStateOf(false) }
    val clipboard = LocalClipboardManager.current
    if (confirmStop) {
        AlertDialog(
            onDismissRequest = { confirmStop = false },
            icon = { Icon(Icons.Default.Link, contentDescription = null) },
            title = { Text("Stop sharing $name?") },
            text = { Text("The link stops working for anyone who has it. Sharing again makes a new link.") },
            confirmButton = {
                TextButton(onClick = { confirmStop = false; onStop() }, modifier = Modifier.testTag("recipe_share_stop_confirm")) {
                    Text("Stop sharing", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmStop = false }) { Text("Cancel") } },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Default.Link, contentDescription = null) },
        title = { Text("$name is shared") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Anyone with the link can see the recipe and cook it step by step, without signing in. They see its name, picture, ingredients and steps, nothing else of yours.")
                if (link != null) {
                    SelectionContainer {
                        Text(link, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.testTag("recipe_share_link"))
                    }
                } else {
                    Text(
                        "Set Basil Server's public address (on its admin page, under Public address) to get a link others can open." +
                            (path?.let { " The recipe's page is at $it on the server." } ?: ""),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = { confirmStop = true }, modifier = Modifier.testTag("recipe_share_stop")) {
                    Text("Stop sharing", color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            if (link != null) TextButton(onClick = {
                clipboard.setText(AnnotatedString(link))
                onCopied()
            }, modifier = Modifier.testTag("recipe_share_copy")) { Text("Copy link") }
            else TextButton(onClick = onDismiss) { Text("Done") }
        },
        dismissButton = {
            if (link != null) TextButton(onClick = { onSend(link) }, modifier = Modifier.testTag("recipe_share_send")) { Text("Send…") }
        },
    )
}

@Composable
private fun StepRow(number: Int, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(
            modifier = Modifier.size(26.dp).clip(CircleShape).background(BasilAccent),
            contentAlignment = Alignment.Center,
        ) { Text("$number", color = BasilOnAccent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold) }
        Text(text, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f).padding(top = 3.dp))
    }
}

@Composable
private fun ServingsStepper(recipe: Recipe, enabled: Boolean, onServings: (Int) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
            .padding(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(RecipeList.servingsText(recipe.servings), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text(
                if (recipe.baseServings != recipe.servings) {
                    "The recipe is for ${RecipeList.servingsText(recipe.baseServings).substringBefore(' ')}; amounts are scaled"
                } else {
                    "Amounts below are for this many"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        FilledTonalIconButton(
            onClick = { onServings(-1) },
            enabled = enabled && recipe.servings > 1,
            modifier = Modifier.testTag("recipe_servings_less"),
        ) { Icon(Icons.Default.Remove, contentDescription = "Fewer servings") }
        Spacer(Modifier.size(6.dp))
        FilledTonalIconButton(
            onClick = { onServings(1) },
            enabled = enabled,
            modifier = Modifier.testTag("recipe_servings_more"),
        ) { Icon(Icons.Default.Add, contentDescription = "More servings") }
    }
}

@Composable
private fun IngredientRow(
    ingredient: RecipeIngredient,
    enabled: Boolean = true,
    onAmountCheck: ((Int, Boolean) -> Unit)? = { _, _ -> },
    // A count that reads with its words ("6 chicken nuggets") can pick the one it goes with; null can't
    onCountLabel: ((Int, String) -> Unit)? = null,
) {
    var labelling by remember { mutableStateOf(false) }
    val canLabel = onCountLabel != null && ingredient.countChips.isNotEmpty()
    val (icon, tint) = when {
        ingredient.inStock -> Icons.Default.Check to MaterialTheme.colorScheme.secondary
        ingredient.onList -> Icons.Default.ShoppingCart to AmberContent
        else -> Icons.Default.ErrorOutline to RedContent
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape).background(tint.copy(alpha = 0.16f)),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(16.dp)) }
        Column(modifier = Modifier.weight(1f)) {
            Text(ingredient.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            ingredient.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            Text(
                ingredient.status,
                style = MaterialTheme.typography.bodySmall,
                color = if (ingredient.inStock) MaterialTheme.colorScheme.onSurfaceVariant else tint,
            )
        }
        if (canLabel) {
            TextButton(onClick = { labelling = true }, enabled = enabled, modifier = Modifier.testTag("count_label")) {
                Text(ingredient.amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            }
        } else {
            Text(ingredient.amount, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
        }
    }
    ingredient.check?.let { AmountCheckCard(it, enabled, onAmountCheck) }
    if (labelling && onCountLabel != null) {
        CountLabelDialog(ingredient, onPick = { label ->
            labelling = false
            if (label != ingredient.amount) onCountLabel(ingredient.id, label)
        }, onDismiss = { labelling = false })
    }
}

/** Basil Server's question about an amount that looks like the wrong unit, with its fix, as on Basil Web. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountCheckCard(check: AmountCheck, enabled: Boolean, onAmountCheck: ((Int, Boolean) -> Unit)?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(AmberContainer)
            .padding(10.dp)
            .testTag("amount_check_${check.recipePosId}"),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AmberContent, modifier = Modifier.size(16.dp).padding(top = 2.dp))
            Text(check.ask, style = MaterialTheme.typography.bodySmall, color = AmberContent)
        }
        if (onAmountCheck != null) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(onClick = { onAmountCheck(check.recipePosId, true) }, enabled = enabled) { Text(check.fix) }
            TextButton(onClick = { onAmountCheck(check.recipePosId, false) }, enabled = enabled) { Text(check.keep) }
        }
    }
}
