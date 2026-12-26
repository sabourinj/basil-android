package com.basil.grocyscanner.ui.screens

import com.basil.grocyscanner.ui.components.PinnedFooterBox
import com.basil.grocyscanner.ui.components.PinnedFooterDefaults
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.fadeIn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LocalPinnableContainer
import androidx.compose.ui.layout.PinnableContainer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.zIndex
import com.basil.grocyscanner.domain.model.MealPlanSectionEntries
import kotlin.math.roundToInt
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.EditCalendar
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.outlined.TakeoutDining
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextAlign
import com.basil.grocyscanner.domain.model.MealSlot
import com.basil.grocyscanner.ui.components.ChoiceChip
import com.basil.grocyscanner.ui.components.ChoiceChips
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilScrim
import java.time.LocalTime
import androidx.compose.ui.draw.alpha
import androidx.compose.material3.FilledTonalButton
import com.basil.grocyscanner.domain.model.mealIsOver
import com.basil.grocyscanner.domain.model.parseMealTime
import kotlin.math.abs
import kotlinx.coroutines.launch
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import java.time.format.FormatStyle
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.VisibilityOff
import com.basil.grocyscanner.domain.model.HiddenSchoolMeal
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.SubcomposeAsyncImage
import com.basil.grocyscanner.ui.components.ZoomablePhoto
import com.basil.grocyscanner.ui.components.largerPicture
import com.basil.grocyscanner.domain.model.MealPlanDay
import com.basil.grocyscanner.domain.model.MealPlanEntry
import com.basil.grocyscanner.domain.model.MealPlanSection
import com.basil.grocyscanner.domain.model.MealPlanKind
import com.basil.grocyscanner.domain.model.MealPlanAddition
import com.basil.grocyscanner.domain.model.ProductStock
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.FloatingActionButton
import com.basil.grocyscanner.ui.MealPlanUiState
import com.basil.grocyscanner.ui.MealIdeasUiState
import com.basil.grocyscanner.domain.model.MealRequest
import com.basil.grocyscanner.domain.model.MealSuggestion
import com.basil.grocyscanner.ui.components.StockIcons
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import com.basil.grocyscanner.ui.theme.AmberContainer
import com.basil.grocyscanner.ui.theme.AmberContent

