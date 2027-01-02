package com.basil.grocyscanner.ui.screens

import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.IconButton
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.BoxScope
import androidx.activity.compose.BackHandler
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilScrim
import com.basil.grocyscanner.ui.components.ForwardScannerKeys
import com.basil.grocyscanner.ui.components.SaladToss
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.outlined.ThumbUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.outlined.TakeoutDining
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealSlot
import com.basil.grocyscanner.domain.model.MealRequest
import com.basil.grocyscanner.domain.model.MealIngredient
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.ui.MealIdeasUiState
import com.basil.grocyscanner.ui.sheetBelowHeader
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale

/**
 * Leftovers still good, leading What to eat's row ([MealIdeasCard]): for the meal [forMeal] names, each put in
 * it by [onPlan]; [planned] holds the product keys already sent to the plan, whose buttons stay off.
 */
class LeftoverLead(
    val items: List<com.basil.grocyscanner.domain.model.InventoryItem>,
    val forMeal: String?,
    val today: LocalDate,
    val planned: Set<String> = emptySet(),
    val onPlan: (com.basil.grocyscanner.domain.model.InventoryItem) -> Unit = {},
)

/**
 * The Plan tab's What to eat, as on Basil Web: one card with one row, the leftovers still good first
 * ([leftovers], marked Leftover on their picture), then Gemini's Suggest, then the recipes stock covers
 * ([cookable]), each opened by a tap ([onOpenRecipe]) or planned ([onPlanRecipe]). With no leftovers it's
 * What can I make?.
 */
@Composable
fun MealIdeasCard(
    aiAvailable: Boolean,
    isLoading: Boolean,
    onSuggest: () -> Unit,
    cookable: List<com.basil.grocyscanner.domain.model.Recipe> = emptyList(),
    // Recipes people asked for: their tiles say who
    requests: List<com.basil.grocyscanner.domain.model.RecipeRequest> = emptyList(),
    onOpenRecipe: ((com.basil.grocyscanner.domain.model.Recipe) -> Unit)? = null,
    onPlanRecipe: ((com.basil.grocyscanner.domain.model.Recipe) -> Unit)? = null,
    leftovers: LeftoverLead? = null,
) {
    val lead = leftovers?.takeIf { it.items.isNotEmpty() }
    // Sunk into the page, not outlined: a helper beside the meals, quieter than they are
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth().testTag("plan_what_to_eat"),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // The sparkle is Gemini's: without AI, a card of recipes you can make, or leftovers, has none (as on web and iOS)
            if (aiAvailable || (cookable.isEmpty() && lead == null)) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(if (lead != null) "What to eat" else "What can I make?", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface)
                val sub = when {
                    lead != null -> "Leftovers first" + (lead.forMeal?.let { ", for $it" } ?: "")
                    cookable.isNotEmpty() -> null
                    aiAvailable -> "Meal ideas from your stock, using what's expiring first"
                    else -> "Turn on Gemini AI in Settings for meal ideas"
                }
                if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            // With tiles to show, Suggest is the row's card after the leftovers instead
            if (cookable.isEmpty() && lead == null) FilledTonalButton(
                onClick = onSuggest,
                enabled = aiAvailable && !isLoading,
                colors = HelperButtonColors(),
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier
                    .height(40.dp)
                    .widthIn(min = MealCardButtonWidth)
                    .testTag("plan_suggest_meals"),
            ) {
                Text("Suggest")
            }
        }
        if (cookable.isNotEmpty() || lead != null) CookableShelf(cookable, requests, aiAvailable, isLoading, onSuggest, onOpenRecipe, onPlanRecipe, lead)
    }
}

/**
 * Leftovers still good ([lead]), then a Suggest card when Gemini is on, then recipes stock covers, as picture
 * cards in a row that scrolls sideways: tapping a recipe opens it, as a meal on the plan does; Plan puts one
 * in a meal.
 */
