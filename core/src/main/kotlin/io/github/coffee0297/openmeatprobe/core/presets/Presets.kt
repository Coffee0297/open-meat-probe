package io.github.coffee0297.openmeatprobe.core

/** What the food-safety card uses for a cook: no guidance, the meat table, or the poultry table. */
enum class PasteurCategory { OFF, OTHER_MEAT, POULTRY }

enum class Meat { BEEF, LAMB, PORK, POULTRY, FISH }

enum class Cut { STEAK, CHOP, ROAST, BRISKET, SHOULDER, GROUND, BREAST, THIGH, WHOLE, FILLET }

enum class Doneness { RARE, MEDIUM_RARE, MEDIUM, MEDIUM_WELL, WELL, DONE, TENDER, SLICEABLE, PULLED }

/**
 * One row of the preset table: meat, cut and doneness give the finished (rested) core temperature [goalC], the
 * shape for the heat model and the suggested rest method.
 *
 * [safeMinC] is the USDA FSIS safe minimum internal temperature for the product; [belowSafeMinimum] is computed,
 * never set by hand. A preset below the minimum is still offered (the app does not block it) but the UI marks it.
 */
data class Preset(
    val meat: Meat,
    val cut: Cut,
    val doneness: Doneness,
    val goalC: Double,
    val shape: Shape,
    val rest: RestMethod,
    val safeMinC: Double,
    val category: PasteurCategory,
) {
    val belowSafeMinimum: Boolean get() = goalC < safeMinC
    val id: String get() = "$meat/$cut/$doneness"
}

/**
 * The preset table.
 *
 * Food-safety minimums are the published figures of the USDA FSIS "Safe Minimum Internal Temperature Chart",
 * fetched and read on 2026-12-21:
 * https://www.fsis.usda.gov/food-safety/safe-food-handling-and-preparation/food-safety-basics/safe-temperature-chart
 * Beef, pork, veal and lamb steaks, chops and roasts 145 F (62.8 C) with a 3 minute rest; ham (uncooked) 145 F with a
 * 3 minute rest; fish and shellfish 145 F; ground meats 160 F (71.1 C); ground poultry and all poultry 165 F (73.9 C).
 * The degrees F are kept as published and converted in code; [Preset.belowSafeMinimum] compares against the exact
 * converted value, so a goal of 71 C for ground meat is below the minimum (71.1 C).
 *
 * The culinary doneness temperatures (rare to well done, pulled pork and brisket ranges, poultry thigh) are this
 * project's own table, written from commonly published cooking ranges and rounded to whole degrees. They are
 * finished temperatures after resting, which is what the plan's "finished temperature" means.
 */
object Presets {
    private val SAFE_WHOLE = Units.fToC(145.0)   // 62.8 C
    private val SAFE_GROUND = Units.fToC(160.0)  // 71.1 C
    private val SAFE_POULTRY = Units.fToC(165.0) // 73.9 C

    private fun p(m: Meat, c: Cut, d: Doneness, goal: Double, s: Shape, r: RestMethod, safe: Double, cat: PasteurCategory) =
        Preset(m, c, d, goal, s, r, safe, cat)

    private fun redMeat(m: Meat, c: Cut, s: Shape, r: RestMethod, levels: List<Pair<Doneness, Double>>) =
        levels.map { (d, t) -> p(m, c, d, t, s, r, SAFE_WHOLE, PasteurCategory.OTHER_MEAT) }

    private val beefLevels = listOf(Doneness.RARE to 50.0, Doneness.MEDIUM_RARE to 55.0, Doneness.MEDIUM to 60.0, Doneness.MEDIUM_WELL to 66.0, Doneness.WELL to 71.0)
    private val lambLevels = listOf(Doneness.MEDIUM_RARE to 55.0, Doneness.MEDIUM to 60.0, Doneness.MEDIUM_WELL to 66.0, Doneness.WELL to 71.0)
    private val porkLevels = listOf(Doneness.MEDIUM_RARE to 60.0, Doneness.MEDIUM to 63.0, Doneness.WELL to 71.0)

