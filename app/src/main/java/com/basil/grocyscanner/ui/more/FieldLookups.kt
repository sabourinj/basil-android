package com.basil.grocyscanner.ui.more

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.domain.model.FieldCodes
import com.basil.grocyscanner.domain.model.FieldLookup
import com.basil.grocyscanner.domain.model.LookupFill
import com.basil.grocyscanner.domain.model.LookupResult
import com.basil.grocyscanner.domain.model.UserEntity
import com.basil.grocyscanner.domain.model.UserField
import com.basil.grocyscanner.ui.components.rememberBasilMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * An item sheet's lookups: a code scanned or typed into a field with a lookup is looked up on
 * Basil Server, and what's found fills the item's empty fields. What it would change in a field
 * already filled in waits in [asking] for the user to say.
 */
class FieldLookups internal constructor(
    private val entity: UserEntity,
    private val values: SnapshotStateMap<String, String>,
    private val pictures: SnapshotStateMap<String, ByteArray>,
    // A new item's defaults: a field still holding its default counts as empty
    baseline: Map<String, String>,
    private val scope: CoroutineScope,
    private val lookUp: suspend (String, String) -> Result<LookupResult>,
    private val download: suspend (String) -> Result<ByteArray>,
    private val message: (String, Boolean) -> Unit,
) {
    /** Fields whose code is being looked up. */
    val busy = mutableStateListOf<String>()

    /**
     * The notice each field's last lookup came with, by field name: TMDB's, for a movie it found. Its
     * terms ask for its logo and notice where its data is shown, so the sheet keeps them under the field.
     */
    val credits = mutableStateMapOf<String, String>()

    /** What a lookup would replace in filled-in fields, waiting for an answer. */
    var asking by mutableStateOf<LookupFill?>(null)
        private set

    // The code each field was last looked up by, so it isn't looked up again
    private val lookedUp = mutableMapOf<String, String>()

    // What the user didn't fill in themself: defaults, then what lookups put there, which a later
    // lookup (another book scanned) replaces without asking
    private val baseline = baseline.toMutableMap()
    private val lookupPictures = mutableSetOf<String>()

    init {
        // What an item opens with was looked up before (or typed by hand): only a change is looked up
        entity.fields.forEach { f -> f.lookup?.let { lookedUp[f.name] = keyOf(it.source, values[f.name].orEmpty()) } }
    }

    /**
     * Looks [code] up for [field], if it has a lookup and the code is new. [typed] waits for a
     * code that's complete and valid; a scan or leaving the field asks the server about anything
     * there, so a wrong code gets the server's reason.
     */
    fun run(field: UserField, code: String, typed: Boolean) {
        val setting = field.lookup ?: return
        val trimmed = code.trim()
        if (trimmed.isEmpty()) return
        if (typed && !FieldCodes.isComplete(setting.source, trimmed)) return
        val key = keyOf(setting.source, trimmed)
        if (lookedUp[field.name] == key || field.name in busy) return
        lookedUp[field.name] = key
        busy += field.name
        scope.launch {
            lookUp(setting.source, trimmed)
                .onSuccess { result ->
                    // Typed on while it was asked: this answer is for a code no longer there
                    if (keyOf(setting.source, values[field.name].orEmpty()) == key) {
                        apply(field, FieldLookup.merge(entity.fields, setting, result, values.toMap(), baseline, pictures.keys - lookupPictures), result)
                    }
                }
                .onFailure { e ->
                    // Asked again when the field is left or scanned once more
                    lookedUp.remove(field.name)
                    message(e.message ?: "Couldn't look $trimmed up", true)
                }
            busy -= field.name
        }
    }

    private fun apply(field: UserField, fill: LookupFill, result: LookupResult) {
        if (result.attribution.isNotBlank()) credits[field.name] = result.attribution else credits.remove(field.name)
        fill.fill.forEach { (name, value) -> values[name] = value; baseline[name] = value }
        fetch(fill.pictures)
        message(if (result.foundIn.isNotBlank()) "Found in ${result.foundIn}" else "Found ${result.code}", false)
        if (fill.asksFirst) asking = fill
    }

    /** Puts what the lookup found in the filled-in fields too. */
    fun replace() {
        val fill = asking ?: return
        asking = null
        fill.replace.forEach { (name, value) -> values[name] = value; baseline[name] = value }
        fetch(fill.replacePictures)
    }

    /** Leaves the filled-in fields as they are. */
    fun keep() {
        asking = null
    }

    // Pictures are addresses on the database's site: downloaded and saved as a picture chosen here is
    private fun fetch(urls: Map<String, String>) {
        urls.forEach { (name, url) ->
            scope.launch {
                download(url)
                    .onSuccess { bytes ->
                        pictures[name] = bytes
                        lookupPictures += name
                    }
                    .onFailure {
                        val label = entity.fields.firstOrNull { it.name == name }?.label ?: name
                        message("Couldn't download the picture for $label", true)
                    }
            }
        }
    }

    /** Looks [field]'s code up now, even one it opened with: a new item added from a scan. */
    fun lookUpNow(field: UserField) {
        lookedUp.remove(field.name)
        run(field, values[field.name].orEmpty(), typed = false)
    }

    private fun keyOf(source: String, code: String): String = FieldCodes.clean(source, code) ?: code.trim()
}