/** Grocy's meal planner, a week at a time: what's planned each day and whether stock covers it. */
@Composable
fun PlanScreen(
    state: MealPlanUiState,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onThisWeek: () -> Unit,
    onRetry: () -> Unit,
    mealIdeas: MealIdeasUiState,
    // Gemini is on, with a key: meal ideas can be asked for
    aiAvailable: Boolean,
    // Opens meal ideas on their question; [onRequestMeals] then asks Gemini
    // The open meal the card sits in, which the ideas default to
    onSuggestMeals: (MealSlot?) -> Unit,
    onRequestMeals: (MealRequest) -> Unit,
    onAddMealIdea: (MealSuggestion, LocalDate, MealPlanSection?) -> Unit,
    onDismissMealIdeas: () -> Unit,
    // Plan on screen with Basil in front (true) or not: meal idea news is shown here or notified
    onPlanOnScreen: (Boolean) -> Unit = {},
    onSetMealDone: (MealPlanEntry, Boolean) -> Unit = { _, _ -> },
    onDeleteMeal: (MealPlanEntry) -> Unit = {},
    // A note's new text
    onEditNote: (MealPlanEntry, String) -> Unit = { _, _ -> },
    // The entry, its new day, and its new section (null: leave it be)
    onMoveMeal: (MealPlanEntry, LocalDate, Int?) -> Unit = { _, _, _ -> },
    // A school meal (Basil Server's school menu) stays on its day: it's hidden for the day, and shown again
    onHideSchoolMeal: (MealPlanEntry) -> Unit = {},
    onShowSchoolMeal: (HiddenSchoolMeal) -> Unit = {},
    // A school meal's kid is having it, or isn't: the entry and the kid's user id
    onToggleSchoolKid: (MealPlanEntry, Int) -> Unit = { _, _ -> },
    // What's in stock, for the leftovers the open meal offers
    stock: List<com.basil.grocyscanner.domain.model.InventoryItem> = emptyList(),
    onPlanLeftover: (com.basil.grocyscanner.domain.model.InventoryItem, MealSlot) -> Unit = { _, _ -> },
    // Adding a recipe, product or note: the + button and each empty meal's chip
    canAdd: Boolean = true,
    recipes: List<com.basil.grocyscanner.domain.model.Recipe> = emptyList(),
    recipesLoading: Boolean = false,
    // Recipes people asked for (Basil Server): first in What can I make? and the Add sheet
    recipeRequests: List<com.basil.grocyscanner.domain.model.RecipeRequest> = emptyList(),
    onLoadRecipes: () -> Unit = {},
    // Stock amounts are known: product meals and choices say whether they're in stock
    showStock: Boolean = true,
    onAddToPlan: (MealPlanAddition, LocalDate, MealPlanSection?) -> Unit = { _, _, _ -> },
    // Saving leftovers, from the meal under way and the leftovers to eat; null when stock can't be changed
    onSaveLeftovers: (() -> Unit)? = null,
    // Settings' Days to show: how many days are on screen, from [MealPlanUiState.start]
    planDays: Int = 7,
    // A meal tapped: opens its recipe's card or its product, and says whether it could (as on Basil Web).
    // Otherwise a note's instructions open under it, or its ⋯ menu opens.
    onOpenEntry: (MealPlanEntry) -> Boolean = { false },
    // A recipe in What can I make? tapped: opens its card, as a meal's does; null when recipes can't be seen
    onOpenRecipe: ((Int) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> onPlanOnScreen(true)
                Lifecycle.Event.ON_PAUSE -> onPlanOnScreen(false)
                else -> Unit
            }
        }
        // Adding catches up to the current state, so an open app reports Plan straight away
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            onPlanOnScreen(false)
        }
    }
    var moving by remember { mutableStateOf<MealPlanEntry?>(null) }
    // A leftover being planned, and the open meal it was offered in
    var placingLeftover by remember { mutableStateOf<Pair<com.basil.grocyscanner.domain.model.InventoryItem, MealSlot>?>(null) }
    // A recipe from What can I make? being planned, and the open meal it was offered in
    var placingRecipe by remember { mutableStateOf<Pair<com.basil.grocyscanner.domain.model.Recipe, MealSlot>?>(null) }
    // What can I make? needs the recipes, and keeps its order while the app is open
    if (onOpenRecipe != null) LaunchedEffect(Unit) { if (recipes.isEmpty()) onLoadRecipes() }
    val shuffle = remember { mutableMapOf<Int, Double>() }
    val cookable = remember(recipes, recipeRequests) { com.basil.grocyscanner.domain.model.Cookable.of(recipes, { id -> shuffle.getOrPut(id) { Math.random() } }, recipeRequests) }
    // Leftovers sent to Grocy: their buttons stay off until the plan reloads without them
    var plannedLeftovers by remember { mutableStateOf(setOf<String>()) }
    var deleting by remember { mutableStateOf<MealPlanEntry?>(null) }
    var editingNote by remember { mutableStateOf<MealPlanEntry?>(null) }
    // The Add sheet, open on an empty meal (its slot) or from the + button (no slot)
    var adding by remember { mutableStateOf<AddTarget?>(null) }
    // Picked from the + button: the meal it goes in comes next
    var placing by remember { mutableStateOf<MealPlanAddition?>(null) }

    // ---- A meal held down and dragged to another upcoming meal ----
    var drag by remember { mutableStateOf<MealDrag?>(null) }
    // The finger's height in the list, and the meal it's over
    var dragY by remember { mutableFloatStateOf(0f) }
    var dropTarget by remember { mutableStateOf<MealPeriod?>(null) }
    var listTop by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val now = LocalTime.now()
    // Today led by its meal under way (or next), then the days as compact cards
    val week0 = state.week?.let { it.copy(days = it.days.take(planDays)) }
    val page = week0?.let { planPage(it, today, now) }
    // On today's page, leftovers for the next meal with nothing planned, and meal ideas for the
    // open meal after that (or the same one). Leftovers already on this week's plan aren't offered
    // again. They stay while a meal is dragged, so the page doesn't move under the finger.
    val placed = week0?.takeIf { page?.tonight != null }?.let { week ->
        val plannedTitles = com.basil.grocyscanner.domain.model.Leftovers.plannedIn(week.days, today)
        val openMeals = week.openMeals(today, now).take(2).toList()
        placeOpenMeals(openMeals) { open ->
            com.basil.grocyscanner.domain.model.Leftovers.stillGood(stock, open.date, plannedTitles)
        }
    }.orEmpty()
    // Where each meal still to come is on screen, in root coordinates: a planned meal's lines, an
    // open meal's chip. A day's card holds several meals, so the list's rows can't say.
    val dropZones = remember { HashMap<MealPeriod, androidx.compose.ui.geometry.Rect>() }
    // The finger across the screen, in root coordinates
    var dragX by remember { mutableFloatStateOf(0f) }
    fun periodAt(y: Float): MealPeriod? = dropZones.entries.firstOrNull { it.value.contains(Offset(dragX, y + listTop)) }?.key
    fun updateTarget() {
        val target = periodAt(dragY)
        if (target != dropTarget) {
            dropTarget = target
            if (target != null) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    fun endDrag(drop: Boolean) {
        val d = drag
        val target = dropTarget
        drag = null
        dropTarget = null
        if (drop && d != null && target != null && target != d.from) onMoveMeal(d.entry, target.date, target.sectionId)
    }
    // Held near the top or bottom edge, the list scrolls to reach the meals beyond it
    LaunchedEffect(drag != null) {
        if (drag == null) return@LaunchedEffect
        val edge = with(density) { 88.dp.toPx() }
        val maxStep = with(density) { 14.dp.toPx() }
        while (true) {
            val height = listState.layoutInfo.viewportSize.height.toFloat()
            val step = when {
                dragY < edge -> -maxStep * (1f - dragY / edge).coerceIn(0f, 1f)
                dragY > height - edge -> maxStep * ((dragY - (height - edge)) / edge).coerceIn(0f, 1f)
                else -> 0f
            }
            if (step != 0f) listState.scrollBy(step)
            updateTarget()
            withFrameNanos { }
        }
    }

    // A swipe across the screen turns the week: left for the next, right for the last
    val scope = rememberCoroutineScope()
    val swipe = remember { Animatable(0f) }
    var widthPx by remember { mutableFloatStateOf(1f) }
    val canSwipe = !mealIdeas.isOpen && moving == null && deleting == null && placingLeftover == null && drag == null &&
        adding == null && placing == null

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .widthIn(max = 720.dp)
                .fillMaxSize()
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .onGloballyPositioned { listTop = it.positionInRoot().y }
                .pointerInput(canSwipe) {
                    if (!canSwipe) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val x = swipe.value
                            scope.launch {
                                if (abs(x) > widthPx * 0.2f) {
                                    val next = x < 0
                                    swipe.animateTo(if (next) -widthPx else widthPx, tween(140))
                                    if (next) onNextWeek() else onPreviousWeek()
                                    // The new week comes in from the side the finger came from
                                    swipe.snapTo(if (next) widthPx * 0.3f else -widthPx * 0.3f)
                                    swipe.animateTo(0f, tween(220))
                                } else {
                                    swipe.animateTo(0f, spring())
                                }
                            }
                        },
                        onDragCancel = { scope.launch { swipe.animateTo(0f, spring()) } },
                    ) { change, dragAmount ->
                        change.consume()
                        scope.launch { swipe.snapTo(swipe.value + dragAmount) }
                    }
                }
                .graphicsLayer {
                    translationX = swipe.value
                    alpha = 1f - (abs(swipe.value) / widthPx).coerceAtMost(0.6f)
                }
                .testTag("plan_list"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(RowGap),
        ) {
            item(key = "week_switcher") {
                WeekSwitcher(
                    start = state.start,
                    today = today,
                    onPreviousWeek = onPreviousWeek,
                    onNextWeek = onNextWeek,
                    onThisWeek = onThisWeek,
                    days = planDays,
                )
            }

            val week = week0
            // Yesterday's meals nobody ticked off, so it needn't be swiped back to
            val unfinished = week?.takeIf { state.start == today }?.unfinishedBefore.orEmpty()
            if (unfinished.isNotEmpty()) {
                item(key = "not_done") {
                    NotDoneCard(entries = unfinished, onDone = { onSetMealDone(it, true) })
                }
            }
            // A meal, large as the meal Plan leads with or as a line of a day's card
            val entryCard: @Composable (MealPlanEntry, DayMeal, EntryLook, Boolean) -> Unit = { entry, meal, look, labelled ->
                EntryCard(
                    entry = entry,
                    look = look,
                    label = meal.section.takeIf { labelled },
                    // A day gone by fades as a whole
                    past = meal.past && !meal.period.date.isBefore(today),
                    stock = if (showStock) entry.productStock(stock) else null,
                    onToggleDone = { onSetMealDone(entry, !entry.done) },
                    onMove = { moving = entry },
                    onDelete = { deleting = entry },
                    onEditNote = if (entry.kind == MealPlanKind.NOTE && !entry.school) ({ editingNote = entry }) else null,
                    onOpen = { onOpenEntry(entry) },
                    onHide = { onHideSchoolMeal(entry) },
                    hideLabel = entry.day?.let { dayWord(it, today) },
                    onToggleKid = { onToggleSchoolKid(entry, it) },
                    // Eaten at school, or a leftover already: no leftovers to save
                    onSaveLeftovers = if (look == EntryLook.HERO && !entry.school && !entry.isLeftover(stock)) onSaveLeftovers else null,
                    leftover = entry.isLeftover(stock),
                    lifted = drag?.entry?.id == entry.id,
                    // A school meal stays on the school's day
                    dragEnabled = !entry.school && (drag == null || drag?.entry?.id == entry.id),
                    onDragStart = { pointer, grab ->
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        dragX = pointer.x
                        dragY = pointer.y - listTop
                        drag = MealDrag(entry, meal.period, grab.y)
                        dropTarget = meal.period.takeIf { !meal.past }
                    },
                    onDrag = { pointer ->
                        dragX = pointer.x
                        dragY = pointer.y - listTop
                        updateTarget()
                    },
                    onDragEnd = { dropped -> endDrag(dropped) },
                )
            }
            // A day as a card of compact lines; with nothing planned, one dashed line. Each meal still to
            // come has a chip to add to it, which also takes a dragged meal.
            val target = dropTarget.takeIf { drag != null }
            val dayCard: @Composable (PlanDay, Boolean) -> Unit = { day, header ->
                val dayPast = day.date.isBefore(today)
                val addTo = if (canAdd) day.open else emptyList()
                val onAdd: (MealPlanSection?) -> Unit = { section -> adding = AddTarget(MealSlot(day.date, section)) }
                // School meals hidden for the day, each with a chip to show it again
                val shows = if (canAdd && !dayPast) day.meals.mapNotNull { m -> week?.hiddenSchoolMeal(day.date, m.section?.id)?.let { it to m.section } } else emptyList()
                // Later today (the card with a title) comes next: a light tint and a step larger than the days
                // after it, still well below the meal under way
                val soon = day.title != null
                if (day.planned.isEmpty()) {
                    BareDay(day, today, addTo, dropZones, target, onAdd, shows, onShowSchoolMeal)
                } else {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (soon) {
                                MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f).compositeOver(MaterialTheme.colorScheme.surface)
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                        ),
                        border = BorderStroke(1.dp, if (soon) MaterialTheme.colorScheme.secondary.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .alpha(if (dayPast) 0.6f else 1f)
                            .testTag(if (header) "plan_day_${day.date}" else "plan_earlier"),
                    ) {
                        Column(modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = if (header) 10.dp else 4.dp, bottom = 6.dp)) {
                            if (header) DayTitle(day, today)
                            day.planned.forEachIndexed { i, meal ->
                                if (i > 0) androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                                DropZone(
                                    period = meal.period.takeIf { !meal.past && !dayPast },
                                    zones = dropZones,
                                    highlighted = target == meal.period,
                                ) {
                                    Column { meal.entries.forEachIndexed { j, entry -> entryCard(entry, meal, if (soon) EntryLook.SOON else EntryLook.LINE, j == 0) } }
                                }
                            }
                            if (addTo.isNotEmpty() || shows.isNotEmpty()) {
                                AddChips(addTo, dropZones, target, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp), onAdd = onAdd, shows = shows, onShow = onShowSchoolMeal)
                            }
                        }
                    }
                }
            }

            when {
                week != null && page != null -> {
                    val tonight = page.tonight
                    if (tonight == null && week.mealCount == 0 && !state.isLoading) {
                        item(key = "empty_week") {
                            Text(
                                "Nothing planned for ${if (planDays == 1) "this day" else "these $planDays days"}. Plan meals here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                    }
                    if (tonight != null) {
                        val focus = tonight.focus
                        item(key = "focus_head") {
                            PlanHeading(
                                text = tonight.title + when {
                                    focus.section == null -> ""
                                    focus.underWay -> " · now"
                                    else -> " · next"
                                },
                                now = focus.underWay,
                                end = focus.section?.timeInfo?.let(::mealTimeLabel),
                                first = true,
                            )
                        }
                        // Each meal it leads with, large; of several at its time, each says which it is
                        val several = tonight.meals.size > 1
                        tonight.meals.forEach { meal ->
                            item(key = "focus_meal_${meal.period.sectionId}") {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (several) meal.section?.let {
                                        Text(
                                            it.name,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.padding(start = 6.dp),
                                        )
                                    }
                                    DropZone(
                                        period = meal.period.takeIf { !meal.past },
                                        zones = dropZones,
                                        highlighted = target == meal.period,
                                        shape = RoundedCornerShape(if (meal.open) 20.dp else 24.dp),
                                    ) {
                                        Column(verticalArrangement = Arrangement.spacedBy(RowGap)) {
                                            if (meal.open) {
                                                NothingPlannedCard(meal.section, canAdd) { adding = AddTarget(MealSlot(today, meal.section)) }
                                                week.hiddenSchoolMeal(today, meal.section?.id)?.takeIf { canAdd }?.let { hidden ->
                                                    ShowSchoolChip(hidden, meal.section) { onShowSchoolMeal(hidden) }
                                                }
                                            } else {
                                                meal.entries.forEach { entryCard(it, meal, EntryLook.HERO, false) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (tonight.earlier.isNotEmpty()) {
                            item(key = "earlier_head") { PlanHeading("Earlier today") }
                            item(key = "earlier") { dayCard(PlanDay(today, tonight.earlier), false) }
                        }
                        placed.firstOrNull { it.leftovers.isNotEmpty() }?.let { cards ->
                            val sections = week.sections
                            item(key = "leftovers_head") {
                                PlanHeading("Leftovers to eat", sub = "for " + periodLabel(MealPeriod(cards.slot.date, cards.slot.section?.id), sections, today))
                            }
                            item(key = "leftovers") {
                                LeftoversShelf(
                                    leftovers = cards.leftovers,
                                    today = today,
                                    planned = plannedLeftovers,
                                    onPlan = { placingLeftover = it to cards.slot },
                                    onSave = onSaveLeftovers,
                                )
                            }
                        }
                        placed.firstOrNull { it.suggest }?.let { cards ->
                            item(key = "meal_ideas") {
                                MealIdeasCard(
                                    aiAvailable = aiAvailable,
                                    isLoading = mealIdeas.isLoading,
                                    onSuggest = { onSuggestMeals(cards.slot) },
                                    cookable = if (onOpenRecipe != null) cookable else emptyList(),
                                    requests = recipeRequests,
                                    onOpenRecipe = onOpenRecipe?.let { open -> { r -> open(r.id) } },
                                    onPlanRecipe = if (canAdd) ({ r -> placingRecipe = r to cards.slot }) else null,
                                )
                            }
                        }
                        item(key = "coming_head") { PlanHeading("Coming up") }
                        val later = tonight.later
                        if (later.planned.isNotEmpty() || (later.open.isNotEmpty() && canAdd)) {
                            item(key = "later_today") { dayCard(later, true) }
                        }
                    }
                    page.days.forEach { day -> item(key = "day_${day.date}") { dayCard(day, true) } }
                }
                state.error != null -> item(key = "error") { ErrorCard(message = state.error, onRetry = onRetry) }
                else -> item(key = "loading") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 200.dp),
                        contentAlignment = Alignment.Center,
                    ) { CircularProgressIndicator() }
                }
            }
            // A failed reload of a week that's already showing: say so, keep the week
            if (week != null && state.error != null) {
                item(key = "reload_error") { ErrorCard(message = state.error, onRetry = onRetry) }
            }
            // Room for the + button over the last meal
            item(key = "bottom_spacer") { Spacer(modifier = Modifier.height(if (canAdd) 88.dp else 24.dp)) }
        }

        // The meal being dragged, under the finger
        drag?.let { d ->
            val sections = state.week?.sections.orEmpty()
            DragGhost(
                entry = d.entry,
                target = dropTarget?.let { t -> periodLabel(t, sections, today) },
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .offset { IntOffset(0, (dragY - d.grabY).roundToInt()) }
                    .zIndex(2f),
            )
        }

        if (canAdd && drag == null && state.week != null) {
            FloatingActionButton(
                onClick = { adding = AddTarget(null) },
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(16.dp)
                    .testTag("plan_add_fab"),
            ) { Icon(Icons.Default.Add, contentDescription = "Add to the meal plan") }
        }

        if (mealIdeas.isOpen) {
            // Today, tomorrow and the day after, whichever days are on screen
            MealIdeasSheet(
                state = mealIdeas,
                days = (0L..2L).map { today.plusDays(it) },
                today = today,
                sections = state.week?.sections.orEmpty(),
                onAdd = onAddMealIdea,
                onSuggest = onRequestMeals,
                slot = mealIdeas.slot,
                onAsk = { onSuggestMeals(mealIdeas.slot) },
                onDismiss = onDismissMealIdeas,
            )
        }
    }

    placingRecipe?.let { (recipe, open) ->
        val sections = state.week?.sections.orEmpty()
        MealSlotSheet(
            title = "Plan ${recipe.name}",
            note = null,
            startDay = open.date,
            startSectionId = open.section?.id,
            sections = sections,
            today = today,
            actionLabel = "Plan",
            onPick = { day, sectionId ->
                placingRecipe = null
                onAddToPlan(MealPlanAddition.Recipe(recipe.id, recipe.servings.takeIf { it > 0 } ?: 1.0, recipe.name), day, sections.firstOrNull { it.id == sectionId })
            },
            onDismiss = { placingRecipe = null },
        )
    }

    placingLeftover?.let { (item, open) ->
        val sections = state.week?.sections.orEmpty()
        MealSlotSheet(
            title = "Plan ${item.name}",
            note = com.basil.grocyscanner.domain.model.Leftovers.dueDate(item)?.let { goodUntil(it, today) },
            startDay = open.date,
            startSectionId = open.section?.id,
            sections = sections,
            today = today,
            actionLabel = "Plan",
            onPick = { day, sectionId ->
                placingLeftover = null
                plannedLeftovers = plannedLeftovers + item.productKey
                onPlanLeftover(item, MealSlot(day, sections.firstOrNull { it.id == sectionId }))
            },
            onDismiss = { placingLeftover = null },
        )
    }

    adding?.let { target ->
        val sections = state.week?.sections.orEmpty()
        LaunchedEffect(Unit) { if (recipes.isEmpty()) onLoadRecipes() }
        AddMealSheet(
            where = target.slot?.let { periodLabel(MealPeriod(it.date, it.section?.id), sections, today) },
            recipes = recipes,
            recipesLoading = recipesLoading,
            requests = recipeRequests,
            stock = stock,
            showStock = showStock,
            day = target.slot?.date ?: today,
            onAdd = { addition ->
                adding = null
                val slot = target.slot
                if (slot != null) onAddToPlan(addition, slot.date, slot.section) else placing = addition
            },
            onDismiss = { adding = null },
        )
    }
    placing?.let { addition ->
        val sections = state.week?.sections.orEmpty()
        // The next meal with nothing planned, to start from
        val next = state.week?.nextOpenMeal(today, LocalTime.now())
        MealSlotSheet(
            title = "Plan ${addition.title}",
            startDay = next?.date ?: today,
            startSectionId = next?.section?.id,
            sections = sections,
            today = today,
            actionLabel = "Plan it",
            onPick = { day, sectionId ->
                placing = null
                onAddToPlan(addition, day, sections.firstOrNull { it.id == sectionId })
            },
            onDismiss = { placing = null },
        )
    }

    moving?.let { entry ->
        MoveMealSheet(
            entry = entry,
            sections = state.week?.sections.orEmpty(),
            today = today,
            onMove = { day, sectionId ->
                moving = null
                onMoveMeal(entry, day, sectionId)
            },
            onDismiss = { moving = null },
        )
    }
    editingNote?.let { entry ->
        EditNoteDialog(
            entry = entry,
            onSave = { text ->
                editingNote = null
                onEditNote(entry, text)
            },
            onDismiss = { editingNote = null },
        )
    }
    deleting?.let { entry ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${entry.title}?") },
            text = { Text("It comes off the meal plan.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        onDeleteMeal(entry)
                    },
                    modifier = Modifier.testTag("plan_delete_confirm"),
                ) { Text("Delete", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun MoveMealSheet(
    entry: MealPlanEntry,
    sections: List<MealPlanSection>,
    today: LocalDate,
    onMove: (LocalDate, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    MealSlotSheet(
        title = "Move ${entry.title}",
        startDay = entry.day ?: today,
        startSectionId = entry.sectionId,
        sections = sections,
        today = today,
        actionLabel = "Move",
        isChange = { day, sectionId -> day != entry.day || sectionId != entry.sectionId },
        onPick = onMove,
        onDismiss = onDismiss,
    )
}

/** Where a meal goes: a day, a week at a time, and which meal of it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MealSlotSheet(
    title: String,
    startDay: LocalDate,
    startSectionId: Int?,
    sections: List<MealPlanSection>,
    today: LocalDate,
    actionLabel: String,
    onPick: (LocalDate, Int?) -> Unit,
    onDismiss: () -> Unit,
    // A line under the title, e.g. how long a leftover keeps
    note: String? = null,
    // Whether the pick differs from where it is now; the button waits for one
    isChange: (LocalDate, Int?) -> Boolean = { _, _ -> true },
) {
    var day by remember(title) { mutableStateOf(startDay) }
    var sectionId by remember(title) { mutableStateOf(startSectionId?.takeIf { id -> sections.any { it.id == id } }) }
    // Pages of 7 days from today, like the plan itself, on the one holding [startDay]
    var weekStart by remember(title) {
        mutableStateOf(today.plusWeeks(Math.floorDiv(java.time.temporal.ChronoUnit.DAYS.between(today, startDay), 7L)))
    }
    val dayFormat = DateTimeFormatter.ofPattern("EEE d", Locale.getDefault())
    val rangeFormat = DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        PinnedFooterBox(footer = {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedButton(onClick = onDismiss, colors = PinnedFooterDefaults.outlinedButtonColors(), modifier = Modifier.weight(1f).height(52.dp)) { Text("Cancel") }
                Button(
                    onClick = { onPick(day, sectionId) },
                    enabled = isChange(day, sectionId),
                    modifier = Modifier.weight(1f).height(52.dp).testTag("move_save"),
                ) { Text(actionLabel) }
            }
        }) { footerSpace ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(start = 20.dp, end = 20.dp, bottom = 20.dp + footerSpace),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                note?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                Text("Day", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { weekStart = weekStart.minusWeeks(1) }, modifier = Modifier.testTag("move_prev_week")) {
                        Icon(Icons.Default.ChevronLeft, contentDescription = "Previous week")
                    }
                    Text(
                        weekStart.format(rangeFormat) + " – " + weekStart.plusDays(6).format(rangeFormat),
                        style = MaterialTheme.typography.titleSmall,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = { weekStart = weekStart.plusWeeks(1) }, modifier = Modifier.testTag("move_next_week")) {
                        Icon(Icons.Default.ChevronRight, contentDescription = "Next week")
                    }
                }
                ChoiceChips(
                    options = (0L..6L).map { offset ->
                        val date = weekStart.plusDays(offset)
                        ChoiceChip(date, if (date == today) "Today" else date.format(dayFormat))
                    },
                    selected = day,
                    onSelect = { day = it },
                    testTagPrefix = "move_day",
                )
                if (sections.isNotEmpty()) {
                    Text("Meal", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ChoiceChips(
                        options = sections.map { ChoiceChip<Int?>(it.id, it.name) },
                        selected = sectionId,
                        onSelect = { sectionId = it },
                        testTagPrefix = "move_section",
                    )
                }
            }
        }
    }
}

/** Yesterday's meals that weren't marked done, each with a Done button. */
@Composable
private fun NotDoneCard(entries: List<MealPlanEntry>, onDone: (MealPlanEntry) -> Unit) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("plan_not_done"),
    ) {
        Column(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp)) {
            Text("Yesterday · not marked done", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            entries.forEach { entry ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        entry.title,
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    FilledTonalButton(
                        onClick = { onDone(entry) },
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier
                            .padding(vertical = 4.dp)
                            .height(40.dp)
                            .widthIn(min = MealCardButtonWidth)
                            .testTag("plan_not_done_${entry.id}"),
                    ) { Text("Done") }
                }
            }
        }
    }
}

/** The [days] days on screen (Days to show): from today by default, that many back or on with the arrows, as Basil Web. */
@Composable
private fun WeekSwitcher(
    start: LocalDate,
    today: LocalDate,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onThisWeek: () -> Unit,
    days: Int = 7,
) {
    val n = days.toLong()
    val nDays = if (days == 1) "day" else "$days days"
    val title = when {
        days == 1 && start == today.minusDays(1) -> "Yesterday"
        days == 1 && start == today -> "Today"
        days == 1 && start == today.plusDays(1) -> "Tomorrow"
        start == today -> "Next $nDays"
        start == today.minusDays(n) -> "Last $nDays"
        start == today.plusDays(n) -> "The $nDays after"
        else -> "From ${start.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))}"
    }
    val end = start.plusDays(n - 1)
    val sameMonth = start.month == end.month
    val range = if (days == 1) {
        start.format(DateTimeFormatter.ofPattern("EEEE, MMM d", Locale.getDefault()))
    } else {
        start.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())) + " – " +
            end.format(DateTimeFormatter.ofPattern(if (sameMonth) "d" else "MMM d", Locale.getDefault()))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onPreviousWeek, modifier = Modifier.testTag("plan_prev_week")) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous $nDays")
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable(enabled = start != today, onClick = onThisWeek)
                    .padding(vertical = 6.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    if (start != today) "$range · tap for today" else range,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(onClick = onNextWeek, modifier = Modifier.testTag("plan_next_week")) {
                Icon(Icons.Default.ChevronRight, contentDescription = "Next $nDays")
            }
        }
    }
}

/** A heading on Plan: "Dinner · now" with a green dot, or "Leftovers to eat" with who they're for. */
@Composable
private fun PlanHeading(text: String, now: Boolean = false, end: String? = null, sub: String? = null, first: Boolean = false) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 4.dp, end = 6.dp, top = if (first) 0.dp else 8.dp),
    ) {
        if (now) {
            Box(
                modifier = Modifier
                    .size(9.dp)
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .background(MaterialTheme.colorScheme.secondary)
                    .testTag("plan_now"),
            )
        }
        Text(text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = muted, modifier = Modifier.alignByBaseline())
        sub?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = muted.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false).alignByBaseline())
        }
        Spacer(Modifier.weight(1f))
        end?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted, modifier = Modifier.alignByBaseline()) }
    }
}

