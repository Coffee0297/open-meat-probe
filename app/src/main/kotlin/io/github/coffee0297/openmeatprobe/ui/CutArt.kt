package io.github.coffee0297.openmeatprobe.ui

import androidx.annotation.DrawableRes
import io.github.coffee0297.openmeatprobe.R

/** The one place that maps a catalogue illustration key (`FoodCut.illustration`) to its drawable `cut_<key>`. */
object CutArt {
    private val drawables: Map<String, Int> = mapOf(
        "beef_brisket" to R.drawable.cut_beef_brisket,
        "beef_cheeks" to R.drawable.cut_beef_cheeks,
        "beef_culotte" to R.drawable.cut_beef_culotte,
        "beef_flank" to R.drawable.cut_beef_flank,
        "beef_rib_roast" to R.drawable.cut_beef_rib_roast,
        "beef_roast" to R.drawable.cut_beef_roast,
        "beef_roastbeef" to R.drawable.cut_beef_roastbeef,
        "beef_steak" to R.drawable.cut_beef_steak,
        "beef_tenderloin" to R.drawable.cut_beef_tenderloin,
        "beef_tomahawk" to R.drawable.cut_beef_tomahawk,
        "fish_cod" to R.drawable.cut_fish_cod,
        "fish_salmon" to R.drawable.cut_fish_salmon,
        "fish_tuna" to R.drawable.cut_fish_tuna,
        "fish_whole_fish" to R.drawable.cut_fish_whole_fish,
        "game_venison_leg" to R.drawable.cut_game_venison_leg,
        "game_venison_loin" to R.drawable.cut_game_venison_loin,
        "game_wild_boar" to R.drawable.cut_game_wild_boar,
        "mince_burger" to R.drawable.cut_mince_burger,
        "mince_forloren_hare" to R.drawable.cut_mince_forloren_hare,
        "mince_meatballs" to R.drawable.cut_mince_meatballs,
        "mince_meatloaf" to R.drawable.cut_mince_meatloaf,
        "mince_pate" to R.drawable.cut_mince_pate,
        "other_cheesecake" to R.drawable.cut_other_cheesecake,
        "other_potatoes" to R.drawable.cut_other_potatoes,
        "other_reheat" to R.drawable.cut_other_reheat,
        "other_rye_bread" to R.drawable.cut_other_rye_bread,
        "other_wheat_bread" to R.drawable.cut_other_wheat_bread,
        "pork_chops" to R.drawable.cut_pork_chops,
        "pork_flaeskesteg" to R.drawable.cut_pork_flaeskesteg,
        "pork_ham" to R.drawable.cut_pork_ham,
        "pork_hamburgerryg" to R.drawable.cut_pork_hamburgerryg,
        "pork_neck" to R.drawable.cut_pork_neck,
        "pork_pulled" to R.drawable.cut_pork_pulled,
        "pork_ribs" to R.drawable.cut_pork_ribs,
        "pork_sausage" to R.drawable.cut_pork_sausage,
        "pork_tenderloin" to R.drawable.cut_pork_tenderloin,
        "poultry_chicken" to R.drawable.cut_poultry_chicken,
        "poultry_chicken_breast" to R.drawable.cut_poultry_chicken_breast,
        "poultry_chicken_leg" to R.drawable.cut_poultry_chicken_leg,
        "poultry_duck" to R.drawable.cut_poultry_duck,
        "poultry_duck_breast" to R.drawable.cut_poultry_duck_breast,
        "poultry_goose" to R.drawable.cut_poultry_goose,
        "poultry_turkey" to R.drawable.cut_poultry_turkey,
        "poultry_turkey_breast" to R.drawable.cut_poultry_turkey_breast,
        "veal_lamb_lamb_leg" to R.drawable.cut_veal_lamb_lamb_leg,
        "veal_lamb_lamb_rack" to R.drawable.cut_veal_lamb_lamb_rack,
        "veal_lamb_lamb_shank" to R.drawable.cut_veal_lamb_lamb_shank,
        "veal_lamb_veal_roast" to R.drawable.cut_veal_lamb_veal_roast,
    )

    val keys: Set<String> get() = drawables.keys

    @DrawableRes fun res(illustration: String): Int? = drawables[illustration]
}
