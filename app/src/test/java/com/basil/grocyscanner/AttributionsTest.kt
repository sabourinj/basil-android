package com.basil.grocyscanner

import com.basil.grocyscanner.ui.ATTRIBUTIONS
import com.basil.grocyscanner.ui.OPEN_FOOD_FACTS_VIA_GROCY
import com.basil.grocyscanner.ui.logoFor
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class AttributionsTest {
    @Test
    fun everyAttributionLinksToItsSource() {
        assertTrue(ATTRIBUTIONS.isNotEmpty())
        ATTRIBUTIONS.forEach { a ->
            // Basil v1 has nowhere to link to; everything else does
            assertTrue("${a.what} needs an https link", a.url?.startsWith("https://") ?: (a.what == "Basil v1"))
            assertTrue("${a.what} needs a source and licence", a.who.isNotBlank() && a.license.isNotBlank())
        }
    }

    @Test
    fun grocysBarcodeLookupCreditsOpenFoodFacts() {
        // Shown on a grocy server only; basil-server lists its own sources
        val off = OPEN_FOOD_FACTS_VIA_GROCY
        assertTrue(off.url!!.startsWith("https://") && "ODbL" in off.license && "Open Food Facts" in off.who)
        assertTrue(off !in ATTRIBUTIONS)
    }

    @Test
    fun tmdbIsCreditedOnlyWhenTheServerListsIt() {
        // No static entry: Basil Server lists TMDB while a movies field uses it, and it shows with TMDB's logo
        assertTrue(ATTRIBUTIONS.none { "TMDB" in it.license || "TMDB" in it.who })
        assertTrue(logoFor("tmdb") != null && logoFor("wikidata") == null)
    }

    @Test
    fun theBundledDataSoundsAndFontsAreCredited() {
        // Unit tests run from the app module, where src/main is
        val main = File("src/main")
        val credited = ATTRIBUTIONS.map { it.what }
        assertTrue("Basil v1" in credited && "grocy" in credited)
        if (File(main, "assets/plu_codes.tsv").exists()) assertTrue("PLU codes" in credited)
        if (File(main, "res/raw").listFiles()?.any { it.name.startsWith("scan_") } == true) assertTrue("Scan sounds" in credited)
        File(main, "res/font").listFiles()?.forEach { font ->
            val name = when (font.nameWithoutExtension) {
                "plus_jakarta_sans" -> "Plus Jakarta Sans"
                "jetbrains_mono" -> "JetBrains Mono"
                else -> font.nameWithoutExtension
            }
            assertTrue("The font ${font.name} isn't credited", name in credited)
        }
    }
}