/** A day's name and date, "Tomorrow  Tue, Dec 22"; or its card's title, "Later today". */
@Composable
private fun DayTitle(day: PlanDay, today: LocalDate, modifier: Modifier = Modifier) {
    val date = day.date
    val relative = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> null
    }
    val name = day.title ?: relative ?: date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    // The weekday is already the name unless it's Today, Tomorrow or Yesterday
    val shown = if (day.title != null) null else date.format(DateTimeFormatter.ofPattern(if (relative != null) "EEE, MMM d" else "MMM d", Locale.getDefault()))
    Row(modifier = modifier.padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            // Today's name, and Later today's title, in the accent
            color = if (date == today) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.alignByBaseline(),
        )
        shown?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.alignByBaseline())
        }
    }
}

// The meal's name and time on a day's line, before its picture
private val LabelWidth = 72.dp

// The list's spacing between rows
private val RowGap = 10.dp

private val timeFormat: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault())

/** Grocy's time for a meal ("18:00") in the phone's own way ("6:00 PM"); text that isn't a time as it is. */
private fun mealTimeLabel(timeInfo: String): String = parseMealTime(timeInfo)?.format(timeFormat) ?: timeInfo

/** A meal's chip to add to it, "+ Dinner"; a null section is the whole day. */
@Composable
private fun AddChip(section: MealPlanSection?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
        contentPadding = PaddingValues(start = 8.dp, end = 12.dp),
        modifier = modifier.height(34.dp).testTag("plan_add_slot_${section?.id ?: "day"}"),
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(4.dp))
        Text(section?.name ?: "Add a meal", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** An open meal's chip, which also takes a dragged meal ([target] is the meal it's over). */
