package routeberekening.zoeken

import routeberekening.aanwijzingen.AanwijzingMaker
import routeberekening.kosten.Kostenmodel
import routeberekening.kosten.StandaardKostenmodel
import routeberekening.model.NodeType
import routeberekening.model.Profiel
import routeberekening.netwerk.Netwerk
import routeberekening.toegang.StandaardToegang
import routeberekening.toegang.Toegangsregel

class Routezoeker(
    private val netwerk: Netwerk,
    private val kosten: Kostenmodel = StandaardKostenmodel(),
    private val toegang: Toegangsregel = StandaardToegang,
    private val aanwijzingen: AanwijzingMaker = AanwijzingMaker()
) {

    fun zoek(start: String, doel: String, profiel: Profiel): Route? {
        return zoekNaarEenVan(setOf(start), setOf(doel), profiel)
    }

    fun zoekNaarEenVan(starts: Set<String>, doelen: Set<String>, profiel: Profiel): Route? {
        val startNodes = starts.map { netwerk.node(it) }.filter { toegang.mag(it, profiel) }
        val doelNodes = doelen.map { netwerk.node(it) }.filter { toegang.mag(it, profiel) }
        if (startNodes.isEmpty() || doelNodes.isEmpty()) return null
        // Altijd in het hele netwerk zoeken: eerst op dezelfde verdieping zoeken gaf soms een
        // veel langere route terug, terwijl een kortere route via een andere verdieping bestond.
        return zoekIn(startNodes.map { it.sleutel }.toSet(), doelNodes.map { it.sleutel }.toSet(), profiel, Zoekbereiken.overal)
    }

    private fun zoekIn(starts: Set<String>, doelen: Set<String>, profiel: Profiel, bereik: Zoekbereik): Route? {
        val kost = HashMap<String, Double>()
        val vorige = HashMap<String, String>()
        val wachtrij = MinHeap()
        for (start in starts) {
            kost[start] = 0.0
            wachtrij.add(start, 0.0)
        }

        var gevonden: String? = null
        while (!wachtrij.isEmpty()) {
            val (huidige, gekend) = wachtrij.pop()
            if (gekend > (kost[huidige] ?: Double.POSITIVE_INFINITY)) continue
            if (huidige in doelen) { gevonden = huidige; break }
            val node = netwerk.node(huidige)
            if (node.type == NodeType.EINDPUNT && huidige !in starts) continue

            for (pad in netwerk.paden(huidige)) {
                val buur = netwerk.node(pad.naar)
                if (!toegang.mag(buur, profiel) || !bereik.toegestaan(node, buur)) continue
                val nieuw = gekend + kosten.stap(node, buur, pad.lengte)
                if (nieuw < (kost[pad.naar] ?: Double.POSITIVE_INFINITY)) {
                    kost[pad.naar] = nieuw
                    vorige[pad.naar] = huidige
                    wachtrij.add(pad.naar, nieuw)
                }
            }
        }

        val doel = gevonden ?: return null
        val totaal = kost[doel] ?: return null
        val sleutels = generateSequence(doel) { if (it in starts) null else vorige.getValue(it) }
            .toList()
            .reversed()
        val nodes = sleutels.map { netwerk.node(it) }
        return Route(nodes, totaal, aanwijzingen.maak(nodes))
    }
}
