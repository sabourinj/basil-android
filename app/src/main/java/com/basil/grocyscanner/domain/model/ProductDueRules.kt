package com.basil.grocyscanner.domain.model

/**
 * A Grocy product's due date rules, from its master data (not a stock entry): how long
 * it keeps, and how opening, freezing and thawing change that. Days of 0 leave that rule
 * off, as in Grocy. Also where it's used up from (Grocy's consume location), saved with them.
 */
data class ProductDueRules(
    // Days until a new purchase is due; NEVER for never due
    val days: Int = 0,
    val daysAfterOpen: Int = 0,
    val daysAfterFreezing: Int = 0,
    val daysAfterThawing: Int = 0,
    // A use-by date (expires) rather than a best-before date (only "due")
    val expires: Boolean = false,
    val doNotFreeze: Boolean = false,
    // Grocy's default consume location: using it up without picking a location takes from here
    // first. Null is none set: Grocy then uses the opened one, then the soonest due, from any
    // location, and [moveOnOpen] moves nothing. [moveOnOpen] moves an opened one here.
    val consumeLocationId: Int? = null,
    val moveOnOpen: Boolean = false,
) {
    val neverDue: Boolean get() = days == NEVER

    /** Use First as shown: the location set, or with none set the product's own, as on Basil Web. */
    fun useFirstShown(productLocationId: Int?): Int? = consumeLocationId ?: productLocationId

    /**
     * Use First picked. With none set before ([wasSet] null), picking the product's own location keeps
     * none set; any other location sets it, the product's own included once one was set, so that one
     * stays first even if the product's location moves.
     */
    fun pickUseFirst(locationId: Int, productLocationId: Int?, wasSet: Int?): ProductDueRules =
        copy(consumeLocationId = if (wasSet == null && locationId == productLocationId) null else locationId)

    /**
     * As saved: Move when opened needs a location set to move to, so with none set it gets the
     * one Use First shows, the product's own.
     */
    fun forSave(productLocationId: Int?): ProductDueRules =
        if (moveOnOpen && consumeLocationId == null && productLocationId != null) copy(consumeLocationId = productLocationId) else this

    /** The fields Grocy's product object takes for these rules. */
    fun toGrocyFields(): Map<String, Any?> = linkedMapOf(
        "default_best_before_days" to days,
        "default_best_before_days_after_open" to daysAfterOpen,
        "default_best_before_days_after_freezing" to daysAfterFreezing,
        "default_best_before_days_after_thawing" to daysAfterThawing,
        "due_type" to if (expires) DUE_TYPE_EXPIRES else DUE_TYPE_BEST_BEFORE,
        "should_not_be_frozen" to if (doNotFreeze) 1 else 0,
        "default_consume_location_id" to consumeLocationId,
        "move_on_open" to if (moveOnOpen) 1 else 0,
    )

    companion object {
        const val NEVER = -1
        const val DUE_TYPE_BEST_BEFORE = 1
        const val DUE_TYPE_EXPIRES = 2
    }
}
