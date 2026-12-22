package io.github.coffee0297.openmeatprobe.core

import io.github.coffee0297.openmeatprobe.core.Doneness.DONE
import io.github.coffee0297.openmeatprobe.core.Doneness.MEDIUM
import io.github.coffee0297.openmeatprobe.core.Doneness.MEDIUM_RARE
import io.github.coffee0297.openmeatprobe.core.Doneness.PINK
import io.github.coffee0297.openmeatprobe.core.Doneness.PULLED
import io.github.coffee0297.openmeatprobe.core.Doneness.RARE
import io.github.coffee0297.openmeatprobe.core.Doneness.SAFE_MIN
import io.github.coffee0297.openmeatprobe.core.Doneness.SLICEABLE
import io.github.coffee0297.openmeatprobe.core.Doneness.TENDER
import io.github.coffee0297.openmeatprobe.core.Doneness.WELL

/**
 * The cuts. Every temperature is the finished core temperature and has its sources (ids in [FoodSources]):
 * mv = Madens Verden table, wb = Weber/Bømsen table (one table, counted once), lf = Landbrug & Fødevarer.
 * Where a table gives a range, the level sits inside the range (inside the overlap where two sources have one).
 * Cuts with no levels have no reputable core-temperature source; the user types the temperature.
 * Safety rules: see [Safety]. Beef, veal, lamb and game whole cuts get a note only; poultry, minced products,
 * sausage, fish, pork and reheating get a warning below the stricter of the Danish authority and the USDA.
 */
internal object FoodCatalog {
    private const val MV = "mv_table"
    private const val WB = "weber_boemsen"
    private const val LF = "lf_stegetider"

    private val usda = listOf("usda_chart")
    private val noteSafety = Safety.note()
    private val porkSafety = Safety.warn(SafetyText.PORK, Safety.USDA_WHOLE_C, 3)
    private val fishSafety = Safety.warn(SafetyText.FISH, Safety.USDA_WHOLE_C)
    private val poultrySafety = Safety.warn(SafetyText.POULTRY, 75.0)
    private val minceSafety = Safety.warn(SafetyText.MINCE, 75.0)

    private fun lv(d: Doneness, c: Double, vararg src: String) = Level(d.name.lowercase(), d, c, src.toList())

    private fun cut(
        group: FoodGroup, name: String, da: String, en: String, aliases: String, shape: Shape, rest: RestMethod,
        category: PasteurCategory, safety: Safety, levels: List<Level>, picture: String = name,
        estimate: Boolean = true, safetySources: List<String> = emptyList(),
    ) = FoodCut(
        id = group.key + "_" + name, group = group, nameDa = da, nameEn = en,
        aliases = aliases.split(',').map { it.trim() }.filter { it.isNotEmpty() },
        shape = shape, rest = rest, category = category, safety = safety,
        illustration = group.key + "_" + picture, levels = levels, supportsEstimate = estimate, safetySources = safetySources,
    )

    private val M = PasteurCategory.OTHER_MEAT
    private val U = RestMethod.UNCOVERED
    private val F = RestMethod.FOIL
    private val W = RestMethod.WRAPPED

    // Beef: red 52-54 (mv steak), medium rare 54-57, medium 58-62, through 68-70 (mv); wb 55-60 / 60-65 / 65-68.
    private fun beefSteakLevels() = listOf(lv(RARE, 54.0, MV), lv(MEDIUM_RARE, 56.0, MV, WB), lv(MEDIUM, 60.0, MV, WB), lv(WELL, 68.0, MV, WB))