@Composable
private fun OpenMealChip(
    meal: DayMeal,
    zones: MutableMap<MealPeriod, androidx.compose.ui.geometry.Rect>,
    target: MealPeriod?,
    modifier: Modifier = Modifier,
    onAdd: (MealPlanSection?) -> Unit,
) {
    DropZone(period = meal.period, zones = zones, highlighted = target == meal.period, modifier = modifier) {
        AddChip(meal.section) { onAdd(meal.section) }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun AddChips(
    meals: List<DayMeal>,
    zones: MutableMap<MealPeriod, androidx.compose.ui.geometry.Rect>,
    target: MealPeriod?,
    modifier: Modifier = Modifier,
    onAdd: (MealPlanSection?) -> Unit,
    shows: List<Pair<HiddenSchoolMeal, MealPlanSection?>> = emptyList(),
    onShow: (HiddenSchoolMeal) -> Unit = {},
) {
    androidx.compose.foundation.layout.FlowRow(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        meals.forEach { meal -> OpenMealChip(meal, zones, target, onAdd = onAdd) }
        shows.forEach { (hidden, section) -> ShowSchoolChip(hidden, section) { onShow(hidden) } }
    }
}

/** A school meal hidden for its day: "Show lunch" puts it back. */
@Composable
private fun ShowSchoolChip(hidden: HiddenSchoolMeal, section: MealPlanSection?, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.4f)),
        contentPadding = PaddingValues(start = 8.dp, end = 12.dp),
        modifier = modifier.height(34.dp).testTag("plan_show_school_${hidden.date}_${hidden.sectionId}"),
    ) {
        Icon(Icons.Default.School, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.size(4.dp))
        Text(
            "Show " + (section?.name?.lowercase(Locale.getDefault()) ?: "school meal"),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** "today", "tomorrow" or the weekday, for "Hide for tomorrow". */
private fun dayWord(day: LocalDate, today: LocalDate): String = when (day) {
    today -> "today"
    today.plusDays(1) -> "tomorrow"
    else -> day.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, Locale.getDefault())
}

/** A day with nothing planned: one dashed line, with a chip for each meal still to come ([addTo]). */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun BareDay(
    day: PlanDay,
    today: LocalDate,
    addTo: List<DayMeal>,
    zones: MutableMap<MealPeriod, androidx.compose.ui.geometry.Rect>,
    target: MealPeriod?,
    onAdd: (MealPlanSection?) -> Unit,
    shows: List<Pair<HiddenSchoolMeal, MealPlanSection?>> = emptyList(),
    onShow: (HiddenSchoolMeal) -> Unit = {},
) {
    val outline = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (day.date.isBefore(today)) 0.6f else 1f)
            .drawBehind {
                drawRoundRect(
                    color = outline,
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(20.dp.toPx()),
                    style = Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                )
            }
            .padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
            .testTag("plan_day_${day.date}"),
    ) {
        DayTitle(day, today, Modifier.align(Alignment.CenterVertically))
        // The chips say it on their own; with none, say so
        if (addTo.isEmpty()) {
            Text(
                "Nothing planned",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.CenterVertically),
            )
        }
        addTo.forEach { meal -> OpenMealChip(meal, zones, target, Modifier.align(Alignment.CenterVertically), onAdd) }
        shows.forEach { (hidden, section) -> ShowSchoolChip(hidden, section, Modifier.align(Alignment.CenterVertically)) { onShow(hidden) } }
    }
}

