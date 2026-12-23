package com.basil.grocyscanner.ui.scan

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.basil.grocyscanner.domain.model.PluItem
import com.basil.grocyscanner.domain.model.ProduceCatalog
import com.basil.grocyscanner.ui.components.ForwardScannerKeys
import com.basil.grocyscanner.ui.sheetBelowHeader
import com.basil.grocyscanner.ui.theme.BasilSheet
import com.basil.grocyscanner.ui.theme.BasilScrim
import com.basil.grocyscanner.viewmodel.AppMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.basil.grocyscanner.ui.theme.BasilInk
import com.basil.grocyscanner.ui.theme.LocalBasilPalette

/** The produce button on Scan: fruit and vegetables have a sticker code, not a barcode. */
@Composable
fun ProduceButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .size(56.dp)
            .testTag("produce_button")
            .semantics { contentDescription = "Produce without a barcode" },
    ) {
        Box(contentAlignment = Alignment.Center) {
            ProduceIcon(size = 26.dp, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/**
 * The produce icon: the phone's bell pepper emoji filled in flat with [tint], to match
 * the other (flat Material) icons; there's no pepper among those. [size] is the square
 * it sits in, as for a Material icon.
 */
@Composable
fun ProduceIcon(size: Dp, tint: Color, modifier: Modifier = Modifier) {
    // Sized by the icon, not the font-size setting, like the icons beside it
    val glyph = with(LocalDensity.current) { (size * 0.8f).toSp() }
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Text(
            "🫑",
            fontSize = glyph,
            modifier = Modifier
                // Its own layer, so the fill covers the pepper and nothing around it
                .graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen)
                .drawWithContent {
                    drawContent()
                    drawRect(tint, blendMode = BlendMode.SrcIn)
                },
        )
    }
}

/**
 * Picking produce that has no barcode: search the PLU list by name or the code on the
 * sticker, choose how many, and it goes through like a scan in [mode]. [onPick] gets the
 * code (9 in front for organic), the product's name in Grocy, its emoji, and the amount.
 * [grocyLoader] says which codes Grocy already has and how many are in stock: those are
 * listed first, and in Consume they're all that's offered. With [onModeChange] the
 * scanner's mode buttons come up with the sheet, along its bottom, so the mode can still be
 * set (or put right) once the sheet covers the scanner's own.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProduceSheet(
    mode: AppMode,
    accent: Color,
    onPick: (plu: String, productName: String, emoji: String, amount: Double) -> Unit,
    onDismiss: () -> Unit,
    grocyLoader: (suspend () -> Map<String, Double>?)? = null,
    onModeChange: ((AppMode) -> Unit)? = null,
    // Offer Stock among the modes too, as the scanner does in scan-only use
    withStockMode: Boolean = false,
    // Picking for the shopping list rather than scanning: "Add 3 to list"
    toShoppingList: Boolean = false,
) {
    val context = LocalContext.current
    // The codes Grocy has, with how many are in stock; null while asking. If Grocy can't
    // say, everything is offered, in Consume too
    var known by remember { mutableStateOf<Map<String, Double>?>(null) }
    var knownUnavailable by remember { mutableStateOf(grocyLoader == null) }
    if (grocyLoader != null) {
        LaunchedEffect(Unit) { grocyLoader()?.let { known = it } ?: run { knownUnavailable = true } }
    }
    val onlyInStock = mode == AppMode.CONSUME && !knownUnavailable
    val stock = known?.filterValues { it > 0.0 }
    val items = rememberProduceItems()
    val recents = remember { ProduceRecents(context) }
    var picked by remember { mutableStateOf<PluItem?>(null) }
    var organic by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        modifier = Modifier.sheetBelowHeader(),
        containerColor = BasilSheet,
        scrimColor = BasilScrim,
    ) {
        ForwardScannerKeys()
        // Switched to Consume on something there's none of: back to what there is
        val pickedCode = picked?.barcode(organic)
        if (onlyInStock && stock != null && pickedCode != null && pickedCode !in stock) picked = null
        val current = picked
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
        Box(modifier = Modifier.weight(1f, fill = false)) {
        if (current == null) {
            PickStep(
                // Waits for Grocy's answer in Consume; elsewhere the list shows at once
                items = items.takeUnless { onlyInStock && stock == null },
                inStock = stock.takeIf { onlyInStock },
                inGrocy = known.takeUnless { onlyInStock },
                recentCodes = recents.codes(),
                accent = accent,
                onChoose = { item, isOrganic ->
                    picked = item
                    organic = isOrganic
                },
            )
        } else {
            BackHandler { picked = null }
            AmountStep(
                item = current,
                organic = organic,
                // No using more than there is
                maxCount = stock?.get(current.barcode(organic))?.takeIf { onlyInStock }?.toInt()?.coerceAtLeast(1) ?: 99,
                onOrganicChange = { organic = it },
                mode = mode,
                accent = accent,
                onBack = { picked = null },
                inGrocy = known?.containsKey(current.barcode(organic)),
                toShoppingList = toShoppingList,
                onConfirm = { amount ->
                    val code = current.barcode(organic)
                    recents.add(code)
                    onPick(code, current.productName(organic), current.emoji, amount)
                    onDismiss()
                },
            )
        }
        }
        // Out of the way while typing a search: the keyboard means the mode's been chosen
        if (onModeChange != null && mode != AppMode.BATCH_MOVE && !WindowInsets.isImeVisible) {
            Box(modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 12.dp)) {
                ModeSelector(mode, withStock = withStockMode, onSelect = onModeChange)
            }
        }
        }
    }
}

private val CATEGORIES = listOf("Fruits", "Vegetables", "Herbs", "Nuts", "Dried Fruits")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PickStep(
    items: List<PluItem>?,
    // Codes in stock with how much (Consume): only those are offered. Null offers everything
    inStock: Map<String, Double>?,
    // Codes the server already has, with how much is in stock: listed first, under "Already a product"
    inGrocy: Map<String, Double>?,
    recentCodes: List<String>,
    accent: Color,
    onChoose: (PluItem, Boolean) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var category by rememberSaveable { mutableStateOf<String?>(null) }
    val focus = LocalFocusManager.current
    val queryOrganic = ProduceCatalog.organicCode(query.trim()) != null
    val results = remember(items, inStock, inGrocy, query, category) {
        val pool = items.orEmpty().filter { item ->
            (category == null || item.category == category) &&
                (inStock == null || item.barcode(false) in inStock || item.barcode(true) in inStock)
        }
        val found = ProduceCatalog.search(pool, query)
        if (inStock == null) {
            // What Grocy has (plain and organic are each their own product), then the rest
            val have = inGrocy.orEmpty()
            val inGrocyFirst = found.flatMap { item ->
                listOf(false, true).mapNotNull { organic ->
                    have[item.barcode(organic)]?.let { ProduceChoice(item, organic, it, inGrocy = true) }
                }
            }
            inGrocyFirst + found
                .filterNot { it.barcode(queryOrganic) in have }
                .map { ProduceChoice(it, queryOrganic, null) }
        } else {
            // In stock, plain and organic are each their own product
            found.flatMap { item ->
                listOf(false, true).mapNotNull { organic ->
                    inStock[item.barcode(organic)]?.let { ProduceChoice(item, organic, it) }
                }
            }
        }
    }
    // Recent picks, organic ones by their 9-code; in Consume, the ones still in stock
    val recent = remember(items, inStock, recentCodes) {
        val byCode = items.orEmpty().associateBy { it.code }
        recentCodes.mapNotNull { code ->
            val plain = ProduceCatalog.organicCode(code)
            (byCode[plain ?: code])
                ?.takeIf { inStock == null || code in inStock }
                ?.let { it to (plain != null) }
        }
    }
    fun choose(item: PluItem, organic: Boolean = queryOrganic) {
        focus.clearFocus()
        onChoose(item, organic)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .padding(horizontal = 16.dp),
    ) {
        Text("Produce", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            if (inStock != null) "What's in stock, by name or the code on its sticker" else "Pick it by name, or by the 4-digit code on its sticker",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Banana, Honeycrisp or 4011", maxLines = 1) },
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = { query = "" }) { Icon(Icons.Filled.Close, contentDescription = "Clear search") }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surface,
                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                focusedBorderColor = accent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = {
                // Enter on a single match (a code typed in, say) picks it
                results.singleOrNull()?.let { choose(it.item, it.organic) } ?: focus.clearFocus()
            }),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("produce_search"),
        )
        Spacer(Modifier.height(8.dp))
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                FilterChip(
                    selected = category == null,
                    onClick = { category = null },
                    label = { Text("All") },
                    colors = chipColors(accent),
                )
            }
            items(CATEGORIES) { name ->
                FilterChip(
                    selected = category == name,
                    onClick = { category = if (category == name) null else name },
                    label = { Text(name) },
                    colors = chipColors(accent),
                )
            }
        }

        when {
            items == null -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = accent)
            }
            results.isEmpty() -> Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    when {
                        query.isNotBlank() -> "Nothing matches “${query.trim()}”"
                        inStock != null -> "No produce in stock${category?.let { " in $it" }.orEmpty()}.\nProduce shows here once it's bought in Purchase."
                        else -> "Nothing here"
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
            else -> LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .testTag("produce_list"),
                contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
            ) {
                val showRecent = query.isBlank() && category == null && recent.isNotEmpty()
                if (showRecent) {
                    item(key = "recent") {
                        Column {
                            ListLabel("Recent")
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(bottom = 8.dp)) {
                                items(recent, key = { (item, organic) -> item.barcode(organic) }) { (item, organic) ->
                                    RecentCard(item, organic, accent) { choose(item, organic) }
                                }
                            }
                        }
                    }
                }
                val haveCount = results.count { it.inGrocy }
                val rowKey = { choice: ProduceChoice -> "${choice.item.barcode(choice.organic)}-${choice.item.variety}-${choice.item.size}" }
                if (haveCount > 0) {
                    item(key = "label-have") { ListLabel("Already a product") }
                    items(results.take(haveCount), key = rowKey) { choice ->
                        ProduceRow(choice, accent) { choose(choice.item, choice.organic) }
                    }
                }
                if (results.size > haveCount) {
                    if (showRecent || haveCount > 0) item(key = "label-all") { ListLabel("Everything") }
                    items(results.drop(haveCount), key = rowKey) { choice ->
                        ProduceRow(choice, accent) { choose(choice.item, choice.organic) }
                    }
                }
            }
        }
    }
}

@Composable
private fun chipColors(accent: Color) = FilterChipDefaults.filterChipColors(
    selectedContainerColor = accent.copy(alpha = 0.25f),
    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
)

@Composable
private fun ListLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 8.dp, bottom = 6.dp),
    )
}

@Composable
private fun ProduceEmoji(item: PluItem, size: Int) {
    Box(
        modifier = Modifier
            .size(size.dp)
            .clip(CircleShape)
            .background(BasilInk.copy(alpha = 0.08f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(item.emoji, fontSize = (size * 0.55f).sp)
    }
}

@Composable
private fun CodeTag(code: String, accent: Color) {
    Surface(shape = RoundedCornerShape(8.dp), color = accent.copy(alpha = 0.2f)) {
        Text(
            code,
            style = MaterialTheme.typography.labelLarge,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

/**
 * A row of the list: [item], organic or not, and how much is in stock when that's known.
 * [inGrocy] when Grocy already has it as a product.
 */
private data class ProduceChoice(
    val item: PluItem,
    val organic: Boolean,
    val inStock: Double?,
    val inGrocy: Boolean = false,
)

@Composable
private fun ProduceRow(choice: ProduceChoice, accent: Color, onClick: () -> Unit) {
    val item = choice.item
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
    ) {
        ProduceEmoji(item, 48)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                if (choice.organic) "Organic ${item.commodityLabel}" else item.commodityLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val stockLine = when {
                choice.inStock != null && choice.inStock > 0.0 -> "${formatAmount(choice.inStock)} in stock"
                choice.inGrocy -> "None in stock"
                else -> null
            }
            val detail = listOfNotNull(stockLine, item.detail.takeIf { it.isNotBlank() }).joinToString(" · ")
            if (detail.isNotBlank()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        CodeTag(item.barcode(choice.organic), accent)
    }
}

private fun formatAmount(amount: Double): String =
    if (amount % 1.0 == 0.0) amount.toInt().toString() else "%.1f".format(amount)

@Composable
private fun RecentCard(item: PluItem, organic: Boolean, accent: Color, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = BasilInk.copy(alpha = 0.06f),
        modifier = Modifier.width(96.dp),
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(8.dp)) {
            Text(item.emoji, fontSize = 30.sp)
            Text(item.commodityLabel, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                if (organic) "Organic · ${item.barcode(true)}" else item.code,
                style = MaterialTheme.typography.labelSmall,
                color = if (organic) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AmountStep(
    item: PluItem,
    organic: Boolean,
    maxCount: Int,
    onOrganicChange: (Boolean) -> Unit,
    mode: AppMode,
    accent: Color,
    onBack: () -> Unit,
    onConfirm: (Double) -> Unit,
    // Grocy has it already (null: couldn't ask), so buying it creates nothing
    inGrocy: Boolean? = null,
    toShoppingList: Boolean = false,
) {
    // Inventory shows what's in stock and a move takes it all: neither needs a count
    val counts = mode == AppMode.PURCHASE || mode == AppMode.CONSUME
    var count by remember(item.code) { mutableIntStateOf(1) }
    Column(
        modifier = Modifier
            // Scrolls when the mode buttons leave it too little room
            .verticalScroll(rememberScrollState())
            .fillMaxWidth()
            .padding(start = 8.dp, end = 16.dp, bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to the list") }
            Text("Produce", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(start = 8.dp)) {
            ProduceEmoji(item, 112)
            Spacer(Modifier.height(12.dp))
            Text(
                if (organic) "Organic ${item.commodityLabel}" else item.commodityLabel,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            if (item.detail.isNotBlank()) {
                Text(item.detail, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(8.dp))
            CodeTag("PLU ${item.barcode(organic)}", accent)

            Spacer(Modifier.height(16.dp))
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(BasilInk.copy(alpha = 0.06f))
                    .clickable { onOrganicChange(!organic) }
                    .padding(horizontal = 16.dp, vertical = 10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Organic", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Its sticker's code starts with a 9", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(
                    checked = organic,
                    onCheckedChange = onOrganicChange,
                    colors = SwitchDefaults.colors(checkedTrackColor = accent),
                    modifier = Modifier.testTag("produce_organic"),
                )
            }

            if (counts) {
                Spacer(Modifier.height(20.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    FilledTonalIconButton(onClick = { if (count > 1) count-- }, enabled = count > 1, modifier = Modifier.size(64.dp)) {
                        Icon(Icons.Filled.Remove, contentDescription = "One fewer", modifier = Modifier.size(32.dp))
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.widthIn(min = 72.dp)) {
                        Text(
                            "$count",
                            style = MaterialTheme.typography.displayMedium,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.testTag("produce_count"),
                        )
                        Text("each", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalIconButton(onClick = { if (count < maxCount) count++ }, enabled = count < maxCount, modifier = Modifier.size(64.dp)) {
                        Icon(Icons.Filled.Add, contentDescription = "One more", modifier = Modifier.size(32.dp))
                    }
                }
                Spacer(Modifier.height(12.dp))
                // The usual bag and bunch sizes, a tap away
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), modifier = Modifier.fillMaxWidth()) {
                    listOf(1, 2, 3, 4, 5, 6, 8, 10, 12).filter { it <= maxCount }.forEach { n ->
                        FilterChip(
                            selected = count == n,
                            onClick = { count = n },
                            label = { Text("$n") },
                            colors = chipColors(accent),
                        )
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = { onConfirm(count.toDouble()) },
                colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = if (LocalBasilPalette.current.isDark) Color.Black else Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .testTag("produce_confirm"),
            ) {
                Text(
                    when {
                        toShoppingList -> "Add $count to list"
                        else -> when (mode) {
                        AppMode.PURCHASE -> "Buy $count"
                        AppMode.CONSUME -> "Use $count"
                        AppMode.INVENTORY -> "Show stock"
                        AppMode.BATCH_MOVE -> "Move it"
                        }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            // Only when Grocy said it has no such product, not when it couldn't be asked
            if (mode == AppMode.PURCHASE && inGrocy == false) {
                Spacer(Modifier.height(8.dp))
                Text(
                    "A new product will be added.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

// Read once per run: the list ships with Basil
private object ProduceList {
    @Volatile var items: List<PluItem>? = null
}

@Composable
private fun rememberProduceItems(): List<PluItem>? {
    val context = LocalContext.current
    var items by remember { mutableStateOf(ProduceList.items) }
    LaunchedEffect(Unit) {
        if (items != null) return@LaunchedEffect
        items = withContext(Dispatchers.IO) {
            val text = context.assets.open(ProduceCatalog.ASSET).bufferedReader().use { it.readText() }
            ProduceCatalog.parse(text)
        }.also { ProduceList.items = it }
    }
    return items
}

/** The last dozen produce codes picked on this phone, newest first. */
private class ProduceRecents(context: Context) {
    private val prefs = context.getSharedPreferences("basil_produce", Context.MODE_PRIVATE)

    fun codes(): List<String> = prefs.getString(KEY, null).orEmpty().split(',').filter { it.isNotBlank() }

    fun add(code: String) {
        val list = (listOf(code) + codes().filter { it != code }).take(12)
        prefs.edit { putString(KEY, list.joinToString(",")) }
    }

    private companion object {
        const val KEY = "recent"
    }
}