    private val beef = listOf(
        cut(FoodGroup.BEEF, "roast", "Oksesteg", "Beef roast", "steg,tyksteg,tyndsteg,okse,pot roast", Shape.ROUND, F, M, noteSafety,
            listOf(lv(MEDIUM_RARE, 56.0, MV, WB), lv(MEDIUM, 60.0, MV, WB), lv(WELL, 68.0, MV, WB)), safetySources = usda),
        cut(FoodGroup.BEEF, "roastbeef", "Roastbeef", "Roast beef", "roast beef", Shape.OBLONG, F, M, noteSafety,
            listOf(lv(RARE, 54.0, MV), lv(MEDIUM, 60.0, MV, LF, WB), lv(WELL, 68.0, MV, WB))),
        cut(FoodGroup.BEEF, "culotte", "Culotte", "Culotte (rump cap)", "culotte steg", Shape.OBLONG, F, M, noteSafety,
            listOf(lv(MEDIUM_RARE, 56.0, MV, WB), lv(MEDIUM, 60.0, MV, WB))),
        cut(FoodGroup.BEEF, "tenderloin", "Oksemørbrad", "Beef tenderloin", "mørbrad,oksefilet,filet,fillet,chateaubriand", Shape.OBLONG, F, M, noteSafety,
            listOf(lv(MEDIUM_RARE, 56.0, MV, WB), lv(MEDIUM, 60.0, MV, LF, WB))),
        cut(FoodGroup.BEEF, "rib_roast", "Højreb", "Rib roast", "ribeye roast,prime rib,oksehøjreb,okseryg", Shape.ROUND, F, M, noteSafety, beefSteakLevels()),
        cut(FoodGroup.BEEF, "steak", "Entrecôte og bøf", "Steak", "entrecote,ribeye,bøf,rumpsteak,mørbradbøf,culottesteak", Shape.FLAT, U, M, noteSafety, beefSteakLevels()),
        cut(FoodGroup.BEEF, "flank", "Flanksteak", "Flank steak", "flank", Shape.FLAT, U, M, noteSafety,
            listOf(lv(MEDIUM_RARE, 54.0, "thermoworks_flank", "grillfuerst_flank"), lv(MEDIUM, 58.0, "grillfuerst_flank"))),
        cut(FoodGroup.BEEF, "tomahawk", "Tomahawk", "Tomahawk steak", "tomahawksteak,ribeye med ben", Shape.OBLONG, U, M, noteSafety, beefSteakLevels()),
        cut(FoodGroup.BEEF, "brisket", "Spidsbryst", "Brisket", "oksebryst,bryst,tykkam,oksebov", Shape.OBLONG, W, M, noteSafety,
            listOf(lv(TENDER, 93.0, MV, "weber_brisket"))),
        cut(FoodGroup.BEEF, "cheeks", "Oksekæber", "Beef cheeks", "oksekinder,kinder", Shape.ROUND, W, M, noteSafety, emptyList()),
    )

    // Pork whole cuts: pink 63-65 (mv, lf 62-65), medium 65 and through 70 (wb), 68-70 (mv).
    private val pork = listOf(
        cut(FoodGroup.PORK, "flaeskesteg", "Flæskesteg", "Pork roast with crackling", "svinesteg,svinekam,kamsteg", Shape.OBLONG, F, M, porkSafety,
            listOf(lv(DONE, 65.0, LF, MV, WB))),
        cut(FoodGroup.PORK, "neck", "Nakkesteg", "Pork neck roast", "nakkekam,nakkefilet,svinenakke", Shape.ROUND, F, M, porkSafety,
            listOf(lv(SLICEABLE, 80.0, LF), lv(TENDER, 90.0, MV))),
        cut(FoodGroup.PORK, "tenderloin", "Svinemørbrad", "Pork tenderloin", "mørbrad,svinefilet", Shape.OBLONG, U, M, porkSafety,
            listOf(lv(PINK, 63.0, MV, LF), lv(MEDIUM, 65.0, MV, WB), lv(WELL, 70.0, MV, WB))),
        cut(FoodGroup.PORK, "chops", "Koteletter", "Pork chops", "kotelet,svinekotelet", Shape.FLAT, U, M, porkSafety,
            listOf(lv(PINK, 63.0, MV), lv(MEDIUM, 65.0, MV, WB), lv(WELL, 70.0, MV, WB))),
        cut(FoodGroup.PORK, "ham", "Skinke", "Ham", "skinkesteg,skinkeculotte", Shape.ROUND, F, M, porkSafety,
            listOf(lv(DONE, 67.0, MV, WB))),
        // Cured pork loin: no source names it; the pork row of the Weber/Bømsen table is used.
        cut(FoodGroup.PORK, "hamburgerryg", "Hamburgerryg", "Cured pork loin (hamburgerryg)", "hamburger ryg", Shape.OBLONG, F, M, porkSafety,
            listOf(lv(MEDIUM, 65.0, WB))),
        cut(FoodGroup.PORK, "pulled", "Pulled pork", "Pulled pork", "pulled,nakkesteg pulled", Shape.ROUND, W, M, porkSafety,
            listOf(lv(PULLED, 94.0, MV))),
        cut(FoodGroup.PORK, "ribs", "Spareribs", "Pork ribs", "ribs,ribben,svineribs", Shape.OBLONG, W, M, porkSafety,
            listOf(lv(TENDER, 90.0, MV))),
        cut(FoodGroup.PORK, "sausage", "Medister", "Medister sausage", "pølse,pølser,medisterpølse,sausage", Shape.OBLONG, U, M, minceSafety,
            listOf(lv(DONE, 75.0, MV, "fvst_hyg27"))),
    )

