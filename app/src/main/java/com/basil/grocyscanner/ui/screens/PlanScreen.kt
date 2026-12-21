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
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SheetScrim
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.StickyNote2
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Restaurant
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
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
    // The entry, its new day, and its new section (null: leave it be)
    onMoveMeal: (MealPlanEntry, LocalDate, Int?) -> Unit = { _, _, _ -> },
    // What's in stock, for the leftovers the open meal offers
    stock: List<com.basil.grocyscanner.domain.model.InventoryItem> = emptyList(),
    onPlanLeftover: (com.basil.grocyscanner.domain.model.InventoryItem, MealSlot) -> Unit = { _, _ -> },
    // Adding a recipe, product or note: the + button and each empty meal's chip
    canAdd: Boolean = true,
    recipes: List<com.basil.grocyscanner.domain.model.Recipe> = emptyList(),
    recipesLoading: Boolean = false,
    onLoadRecipes: () -> Unit = {},
    // Stock amounts are known: product meals and choices say whether they're in stock
    showStock: Boolean = true,
    onAddToPlan: (MealPlanAddition, LocalDate, MealPlanSection?) -> Unit = { _, _, _ -> },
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
    // Leftovers sent to Grocy: their buttons stay off until the plan reloads without them
    var plannedLeftovers by remember { mutableStateOf(setOf<String>()) }
    var deleting by remember { mutableStateOf<MealPlanEntry?>(null) }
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
    // The week as a line through each day: its meals, the open ones, and now
    val week0 = state.week
    val timeline = week0?.let { week ->
        // Leftovers wait in the next meal with nothing planned, and meal ideas in the open meal
        // after that (or alongside, when there isn't one). Leftovers already on this week's
        // plan aren't offered again.
        val plannedTitles = week.days.flatMap { day -> day.sections.flatMap { s -> s.entries.map { it.title } } }
        val openMeals = week.openMeals(today, now).take(2).toList()
        val placed = placeOpenMeals(openMeals) { open ->
            com.basil.grocyscanner.domain.model.Leftovers.stillGood(stock, open.date, plannedTitles)
        }
        timelineDays(week, today, now, placed, dragging = drag != null, canAdd = canAdd)
    }.orEmpty()
    // Every row of the list a meal can be dropped on, by its key: the meals still to come
    val dropKeys = buildMap<Any, MealPeriod> {
        timeline.forEach { day ->
            day.rows.forEach { row ->
                when (row) {
                    is RailRow.Entry -> if (!row.past) put(row.key, row.period)
                    is RailRow.Open -> put(row.key, row.period)
                    else -> Unit
                }
            }
        }
    }
    val currentDropKeys by rememberUpdatedState(dropKeys)
    val spacingPx = with(density) { 10.dp.toPx() }
    fun periodAt(y: Float): MealPeriod? {
        val info = listState.layoutInfo
        val row = info.visibleItemsInfo.firstOrNull { item ->
            val top = item.offset - info.viewportStartOffset
            y >= top && y < top + item.size + spacingPx
        } ?: return null
        return currentDropKeys[row.key]
    }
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
                )
            }

            val week = state.week
            // Yesterday's meals nobody ticked off, so it needn't be swiped back to
            val unfinished = week?.takeIf { state.start == today }?.unfinishedBefore.orEmpty()
            if (unfinished.isNotEmpty()) {
                item(key = "not_done") {
                    NotDoneCard(entries = unfinished, onDone = { onSetMealDone(it, true) })
                }
            }
            when {
                week != null -> {
                    if (week.mealCount == 0 && !state.isLoading) {
                        item(key = "empty_week") {
                            Text(
                                "Nothing planned for these 7 days. Plan meals here.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            )
                        }
                    }
                    timeline.forEach { day ->
                        item(key = "day_${day.date}") { DayHeader(date = day.date, today = today, quiet = day.folded) }
                        if (day.folded) {
                            // Nothing planned: one line, with a chip for each meal still to come
                            item(key = "fold_${day.date}") {
                                RailRowLayout(dot = StopDot.HOLLOW, lineAbove = false, lineBelow = false) {
                                    FoldedDay(day.addTo) { section -> adding = AddTarget(MealSlot(day.date, section)) }
                                }
                            }
                            return@forEach
                        }
                        val lastDot = day.rows.indexOfLast { it.dot != StopDot.NONE }
                        day.rows.forEachIndexed { i, row ->
                            val period = when (row) {
                                is RailRow.Entry -> row.period
                                is RailRow.Open -> row.period
                                else -> null
                            }
                            val isTarget = drag != null && period != null && dropTarget == period
                            item(key = row.key) {
                                RailRowLayout(
                                    dot = row.dot,
                                    name = row.name,
                                    timeInfo = row.timeInfo,
                                    now = (row as? RailRow.Now)?.time,
                                    faded = (row as? RailRow.Entry)?.past == true,
                                    lineAbove = i in 1..lastDot,
                                    lineBelow = i < lastDot,
                                    highlighted = isTarget,
                                ) {
                                    when (row) {
                                        is RailRow.Entry -> {
                                            val entry = row.entry
                                            EntryCard(
                                                entry = entry,
                                                past = row.past,
                                                stock = if (showStock) entry.productStock(stock) else null,
                                                onToggleDone = { onSetMealDone(entry, !entry.done) },
                                                onMove = { moving = entry },
                                                onDelete = { deleting = entry },
                                                lifted = drag?.entry?.id == entry.id,
                                                dropHighlight = isTarget && drag?.entry?.id != entry.id,
                                                dragEnabled = drag == null || drag?.entry?.id == entry.id,
                                                onDragStart = { pointer, grab ->
                                                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                                                    dragY = pointer.y - listTop
                                                    drag = MealDrag(entry, row.period, grab.y)
                                                    dropTarget = row.period
                                                },
                                                onDrag = { pointer ->
                                                    dragY = pointer.y - listTop
                                                    updateTarget()
                                                },
                                                onDragEnd = { dropped -> endDrag(dropped) },
                                            )
                                        }
                                        is RailRow.Open -> when {
                                            drag != null -> DropBox(highlighted = isTarget)
                                            canAdd -> AddLine(row.section) { adding = AddTarget(MealSlot(day.date, row.section)) }
                                            else -> QuietLine("Nothing planned")
                                        }
                                        is RailRow.Leftovers -> LeftoversCard(
                                            leftovers = row.cards.leftovers,
                                            today = today,
                                            planned = plannedLeftovers,
                                            onPlan = { placingLeftover = it to row.cards.slot },
                                        )
                                        is RailRow.Ideas -> MealIdeasCard(
                                            aiAvailable = aiAvailable,
                                            isLoading = mealIdeas.isLoading,
                                            onSuggest = { onSuggestMeals(row.cards.slot) },
                                        )
                                        is RailRow.Now -> NowBar()
                                    }
                                }
                            }
                        }
                    }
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
                    .padding(start = 12.dp + RailInset, end = 12.dp)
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
            stock = stock,
            showStock = showStock,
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
        containerColor = SheetPurple,
        scrimColor = SheetScrim,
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

/** The 7 days on screen: from today by default, a week back or on with the arrows. */
@Composable
private fun WeekSwitcher(
    start: LocalDate,
    today: LocalDate,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onThisWeek: () -> Unit,
) {
    val title = when (start) {
        today -> "Next 7 days"
        today.minusWeeks(1) -> "Last 7 days"
        today.plusWeeks(1) -> "The 7 days after"
        else -> "From ${start.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.getDefault()))}"
    }
    val end = start.plusDays(6)
    val sameMonth = start.month == end.month
    val range = start.format(DateTimeFormatter.ofPattern("MMM d", Locale.getDefault())) + " – " +
        end.format(DateTimeFormatter.ofPattern(if (sameMonth) "d" else "MMM d", Locale.getDefault()))

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(4.dp)) {
            IconButton(onClick = onPreviousWeek, modifier = Modifier.testTag("plan_prev_week")) {
                Icon(Icons.Default.ChevronLeft, contentDescription = "Previous 7 days")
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
                Icon(Icons.Default.ChevronRight, contentDescription = "Next 7 days")
            }
        }
    }
}

@Composable
private fun DayHeader(date: LocalDate, today: LocalDate, quiet: Boolean) {
    val isToday = date == today
    val relative = when (date) {
        today -> "Today"
        today.plusDays(1) -> "Tomorrow"
        today.minusDays(1) -> "Yesterday"
        else -> null
    }
    val name = relative ?: date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.getDefault())
    // The weekday is already the name unless it's Today, Tomorrow or Yesterday
    val shown = date.format(DateTimeFormatter.ofPattern(if (relative != null) "EEE, MMM d" else "MMM d", Locale.getDefault()))
    // In line with the meals, right of the times; a day with nothing planned is quieter
    Row(
        modifier = Modifier.padding(start = RailInset, top = if (quiet) 4.dp else 10.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            name,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = when {
                isToday -> MaterialTheme.colorScheme.secondary
                quiet -> MaterialTheme.colorScheme.onSurfaceVariant
                else -> MaterialTheme.colorScheme.onBackground
            },
            modifier = Modifier.alignByBaseline(),
        )
        Text(
            shown,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.alignByBaseline(),
        )
    }
}

