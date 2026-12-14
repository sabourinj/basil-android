package com.basil.grocyscanner.domain.model

import java.text.Normalizer

/**
 * One fresh produce item from the IFPS PLU list: the 4-digit code on the sticker, what it
 * is, and a picture to know it by. An organic one carries the same code with a 9 in front.
 */
data class PluItem(
    val code: String,
    val category: String,
    val commodity: String,
    val variety: String,
    val size: String,
    val aka: String,
) {
    /** "Peppers" for "PEPPERS (CAPSICUMS)", "Arugula" for "ARUGULA/ROCKET". */
    val commodityLabel: String = titleCase(firstName(commodity).ifBlank { commodity })

    /** What tells it apart from others of its kind: the variety, then any size. */
    val detail: String = listOf(variety, size).filter { it.isNotBlank() }.joinToString(" · ")

    val emoji: String = ProduceEmoji.forItem(category, commodity, variety)

    internal val searchText: String = normalize("$commodity $variety $size $aka $category")

    /** The code to put on the product in Grocy: 9 in front for organic, as on the sticker. */
    fun barcode(organic: Boolean): String = if (organic) "9$code" else code

    /** "Bananas (Yellow)", "Organic Avocados (Hass, Large)": the product's name in Grocy. */
    fun productName(organic: Boolean): String {
        val plainVariety = variety.replace(Regex("\\s*\\([^)]*\\)"), "").trim()
        val inBrackets = listOf(plainVariety, size).filter { it.isNotBlank() }.joinToString(", ")
        val name = if (inBrackets.isBlank()) commodityLabel else "$commodityLabel ($inBrackets)"
        return (if (organic) "Organic $name" else name).take(120)
    }

    companion object {
        private fun firstName(raw: String): String =
            raw.replace(Regex("\\s*\\([^)]*\\)"), "").substringBefore("/").substringBefore(",").trim()

        private fun titleCase(raw: String): String =
            raw.lowercase().split(" ").joinToString(" ") { word -> word.replaceFirstChar { it.uppercase() } }
    }
}

/** The PLU list bundled with Basil (assets/plu_codes.tsv), and searching it. */
object ProduceCatalog {
    const val ASSET = "plu_codes.tsv"

    /** Lines of code, category, commodity, variety, size and aka, tab-separated; # starts a comment. */
    fun parse(text: String): List<PluItem> = text.lineSequence()
        .filter { it.isNotBlank() && !it.startsWith("#") }
        .mapNotNull { line ->
            val f = line.split('\t')
            if (f.size < 3 || f[0].length != 4 || !f[0].all(Char::isDigit)) return@mapNotNull null
            PluItem(
                code = f[0],
                category = f[1],
                commodity = f[2],
                variety = f.getOrElse(3) { "" },
                size = f.getOrElse(4) { "" },
                aka = f.getOrElse(5) { "" },
            )
        }
        .sortedWith(compareBy({ it.commodityLabel }, { it.variety.lowercase() }, { it.code }))
        .toList()

    /**
     * [items] matching [query]: digits look up the code ("4011", or "94011" for organic
     * bananas), words look up the name, variety and other names, each word anywhere.
     */
    fun search(items: List<PluItem>, query: String): List<PluItem> {
        val q = query.trim()
        if (q.isEmpty()) return items
        if (q.all(Char::isDigit)) {
            val code = organicCode(q) ?: q
            return items.filter { it.code.startsWith(code) }.sortedBy { it.code }
        }
        val words = normalize(q).split(' ').filter { it.isNotBlank() }.map(::stem)
        val first = words.firstOrNull() ?: return items
        return items
            .filter { item -> words.all { it in item.searchText } }
            .sortedBy { item ->
                val name = normalize(item.commodityLabel)
                when {
                    name.startsWith(first) -> 0
                    first in name -> 1
                    else -> 2
                }
            }
    }

    /** "94011" is organic 4011; null when [code] isn't an organic PLU. */
    fun organicCode(code: String): String? =
        code.takeIf { it.length == 5 && it.startsWith("9") && it.all(Char::isDigit) }?.drop(1)

    /** A barcode that's a produce sticker's code: 4 digits, or 9 and those 4 for organic. */
    fun isProduceCode(code: String): Boolean =
        (code.length == 4 && code.all(Char::isDigit)) || organicCode(code) != null
}

/** Lowercase, without accents or punctuation: "Jalapeño - Red" reads "jalapeno red". */
internal fun normalize(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD)
        .replace(Regex("\\p{M}+"), "")
        .lowercase()
        .replace(Regex("[^a-z0-9]+"), " ")
        .trim()