/** Today's meal with nothing planned in it: say so, with a way to add. */
@Composable
private fun NothingPlannedCard(section: MealPlanSection?, canAdd: Boolean, onAdd: () -> Unit) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth().testTag("plan_focus_empty"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp).heightIn(min = 40.dp),
        ) {
            Icon(Icons.Default.Restaurant, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            Text(
                "Nothing planned for " + (section?.name?.lowercase(Locale.getDefault()) ?: "today"),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (canAdd) {
                OutlinedButton(
                    onClick = onAdd,
                    contentPadding = PaddingValues(start = 10.dp, end = 14.dp),
                    modifier = Modifier.height(40.dp).testTag("plan_add_slot_${section?.id ?: "day"}"),
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(6.dp))
                    Text("Add")
                }
            }
        }
    }
}

/**
 * A meal still to come, where a dragged meal can drop: it keeps [zones] told where it is on screen.
 * A null [period] takes no drop. [highlighted] outlines it, as where the meal would go.
 */
@Composable
private fun DropZone(
    period: MealPeriod?,
    zones: MutableMap<MealPeriod, androidx.compose.ui.geometry.Rect>,
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(12.dp),
    content: @Composable () -> Unit,
) {
    if (period != null) {
        DisposableEffect(period) { onDispose { zones.remove(period) } }
    }
    Box(
        modifier = modifier
            .then(
                if (period == null) {
                    Modifier
                } else {
                    Modifier.onGloballyPositioned { zones[period] = it.boundsInRoot() }
                },
            )
            .then(if (highlighted) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier),
    ) { content() }
}