// ---- The day's line: each meal a stop on it, its name and time to the left ----

// The meal's name and time, then the line
private val RailLabelWidth = 66.dp
private val RailWidth = 18.dp
private val RailInset = RailLabelWidth + RailWidth

// From a row's top to its dot, level with the meal's name and the card's title
private val DotY = 18.dp

// The list's spacing between rows, which the line carries on through
private val RowGap = 10.dp

private val timeFormat: DateTimeFormatter get() = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(Locale.getDefault())

/** Grocy's time for a meal ("18:00") in the phone's own way ("6:00 PM"); text that isn't a time as it is. */
private fun mealTimeLabel(timeInfo: String): String = parseMealTime(timeInfo)?.format(timeFormat) ?: timeInfo

/**
 * One row of the timeline: the meal's name and time (or now's time), the line with the stop's
 * dot, and the row's own content. The line runs up into the row above ([lineAbove]) and down to
 * the next ([lineBelow]), so a day's meals hang on one line.
 */
@Composable
private fun RailRowLayout(
    dot: StopDot,
    lineAbove: Boolean,
    lineBelow: Boolean,
    name: String? = null,
    timeInfo: String? = null,
    now: LocalTime? = null,
    faded: Boolean = false,
    highlighted: Boolean = false,
    content: @Composable () -> Unit,
) {
    val line = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val accent = MaterialTheme.colorScheme.secondary
    val hot = MaterialTheme.colorScheme.primary
    val behind = MaterialTheme.colorScheme.background
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .drawBehind {
                val x = (RailLabelWidth + RailWidth / 2).toPx()
                val dotY = DotY.toPx()
                val top = if (lineAbove) -RowGap.toPx() else dotY
                val bottom = if (lineBelow) size.height else dotY
                if (bottom > top) drawLine(line, Offset(x, top), Offset(x, bottom), strokeWidth = 2.dp.toPx())
                val center = Offset(x, dotY)
                when (dot) {
                    StopDot.FILLED -> drawCircle(if (highlighted) hot else muted, radius = 5.dp.toPx(), center = center)
                    StopDot.FADED -> drawCircle(muted.copy(alpha = 0.5f), radius = 4.dp.toPx(), center = center)
                    StopDot.HOLLOW -> {
                        drawCircle(behind, radius = 5.dp.toPx(), center = center)
                        drawCircle(if (highlighted) hot else muted, radius = 4.dp.toPx(), center = center, style = Stroke(2.dp.toPx()))
                    }
                    StopDot.NOW -> drawCircle(accent, radius = 5.dp.toPx(), center = center)
                    StopDot.NONE -> Unit
                }
            },
    ) {
        Column(
            horizontalAlignment = Alignment.End,
            modifier = Modifier
                .width(RailLabelWidth)
                .padding(top = DotY - 9.dp)
                .alpha(if (faded) 0.6f else 1f),
        ) {
            if (now != null) {
                Text(now.format(timeFormat), style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            }
            name?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (highlighted) hot else MaterialTheme.colorScheme.onSurface,
                    textAlign = TextAlign.End,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            timeInfo?.let {
                Text(mealTimeLabel(it), style = MaterialTheme.typography.bodySmall, color = muted, textAlign = TextAlign.End, maxLines = 2)
            }
        }
        Spacer(Modifier.width(RailWidth))
        Box(modifier = Modifier.weight(1f)) { content() }
    }
}