    val all: List<Preset> = buildList {
        addAll(redMeat(Meat.BEEF, Cut.STEAK, Shape.FLAT, RestMethod.UNCOVERED, beefLevels))
        addAll(redMeat(Meat.BEEF, Cut.ROAST, Shape.ROUND, RestMethod.FOIL, beefLevels))
        addAll(redMeat(Meat.BEEF, Cut.BRISKET, Shape.OBLONG, RestMethod.WRAPPED, listOf(Doneness.SLICEABLE to 92.0, Doneness.PULLED to 96.0)))
        add(p(Meat.BEEF, Cut.GROUND, Doneness.DONE, 72.0, Shape.FLAT, RestMethod.UNCOVERED, SAFE_GROUND, PasteurCategory.OTHER_MEAT))

        addAll(redMeat(Meat.LAMB, Cut.CHOP, Shape.FLAT, RestMethod.UNCOVERED, lambLevels))
        addAll(redMeat(Meat.LAMB, Cut.ROAST, Shape.ROUND, RestMethod.FOIL, lambLevels))
        addAll(redMeat(Meat.LAMB, Cut.SHOULDER, Shape.ROUND, RestMethod.WRAPPED, listOf(Doneness.TENDER to 90.0)))

        addAll(redMeat(Meat.PORK, Cut.CHOP, Shape.FLAT, RestMethod.UNCOVERED, porkLevels))
        addAll(redMeat(Meat.PORK, Cut.ROAST, Shape.OBLONG, RestMethod.FOIL, porkLevels))
        addAll(redMeat(Meat.PORK, Cut.SHOULDER, Shape.ROUND, RestMethod.WRAPPED, listOf(Doneness.SLICEABLE to 88.0, Doneness.PULLED to 93.0)))
        add(p(Meat.PORK, Cut.GROUND, Doneness.DONE, 72.0, Shape.FLAT, RestMethod.UNCOVERED, SAFE_GROUND, PasteurCategory.OTHER_MEAT))

        add(p(Meat.POULTRY, Cut.BREAST, Doneness.DONE, 74.0, Shape.OBLONG, RestMethod.UNCOVERED, SAFE_POULTRY, PasteurCategory.POULTRY))
        add(p(Meat.POULTRY, Cut.THIGH, Doneness.DONE, 74.0, Shape.OBLONG, RestMethod.UNCOVERED, SAFE_POULTRY, PasteurCategory.POULTRY))
        add(p(Meat.POULTRY, Cut.THIGH, Doneness.TENDER, 80.0, Shape.OBLONG, RestMethod.UNCOVERED, SAFE_POULTRY, PasteurCategory.POULTRY))
        add(p(Meat.POULTRY, Cut.WHOLE, Doneness.DONE, 74.0, Shape.ROUND, RestMethod.FOIL, SAFE_POULTRY, PasteurCategory.POULTRY))
        add(p(Meat.POULTRY, Cut.GROUND, Doneness.DONE, 74.0, Shape.FLAT, RestMethod.UNCOVERED, SAFE_POULTRY, PasteurCategory.POULTRY))

        add(p(Meat.FISH, Cut.FILLET, Doneness.MEDIUM_RARE, 50.0, Shape.FLAT, RestMethod.UNCOVERED, SAFE_WHOLE, PasteurCategory.OFF))
        add(p(Meat.FISH, Cut.FILLET, Doneness.MEDIUM, 55.0, Shape.FLAT, RestMethod.UNCOVERED, SAFE_WHOLE, PasteurCategory.OFF))
        add(p(Meat.FISH, Cut.FILLET, Doneness.DONE, 63.0, Shape.FLAT, RestMethod.UNCOVERED, SAFE_WHOLE, PasteurCategory.OFF))
    }

    val meats: List<Meat> get() = Meat.entries.filter { m -> all.any { it.meat == m } }
    fun cuts(meat: Meat): List<Cut> = all.filter { it.meat == meat }.map { it.cut }.distinct()
    fun levels(meat: Meat, cut: Cut): List<Preset> = all.filter { it.meat == meat && it.cut == cut }
    fun find(meat: Meat, cut: Cut, d: Doneness): Preset? = all.firstOrNull { it.meat == meat && it.cut == cut && it.doneness == d }

    /** The plan with this preset's goal, shape, rest method and food-safety category applied. */
    fun apply(plan: CookPlan, preset: Preset): CookPlan =
        plan.copy(goalC = preset.goalC, shape = preset.shape, rest = preset.rest, category = preset.category)
}
