package io.github.coffee0297.openmeatprobe.ui

import androidx.annotation.StringRes
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.Doneness
import io.github.coffee0297.openmeatprobe.core.FoodCut
import io.github.coffee0297.openmeatprobe.core.FoodGroup
import io.github.coffee0297.openmeatprobe.core.PasteurCategory
import io.github.coffee0297.openmeatprobe.core.SafetyText

/** String resources for the preset enums, and the cut name in the language in use. */
object PresetText {
    @androidx.compose.runtime.Composable
    fun isDanish(): Boolean = androidx.compose.ui.platform.LocalConfiguration.current.locales[0].language == "da"

    fun name(c: FoodCut, danish: Boolean): String = if (danish) c.nameDa else c.nameEn

    @StringRes fun group(g: FoodGroup) = when (g) {
        FoodGroup.BEEF -> R.string.group_beef; FoodGroup.PORK -> R.string.group_pork; FoodGroup.VEAL_LAMB -> R.string.group_veal_lamb
        FoodGroup.POULTRY -> R.string.group_poultry; FoodGroup.GAME -> R.string.group_game; FoodGroup.FISH -> R.string.group_fish
        FoodGroup.MINCE -> R.string.group_mince; FoodGroup.OTHER -> R.string.group_other
    }

    @StringRes fun doneness(d: Doneness) = when (d) {
        Doneness.RARE -> R.string.done_rare; Doneness.MEDIUM_RARE -> R.string.done_medium_rare
        Doneness.MEDIUM -> R.string.done_medium; Doneness.WELL -> R.string.done_well
        Doneness.DONE -> R.string.done_done; Doneness.TENDER -> R.string.done_tender
        Doneness.SLICEABLE -> R.string.done_sliceable; Doneness.PULLED -> R.string.done_pulled
        Doneness.PINK -> R.string.done_pink; Doneness.SAFE_MIN -> R.string.done_safe_min
    }

    /** The warning text; its arguments are the goal and the minimum. */
    @StringRes fun warning(t: SafetyText) = when (t) {
        SafetyText.MINCE -> R.string.food_warn_mince; SafetyText.POULTRY -> R.string.food_warn_poultry
        SafetyText.PORK -> R.string.food_warn_pork; SafetyText.FISH -> R.string.food_warn_fish
        SafetyText.REHEAT -> R.string.food_warn_reheat; SafetyText.WILD_BOAR -> R.string.food_warn_wild_boar
        SafetyText.WHOLE_USDA -> R.string.food_note_usda
    }

    @StringRes fun category(c: PasteurCategory) = when (c) {
        PasteurCategory.OFF -> R.string.category_off; PasteurCategory.OTHER_MEAT -> R.string.category_other_meat
        PasteurCategory.POULTRY -> R.string.category_poultry
    }
}