/** An open meal's way to add to it: a quiet line, "Add dinner". */
@Composable
private fun AddLine(section: MealPlanSection?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .height(36.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(start = 4.dp, end = 10.dp)
            .testTag("plan_add_slot_${section?.id ?: "day"}"),
    ) {
        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(6.dp))
        Text(
            section?.let { "Add ${it.name.lowercase(Locale.getDefault())}" } ?: "Add a meal",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun QuietLine(text: String) {
    Box(modifier = Modifier.height(36.dp), contentAlignment = Alignment.CenterStart) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Where now falls among today's meals. */
@Composable
private fun NowBar() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(36.dp)
            .testTag("plan_now"),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(2.dp)
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.7f)),
        )
    }
}

/** A day with nothing planned: one line, with a chip for each meal still to come. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun FoldedDay(addTo: List<MealPlanSection?>, onAdd: (MealPlanSection?) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // The chips say it on their own; with none, say so
        if (addTo.isEmpty()) QuietLine("Nothing planned")
        addTo.forEach { section ->
            OutlinedButton(
                onClick = { onAdd(section) },
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)),
                contentPadding = PaddingValues(start = 8.dp, end = 12.dp),
                modifier = Modifier.height(36.dp).testTag("plan_add_slot_${section?.id ?: "day"}"),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.size(4.dp))
                Text(section?.name ?: "Add", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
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

/** An open meal while a meal is dragged, so it can go there. */
@Composable
private fun DropBox(highlighted: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    val accent = MaterialTheme.colorScheme.primary
    Column {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(36.dp)
                .clip(shape)
                .background(if (highlighted) accent.copy(alpha = 0.16f) else Color.Transparent)
                .border(
                    width = if (highlighted) 2.dp else 1.dp,
                    color = if (highlighted) accent else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                    shape = shape,
                )
                .testTag("plan_drop_zone"),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                if (highlighted) "Drop here" else "Nothing planned",
                style = MaterialTheme.typography.labelLarge,
                color = if (highlighted) accent else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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

@Composable
private fun EntryCard(
    entry: MealPlanEntry,
    // A meal that's gone by is shown faded
    past: Boolean = false,
    // A product's: whether stock still covers it
    stock: ProductStock? = null,
    onToggleDone: () -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    // Being dragged: it stays in its place, faded, while a copy follows the finger
    lifted: Boolean = false,
    // In the meal the dragged one would drop into
    dropHighlight: Boolean = false,
    dragEnabled: Boolean = true,
    // A long press picks the meal up: the finger in root coordinates, and where on the card it is
    onDragStart: (pointer: Offset, grab: Offset) -> Unit = { _, _ -> },
    onDrag: (pointer: Offset) -> Unit = {},
    // True when let go (drop it), false when the drag was cancelled
    onDragEnd: (dropped: Boolean) -> Unit = {},
) {
    // A meal idea's instructions open under it with a tap
    var showInstructions by rememberSaveable(entry.id) { mutableStateOf(false) }
    // Kept composed while dragged, even scrolled out of sight, so the drag isn't cut short
    val pinnable = LocalPinnableContainer.current
    var pin by remember { mutableStateOf<PinnableContainer.PinnedHandle?>(null) }
    DisposableEffect(Unit) { onDispose { pin?.release() } }
    var cardInRoot by remember { mutableStateOf(Offset.Zero) }
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDrag by rememberUpdatedState(onDrag)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = if (dropHighlight) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
        },
        modifier = Modifier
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
            .clip(RoundedCornerShape(16.dp))
            .then(
                if (entry.instructions != null) Modifier.clickable { showInstructions = !showInstructions } else Modifier,
            )
            .testTag("plan_entry_${entry.id}"),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            EntryPicture(entry)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    entry.title,
                    style = if (entry.kind == MealPlanKind.NOTE) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium,
                    maxLines = if (entry.kind == MealPlanKind.NOTE) 4 else 2,
                    overflow = TextOverflow.Ellipsis,
                    textDecoration = if (entry.done) TextDecoration.LineThrough else null,
                    color = if (entry.done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                val chips = buildList {
                    if (entry.done) add(Chip("DONE", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant))
                    else when {
                        entry.missingCount == 0 -> add(Chip("IN STOCK", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer))
                        (entry.missingCount ?: 0) > 0 -> add(Chip("MISSING ${entry.missingCount}", MissingContainer, MissingContent))
                        stock == ProductStock.Enough -> add(Chip("IN STOCK", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer))
                        stock is ProductStock.Some -> add(Chip("ONLY ${stock.have} ${stock.unit}".trim().uppercase(), MissingContainer, MissingContent))
                        stock == ProductStock.Out -> add(Chip("OUT OF STOCK", MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer))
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
            EntryMenu(done = entry.done, entryId = entry.id, onToggleDone = onToggleDone, onMove = onMove, onDelete = onDelete)
        }
        if (entry.instructions != null) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = if (showInstructions) 4.dp else 10.dp),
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
                    modifier = Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp),
                )
            }
        }
    }
}

