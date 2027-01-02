package com.basil.grocyscanner.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.basil.grocyscanner.R

/**
 * Work Basil bundles that isn't a code library: data, sounds and fonts. Libraries are credited
 * apart, in Open source licenses, which the AboutLibraries plugin builds from the dependencies.
 * Basil Web keeps the same list (settings.js, ATTRIBUTIONS).
 */
data class Attribution(val what: String, val who: String, val license: String, val url: String?, val logo: Int? = null)

const val TMDB_URL = "https://www.themoviedb.org"

val ATTRIBUTIONS = listOf(
    // Where Basil came from: the 2010 original, and grocy, which brought it back
    Attribution("Basil v1", "Justin Sabourin's 2010 hobby project, where Basil began", "2010", null),
    Attribution("grocy", "Bernd Bestel. It revitalized Basil as this advanced version", "MIT", "https://grocy.info"),
    // assets/plu_codes.tsv
    Attribution("PLU codes", "International Federation for Produce Standards", "IFPS", "https://www.ifpsglobal.com/"),
    // res/raw/scan_*.ogg
    Attribution("Scan sounds", "Kenney, Interface Sounds", "CC0", "https://kenney.nl/assets/interface-sounds"),
    // res/font; the licence text is in assets/licenses
    Attribution("Plus Jakarta Sans", "Tokotype", "SIL Open Font License", "https://github.com/tokotype/PlusJakartaSans"),
    Attribution("JetBrains Mono", "JetBrains", "SIL Open Font License", "https://github.com/JetBrains/JetBrainsMono"),
    // Basil Server's movies lookup, when its admin saved a TMDB key (TMDB's terms ask for this notice in About)
    Attribution(
        "Movie data",
        "With a TMDB key on your server: this product uses the TMDB API but is not endorsed or certified by TMDB",
        "TMDB",
        TMDB_URL,
        R.drawable.tmdb_logo,
    ),
)

/** On grocy, the product data its barcode lookup brings: its default plugin asks Open Food Facts. */
val OPEN_FOOD_FACTS_VIA_GROCY = Attribution(
    "Product data and pictures",
    "Open Food Facts contributors, through grocy's barcode lookup",
    "ODbL · photos CC BY-SA",
    "https://world.openfoodfacts.org",
)

/**
 * Settings › About › Attributions: each one with a link opens its source. [sources] adds the outside
 * sources in use (MoreController.sourceCredits), read when the dialog opens, after Basil's own.
 */
@Composable
fun AttributionsDialog(onDismiss: () -> Unit, sources: suspend () -> List<Attribution> = { emptyList() }) {
    val uri = LocalUriHandler.current
    var extra by remember { mutableStateOf(emptyList<Attribution>()) }
    LaunchedEffect(Unit) { extra = runCatching { sources() }.getOrDefault(emptyList()) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Attributions") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                (ATTRIBUTIONS + extra).forEach { a ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(enabled = a.url != null) { a.url?.let { runCatching { uri.openUri(it) } } }
                            .padding(vertical = 10.dp)
                            .testTag("attribution_${a.what}"),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(a.what, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${a.who} · ${a.license}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        // A logo the source asks for (TMDB's), smaller than Basil's own
                        a.logo?.let { Image(painterResource(it), contentDescription = a.license, modifier = Modifier.padding(start = 12.dp).height(12.dp)) }
                        if (a.url != null) Icon(
                            Icons.AutoMirrored.Filled.OpenInNew,
                            contentDescription = "Open",
                            modifier = Modifier.padding(start = 12.dp).size(18.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
    )
}

/**
 * TMDB's logo and notice under a field it filled (Basil Server's movies lookup), as TMDB's terms ask
 * where its data is used. Tapping it opens TMDB's site.
 */
@Composable
fun TmdbCredit(notice: String) {
    val uri = LocalUriHandler.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { runCatching { uri.openUri(TMDB_URL) } }
            .padding(top = 4.dp, bottom = 8.dp)
            .testTag("tmdb_credit"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.tmdb_logo), contentDescription = "TMDB", modifier = Modifier.padding(end = 8.dp).height(10.dp))
        Text(notice, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
