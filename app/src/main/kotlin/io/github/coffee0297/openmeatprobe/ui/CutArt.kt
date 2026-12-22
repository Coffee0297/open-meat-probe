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
        "beef_brisket" to intArrayOf(88, 236, 931, 844, 720, 480),
        "beef_cheeks" to intArrayOf(103, 367, 842, 892, 720, 480),
        "beef_culotte" to intArrayOf(78, 211, 930, 869, 720, 480),
        "beef_flank" to intArrayOf(57, 320, 957, 827, 720, 480),
        "beef_rib_roast" to intArrayOf(88, 176, 910, 836, 720, 480),
        "beef_roast" to intArrayOf(174, 51, 880, 896, 720, 480),
        "beef_roastbeef" to intArrayOf(71, 247, 963, 923, 720, 480),
        "beef_steak" to intArrayOf(106, 76, 843, 886, 720, 480),
        "beef_tenderloin" to intArrayOf(68, 367, 936, 823, 720, 480),
        "beef_tomahawk" to intArrayOf(31, 134, 959, 936, 720, 480),
        "fish_cod" to intArrayOf(82, 207, 898, 884, 720, 480),
        "fish_salmon" to intArrayOf(42, 324, 950, 796, 720, 480),
        "fish_tuna" to intArrayOf(113, 226, 906, 817, 720, 480),
        "fish_whole_fish" to intArrayOf(70, 228, 946, 865, 720, 480),
        "game_venison_leg" to intArrayOf(86, 251, 964, 873, 720, 480),
        "game_venison_loin" to intArrayOf(72, 240, 930, 919, 720, 480),
        "game_wild_boar" to intArrayOf(100, 228, 882, 884, 720, 480),
        "mince_burger" to intArrayOf(110, 142, 892, 871, 720, 480),
        "mince_forloren_hare" to intArrayOf(68, 261, 911, 859, 720, 480),
        "mince_meatballs" to intArrayOf(86, 276, 938, 927, 720, 480),
        "mince_meatloaf" to intArrayOf(58, 261, 918, 873, 720, 480),
        "mince_pate" to intArrayOf(107, 317, 916, 844, 720, 480),
        "other_cheesecake" to intArrayOf(65, 272, 935, 894, 720, 480),
        "other_potatoes" to intArrayOf(79, 259, 943, 923, 720, 480),
        "other_reheat" to intArrayOf(113, 32, 886, 869, 720, 480),
        "other_rye_bread" to intArrayOf(60, 297, 936, 888, 720, 480),
        "other_wheat_bread" to intArrayOf(89, 309, 967, 900, 720, 480),
        "pork_chops" to intArrayOf(39, 167, 993, 1000, 720, 480),
        "pork_flaeskesteg" to intArrayOf(54, 228, 955, 888, 720, 480),
        "pork_ham" to intArrayOf(83, 199, 949, 863, 720, 480),
        "pork_hamburgerryg" to intArrayOf(74, 161, 759, 873, 720, 480),
        "pork_neck" to intArrayOf(67, 238, 921, 865, 720, 480),
        "pork_pulled" to intArrayOf(26, 274, 932, 917, 720, 480),
        "pork_ribs" to intArrayOf(58, 240, 948, 842, 720, 480),
        "pork_sausage" to intArrayOf(117, 184, 816, 902, 720, 480),
        "pork_tenderloin" to intArrayOf(51, 151, 959, 944, 720, 480),
        "poultry_chicken" to intArrayOf(81, 99, 966, 886, 720, 480),
        "poultry_chicken_breast" to intArrayOf(120, 199, 896, 867, 720, 480),
        "poultry_chicken_leg" to intArrayOf(100, 265, 942, 859, 720, 480),
        "poultry_duck" to intArrayOf(90, 249, 927, 923, 720, 480),
        "poultry_duck_breast" to intArrayOf(85, 236, 907, 955, 720, 480),
        "poultry_goose" to intArrayOf(79, 355, 891, 930, 720, 480),
        "poultry_turkey" to intArrayOf(92, 113, 946, 934, 720, 480),
        "poultry_turkey_breast" to intArrayOf(101, 234, 964, 909, 720, 480),
        "veal_lamb_lamb_leg" to intArrayOf(86, 228, 970, 877, 720, 480),
        "veal_lamb_lamb_rack" to intArrayOf(60, 130, 938, 880, 720, 480),
        "veal_lamb_lamb_shank" to intArrayOf(99, 245, 909, 865, 720, 480),
        "veal_lamb_veal_roast" to intArrayOf(71, 211, 850, 844, 720, 480),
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