// "tomatoes" finds "tomato", "apples" finds "apple"
private fun stem(word: String): String = when {
    word.length > 4 && word.endsWith("es") -> word.dropLast(2)
    word.length > 3 && word.endsWith("s") -> word.dropLast(1)
    else -> word
}

/** A picture for each kind of produce, from the emoji the phone already has. */
internal object ProduceEmoji {
    // Checked in order against the commodity, then the variety; the first match wins
    private val byName = listOf(
        "WATERMELON" to "🍉",
        "PINEAPPLE" to "🍍",
        "BITTER MELON" to "🥒",
        "APPLE" to "🍎",
        "PEAR" to "🍐",
        "BANANA" to "🍌",
        "PLANTAIN" to "🍌",
        "LEMON" to "🍋",
        "LIME" to "🍋",
        "ORANGE" to "🍊",
        "TANGERINE" to "🍊",
        "TANGELO" to "🍊",
        "MANDARIN" to "🍊",
        "KUMQUAT" to "🍊",
        "GRAPEFRUIT" to "🍊",
        "GRAPE" to "🍇",
        "RAISIN" to "🍇",
        "CURRANT" to "🍇",
        "STRAWBERR" to "🍓",
        "BLUEBERR" to "🫐",
        "BERR" to "🫐",
        "CHERR" to "🍒",
        "PEACH" to "🍑",
        "NECTARINE" to "🍑",
        "APRICOT" to "🍑",
        "PLUM" to "🍑",
        "PRUNE" to "🍑",
        "MANGO" to "🥭",
        "COCONUT" to "🥥",
        "KIWI" to "🥝",
        "MELON" to "🍈",
        "TOMATO" to "🍅",
        "TAMARILLO" to "🍅",
        "EGGPLANT" to "🍆",
        "AVOCADO" to "🥑",
        "BROCCOLI" to "🥦",
        "CAULIFLOWER" to "🥦",
        "GAI LAN" to "🥦",
        "CUCUMBER" to "🥒",
        "GOURD" to "🥒",
        "ZUCCHINI" to "🥒",
        "CORN" to "🌽",
        "CARROT" to "🥕",
        "PARSNIP" to "🥕",
        "GARLIC" to "🧄",
        "ONION" to "🧅",
        "LEEK" to "🧅",
        "SHALLOT" to "🧅",
        "SWEET POTATO" to "🍠",
        "YAM" to "🍠",
        "POTATO" to "🥔",
        "GINGER" to "🫚",
        "GALANGAL" to "🫚",
        "CHESTNUT" to "🌰",
        "PEANUT" to "🥜",
        "MUSHROOM" to "🍄",
        "PEAS" to "🫛",
        "BEANS" to "🫘",
        "CHICKPEA" to "🫘",
        "OLIVE" to "🫒",
        "PUMPKIN" to "🎃",
        "SQUASH" to "🎃",
        "LETTUCE" to "🥬",
        "CABBAGE" to "🥬",
        "CHOY" to "🥬",
        "KALE" to "🥬",
        "CHARD" to "🥬",
        "SPINACH" to "🥬",
        "GREENS" to "🥬",
        "CELERY" to "🥬",
        "SPROUT" to "🌱",
        "ASPARAGUS" to "🌱",
        "CACTUS" to "🌵",
        "ALOE" to "🌵",
        "SUGAR CANE" to "🎋",
        "SALAD" to "🥗",
    )

    private val hotPepper = Regex("HOT|CHIL|JALAPE|HABANERO|SERRANO|POBLANO|ANAHEIM|TABASCO|WAX|CAYENNE|THAI|SCOTCH")

    fun forItem(category: String, commodity: String, variety: String): String {
        val name = commodity.uppercase()
        val kind = variety.uppercase()
        if (name.startsWith("PEPPER")) return if (hotPepper.containsMatchIn(kind)) "🌶️" else "🫑"
        if (name.startsWith("APPLE") && ("GRANNY" in kind || "GREEN" in kind)) return "🍏"
        if (name.startsWith("MELON") && "WATERMELON" in kind) return "🍉"
        byName.firstOrNull { (key, _) -> key in name }?.let { return it.second }
        return when (category) {
            "Fruits" -> "🍈"
            "Vegetables" -> "🥬"
            "Herbs" -> "🌿"
            "Nuts" -> "🥜"
            "Dried Fruits" -> "🍇"
            else -> "🧺"
        }
    }
}
