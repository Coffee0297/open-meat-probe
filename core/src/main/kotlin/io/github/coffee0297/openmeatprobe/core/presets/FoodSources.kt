package io.github.coffee0297.openmeatprobe.core

/** A page a target or safety figure comes from. [dateRead] is the day it was read; details in docs/CORE_TEMPERATURES_DK.md. */
data class Source(val id: String, val title: String, val url: String, val dateRead: String)

object FoodSources {
    private const val READ = "2026-12-22"
    private fun s(id: String, title: String, url: String) = Source(id, title, url, READ)

    val all: List<Source> = listOf(
        s("fvst_hakkeboef", "Fødevarestyrelsen: Varm mad ordentligt op (hakkebøf 75 °C)", "https://www.foedevarestyrelsen.dk/kost-og-foedevarer/alt-om-mad/god-koekkenhygiejne/fem-raad-til-god-koekkenhygiejne/varm-mad-ordentligt-op"),
        s("fvst_hyg27", "Fødevarestyrelsen: Hygiejnevejledningen 27, varmebehandling (75 °C)", "https://www.foedevarestyrelsen.dk/lovstof/vejledninger/hygiejnevejledningen/27-varmebehandling-og-varmholdelse-af-foedevarer"),
        s("fvst_parasites", "Fødevarestyrelsen: Parasitter i fødevarer (trikiner 63-71 °C, mindst 3 min)", "https://foedevarestyrelsen.dk/Media/639171928172890525/Parasitter%20i%20f%C3%B8devarer2022-a.pdf"),
        s("fvst_fish69", "Fødevarestyrelsen: Hygiejnevejledningen 69, parasitter i fiskevarer (60 °C, 1 min)", "https://www.foedevarestyrelsen.dk/lovstof/vejledninger/hygiejnevejledningen/69-parasitter-i-fiskevarer"),
        s("usda_chart", "USDA FSIS: Safe Minimum Internal Temperature Chart", "https://www.fsis.usda.gov/food-safety/safe-food-handling-and-preparation/food-safety-basics/safe-temperature-chart"),
        s("lf_stegetider", "Landbrug & Fødevarer: Stegetider 2018", "https://voresmad.dk/media/iged0rru/stegetider-2018-web.pdf"),
        s("mv_table", "Madens Verden: Kernetemperatur og stegetid på alt kød (opdateret 2026-08-04)", "https://madensverden.dk/kernetemperatur-og-stegetid-paa-alt-koed/"),
        s("weber_boemsen", "Weber Danmark og Bømsen: kernetemperatur-tabel (samme tabel på begge sider)", "https://www.weber.com/DK/da/kernetemperatur/weber-49363.html"),
        s("weber_brisket", "Weber: Begynder-spidsbryst (90-95 °C)", "https://www.weber.com/DK/da/opskrifter/oksek%C3%B8d/begynder-spidsbryst/weber-175674.html"),
        s("mv_laks", "Madens Verden: Ovnbagt laks", "https://madensverden.dk/ovnbagt-laks/"),
        s("weber_laks", "Weber: SmokeFire varmrøget laks (af ved 50, hviler til 54 °C)", "https://www.weber.com/DK/da/opskrifter/smokefire-varmr%C3%B8get-laks-med-citronpeberrub-og-rygeostcreme/weber-1980097.html"),
        s("arla_lammekolle", "Arla: Lammekølle (rosa 62-65, medium 66-69, gennemstegt 70-72)", "https://www.arla.dk/opskrifter/lammekolle/"),
        s("arla_forloren_hare", "Arla: Forloren hare (skal nå 75 °C)", "https://www.arla.dk/opskrifter/forloren-hare/"),
        s("mv_farsbroed", "Madens Verden: Farsbrød (mindst 75 °C)", "https://madensverden.dk/farsbroed/"),
        s("grillfuerst_duck", "Grillfürst: Kerntemperatur Entenbrust (opdateret 2026-11-28)", "https://www.grillfuerst.de/magazin/kerntemperatur/ente/entenbrust/"),
        s("grillfuerst_flank", "Grillfürst: Kerntemperatur Flank Steak (opdateret 2026-11-16)", "https://www.grillfuerst.de/magazin/kerntemperatur/rind/flank-steak/"),
        s("thermoworks_flank", "ThermoWorks: Grilled flank steak (2025-04-14)", "https://blog.thermoworks.com/grilled-chipotle-flank-steak-spicy-tender-perfectly-cooked-2/"),
        s("nemlig_goose", "Nemlig.com: Helstegt gåsesteg (75 °C)", "https://www.nemlig.com/maaltider/opskrift/helstegt-gaasesteg-98003204"),
        s("coop_turkey", "Coop: Stegt kalkunbryst (75 °C)", "https://opskrifter.coop.dk/opskrifter/stegt-kalkunbryst-1127"),
        s("nordic_pate", "Nordic Food & Living: Danish liver pâté (kerne 75 °C)", "https://nordicfoodliving.com/danish-liver-pate-leverpostej/"),
        s("mv_rugbroed", "Madens Verden: Kernerugbrød (96-98 °C)", "https://madensverden.dk/kernerugbroed"),
        s("ka_bread", "King Arthur: Using a thermometer with yeast bread (2017-04-07)", "https://www.kingarthurbaking.com/blog/2017/04/07/using-a-thermometer-with-yeast-bread"),
        s("kvalimad_wheat", "Kvalimad: Lyst hvedebrød (88 °C i midten, 2013-11-27)", "https://kvalimad.dk/posts/light-wheat-bread/"),
        s("thermoworks_baked", "ThermoWorks: Doneness temperatures for baked goods (2025-09-24)", "https://blog.thermoworks.com/baked-good-doneness-temps/"),
        s("ka_cheesecake", "King Arthur: Why did my cheesecake crack (2024-05-09)", "https://www.kingarthurbaking.com/blog/2024/05/09/why-did-my-cheesecake-crack"),
        s("idaho_potato", "Idaho Potato Commission: When is a baked potato done (208-211 F)", "https://idahopotato.com/dr-potato/print/how-to-know-when-your-baked-potato-is-done"),
        s("kitchen_whisperer", "The Kitchen Whisperer: How to know when baked potatoes are ready (93-99 C, 2026-06-01)", "https://www.thekitchenwhisperer.net/2025/02/25/how-to-know-when-baked-potatoes-are-ready/"),
    )

    private val byId = all.associateBy { it.id }
    fun get(id: String): Source? = byId[id]
}
