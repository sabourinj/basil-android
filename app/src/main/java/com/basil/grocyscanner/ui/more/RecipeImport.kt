package com.basil.grocyscanner.ui.more

import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.window.DialogProperties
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
 * Recipes' +, as Basil Web's Add recipe: a photo of the page or card, or a file, that Gemini
 * reads in. (Writing a recipe from scratch happens in Basil Web.)
 */
@Composable
fun AddRecipeDialog(onTakePicture: () -> Unit, onChooseFile: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add recipe") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text(
                    "Import one from a photo of the page or card, or a file (a picture, PDF or text), and Gemini reads it in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onTakePicture, modifier = Modifier.weight(1f).testTag("recipe_import_camera")) {
                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Take a picture", maxLines = 1)
                    }
                    OutlinedButton(onClick = onChooseFile, modifier = Modifier.weight(1f).testTag("recipe_import_file")) {
                        Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Choose a file", maxLines = 1)
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

/** What a recipe import is doing now ("Gemini is reading the recipe…"); it can't be closed. */
@Composable
fun RecipeImportProgress(message: String) {
    AlertDialog(
        onDismissRequest = {},
        properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
        title = { Text("Importing a recipe") },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                Text(message, style = MaterialTheme.typography.bodyMedium)
            }
        },
        confirmButton = {},
    )
}
