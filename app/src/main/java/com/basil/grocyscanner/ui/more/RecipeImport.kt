package com.basil.grocyscanner.ui.more

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import com.basil.grocyscanner.ui.components.ChefJuggle
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.basil.grocyscanner.domain.model.RecipeImport
import com.basil.grocyscanner.ui.components.rememberBasilMessage
import com.basil.grocyscanner.ui.rememberCameraPermission
import java.io.File

/** Where a photo of a recipe waits between the camera app and Gemini; emptied once it's read. */
fun recipePhotoDir(context: Context): File = File(context.filesDir, "recipe_photos").apply { mkdirs() }

/** Ways into a recipe import: the camera, and the phone's file picker. */
class RecipeImportPickers(val takePicture: () -> Unit, val chooseFiles: () -> Unit)

/**
 * The camera and file picker that start a recipe import, handing what was picked to [onPicked].
 * Call it where it outlives the Add recipe dialog: the dialog closes as the camera or picker
 * opens, and the result comes back to these.
 */
@Composable
fun rememberRecipeImportPickers(onPicked: (List<Uri>) -> Unit): RecipeImportPickers {
    val context = LocalContext.current
    val showMessage = rememberBasilMessage()
    val currentOnPicked by rememberUpdatedState(onPicked)
    // The file the camera app is writing to; kept across the trip out to the camera app
    var pendingPath by rememberSaveable { mutableStateOf<String?>(null) }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val path = pendingPath ?: return@rememberLauncherForActivityResult
        pendingPath = null
        val file = File(path)
        if (saved && file.length() > 0) {
            currentOnPicked(listOf(FileProvider.getUriForFile(context, "${context.packageName}.photos", file)))
        } else {
            file.delete()
        }
    }
    val files = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) currentOnPicked(uris)
    }
    val launchCamera = remember(context) {
        {
            val file = File(recipePhotoDir(context), "recipe-${System.currentTimeMillis()}.jpg")
            pendingPath = file.path
            try {
                camera.launch(FileProvider.getUriForFile(context, "${context.packageName}.photos", file))
            } catch (e: android.content.ActivityNotFoundException) {
                pendingPath = null
                showMessage("No camera app to take the picture", true)
            }
        }
    }
    // The phone's camera app needs Basil's camera permission too, since Basil asks for it
    val takePicture = rememberCameraPermission(onGranted = { launchCamera() })
    return remember(takePicture) {
        RecipeImportPickers(
            takePicture = takePicture,
            chooseFiles = {
                try {
                    files.launch(RecipeImport.FILE_TYPES)
                } catch (e: android.content.ActivityNotFoundException) {
                    showMessage("No app to choose a file with", true)
                }
            },
        )
    }
}

/**
 * Recipes' +, as Basil Web's Add recipe. With Gemini and Basil Server ([canImport]) it opens on importing one
 * from a photo of the page or card, or a file, that Gemini reads in; Manual entry switches to naming a new
 * recipe ([onCreate]), where it opens without them, saying to turn on Gemini when [needsGemini].
 */
@Composable
fun AddRecipeDialog(
    canImport: Boolean,
    needsGemini: Boolean,
    onTakePicture: () -> Unit,
    onChooseFile: () -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    // The household's pantry staples, which an import leaves out (PantryStaplesPicker), with Basil Server
    staples: (@Composable () -> Unit)? = null,
) {
    var manual by rememberSaveable { mutableStateOf(!canImport) }
    var name by rememberSaveable { mutableStateOf("") }
    val focus = remember { FocusRequester() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add recipe", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        text = {
            if (!manual) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(64.dp)
                            .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f), RoundedCornerShape(20.dp)),
                    ) {
                        Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(34.dp))
                    }
                    Text(
                        "Snap a recipe card or cookbook page, or choose a picture, PDF or text file. Gemini reads in its title, ingredients and steps.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(bottom = 6.dp),
                    )
                    Button(onClick = onTakePicture, modifier = Modifier.fillMaxWidth().height(50.dp).testTag("recipe_import_camera")) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Take a picture")
                    }
                    OutlinedButton(onClick = onChooseFile, modifier = Modifier.fillMaxWidth().height(50.dp).testTag("recipe_import_file")) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Choose a file")
                    }
                    staples?.invoke()
                }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (needsGemini) {
                        Text(
                            "Turn on Gemini AI in Settings to import a recipe from a photo or file.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it.take(120) },
                        label = { Text("Name") },
                        placeholder = { Text("Taco night") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { if (name.isNotBlank()) onCreate(name.trim()) }),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus).testTag("recipe_new_name"),
                    )
                    Text(
                        "Add its steps here once it's made; its ingredients in Basil Web.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                LaunchedEffect(Unit) { focus.requestFocus() }
            }
        },
        confirmButton = {
            if (manual) {
                TextButton(onClick = { onCreate(name.trim()) }, enabled = name.isNotBlank()) { Text("Add") }
            } else {
                TextButton(onClick = { manual = true }, modifier = Modifier.testTag("recipe_manual_entry")) { Text("Manual entry") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** The same words as meal ideas' wait */
const val IMPORT_WAIT = "This takes a while.\nIf you leave, Basil will notify you when ready."

/**
 * What a recipe import is doing now ("Gemini is reading the recipe…"), under the juggling chef. Closing it
 * ([onLeave]) leaves the import going, as meal ideas do: Basil says when it's done.
 */
@Composable
fun RecipeImportProgress(message: String, onLeave: () -> Unit) {
    AlertDialog(
        onDismissRequest = onLeave,
        title = { Text("Importing a recipe", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                ChefJuggle(color = MaterialTheme.colorScheme.onSurface, cutout = AlertDialogDefaults.containerColor)
                Spacer(Modifier.height(10.dp))
                Text(message, style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Text(
                    IMPORT_WAIT,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        },
        confirmButton = {},
    )
}
