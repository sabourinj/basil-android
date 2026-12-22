package com.basil.grocyscanner.domain.model

/**
 * A recipe's instructions as steps. Basil Server keeps them (/api/basil/recipes/{id}/steps) and writes
 * them into Grocy's description as a numbered list; on Grocy they're read from the description, one per
 * paragraph, line or list item, as the server does, without a step's own "1." or bullet.
 */
object RecipeSteps {
    // A step's own number or bullet, which the list numbers anyway: "1.", "2)", "Step 3:", "•", "-"
    private val LEAD = Regex("""^\s*(?:(?:step\s*)?\d{1,3}\s*[.):\-]\s+|step\s*\d{1,3}\s*$|[•\-*–]\s+)""", RegexOption.IGNORE_CASE)
    private val ENTITY = Regex("""&(#\d+|#x[0-9a-fA-F]+|amp|lt|gt|quot|apos|nbsp|#39);""")

    /** The steps in a description, HTML or plain text. */
    fun split(description: String?): List<String> {
        var text = description.orEmpty()
        if ('<' in text) {
            text = text
                .replace(Regex("""<br\s*/?>\s*</(p|li|div)>""", RegexOption.IGNORE_CASE), "</$1>")
                .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""</(p|div|li|h[1-6]|tr)\s*>""", RegexOption.IGNORE_CASE), "\n")
                .replace(Regex("""<[^>]*>"""), "")
            text = unescape(text)
        }
        return text.replace("\r", "").split('\n')
            .map { LEAD.replace(it.trim(), "").trim() }
            .filter { it.isNotEmpty() }
    }

    /** Grocy's description for [steps]: a numbered list, as Basil Server writes it; "" for none. */
    fun render(steps: List<String>): String {
        if (steps.isEmpty()) return ""
        return steps.joinToString("", prefix = "<ol>", postfix = "</ol>") { step ->
            "<li>" + step.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\n", "<br>") + "</li>"
        }
    }

    /** Steps as they're saved: trimmed, blank ones dropped. */
    fun clean(steps: List<String>): List<String> = steps.map { it.replace("\r", "").trim() }.filter { it.isNotEmpty() }

    private fun unescape(text: String): String = ENTITY.replace(text) { m ->
        when (val name = m.groupValues[1]) {
            "amp" -> "&"
            "lt" -> "<"
            "gt" -> ">"
            "quot" -> "\""
            "apos", "#39" -> "'"
            "nbsp" -> " "
            else -> {
                val code = if (name.startsWith("#x")) name.drop(2).toIntOrNull(16) else name.drop(1).toIntOrNull()
                code?.let { String(Character.toChars(it)) } ?: m.value
            }
        }
    }.replace('\u00a0', ' ')
}
