package com.basil.grocyscanner.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow

/**
 * The one way an edit dialog or sheet offers to delete the thing it edits: a small trash icon in the
 * warning colour, with no text, in the top right of the title row (as Edit product does). What
 * deleting does goes in the confirmation it opens, not beside the icon. [description] is what a
 * screen reader says, such as "Delete barcode".
 */
@Composable
fun DeleteIconButton(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(
            Icons.Default.Delete,
            contentDescription = description,
            tint = MaterialTheme.colorScheme.error,
        )
    }
}

/**
 * An edit dialog's or sheet's title, with an optional line under it, and [DeleteIconButton] in the
 * top right when [onDelete] is given (leave it null when adding something new).
 */
@Composable
fun EditTitleRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    titleStyle: TextStyle = LocalTextStyle.current,
    titleWeight: FontWeight? = null,
    deleteDescription: String = "Delete",
    deleteTag: String? = null,
    deleteEnabled: Boolean = true,
    onDelete: (() -> Unit)? = null,
) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = titleStyle, fontWeight = titleWeight, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (onDelete != null) {
            DeleteIconButton(
                description = deleteDescription,
                onClick = onDelete,
                enabled = deleteEnabled,
                modifier = if (deleteTag != null) Modifier.testTag(deleteTag) else Modifier,
            )
        }
    }
}