    private val vealLamb = listOf(
        cut(FoodGroup.VEAL_LAMB, "veal_roast", "Kalvesteg", "Veal roast", "kalv,kalvekød", Shape.ROUND, F, M, noteSafety,
            listOf(lv(PINK, 60.0, MV, WB), lv(MEDIUM, 63.0, MV, WB), lv(WELL, 67.0, WB))),
        cut(FoodGroup.VEAL_LAMB, "veal_tenderloin", "Kalvemørbrad", "Veal tenderloin", "kalvefilet,mørbrad", Shape.OBLONG, F, M, noteSafety,
            listOf(lv(PINK, 60.0, MV, LF)), picture = "veal_roast"),
        cut(FoodGroup.VEAL_LAMB, "lamb_leg", "Lammekølle", "Leg of lamb", "lammesteg,lam", Shape.ROUND, F, M, noteSafety,
            listOf(lv(PINK, 62.0, MV, "arla_lammekolle"), lv(MEDIUM, 66.0, MV, "arla_lammekolle"), lv(WELL, 71.0, "arla_lammekolle"))),
        cut(FoodGroup.VEAL_LAMB, "lamb_rack", "Lammekrone", "Rack of lamb", "lammekotelet,lam", Shape.OBLONG, U, M, noteSafety,
            listOf(lv(PINK, 58.0, MV, WB))),
        cut(FoodGroup.VEAL_LAMB, "lamb_culotte", "Lammeculotte", "Lamb culotte", "lam", Shape.OBLONG, F, M, noteSafety,
            listOf(lv(PINK, 58.0, MV, WB)), picture = "lamb_rack"),
        cut(FoodGroup.VEAL_LAMB, "lamb_shank", "Lammeskank", "Lamb shank", "lammebov,skank", Shape.ROUND, W, M, noteSafety,
            listOf(lv(TENDER, 90.0, MV))),
    )

    // Poultry: 75 is the stricter of Fødevarestyrelsen (business figure) and the USDA (73.9).
    private val P = PasteurCategory.POULTRY
    private val poultry = listOf(
        cut(FoodGroup.POULTRY, "chicken", "Hel kylling", "Whole chicken", "kylling,hønsekød,stegt kylling", Shape.ROUND, F, P, poultrySafety, listOf(lv(DONE, 75.0, MV, WB))),
        cut(FoodGroup.POULTRY, "chicken_breast", "Kyllingebryst", "Chicken breast", "kyllingefilet", Shape.OBLONG, U, P, poultrySafety, listOf(lv(DONE, 75.0, MV, WB))),
        cut(FoodGroup.POULTRY, "chicken_leg", "Kyllingelår", "Chicken thigh and drumstick", "kyllingeben,drumstick,lår,kyllingevinger", Shape.OBLONG, U, P, poultrySafety,
            listOf(lv(DONE, 75.0, MV), lv(TENDER, 80.0, MV))),
        cut(FoodGroup.POULTRY, "duck", "Hel and", "Whole duck", "and,andesteg", Shape.ROUND, F, P, poultrySafety, listOf(lv(DONE, 75.0, MV, WB))),
        // Pink and medium duck breast are below the poultry limit and get the warning.
        cut(FoodGroup.POULTRY, "duck_breast", "Andebryst", "Duck breast", "and,andefilet", Shape.OBLONG, U, P, poultrySafety,
            listOf(lv(PINK, 57.0, "grillfuerst_duck"), lv(MEDIUM, 62.0, "grillfuerst_duck", WB), lv(DONE, 75.0, MV, WB))),
        cut(FoodGroup.POULTRY, "goose", "Gås", "Goose", "gåsesteg,julegås", Shape.ROUND, F, P, poultrySafety, listOf(lv(DONE, 75.0, "nemlig_goose", MV))),
        cut(FoodGroup.POULTRY, "turkey", "Kalkun", "Whole turkey", "hel kalkun", Shape.ROUND, F, P, poultrySafety, listOf(lv(DONE, 75.0, MV, WB))),
        cut(FoodGroup.POULTRY, "turkey_breast", "Kalkunbryst", "Turkey breast", "kalkunfilet", Shape.OBLONG, U, P, poultrySafety, listOf(lv(DONE, 75.0, "coop_turkey", MV))),
    )

    private val game = listOf(
        cut(FoodGroup.GAME, "venison_leg", "Dyrekølle", "Venison leg", "hjortekølle,vildtsteg,hjort,rådyr,vildt", Shape.ROUND, F, M, noteSafety,
            listOf(lv(MEDIUM, 62.0, MV, WB), lv(WELL, 72.0, WB))),
        cut(FoodGroup.GAME, "venison_loin", "Dyreryg", "Venison loin", "hjorteryg,dyrefilet,vildt", Shape.OBLONG, F, M, noteSafety,
            listOf(lv(PINK, 60.0, MV, WB))),
        // Fødevarestyrelsen's trichinella table: 63-71 for at least 3 minutes; the top of the range is the limit here.
        cut(FoodGroup.GAME, "wild_boar", "Vildsvin", "Wild boar", "vildt,galt", Shape.ROUND, F, M, Safety.warn(SafetyText.WILD_BOAR, 71.0, 3),
            listOf(lv(DONE, 75.0, WB)), safetySources = listOf("fvst_parasites")),
    )

