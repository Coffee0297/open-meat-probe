package io.github.coffee0297.openmeatprobe.ui

import androidx.annotation.StringRes
import io.github.coffee0297.openmeatprobe.R
import io.github.coffee0297.openmeatprobe.core.Cut
import io.github.coffee0297.openmeatprobe.core.Doneness
import io.github.coffee0297.openmeatprobe.core.Meat
import io.github.coffee0297.openmeatprobe.core.PasteurCategory

/** String resources for the preset enums. */
object PresetText {
    @StringRes fun meat(m: Meat) = when (m) {
        Meat.BEEF -> R.string.meat_beef; Meat.LAMB -> R.string.meat_lamb; Meat.PORK -> R.string.meat_pork
        Meat.POULTRY -> R.string.meat_poultry; Meat.FISH -> R.string.meat_fish
    }

    @StringRes fun cut(c: Cut) = when (c) {
        Cut.STEAK -> R.string.cut_steak; Cut.CHOP -> R.string.cut_chop; Cut.ROAST -> R.string.cut_roast
        Cut.BRISKET -> R.string.cut_brisket; Cut.SHOULDER -> R.string.cut_shoulder; Cut.GROUND -> R.string.cut_ground
        Cut.BREAST -> R.string.cut_breast; Cut.THIGH -> R.string.cut_thigh; Cut.WHOLE -> R.string.cut_whole
        Cut.FILLET -> R.string.cut_fillet
    }

    @StringRes fun doneness(d: Doneness) = when (d) {
        Doneness.RARE -> R.string.done_rare; Doneness.MEDIUM_RARE -> R.string.done_medium_rare
        Doneness.MEDIUM -> R.string.done_medium; Doneness.MEDIUM_WELL -> R.string.done_medium_well
        Doneness.WELL -> R.string.done_well; Doneness.DONE -> R.string.done_done; Doneness.TENDER -> R.string.done_tender
        Doneness.SLICEABLE -> R.string.done_sliceable; Doneness.PULLED -> R.string.done_pulled
    }

    @StringRes fun category(c: PasteurCategory) = when (c) {
        PasteurCategory.OFF -> R.string.category_off; PasteurCategory.OTHER_MEAT -> R.string.category_other_meat
        PasteurCategory.POULTRY -> R.string.category_poultry
    }
}
