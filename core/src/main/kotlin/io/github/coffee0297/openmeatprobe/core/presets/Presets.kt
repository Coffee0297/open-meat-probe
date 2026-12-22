package io.github.coffee0297.openmeatprobe.core

import java.text.Normalizer

/** What the food-safety card uses for a cook: no guidance, the meat table, or the poultry table. */
enum class PasteurCategory { OFF, OTHER_MEAT, POULTRY }

/** [key] is the first part of every cut id and picture key. Stable, independent of language. */
enum class FoodGroup(val key: String) {
    BEEF("beef"), PORK("pork"), VEAL_LAMB("veal_lamb"), POULTRY("poultry"), GAME("game"), FISH("fish"), MINCE("mince"), OTHER("other"),
}

enum class Doneness { RARE, MEDIUM_RARE, MEDIUM, WELL, DONE, TENDER, SLICEABLE, PULLED, PINK, SAFE_MIN }

/** [WARN]: a goal below [Safety.minC] is marked as unsafe. [NOTE]: only a neutral note. [NONE]: nothing. */
enum class SafetyKind { NONE, NOTE, WARN }

/** Which wording explains the rule (the UI has one text per value). */
enum class SafetyText { MINCE, POULTRY, PORK, FISH, REHEAT, WILD_BOAR, WHOLE_USDA }

/**
 * The food-safety rule of a cut: the stricter of the Danish authority (Fødevarestyrelsen) and the USDA, or, for beef,
 * veal, lamb and other game whole cuts, only a note (the Danish authority accepts a red or pink centre).
 * [restMin] is the rest the USDA asks for with the figure (pork 3 minutes).
 */
data class Safety(val kind: SafetyKind, val text: SafetyText?, val minC: Double, val restMin: Int = 0) {
    fun warns(goalC: Double?): Boolean = kind == SafetyKind.WARN && goalC != null && goalC < minC

    companion object {
        val NONE = Safety(SafetyKind.NONE, null, 0.0)
        val USDA_WHOLE_C = Units.fToC(145.0) // 62.8
        fun warn(text: SafetyText, minC: Double, restMin: Int = 0) = Safety(SafetyKind.WARN, text, minC, restMin)
        fun note() = Safety(SafetyKind.NOTE, SafetyText.WHOLE_USDA, USDA_WHOLE_C, 3)
    }
}

/** One doneness of a cut: the finished (rested) core temperature [goalC] with the sources that name it. */
data class Level(val id: String, val doneness: Doneness, val goalC: Double, val sources: List<String>)

/**
 * One cut. [id] and the level ids are stable and independent of language. [levels] is empty when no reputable source
 * for a core temperature was found: the user types the temperature. [illustration] is the picture key; two cuts
 * reuse the picture of the nearest cut. [supportsEstimate] false: the app shows only the target and an alarm at it
 * (no oven temperature, carry-over, pull temperature or time estimate).
 */
data class FoodCut(
    val id: String,
    val group: FoodGroup,
    val nameDa: String,
    val nameEn: String,
    val aliases: List<String>,
    val shape: Shape,
    val rest: RestMethod,
    val category: PasteurCategory,
    val safety: Safety,
    val illustration: String,
    val levels: List<Level>,
    val supportsEstimate: Boolean = true,
    /** Sources behind the safety rule (not the targets). */
    val safetySources: List<String> = emptyList(),
) {
    fun level(levelId: String): Level? = levels.firstOrNull { it.id == levelId }
    fun levelAt(goalC: Double?): Level? = levels.firstOrNull { goalC != null && it.goalC == goalC }
}

/** Case, æøå and accents folded so that "flaeskesteg", "flæskesteg" and "FLÆSKESTEG" are one word. */
object Fold {
    private fun strip(s: String) = Normalizer.normalize(s, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

    /** Two spellings of [s]: æ ø å as ae oe aa, and as a o a. Both are compared, so either way of typing finds either name. */
    fun variants(s: String): List<String> {
        val l = s.lowercase()
        val long = strip(l.replace("æ", "ae").replace("ø", "oe").replace("å", "aa"))
        val short = strip(l.replace("æ", "a").replace("ø", "o").replace("å", "a"))
        return if (long == short) listOf(long) else listOf(long, short)
    }
}

/** The most recently used cuts, newest first. Stored as a comma separated string. */
object Recents {
    const val MAX = 5
    fun push(list: List<String>, id: String, max: Int = MAX): List<String> = (listOf(id) + list.filter { it != id }).take(max)
    fun encode(list: List<String>): String = list.joinToString(",")
    fun decode(s: String?): List<String> = s?.split(',')?.filter { it.isNotBlank() } ?: emptyList()
}

/** Whether the app may show carry-over, pull temperature and a time estimate for this plan. Plans without a known food do, as before. */
val CookPlan.estimates: Boolean get() = foodId?.let { Presets.cut(it)?.supportsEstimate } ?: true

/** A food that is not meat (bread, cake, potatoes, leftovers): the texts say "it", not "the meat". A plan without a known food counts as meat. */
val CookPlan.neutralFood: Boolean get() = foodId?.let { Presets.cut(it)?.group == FoodGroup.OTHER } ?: false

/**
 * The preset catalogue (groups, cuts, doneness levels), in [FoodCatalog]; every target names its sources in
 * [FoodSources] and docs/CORE_TEMPERATURES_DK.md. Targets are finished (rested) core temperatures, which is what the
 * plan's "finished temperature" means.
 */
object Presets {
    val all: List<FoodCut> get() = FoodCatalog.cuts
    private val byId: Map<String, FoodCut> by lazy { all.associateBy { it.id } }

    fun cut(id: String): FoodCut? = byId[id]
    fun cuts(group: FoodGroup): List<FoodCut> = all.filter { it.group == group }
    val groups: List<FoodGroup> get() = FoodGroup.entries.filter { g -> all.any { it.group == g } }

    /** Cuts whose Danish or English name or alias contains every word of [query]; [query] blank gives all. Name starts first. */
    fun search(query: String): List<FoodCut> {
        val words = query.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return all
        val wv = words.map { Fold.variants(it) }
        fun hay(c: FoodCut) = (listOf(c.nameDa, c.nameEn) + c.aliases).map { Fold.variants(it) }
        val matched = all.filter { c ->
            val h = hay(c).flatten()
            wv.all { variants -> variants.any { v -> h.any { it.contains(v) } } }
        }
        fun startsWithName(c: FoodCut) = wv.first().any { v -> listOf(c.nameDa, c.nameEn).any { n -> Fold.variants(n).any { it.startsWith(v) } } }
        return matched.sortedBy { if (startsWithName(it)) 0 else 1 }
    }

    /**
     * The plan with this cut and level applied: goal (none when the cut has no target), shape, rest method,
     * food-safety category and the food id. A food without an estimate also loses the oven temperature.
     */
    fun apply(plan: CookPlan, cut: FoodCut, level: Level?): CookPlan = plan.copy(
        goalC = level?.goalC, shape = cut.shape, rest = cut.rest, category = cut.category, foodId = cut.id,
        ovenC = if (cut.supportsEstimate) plan.ovenC else null,
    )
}
