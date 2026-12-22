package com.basil.grocyscanner.ui.more

import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.basil.grocyscanner.domain.model.Recipe
import com.basil.grocyscanner.domain.model.RecipeIngredients
import com.basil.grocyscanner.ui.theme.BasilGreenDarkText
import com.basil.grocyscanner.ui.theme.DarkerHeaderPurple
import com.basil.grocyscanner.ui.theme.DeepPurple
import com.basil.grocyscanner.ui.theme.SheetPurple
import com.basil.grocyscanner.ui.theme.SuccessGreen
import kotlinx.coroutines.launch

/**
 * Cooking mode: the recipe full screen, one step at a time, large enough to read from the counter.
 * Swipe or tap the arrows between steps; Ingredients is one tap away, with each one ticked off as
 * it's used; the screen stays on, and a last page offers to take the ingredients out of stock, which
 * goes back to the recipe to say how that went.
 */
@Composable
fun CookingMode(
    recipe: Recipe,
    steps: List<String>,
    ingredients: RecipeIngredients?,
    busy: Boolean,
    onCook: () -> Unit,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        FullScreenWindow()
        CookingPages(recipe, steps, ingredients, busy, onCook, onClose)
    }
}

/** The dialog's window: edge to edge, system bars out of the way until swiped in, and the screen kept on. */
@Composable
private fun FullScreenWindow() {
    val window = (LocalView.current.parent as? DialogWindowProvider)?.window ?: return
    DisposableEffect(window) {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
}

@Composable
private fun CookingPages(
    recipe: Recipe,
    steps: List<String>,
    ingredients: RecipeIngredients?,
    busy: Boolean,
    onCook: () -> Unit,
    onClose: () -> Unit,
) {
    // The steps, then a last page for when it's done
    val pages = steps.size + 1
    val pager = rememberPagerState(pageCount = { pages })
    val scope = rememberCoroutineScope()
    var showIngredients by rememberSaveable { mutableStateOf(false) }
    var ticked by rememberSaveable { mutableStateOf(setOf<Int>()) }
    val focus = remember { FocusRequester() }
    val page = pager.currentPage
    val done = page >= steps.size
    fun go(to: Int) = scope.launch { pager.animateScrollToPage(to.coerceIn(0, pages - 1)) }

    BackHandler(enabled = showIngredients) { showIngredients = false }
    LaunchedEffect(Unit) { focus.requestFocus() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(DarkerHeaderPurple)
            .focusRequester(focus)
            .focusable()
            .onPreviewKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onPreviewKeyEvent false
                when (event.key) {
                    Key.DirectionRight, Key.PageDown, Key.Spacebar -> { go(page + 1); true }
                    Key.DirectionLeft, Key.PageUp -> { go(page - 1); true }
                    Key.MoveHome -> { go(0); true }
                    Key.MoveEnd -> { go(pages - 1); true }
                    Key.I -> { showIngredients = !showIngredients; true }
                    else -> false
                }
            }
            .testTag("cooking_mode"),
    ) {
        Column(modifier = Modifier.fillMaxSize().safeDrawingPadding()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp, top = 4.dp),
            ) {
                IconButton(onClick = onClose, modifier = Modifier.testTag("cooking_close")) {
                    Icon(Icons.Default.Close, contentDescription = "Leave cooking mode", tint = Color.White)
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        recipe.name,
                        color = Color.White,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (done) "All ${steps.size} steps done" else "Step ${page + 1} of ${steps.size}",
                        color = SuccessGreen,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("cooking_position"),
                    )
                }
                if (ingredients != null && ingredients.all.isNotEmpty()) {
                    OutlinedButton(
                        onClick = { showIngredients = true },
                        modifier = Modifier.testTag("cooking_ingredients"),
                    ) {
                        Icon(Icons.Default.FormatListBulleted, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Text("Ingredients", color = Color.White, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            LinearProgressIndicator(
                progress = { (page + 1f) / pages },
                color = SuccessGreen,
                trackColor = DeepPurple,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(6.dp).clip(RoundedCornerShape(3.dp)),
            )
            HorizontalPager(
                state = pager,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                key = { it },
            ) { index ->
                if (index < steps.size) {
                    StepPage(index + 1, steps[index])
                } else {
                    DonePage(
                        recipe = recipe,
                        canCook = ingredients != null && ingredients.all.isNotEmpty(),
                        busy = busy,
                        // Back to the recipe, where what happened is said
                        onCook = { onCook(); onClose() },
                        onRestart = { go(0) },
                        onClose = onClose,
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                FilledIconButton(
                    onClick = { go(page - 1) },
                    enabled = page > 0,
                    modifier = Modifier.size(64.dp).testTag("cooking_back"),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = SheetPurple, contentColor = Color.White),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Step before", modifier = Modifier.size(30.dp)) }
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // Dots, when there are few enough to fit
                    if (pages <= 14) repeat(pages) { i ->
                        Box(
                            Modifier
                                .size(if (i == page) 10.dp else 7.dp)
                                .clip(CircleShape)
                                .background(if (i == page) SuccessGreen else Color.White.copy(alpha = 0.3f))
                                .clickable { go(i) },
                        )
                    }
                }
                FilledIconButton(
                    onClick = { go(page + 1) },
                    enabled = !done,
                    modifier = Modifier.size(64.dp).testTag("cooking_next"),
                    colors = IconButtonDefaults.filledIconButtonColors(containerColor = SuccessGreen, contentColor = BasilGreenDarkText),
                ) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next step", modifier = Modifier.size(30.dp)) }
            }
        }

        // Ingredients, over the steps: tap one to tick it off as it goes in
        AnimatedVisibility(visible = showIngredients, enter = fadeIn(), exit = fadeOut()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { showIngredients = false },
            )
        }
        AnimatedVisibility(
            visible = showIngredients && ingredients != null,
            enter = slideInVertically { it },
            exit = slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            if (ingredients != null) IngredientsPanel(
                ingredients = ingredients,
                ticked = ticked,
                onTick = { id -> ticked = if (id in ticked) ticked - id else ticked + id },
                onClose = { showIngredients = false },
            )
        }
    }
}

@Composable
private fun StepPage(number: Int, text: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 28.dp, vertical = 24.dp)
            .testTag("cooking_step_$number"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier.size(64.dp).clip(CircleShape).background(SuccessGreen),
            contentAlignment = Alignment.Center,
        ) {
            Text("$number", color = BasilGreenDarkText, fontSize = 30.sp, fontWeight = FontWeight.Bold)
        }
        Text(
            text,
            color = Color.White,
            fontSize = when {
                text.length > 400 -> 22.sp
                text.length > 200 -> 26.sp
                else -> 30.sp
            },
            lineHeight = when {
                text.length > 400 -> 30.sp
                text.length > 200 -> 36.sp
                else -> 40.sp
            },
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 720.dp),
        )
    }
}