// Done, move or delete: behind the three dots, so a tap on the card still opens its instructions
@Composable
private fun EntryMenu(done: Boolean, entryId: Int, onToggleDone: () -> Unit, onMove: () -> Unit, onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.size(36.dp).testTag("plan_entry_menu_$entryId")) {
            Icon(Icons.Default.MoreVert, contentDescription = "Meal options", tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(if (done) "Mark not done" else "Mark done") },
                leadingIcon = { Icon(if (done) Icons.AutoMirrored.Filled.Undo else Icons.Default.CheckCircle, contentDescription = null) },
                onClick = {
                    open = false
                    onToggleDone()
                },
                modifier = Modifier.testTag("plan_entry_done"),
            )
            DropdownMenuItem(
                text = { Text("Change day or meal") },
                leadingIcon = { Icon(Icons.Default.EditCalendar, contentDescription = null) },
                onClick = {
                    open = false
                    onMove()
                },
                modifier = Modifier.testTag("plan_entry_move"),
            )
            DropdownMenuItem(
                text = { Text("Delete", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                onClick = {
                    open = false
                    onDelete()
                },
                modifier = Modifier.testTag("plan_entry_delete"),
            )
        }
    }
}

private class Chip(val label: String, val container: Color, val content: Color)

private val MissingContainer = Color(0xFF5A4317)
private val MissingContent = Color(0xFFFFD08A)

@Composable
private fun EntryPicture(entry: MealPlanEntry) {
    val icon: ImageVector = when (entry.kind) {
        MealPlanKind.RECIPE -> Icons.Default.Restaurant
        MealPlanKind.PRODUCT -> StockIcons.Filled
        MealPlanKind.NOTE -> Icons.AutoMirrored.Filled.StickyNote2
    }
    // A plain note gets a smaller square; anything with a picture, a meal idea's included, full size
    val size = if (entry.kind == MealPlanKind.NOTE && entry.imageUrl == null) 40.dp else 56.dp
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