/** Where the Add sheet adds: an empty meal, or (null) one picked after. */
private class AddTarget(val slot: MealSlot?)

/** A meal being dragged: where it came from, and where on the card the finger took hold. */
private class MealDrag(val entry: MealPlanEntry, val from: MealPeriod, val grabY: Float)

/** Where a dragged meal would land, e.g. "Tomorrow · Dinner". */
private fun periodLabel(period: MealPeriod, sections: List<MealPlanSection>, today: LocalDate): String {
    val day = when (period.date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        else -> period.date.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))
    }
    val section = period.sectionId?.let { id -> sections.firstOrNull { it.id == id }?.name }
    return listOfNotNull(day, section).joinToString(" · ")
}

/** The meal under the finger while it's dragged, saying where it would land. */
@Composable
private fun DragGhost(entry: MealPlanEntry, target: String?, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
        shadowElevation = 12.dp,
        modifier = modifier.testTag("plan_drag_ghost"),
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                if (entry.imageUrl != null) {
                    SubcomposeAsyncImage(
                        model = entry.imageUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.matchParentSize(),
                    )
                } else {
                    Icon(Icons.Default.EditCalendar, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    target?.let { "Move to $it" } ?: "Drop on an upcoming meal",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (target != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** How a meal shows: large, as the meal Plan leads with, or as a line of a day's card. */
/** HERO: the meal under way, large. LINE: a compact line in a day's card. SOON: a line in Later today's card,
 * a step larger, as what comes next (nowhere near the hero). */
internal enum class EntryLook { HERO, LINE, SOON }

@Composable
private fun EntryCard(
    entry: MealPlanEntry,
    look: EntryLook,
    // A line's meal of the day, named with its time before the picture; null leaves the space
    label: MealPlanSection? = null,
    // A meal that's gone by is shown faded
    past: Boolean = false,
    // A product's: whether stock still covers it
    stock: ProductStock? = null,
    onToggleDone: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    // A note's: edit its text; null for anything else
    onEditNote: (() -> Unit)? = null,
    // Tapped: opens its recipe or product, true when it did
    onOpen: () -> Boolean = { false },
    // A school meal's: hide it for its day ("Hide for tomorrow")
    onHide: () -> Unit = {},
    hideLabel: String? = null,
    // A school meal's kid (user id) tapped: having it, or not
    onToggleKid: (Int) -> Unit = {},
    // The meal under way's button to save what's left of it
    onSaveLeftovers: (() -> Unit)? = null,
    // A leftover: its picture stays small, never across the card's top
    leftover: Boolean = false,
    // Being dragged: it stays in its place, faded, while a copy follows the finger
    lifted: Boolean = false,
    dragEnabled: Boolean = true,
    // A long press picks the meal up: the finger in root coordinates, and where on the card it is
    onDragStart: (pointer: Offset, grab: Offset) -> Unit = { _, _ -> },
    onDrag: (pointer: Offset) -> Unit = {},
    // True when let go (drop it), false when the drag was cancelled
    onDragEnd: (dropped: Boolean) -> Unit = {},
) {
    // A meal idea's instructions open under it with a tap
    var showInstructions by rememberSaveable(entry.id) { mutableStateOf(false) }
    // The ⋯ menu, which a tap opens on a meal with nothing else to open
    var menuOpen by remember { mutableStateOf(false) }
    // Kept composed while dragged, even scrolled out of sight, so the drag isn't cut short
    val pinnable = LocalPinnableContainer.current
    var pin by remember { mutableStateOf<PinnableContainer.PinnedHandle?>(null) }
    DisposableEffect(Unit) { onDispose { pin?.release() } }
    var cardInRoot by remember { mutableStateOf(Offset.Zero) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val hero = look == EntryLook.HERO
    val shape = RoundedCornerShape(if (hero) 24.dp else 12.dp)
    val handling = Modifier
        .fillMaxWidth()
        .onGloballyPositioned { cardInRoot = it.positionInRoot() }
        .pointerInput(entry.id, dragEnabled) {
            if (!dragEnabled) return@pointerInput
            detectDragGesturesAfterLongPress(
                onDragStart = { grab ->
                    pin = pinnable?.pin()
                    currentOnDragStart(cardInRoot + grab, grab)
                },
                onDrag = { change, _ ->
                    change.consume()
                    currentOnDrag(cardInRoot + change.position)
                },
                onDragEnd = {
                    pin?.release()
                    pin = null
                    currentOnDragEnd(true)
                },
                onDragCancel = {
                    pin?.release()
                    pin = null
                    currentOnDragEnd(false)
                },
            )
        }
        .alpha(if (lifted) 0.3f else if (past) 0.55f else 1f)
        .clip(shape)
        // A tap opens the recipe or product, else a note's instructions, else the ⋯ menu
        .clickable(onClickLabel = "Open ${entry.title}") {
            when {
                onOpen() -> Unit
                entry.instructions != null -> showInstructions = !showInstructions
                else -> menuOpen = true
            }
        }
        .testTag("plan_entry_${entry.id}")
    val content: @Composable () -> Unit = {
        Column {
            // A leftover's picture (most often the takeout box) stays small
            val banner = if (hero && !leftover) entry.imageUrl else null
            if (banner != null) {
                // The meal under way's picture, large across the card's top
                ZoomablePhoto(
                    key = "plan_photo_${entry.id}",
                    model = largerPicture(banner),
                    description = entry.title,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(2f)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) { imageModifier ->
                    SubcomposeAsyncImage(
                        model = largerPicture(banner),
                        contentDescription = entry.title,
                        contentScale = ContentScale.Crop,
                        modifier = imageModifier.testTag("plan_entry_photo_${entry.id}"),
                    )
                }
            }
            Row(
                modifier = if (hero) {
                    Modifier.padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = if (onSaveLeftovers != null || entry.instructions != null) 4.dp else 14.dp)
                } else {
                    Modifier.padding(vertical = 8.dp)
                },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(if (hero) 14.dp else 10.dp),
            ) {
                if (!hero) {
                    Column(modifier = Modifier.width(LabelWidth)) {
                        label?.let { section ->
                            Text(
                                section.name,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            section.timeInfo?.let {
                                Text(mealTimeLabel(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                            }
                        }
                    }
                }
                val soon = look == EntryLook.SOON
                if (banner == null) EntryPicture(entry, size = if (hero) 56.dp else if (soon) 48.dp else 40.dp)
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        entry.title,
                        style = when {
                            hero -> MaterialTheme.typography.titleLarge
                            soon -> MaterialTheme.typography.titleMedium
                            entry.kind == MealPlanKind.NOTE -> MaterialTheme.typography.bodyLarge
                            else -> MaterialTheme.typography.titleSmall
                        },
                        fontWeight = if (hero) FontWeight.Bold else if (soon) FontWeight.SemiBold else null,
                        maxLines = if (entry.kind == MealPlanKind.NOTE) 4 else 2,
                        overflow = TextOverflow.Ellipsis,
                        textDecoration = if (entry.done) TextDecoration.LineThrough else null,
                        color = if (entry.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    val chips = buildList {
                        // A leftover already says so, as Done does
                        if (leftover) add(Chip("LEFTOVER", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant))
                        // A school meal is done on its own once it's eaten: the struck-through name says so
                        if (entry.done) { if (!entry.school) add(Chip("DONE", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)) }
                        else when {
                            entry.missingCount == 0 -> add(Chip("IN STOCK", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer))
                            (entry.missingCount ?: 0) > 0 -> add(Chip("MISSING ${entry.missingCount}", AmberContainer, AmberContent))
                            stock == ProductStock.Enough -> add(Chip("IN STOCK", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer))
                            stock is ProductStock.Some -> add(Chip("ONLY ${stock.have} ${stock.unit}".trim().uppercase(), AmberContainer, AmberContent))
                            stock == ProductStock.Out -> add(Chip("OUT OF STOCK", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer))
                        }
                    }
                    // A school meal's kids: filled for those having it, an outline (struck through) for one
                    // who isn't; a tap changes it, until the meal is done and who had it is settled
                    if (entry.kids.isNotEmpty()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            entry.kids.forEach { kid -> KidChip(kid, enabled = !entry.done, onClick = { onToggleKid(kid.id) }, testTag = "plan_kid_${entry.id}_${kid.id}") }
                        }
                    }
                    if (entry.detail != null || chips.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            entry.detail?.let {
                                Text(
                                    it,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                            chips.forEach { chip ->
                                Surface(color = chip.container, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        chip.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = chip.content,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                if (entry.aiGenerated) {
                    // The same sparkle as the Suggest card's
                    Icon(
                        Icons.Default.AutoAwesome,
                        contentDescription = "AI generated",
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(22.dp).testTag("plan_entry_ai_${entry.id}"),
                    )
                }
                EntryMenu(
                    open = menuOpen,
                    onOpenChange = { menuOpen = it },
                    done = entry.done,
                    entryId = entry.id,
                    onToggleDone = onToggleDone,
                    onMove = onMove,
                    onDelete = onDelete,
                    onEditNote = onEditNote,
                    hideFor = if (entry.school) hideLabel ?: "the day" else null,
                    onHide = onHide,
                )
            }
            val inset = if (hero) 16.dp else LabelWidth + 10.dp
            if (entry.instructions != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = inset, end = 10.dp, bottom = if (showInstructions) 4.dp else if (hero) 10.dp else 8.dp),
                ) {
                    Text(
                        if (showInstructions) "Hide instructions" else "Instructions",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                    Icon(
                        if (showInstructions) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp),
                    )
                }
                if (showInstructions) {
                    Text(
                        entry.instructions,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(start = inset, end = 10.dp, bottom = 10.dp),
                    )
                }
            }
            if (onSaveLeftovers != null) {
                OutlinedButton(
                    onClick = onSaveLeftovers,
                    contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                    modifier = Modifier
                        .padding(start = 16.dp, bottom = 14.dp, top = 4.dp)
                        .height(40.dp)
                        .testTag("plan_save_leftovers"),
                ) {
                    Icon(Icons.Outlined.TakeoutDining, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.size(8.dp))
                    Text("Save leftovers")
                }
            }
        }
    }
    if (hero) {
        Card(
            shape = shape,
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)),
            modifier = handling,
        ) { content() }
    } else {
        Box(modifier = handling) { content() }
    }
}

/**
 * Cooked leftovers still good for the next open meal, soonest due first, as picture cards in a row
 * that scrolls sideways: Plan puts one in that meal. [onSave] adds a card to save more.
 */
@Composable
private fun LeftoversShelf(
    leftovers: List<com.basil.grocyscanner.domain.model.InventoryItem>,
    today: LocalDate,
    // Product keys already sent to the plan, whose buttons stay off
    planned: Set<String>,
    onPlan: (com.basil.grocyscanner.domain.model.InventoryItem) -> Unit,
    onSave: (() -> Unit)?,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val outline = MaterialTheme.colorScheme.outline
    androidx.compose.foundation.lazy.LazyRow(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxWidth().testTag("plan_leftovers"),
    ) {
        items(leftovers, key = { it.productKey }) { item ->
            Card(
                shape = cardShape,
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, outline.copy(alpha = 0.35f)),
                modifier = Modifier.width(ShelfCardWidth).height(ShelfCardHeight),
            ) {
                val fallback: @Composable () -> Unit = {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Icon(Icons.Outlined.TakeoutDining, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(26.dp))
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    if (item.imageUrl != null) {
                        SubcomposeAsyncImage(
                            model = item.imageUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            loading = { fallback() },
                            error = { fallback() },
                            modifier = Modifier.matchParentSize(),
                        )
                    } else {
                        fallback()
                    }
                }
                Column(modifier = Modifier.padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp).weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    com.basil.grocyscanner.domain.model.Leftovers.dueDate(item)?.let { due ->
                        Text(goodUntil(due, today), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
                    }
                    Spacer(Modifier.weight(1f))
                    FilledTonalButton(
                        onClick = { onPlan(item) },
                        enabled = item.productKey !in planned,
                        contentPadding = PaddingValues(horizontal = 14.dp),
                        modifier = Modifier.height(36.dp).testTag("plan_leftover_${item.productKey}"),
                    ) { Text("Plan") }
                }
            }
        }
        if (onSave != null) {
            item(key = "save_leftovers") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
                    modifier = Modifier
                        .width(ShelfCardWidth)
                        .height(ShelfCardHeight)
                        .clip(cardShape)
                        .drawBehind {
                            drawRoundRect(
                                color = outline.copy(alpha = 0.6f),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx()),
                                style = Stroke(1.dp.toPx(), pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                            )
                        }
                        .clickable(onClick = onSave)
                        .testTag("plan_shelf_save_leftovers"),
                ) {
                    Icon(Icons.Outlined.TakeoutDining, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
                    Text("Save leftovers", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

private val ShelfCardWidth = 150.dp
private val ShelfCardHeight = 212.dp

// Done, move or delete: behind the three dots, so a tap on the card opens what it is
@Composable
private fun EntryMenu(
    open: Boolean,
    onOpenChange: (Boolean) -> Unit,
    done: Boolean,
    entryId: Int,
    onToggleDone: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onEditNote: (() -> Unit)? = null,
    // A school meal: hidden for [hideFor] ("tomorrow") instead of moved or deleted
    hideFor: String? = null,
    onHide: () -> Unit = {},
) {
    Box {
        IconButton(onClick = { onOpenChange(true) }, modifier = Modifier.size(36.dp).testTag("plan_entry_menu_$entryId")) {
            Icon(Icons.Default.MoreVert, contentDescription = "Meal options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { onOpenChange(false) }) {
            // A school meal is only hidden: it's done on its own once it's eaten
            if (hideFor != null) {
                DropdownMenuItem(
                    text = { Text("Hide for $hideFor") },
                    leadingIcon = { Icon(Icons.Default.VisibilityOff, contentDescription = null) },
                    onClick = {
                        onOpenChange(false)
                        onHide()
                    },
                    modifier = Modifier.testTag("plan_entry_hide"),
                )
                return@DropdownMenu
            }
            DropdownMenuItem(
                text = { Text(if (done) "Mark not done" else "Mark done") },
                leadingIcon = { Icon(if (done) Icons.AutoMirrored.Filled.Undo else Icons.Default.CheckCircle, contentDescription = null) },
                onClick = {
                    onOpenChange(false)
                    onToggleDone()
                },
                modifier = Modifier.testTag("plan_entry_done"),
            )
            if (onEditNote != null) {
                DropdownMenuItem(
                    text = { Text("Edit note") },
                    leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null) },
                    onClick = {
                        onOpenChange(false)
                        onEditNote()
                    },
                    modifier = Modifier.testTag("plan_entry_edit_note"),
                )
            }
            DropdownMenuItem(
                text = { Text("Change day or meal") },
                leadingIcon = { Icon(Icons.Default.EditCalendar, contentDescription = null) },
                onClick = {
                    onOpenChange(false)
                    onMove()
                },
                modifier = Modifier.testTag("plan_entry_move"),
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    onOpenChange(false)
                    onDelete()
                },
                modifier = Modifier.testTag("plan_entry_delete"),
            )
        }
    }
}

private class Chip(val label: String, val container: Color, val content: Color)

// A note's text, as it was added (a meal idea's instructions are in it on a Grocy without the userfield)
@Composable
private fun EditNoteDialog(entry: MealPlanEntry, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    val original = entry.title.trim()
    var text by remember(entry.id) { mutableStateOf(TextFieldValue(original, TextRange(original.length))) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    val trimmed = text.text.trim()
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit note") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { if (it.text.length <= 500) text = it },
                minLines = 2,
                maxLines = 8,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focus)
                    .testTag("plan_note_editor"),
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(trimmed) },
                enabled = trimmed.isNotEmpty() && trimmed != original,
                modifier = Modifier.testTag("plan_note_save"),
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}


/** One of a school meal's kids, as a small pill: filled when they're having it, outlined and struck through when not. */
@Composable
private fun KidChip(kid: com.basil.grocyscanner.domain.model.SchoolKid, enabled: Boolean, onClick: () -> Unit, testTag: String) {
    val on = kid.on
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(50),
        color = if (on) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        border = if (on) null else androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.testTag(testTag).semantics {
            contentDescription = when {
                !enabled -> if (on) "${kid.name} had it" else "${kid.name} didn't have it"
                on -> "${kid.name} is having it"
                else -> "${kid.name} isn't having it"
            }
        },
    ) {
        Text(
            kid.name,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            color = if (on) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            textDecoration = if (on) null else TextDecoration.LineThrough,
            maxLines = 1,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp),
        )
    }
}

@Composable
private fun EntryPicture(entry: MealPlanEntry, size: androidx.compose.ui.unit.Dp = 56.dp) {
    val icon: ImageVector = when {
        entry.school -> Icons.Default.School
        // A planned leftover with no picture: the takeout box, as a leftover has in Stock
        entry.leftover -> Icons.Outlined.TakeoutDining
        else -> when (entry.kind) {
            MealPlanKind.RECIPE -> Icons.Default.Restaurant
            MealPlanKind.PRODUCT -> StockIcons.Filled
            MealPlanKind.NOTE -> Icons.AutoMirrored.Filled.StickyNote2
        }
    }
    // No picture: a small gray icon, so the meals with pictures stand out
    val fallback: @Composable () -> Unit = {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
        }
    }
    if (entry.imageUrl != null) {
        ZoomablePhoto(
            key = "plan_photo_${entry.id}",
            model = entry.imageUrl,
            fullModel = entry.imageUrl?.let(::largerPicture),
            description = entry.title,
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
        ) { imageModifier ->
            SubcomposeAsyncImage(
                model = entry.imageUrl,
                contentDescription = entry.title,
                contentScale = ContentScale.Crop,
                loading = { fallback() },
                error = { fallback() },
                modifier = imageModifier.testTag("plan_entry_photo_${entry.id}"),
            )
        }
    } else {
        fallback()
    }
}

@Composable
private fun ErrorCard(message: String, onRetry: () -> Unit) {
    // Offline is something to wait out, not a failure: the quiet look
    val offline = com.basil.grocyscanner.ui.components.isOfflineMessage(message)
    val content = if (offline) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onErrorContainer
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (offline) MaterialTheme.colorScheme.surfaceContainer else MaterialTheme.colorScheme.errorContainer,
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(Icons.Default.CloudOff, contentDescription = null, tint = content)
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = content,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

/** What an open meal on the plan shows: leftovers to eat, the meal ideas card, or both. */
internal data class OpenMealCards(
    val slot: MealSlot,
    val leftovers: List<com.basil.grocyscanner.domain.model.InventoryItem>,
    val suggest: Boolean,
)

/**
 * Leftovers go in the first of [openMeals] when any are still good then; meal ideas go in
 * the next open meal, or share the first when there's no other (or no leftovers).
 */
internal fun placeOpenMeals(
    openMeals: List<MealSlot>,
    leftoversFor: (MealSlot) -> List<com.basil.grocyscanner.domain.model.InventoryItem>,
): List<OpenMealCards> {
    val first = openMeals.firstOrNull() ?: return emptyList()
    val leftovers = leftoversFor(first)
    val second = openMeals.getOrNull(1)
    return when {
        leftovers.isEmpty() -> listOf(OpenMealCards(first, emptyList(), suggest = true))
        second == null -> listOf(OpenMealCards(first, leftovers, suggest = true))
        else -> listOf(OpenMealCards(first, leftovers, suggest = false), OpenMealCards(second, emptyList(), suggest = true))
    }
}