@Composable
private fun DonePage(
    recipe: Recipe,
    canCook: Boolean,
    busy: Boolean,
    onCook: () -> Unit,
    onRestart: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(28.dp).testTag("cooking_done"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Box(
            modifier = Modifier.size(80.dp).clip(CircleShape).background(SuccessGreen),
            contentAlignment = Alignment.Center,
        ) { Icon(Icons.Default.Restaurant, contentDescription = null, tint = BasilGreenDarkText, modifier = Modifier.size(40.dp)) }
        Text("Enjoy!", color = Color.White, fontSize = 34.sp, fontWeight = FontWeight.Bold)
        Text(
            "That's every step of ${recipe.name}.",
            color = Color.White.copy(alpha = 0.8f),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        if (canCook) {
            Button(
                onClick = onCook,
                enabled = !busy,
                colors = ButtonDefaults.buttonColors(containerColor = SuccessGreen, contentColor = BasilGreenDarkText),
                modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).height(56.dp).testTag("cooking_cook"),
            ) { Text("Take the ingredients out of stock", fontWeight = FontWeight.SemiBold) }
        }
        OutlinedButton(
            onClick = onClose,
            modifier = Modifier.fillMaxWidth().widthIn(max = 420.dp).height(52.dp),
        ) { Text("Close", color = Color.White) }
        TextButton(onClick = onRestart) {
            Icon(Icons.Default.Replay, contentDescription = null, tint = SuccessGreen, modifier = Modifier.size(18.dp))
            Text("Back to step 1", color = SuccessGreen, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun IngredientsPanel(
    ingredients: RecipeIngredients,
    ticked: Set<Int>,
    onTick: (Int) -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight(0.7f)
            .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
            .background(SheetPurple)
            .safeDrawingPadding()
            .testTag("cooking_ingredients_panel"),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp),
        ) {
            Text("Ingredients", color = Color.White, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = "Close ingredients", tint = Color.White) }
        }
        Text(
            "Tap one to tick it off.",
            color = Color.White.copy(alpha = 0.7f),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(horizontal = 20.dp),
        )
        Column(
            modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            ingredients.groups.forEach { (group, rows) ->
                group?.let {
                    Text(it, color = SuccessGreen, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 8.dp, top = 8.dp))
                }
                rows.forEach { ingredient ->
                    val done = ingredient.id in ticked
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onTick(ingredient.id) }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .background(if (done) SuccessGreen else Color.White.copy(alpha = 0.12f)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (done) Icon(Icons.Default.Check, contentDescription = "Ticked off", tint = BasilGreenDarkText, modifier = Modifier.size(18.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                ingredient.name,
                                color = if (done) Color.White.copy(alpha = 0.5f) else Color.White,
                                style = MaterialTheme.typography.titleMedium,
                                textDecoration = if (done) TextDecoration.LineThrough else null,
                            )
                            ingredient.note?.let {
                                Text(it, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        Text(
                            ingredient.amount,
                            color = if (done) Color.White.copy(alpha = 0.5f) else SuccessGreen,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }
}
