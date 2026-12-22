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

    /** The part of a drawing that has paint: left, top, right, bottom in thousandths of the image, then its pixel width and height. */
    private val crops: Map<String, IntArray> = mapOf(
        // measured by CutArtBoundsTest
        "beef_brisket" to intArrayOf(81, 254, 961, 951, 720, 480),
        "beef_cheeks" to intArrayOf(80, 385, 919, 949, 720, 480),
        "beef_culotte" to intArrayOf(69, 229, 930, 953, 720, 480),
        "beef_flank" to intArrayOf(59, 337, 940, 937, 720, 480),
        "beef_rib_roast" to intArrayOf(80, 194, 904, 953, 720, 480),
        "beef_roast" to intArrayOf(138, 69, 873, 980, 720, 480),
        "beef_roastbeef" to intArrayOf(51, 265, 948, 953, 720, 480),
        "beef_steak" to intArrayOf(92, 96, 883, 982, 720, 480),
        "beef_tenderloin" to intArrayOf(59, 387, 940, 901, 720, 480),
        "beef_tomahawk" to intArrayOf(49, 152, 961, 949, 720, 480),
        "fish_cod" to intArrayOf(73, 225, 926, 949, 720, 480),
        "fish_salmon" to intArrayOf(59, 342, 940, 930, 720, 480),
        "fish_tuna" to intArrayOf(73, 244, 957, 960, 720, 480),
        "fish_whole_fish" to intArrayOf(80, 246, 928, 949, 720, 480),
        "game_venison_leg" to intArrayOf(62, 271, 946, 953, 720, 480),
        "game_venison_loin" to intArrayOf(58, 260, 941, 949, 720, 480),
        "game_wild_boar" to intArrayOf(65, 246, 918, 960, 720, 480),
        "mince_burger" to intArrayOf(110, 160, 889, 960, 720, 480),
        "mince_forloren_hare" to intArrayOf(58, 281, 941, 953, 720, 480),
        "mince_meatballs" to intArrayOf(73, 294, 926, 949, 720, 480),
        "mince_meatloaf" to intArrayOf(66, 281, 933, 953, 720, 480),
        "mince_pate" to intArrayOf(73, 335, 941, 953, 720, 480),
        "other_cheesecake" to intArrayOf(62, 292, 946, 945, 720, 480),
        "other_potatoes" to intArrayOf(73, 279, 926, 949, 720, 480),
        "other_reheat" to intArrayOf(110, 52, 889, 957, 720, 480),
        "other_rye_bread" to intArrayOf(73, 317, 926, 953, 720, 480),
        "other_wheat_bread" to intArrayOf(87, 329, 947, 949, 720, 480),
        "pork_chops" to intArrayOf(58, 185, 975, 987, 720, 480),
        "pork_flaeskesteg" to intArrayOf(65, 235, 936, 957, 720, 480),
        "pork_ham" to intArrayOf(73, 219, 930, 962, 720, 480),
        "pork_hamburgerryg" to intArrayOf(55, 179, 965, 901, 720, 480),
        "pork_neck" to intArrayOf(73, 258, 926, 953, 720, 480),
        "pork_pulled" to intArrayOf(46, 294, 916, 962, 720, 480),
        "pork_ribs" to intArrayOf(58, 260, 941, 960, 720, 480),
        "pork_sausage" to intArrayOf(76, 202, 923, 960, 720, 480),
        "pork_tenderloin" to intArrayOf(40, 169, 962, 926, 720, 480),
        "poultry_chicken" to intArrayOf(74, 119, 947, 966, 720, 480),
        "poultry_chicken_breast" to intArrayOf(69, 217, 891, 949, 720, 480),
        "poultry_chicken_leg" to intArrayOf(80, 283, 923, 949, 720, 480),
        "poultry_duck" to intArrayOf(81, 252, 908, 966, 720, 480),
        "poultry_duck_breast" to intArrayOf(88, 256, 911, 949, 720, 480),
        "poultry_goose" to intArrayOf(73, 373, 966, 962, 720, 480),
        "poultry_turkey" to intArrayOf(87, 131, 928, 966, 720, 480),
        "poultry_turkey_breast" to intArrayOf(53, 254, 946, 949, 720, 480),
        "veal_lamb_lamb_leg" to intArrayOf(62, 246, 951, 953, 720, 480),
        "veal_lamb_lamb_rack" to intArrayOf(80, 148, 918, 953, 720, 480),
        "veal_lamb_lamb_shank" to intArrayOf(80, 262, 904, 949, 720, 480),
        "veal_lamb_veal_roast" to intArrayOf(49, 229, 873, 953, 720, 480),
    )

    fun cropTable(key: String): IntArray = crops[key] ?: intArrayOf(0, 0, 1000, 1000, 720, 480)

    /** The crop as fractions of the image (left, top, right, bottom) and the aspect ratio (width / height) of the cropped part. */
    class Crop(val left: Float, val top: Float, val right: Float, val bottom: Float, val aspect: Float)

    fun crop(key: String): Crop {
        val c = cropTable(key)
        val w = (c[2] - c[0]) / 1000f * c[4]; val h = (c[3] - c[1]) / 1000f * c[5]
        return Crop(c[0] / 1000f, c[1] / 1000f, c[2] / 1000f, c[3] / 1000f, w / h)
    }

    @DrawableRes fun res(illustration: String): Int? = drawables[illustration]
}