    private val fish = listOf(
        cut(FoodGroup.FISH, "salmon", "Laks", "Salmon", "lakse,laksefilet,lakseside", Shape.FLAT, U, PasteurCategory.OFF, fishSafety,
            listOf(lv(MEDIUM, 54.0, "weber_laks", "mv_laks"), lv(DONE, 60.0, "mv_laks"), lv(SAFE_MIN, 63.0, "usda_chart")), safetySources = listOf("fvst_fish69")),
        cut(FoodGroup.FISH, "cod", "Torsk", "Cod", "torskefilet,hvid fisk,sej,skrubbe,rødspætte", Shape.FLAT, U, PasteurCategory.OFF, fishSafety, emptyList(), safetySources = usda),
        cut(FoodGroup.FISH, "tuna", "Tun", "Tuna", "tunbøf", Shape.FLAT, U, PasteurCategory.OFF, fishSafety, emptyList()),
        cut(FoodGroup.FISH, "whole_fish", "Hel fisk", "Whole fish", "ørred,dorade,trout,helstegt fisk", Shape.ROUND, U, PasteurCategory.OFF, fishSafety, emptyList()),
    )

    private val mince = listOf(
        cut(FoodGroup.MINCE, "burger", "Hakkebøf og burger", "Burger patty", "hakkebøf,hamburger,bøf", Shape.FLAT, U, M, minceSafety, listOf(lv(DONE, 75.0, "fvst_hakkeboef", MV))),
        cut(FoodGroup.MINCE, "meatloaf", "Farsbrød", "Meatloaf", "hakkekød", Shape.OBLONG, F, M, minceSafety, listOf(lv(DONE, 75.0, "mv_farsbroed", "arla_forloren_hare"))),
        cut(FoodGroup.MINCE, "forloren_hare", "Forloren hare", "Mock hare (Danish meatloaf)", "farsbrød", Shape.OBLONG, F, M, minceSafety, listOf(lv(DONE, 75.0, "arla_forloren_hare", "mv_farsbroed"))),
        cut(FoodGroup.MINCE, "meatballs", "Frikadeller", "Meatballs", "kødboller,boller", Shape.FLAT, U, M, minceSafety, listOf(lv(DONE, 75.0, MV, "fvst_hyg27"))),
        cut(FoodGroup.MINCE, "pate", "Leverpostej", "Liver pâté", "postej,lever,pate", Shape.OBLONG, U, M, minceSafety, listOf(lv(DONE, 75.0, "nordic_pate", "fvst_hyg27"))),
    )

    // Bread, cake, potatoes and reheating: only the target and an alarm at it.
    private val none = PasteurCategory.OFF
    private val other = listOf(
        cut(FoodGroup.OTHER, "rye_bread", "Rugbrød", "Rye bread", "brød,kernerugbrød,rugbrod", Shape.OBLONG, U, none, Safety.NONE, listOf(lv(DONE, 97.0, "mv_rugbroed", "ka_bread")), estimate = false),
        cut(FoodGroup.OTHER, "wheat_bread", "Hvedebrød", "Wheat bread", "brød,franskbrød,sandwichbrød", Shape.OBLONG, U, none, Safety.NONE, listOf(lv(DONE, 88.0, "kvalimad_wheat", "ka_bread", "thermoworks_baked")), estimate = false),
        cut(FoodGroup.OTHER, "cheesecake", "Cheesecake", "Cheesecake", "kage,ostekage", Shape.ROUND, U, none, Safety.NONE, listOf(lv(DONE, 66.0, "thermoworks_baked", "ka_cheesecake")), estimate = false),
        cut(FoodGroup.OTHER, "potatoes", "Kartofler", "Baked potatoes", "bagekartofler,bagt kartoffel,kartoffel", Shape.ROUND, U, none, Safety.NONE, listOf(lv(DONE, 98.0, "idaho_potato", "kitchen_whisperer")), estimate = false),
        cut(FoodGroup.OTHER, "reheat", "Genopvarmning", "Reheating", "rester,leftovers,varm op", Shape.ROUND, U, none, Safety.warn(SafetyText.REHEAT, 75.0),
            listOf(lv(DONE, 75.0, "fvst_hyg27", "usda_chart")), estimate = false),
    )

    val cuts: List<FoodCut> = beef + pork + vealLamb + poultry + game + fish + mince + other
}