@Composable
private fun CookableShelf(
    cookable: List<com.basil.grocyscanner.domain.model.Recipe>,
    requests: List<com.basil.grocyscanner.domain.model.RecipeRequest>,
    aiAvailable: Boolean,
    isLoading: Boolean,
    onSuggest: () -> Unit,
    onOpenRecipe: ((com.basil.grocyscanner.domain.model.Recipe) -> Unit)?,
    onPlanRecipe: ((com.basil.grocyscanner.domain.model.Recipe) -> Unit)?,
    lead: LeftoverLead?,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val outline = MaterialTheme.colorScheme.outline
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp),
        modifier = Modifier.fillMaxWidth().testTag("plan_cookable"),
    ) {
        if (lead != null) items(lead.items, key = { "leftover_${it.productKey}" }) { item ->
            LeftoverTile(item, lead)
        }
        if (aiAvailable) item(key = "ask") {
            Card(
                onClick = onSuggest,
                enabled = !isLoading,
                shape = cardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, outline.copy(alpha = 0.35f)),
                modifier = Modifier.width(CookableCardWidth).height(CookableCardHeight).testTag("plan_suggest_meals"),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
                    modifier = Modifier.fillMaxWidth().weight(1f).padding(10.dp),
                ) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(24.dp))
                    Text(if (isLoading) "Working…" else "Suggest", style = MaterialTheme.typography.titleSmall)
                    Text("New ideas from Gemini", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        items(cookable, key = { "recipe_${it.id}" }) { recipe ->
            val open = onOpenRecipe?.let { { it(recipe) } }
            Card(
                onClick = { open?.invoke() },
                enabled = open != null,
                shape = cardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface, disabledContainerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, outline.copy(alpha = 0.35f)),
                modifier = Modifier.width(CookableCardWidth).height(CookableCardHeight).testTag("plan_cookable_${recipe.id}"),
            ) {
                val fallback: @Composable () -> Unit = {
                    Box(modifier = Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
                    }
                }
                Box(modifier = Modifier.fillMaxWidth().height(96.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
                    if (recipe.pictureUrl != null) {
                        coil.compose.SubcomposeAsyncImage(
                            model = recipe.pictureUrl,
                            contentDescription = null,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            loading = { fallback() },
                            error = { fallback() },
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        fallback()
                    }
                }
                Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp).weight(1f)) {
                    Text(recipe.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    val q = requests.firstOrNull { it.recipeId == recipe.id }
                    Row(verticalAlignment = Alignment.Top) {
                        q?.let {
                            Icon(if (q.mine) Icons.Filled.ThumbUp else Icons.Outlined.ThumbUp, contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp).size(13.dp))
                            Spacer(Modifier.width(4.dp))
                        }
                        Text(com.basil.grocyscanner.domain.model.Cookable.note(recipe, q), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2,
                            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.weight(1f))
                    if (onPlanRecipe != null) FilledTonalButton(
                        onClick = { onPlanRecipe(recipe) },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier.height(36.dp).testTag("plan_cookable_plan_${recipe.id}"),
                    ) {
                        Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Plan")
                    }
                }
            }
        }
    }
}