/**
 * The lookups of an item sheet open on [edit]; none when [onLookUp] is null (grocy, or the item
 * can't be changed). A typed code is looked up a moment after it's complete.
 */
@Composable
fun rememberFieldLookups(
    entity: UserEntity,
    edit: EntityEdit,
    values: SnapshotStateMap<String, String>,
    pictures: SnapshotStateMap<String, ByteArray>,
    onLookUp: (suspend (String, String) -> Result<LookupResult>)?,
    onDownloadPicture: suspend (String) -> Result<ByteArray>,
): FieldLookups {
    val scope = rememberCoroutineScope()
    val message = rememberBasilMessage()
    val lookUp by rememberUpdatedState(onLookUp)
    val download by rememberUpdatedState(onDownloadPicture)
    val lookups = remember(edit, entity) {
        FieldLookups(
            entity = entity,
            values = values,
            pictures = pictures,
            baseline = if (edit.itemId == null) edit.values else emptyMap(),
            scope = scope,
            lookUp = { s, c -> lookUp?.invoke(s, c) ?: Result.failure(IllegalStateException("Lookups need Basil Server")) },
            download = { download(it) },
            message = message,
        )
    }
    if (onLookUp != null) {
        // Added from a scan: the code it opened with is looked up straight away
        LaunchedEffect(lookups) {
            edit.lookUp?.let { name -> entity.fields.firstOrNull { it.name == name }?.let(lookups::lookUpNow) }
        }
        entity.fields.filter { it.lookup != null }.forEach { field ->
            val value = values[field.name].orEmpty()
            key(field.name) {
                LaunchedEffect(value) {
                    // A pause, so a code typed a character at a time is asked about once
                    delay(TYPED_LOOKUP_DELAY_MS)
                    lookups.run(field, value, typed = true)
                }
            }
        }
    }
    return lookups
}

private const val TYPED_LOOKUP_DELAY_MS = 500L

/** Asks before a lookup changes fields the user filled in: each one, with what it would become. */
@Composable
fun ReplaceFilledDialog(entity: UserEntity, fill: LookupFill, onReplace: () -> Unit, onKeep: () -> Unit) {
    fun label(name: String) = entity.fields.firstOrNull { it.name == name }?.label ?: name
    val lines = fill.replace.map { (name, value) -> "${label(name)}: $value" } +
        fill.replacePictures.keys.map { "${label(it)}: the picture found" }
    AlertDialog(
        onDismissRequest = onKeep,
        title = { Text("Replace what's filled in?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.testTag("entity_lookup_replace")) {
                Text(
                    if (lines.size == 1) "The lookup found something else for a field you filled in:" else "The lookup found something else for fields you filled in:",
                    style = MaterialTheme.typography.bodyMedium,
                )
                lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
        },
        confirmButton = { TextButton(onClick = onReplace, modifier = Modifier.testTag("entity_lookup_replace_yes")) { Text("Replace") } },
        dismissButton = { TextButton(onClick = onKeep) { Text("Keep mine") } },
    )
}