/** A leftover still good, first in What to eat's row: its picture marked Leftover, how long it's good, and Plan. */
@Composable
private fun LeftoverTile(item: com.basil.grocyscanner.domain.model.InventoryItem, lead: LeftoverLead) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.width(CookableCardWidth).height(CookableCardHeight).testTag("plan_leftover_tile_${item.productKey}"),
    ) {
        val fallback: @Composable () -> Unit = {
            Box(modifier = Modifier.fillMaxWidth().height(96.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.TakeoutDining, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
            }
        }
        Box(modifier = Modifier.fillMaxWidth().height(96.dp).background(MaterialTheme.colorScheme.surfaceVariant)) {
            if (item.imageUrl != null) {
                coil.compose.SubcomposeAsyncImage(
                    model = item.imageUrl,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    loading = { fallback() },
                    error = { fallback() },
                    modifier = Modifier.matchParentSize(),
                )
            } else {
                fallback()
            }
            // What sets it apart from the recipes after it in the row
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                modifier = Modifier.align(Alignment.TopStart).padding(6.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)) {
                    Icon(Icons.Outlined.TakeoutDining, contentDescription = null, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Leftover", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp).weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            com.basil.grocyscanner.domain.model.Leftovers.dueDate(item)?.let { due ->
                Text(goodUntil(due, lead.today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
            }
            Spacer(Modifier.weight(1f))
            FilledTonalButton(
                onClick = { lead.onPlan(item) },
                enabled = item.productKey !in lead.planned,
                contentPadding = PaddingValues(horizontal = 14.dp),
                modifier = Modifier.height(36.dp).testTag("plan_leftover_${item.productKey}"),
            ) {
                Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Plan")
            }
        }
    }
}

private val CookableCardWidth = 150.dp
private val CookableCardHeight = 212.dp

// The buttons on the Plan tab's cards (Suggest, Plan, Done) share one width, so they line up
internal val MealCardButtonWidth = 88.dp

// On the sunken helper cards, the buttons are raised to the meal cards' color so they still show
@Composable
private fun HelperButtonColors() = ButtonDefaults.filledTonalButtonColors(containerColor = MaterialTheme.colorScheme.surface)

internal fun goodUntil(due: LocalDate, today: LocalDate): String = when (due) {
    today -> "Good through today"
    today.plusDays(1) -> "Good through tomorrow"
    else -> "Good until " + due.format(java.time.format.DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
}

/** What to ask Gemini, then its ideas, each with what it uses and a day to put it on, in a sheet up to Basil's header. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MealIdeasSheet(
    state: MealIdeasUiState,
    days: List<LocalDate>,
    today: LocalDate,
    // Grocy's meal plan sections, its user config; none skips that question
    sections: List<MealPlanSection>,
    onAdd: (MealSuggestion, LocalDate, MealPlanSection?) -> Unit,
    // The open meal they were asked from: Add to plan puts them there
    slot: MealSlot? = null,
    // Gemini, for the meal and eaters picked
    onSuggest: (MealRequest) -> Unit,
    // Back to the question, to change the meal or who's eating
    onAsk: () -> Unit,
    onDismiss: () -> Unit,
    // The household's pantry staples to see and change, with Basil Server (PantryStaplesPicker)
    staples: (@Composable () -> Unit)? = null,
) {
    // A sheet up to Basil's header, like Edit product: a swipe down, a tap above it or Back closes it
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        modifier = Modifier
            .sheetBelowHeader()
            .testTag("meal_ideas_card"),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
    ) {
        ForwardScannerKeys()
        // The question is only as tall as it needs, and the wait keeps that size; the ideas get the whole sheet
        val ideasShown = !state.asking && !state.isLoading && state.error == null
        // The question's height, for the wait to keep
        var formHeight by remember { mutableIntStateOf(0) }
        // The day and meal the first idea added was confirmed for; the rest follow it
        var confirmedSlot by remember(state.request) { mutableStateOf<MealSlot?>(null) }
        val plannedTo = remember(state.request) { mutableStateMapOf<String, MealSlot>() }
        val density = LocalDensity.current
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (ideasShown) Modifier.fillMaxHeight() else Modifier.padding(bottom = 16.dp))
                .navigationBarsPadding()
                .padding(start = 20.dp, end = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Meal ideas", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        when {
                            state.asking -> "From your stock, expiring items first"
                            state.request != null -> "${state.request.label} · expiring items first"
                            else -> "From your stock, expiring items first"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (!state.asking && !state.isLoading && state.adding == null) {
                    TextButton(onClick = onAsk, modifier = Modifier.testTag("meal_ideas_change")) {
                        Text("Change")
                    }
                    state.request?.let { request ->
                        TextButton(onClick = { onSuggest(request) }, modifier = Modifier.testTag("meal_ideas_retry")) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (state.error != null) "Try again" else "New ideas")
                        }
                    }
                }
            }
            Spacer(modifier = Modifier.height(12.dp))

            Column(modifier = Modifier.padding(end = 12.dp).weight(1f, fill = false)) { when {
                state.asking -> Box(Modifier.onSizeChanged { formHeight = it.height }) {
                    MealRequestForm(
                        initial = state.request,
                        sections = sections,
                        onSubmit = onSuggest,
                        staples = staples,
                    )
                }
                state.isLoading -> Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (formHeight > 0) Modifier.height(with(density) { formHeight.toDp() })
                            else Modifier.heightIn(min = 320.dp)
                        )
                        .testTag("meal_ideas_loading"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    SaladToss(cutout = BasilSheet)
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        state.loadingStep ?: "Looking through your stock…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        "This takes a while.\nIf you leave, Basil will notify you when ready.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                state.error != null -> Text(
                    state.error,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(vertical = 24.dp),
                )
                else -> LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 20.dp),
                ) {
                    items(state.suggestions, key = { it.title }) { suggestion ->
                        SuggestionCard(
                            suggestion = suggestion,
                            picture = state.pictures[suggestion.title],
                            days = days,
                            today = today,
                            sections = sections,
                            slot = confirmedSlot ?: slot,
                            confirmed = confirmedSlot != null,
                            plannedFor = plannedTo[suggestion.title],
                            isAdding = state.adding == suggestion.title,
                            addingStep = state.addingStep,
                            isAdded = suggestion.title in state.added,
                            busy = state.adding != null,
                            onAdd = { day, section ->
                                MealSlot(day, section).let {
                                    confirmedSlot = it
                                    plannedTo[suggestion.title] = it
                                }
                                onAdd(suggestion, day, section)
                            },
                        )
                    }
                }
            } }
        }
    }
}

/**
 * The question before Gemini is asked: which meal, who's eating, and anything else to
 * bear in mind. A kids' dinner and a breakfast want different ideas.
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun MealRequestForm(
    initial: MealRequest?,
    sections: List<MealPlanSection>,
    onSubmit: (MealRequest) -> Unit,
    staples: (@Composable () -> Unit)? = null,
) {
    // The usual meals, and any other meal Grocy's plan has a section for
    val meals = remember(sections, initial) {
        val known = MealRequest.MEALS.map { it.lowercase() }.toSet()
        MealRequest.MEALS + (sections.map { it.name.trim() } + listOfNotNull(initial?.meal))
            .filter { it.isNotEmpty() && it.lowercase() !in known }
            .distinctBy { it.lowercase() }
    }
    var meal by rememberSaveable(initial) { mutableStateOf(initial?.meal ?: MealRequest.mealFor(LocalTime.now())) }
    var eaters by rememberSaveable(initial) { mutableStateOf(initial?.eaters ?: MealRequest.EVERYONE) }
    var note by rememberSaveable(initial) { mutableStateOf(initial?.note.orEmpty()) }
    val submit = { onSubmit(MealRequest(meal = meal, eaters = eaters, note = note.trim())) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("What are you planning?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                meals.forEach { option ->
                    FilterChip(
                        selected = meal == option,
                        onClick = { meal = option },
                        label = { Text(option) },
                        modifier = Modifier.testTag("meal_request_meal_$option"),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("Who's eating?", style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MealRequest.EATERS.forEach { option ->
                    FilterChip(
                        selected = eaters == option,
                        onClick = { eaters = option },
                        label = { Text(option) },
                        modifier = Modifier.testTag("meal_request_eaters_$option"),
                    )
                }
            }
        }
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(200) },
            label = { Text("Anything else? (optional)") },
            placeholder = { Text("e.g. quick, vegetarian, no nuts") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Go),
            keyboardActions = androidx.compose.foundation.text.KeyboardActions(onGo = { submit() }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("meal_request_note"),
        )
        staples?.invoke()
        Button(
            onClick = submit,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("meal_request_submit"),
        ) {
            Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text("Suggest ${meal.lowercase()} ideas")
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SuggestionCard(
    suggestion: MealSuggestion,
    // The dish, drawn with the ideas: the card's header when there is one
    picture: java.io.File?,
    days: List<LocalDate>,
    today: LocalDate,
    sections: List<MealPlanSection>,
    // Where Add to plan puts it: the meal asked about, or the one the first idea went to
    slot: MealSlot?,
    // An earlier idea's day and meal were confirmed: Add to plan goes straight to [slot]
    confirmed: Boolean,
    // Where this one went, once planned
    plannedFor: MealSlot?,
    isAdding: Boolean,
    addingStep: String?,
    isAdded: Boolean,
    busy: Boolean,
    onAdd: (LocalDate, MealPlanSection?) -> Unit,
) {
    var showSteps by remember { mutableStateOf(false) }
    // Confirming the day and meal before the first idea goes in the plan
    var confirming by remember { mutableStateOf(false) }
    var pickedDay by remember { mutableStateOf<LocalDate?>(null) }
    var pickedSection by remember { mutableStateOf<MealPlanSection?>(null) }
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        if (picture != null) {
            coil.compose.AsyncImage(
                model = picture,
                contentDescription = null,
                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f)
                    .testTag("meal_idea_picture"),
            )
        }
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(suggestion.title, style = MaterialTheme.typography.titleLarge)
            if (suggestion.summary.isNotBlank()) {
                Text(suggestion.summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            // What it uses, the expiring ones picked out
            if (suggestion.uses.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    val expiring = suggestion.usesExpiring.map { it.lowercase() }.toSet()
                    suggestion.uses.forEach { name ->
                        val isExpiring = name.lowercase() in expiring
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isExpiring) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                        ) {
                            Text(
                                name,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (isExpiring) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }
            if (suggestion.missing.isNotEmpty()) {
                Text(
                    "Also needs: ${suggestion.missing.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // Every ingredient with its amount: from stock, a staple, or to buy
            if (showSteps && suggestion.ingredients.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.testTag("meal_idea_ingredients")) {
                    Text("Ingredients", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    val order = listOf(MealIngredient.FROM_STOCK, MealIngredient.FROM_BUY, MealIngredient.FROM_STAPLE)
                    suggestion.ingredients.sortedBy { order.indexOf(it.from) }.forEach { ingredient ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                ingredient.amountText.ifBlank { "·" },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.widthIn(min = 56.dp),
                            )
                            Text(
                                ingredient.name + when (ingredient.from) {
                                    MealIngredient.FROM_BUY -> " (to buy)"
                                    MealIngredient.FROM_STAPLE -> " (staple)"
                                    else -> ""
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (ingredient.from == MealIngredient.FROM_STOCK) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            if (showSteps && suggestion.steps.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    suggestion.steps.forEachIndexed { index, step ->
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("${index + 1}.", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text(step, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                if (suggestion.steps.isNotEmpty()) {
                    TextButton(onClick = { showSteps = !showSteps }) {
                        Text(if (showSteps) "Hide steps" else "How to make it")
                        Icon(if (showSteps) Icons.Default.ExpandLess else Icons.Default.ExpandMore, contentDescription = null)
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                when {
                    isAdded -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(start = 8.dp),
                    ) {
                        Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(18.dp))
                        Text(
                            plannedFor?.let { "Planned for " + slotLabel(it, today, capitalize = false) } ?: "Planned",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.secondary,
                        )
                    }
                    isAdding -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        addingStep?.let {
                            Text(it, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    !confirming -> FilledTonalButton(
                        onClick = {
                            // Once the first idea's meal and day are confirmed, the rest go there too
                            if (confirmed && slot != null) {
                                onAdd(slot.date, slot.section)
                            } else {
                                confirming = true
                                pickedDay = slot?.date
                                pickedSection = slot?.section
                            }
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("meal_idea_add"),
                    ) {
                        Icon(Icons.Default.EventAvailable, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Add to plan")
                    }
                }
            }

            // The first idea added: the day and meal, the ones it was asked for already picked
            if (confirming && !isAdded && !isAdding) {
                PickLabel("Which day?")
                ChipRow {
                    days.forEach { option ->
                        val label = when (option) {
                            today -> "Today"
                            today.plusDays(1) -> "Tomorrow"
                            else -> option.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
                        }
                        PickChip(label, enabled = !busy, highlighted = option == pickedDay) { pickedDay = option }
                    }
                }
                if (sections.isNotEmpty()) {
                    PickLabel("Which meal?")
                    ChipRow {
                        sections.forEach { section ->
                            PickChip(section.name, enabled = !busy, highlighted = section.id == pickedSection?.id) { pickedSection = section }
                        }
                    }
                }
                val day = pickedDay
                val ready = day != null && (sections.isEmpty() || pickedSection != null)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(onClick = { confirming = false }) { Text("Cancel") }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = {
                            confirming = false
                            onAdd(day!!, pickedSection.takeIf { sections.isNotEmpty() })
                        },
                        enabled = ready && !busy,
                        modifier = Modifier.testTag("meal_idea_confirm"),
                    ) {
                        Text(
                            if (ready) "Add to " + slotLabel(MealSlot(day!!, pickedSection.takeIf { sections.isNotEmpty() }), today, capitalize = false)
                            else "Add to plan",
                        )
                    }
                }
            }
        }
    }
}

// "breakfast tomorrow", "dinner on Monday", or just "Saturday" without sections
private fun slotLabel(slot: MealSlot, today: LocalDate, capitalize: Boolean = true): String {
    val day = when (slot.date) {
        today -> "today"
        today.plusDays(1) -> "tomorrow"
        else -> slot.date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    }
    val section = slot.section?.name ?: return if (capitalize) day.replaceFirstChar { it.uppercase() } else day
    return if (slot.date == today || slot.date == today.plusDays(1)) "${section.lowercase()} $day" else "${section.lowercase()} on $day"
}

@Composable
private fun PickLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipRow(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        content()
    }
}

@Composable
private fun PickChip(label: String, enabled: Boolean, highlighted: Boolean = false, onClick: () -> Unit) {
    // The one it was asked for stands out, so keeping it is one tap
    if (highlighted) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(40.dp),
        ) { Text(label) }
    } else {
        OutlinedButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp),
            modifier = Modifier.height(40.dp),
        ) { Text(label) }
    }
}
