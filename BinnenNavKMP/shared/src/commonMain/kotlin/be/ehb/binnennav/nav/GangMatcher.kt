package be.ehb.binnennav.nav

import be.ehb.binnennav.model.Vec2
import kotlin.math.abs
import kotlin.math.atan2

/**
 * "Map matching" zoals in een gps-app: je loopt altijd in een gang, dus je plaats en je looprichting
 * moeten bij de route op het plan passen. Zo blijft de kleine drift van ARKit/ARCore onder controle.
 */
object GangMatcher {
    /** Binnen zoveel meter van de route leggen we je stip erop; verder weg ben je echt van de route af. */
    const val VASTZET_AFSTAND = 2.5f
    /** Minstens zoveel meter recht gelopen voor we de richting bijsturen. */
    const val MIN_RECHT = 6f
    /** Kleinere afwijkingen zijn ruis; grotere zijn geen drift (afslaan, rondkijken, ander pad). */
    val MIN_FOUT = graden(2f)
    val MAX_FOUT = graden(15f)

    /** Dichtste punt op de route als dat binnen [VASTZET_AFSTAND] ligt, anders [p] zelf. */
    fun vastzetten(p: Vec2, route: List<Vec2>): Vec2 {
        val (q, d) = dichtste(p, route) ?: return p
        return if (d <= VASTZET_AFSTAND) q else p
    }

    /**
     * Gelopen richting en gangrichting als je een stuk recht door een gang van de route liep
     * en die een paar graden van elkaar verschillen; anders null (niets bijsturen).
     */
    fun richtingsfout(spoor: List<Vec2>, routePunten: List<Vec2>): Pair<Vec2, Vec2>? {
        // Een gang bestaat in de graaf uit veel korte stukjes: eerst samenvoegen tot rechte stukken.
        val route = rechteStukken(routePunten)
        if (spoor.size < 2 || route.size < 2) return null
        var lengte = 0f
        for (i in 1 until spoor.size) lengte += (spoor[i] - spoor[i - 1]).lengte
        if (lengte < MIN_RECHT) return null
        val gelopen = spoor.last() - spoor.first()
        if (gelopen.lengte < 0.97f * lengte) return null   // niet recht genoeg
        val midden = spoor[spoor.size / 2]
        val i = dichtsteStuk(midden, route) ?: return null
        val (_, d) = dichtste(midden, route) ?: return null
        if (d > VASTZET_AFSTAND) return null
        var gang = route[i + 1] - route[i]
        if (gang.lengte < MIN_RECHT * 0.5f) return null
        // Ook het begin en einde van het spoor moeten langs dit stuk liggen (niet net een hoek om).
        if (dichtsteStuk(spoor.first(), route) != i || dichtsteStuk(spoor.last(), route) != i) return null
        if (gang.dot(gelopen) < 0f) gang = gang * -1f
        val fout = hoek(gelopen, gang)
        return if (abs(fout) in MIN_FOUT..MAX_FOUT) gelopen.genormaliseerd() to gang.genormaliseerd() else null
    }

    /** Een muur uit de AR, omgezet naar het plan. */
    data class PlanMuur(val midden: Vec2, val richting: Vec2, val lengte: Float)

    /**
     * Correctie uit de muren rond je: [hoek] (radialen, voor [PlanUitlijning.gedraaid]) en [verschuiving]
     * (meter op het plan, voor [PlanUitlijning.verschoven]). Nog zonder demping: de oproeper neemt er een deel van.
     */
    data class MuurCorrectie(val hoek: Float, val verschuiving: Vec2)

    /** Muren korter dan dit (meter) zijn eerder kasten, deuren of ruis. */
    const val MIN_MUUR = 1.5f
    /** Samen minstens zoveel meter muur langs de gang voor we de richting bijsturen. */
    const val MIN_MUREN_SAMEN = 2.5f
    /** Muren die meer dan dit afwijken van de gang zijn dwarse muren of een andere gang. */
    val MAX_MUUR_FOUT = graden(12f)
    /** Kleinere hoekfouten negeren we (ruis van de vlakken). */
    val MIN_MUUR_FOUT = graden(1.5f)

    /**
     * Gangen hebben rechte muren evenwijdig met de gang op het plan. Lopen de muren die de AR ziet (met
     * LiDAR al na een paar beelden) een paar graden schuin, dan is de uitlijning gedraaid: die hoek komt terug.
     * Zie je een muur links én rechts, dan kennen we ook het midden van de gang: hoeveel je stip ernaast ligt
     * komt terug als verschuiving. Null = niets bruikbaars (geen gang, bij een hoek, te weinig muur).
     */
    fun muurCorrectie(muren: List<PlanMuur>, positie: Vec2, routePunten: List<Vec2>): MuurCorrectie? {
        val route = rechteStukken(routePunten)
        val i = dichtsteStuk(positie, route) ?: return null
        val a = route[i]
        val gang = route[i + 1] - a
        val l = gang.lengte
        if (l < 4f) return null
        val u = gang.genormaliseerd()
        val n = Vec2(-u.z, u.x)
        val langs = (positie - a).dot(u)
        val opzij = (positie - a).dot(n)
        // Bij het begin of einde van een stuk (bocht, kruispunt) staan er dwarse muren: niets doen.
        if (langs < 1.5f || langs > l - 1.5f || abs(opzij) > VASTZET_AFSTAND) return null

        data class Meting(val fout: Float, val lengte: Float, val opzij: Float)
        val metingen = muren.mapNotNull { m ->
            if (m.lengte < MIN_MUUR || m.richting.lengte < 0.1f) return@mapNotNull null
            var w = m.richting.genormaliseerd()
            if (w.dot(u) < 0f) w = w * -1f
            val fout = hoek(u, w)
            if (abs(fout) > MAX_MUUR_FOUT) return@mapNotNull null
            val mLangs = (m.midden - a).dot(u)
            val mOpzij = (m.midden - a).dot(n)
            // Enkel muren van dit stuk gang en vlak bij jou.
            if (mLangs < -1f || mLangs > l + 1f || abs(mOpzij - opzij) > 4f) return@mapNotNull null
            Meting(fout, m.lengte, mOpzij)
        }
        if (metingen.sumOf { it.lengte.toDouble() } < MIN_MUREN_SAMEN) return null
        // Uitschieters weg: enkel muren binnen 5° van de mediaan.
        val mediaan = metingen.sortedBy { it.fout }[metingen.size / 2].fout
        val goed = metingen.filter { abs(it.fout - mediaan) < graden(5f) }
        val totaal = goed.sumOf { it.lengte.toDouble() }.toFloat()
        if (totaal < MIN_MUREN_SAMEN) return null
        val fout = goed.sumOf { (it.fout * it.lengte).toDouble() }.toFloat() / totaal
        // Muur scheef t.o.v. de gang = uitlijning draait −fout te veel (zelfde afspraak als bijgestuurd()).
        val draai = if (abs(fout) >= MIN_MUUR_FOUT) -fout else 0f

        // Midden van de gang uit de dichtste muur links en rechts van je.
        var verschuiving = Vec2(0f, 0f)
        val links = goed.filter { it.opzij < opzij }.maxOfOrNull { it.opzij }
        val rechts = goed.filter { it.opzij > opzij }.minOfOrNull { it.opzij }
        if (links != null && rechts != null && rechts - links in 1.2f..6f) {
            val midden = (links + rechts) / 2f
            if (abs(midden) in 0.25f..VASTZET_AFSTAND) verschuiving = n * -midden
        }
        if (draai == 0f && verschuiving.lengte == 0f) return null
        return MuurCorrectie(draai, verschuiving)
    }

    /** Punten waar de route minder dan 10° afbuigt weglaten: wat overblijft zijn de rechte stukken. */
    fun rechteStukken(punten: List<Vec2>): List<Vec2> {
        if (punten.size < 3) return punten
        val uit = mutableListOf(punten.first())
        for (i in 1 until punten.size - 1) {
            val a = punten[i] - uit.last(); val b = punten[i + 1] - punten[i]
            if (a.lengte < 0.01f || b.lengte < 0.01f) continue
            if (abs(hoek(a, b)) > graden(10f)) uit.add(punten[i])
        }
        uit.add(punten.last())
        return uit
    }

    private fun hoek(a: Vec2, b: Vec2) = atan2(a.x * b.z - a.z * b.x, a.dot(b))

    private fun graden(g: Float) = (g * kotlin.math.PI / 180).toFloat()

    private fun dichtste(p: Vec2, route: List<Vec2>): Pair<Vec2, Float>? {
        val i = dichtsteStuk(p, route) ?: return null
        val q = opStuk(p, route[i], route[i + 1])
        return q to (p - q).lengte
    }

    private fun dichtsteStuk(p: Vec2, route: List<Vec2>): Int? {
        if (route.size < 2) return null
        var beste = -1
        var besteD = Float.MAX_VALUE
        for (i in 0 until route.size - 1) {
            val d = (p - opStuk(p, route[i], route[i + 1])).lengte
            if (d < besteD) { besteD = d; beste = i }
        }
        return beste
    }

    private fun opStuk(p: Vec2, a: Vec2, b: Vec2): Vec2 {
        val ab = b - a
        val l2 = ab.dot(ab)
        if (l2 < 1e-6f) return a
        val t = ((p - a).dot(ab) / l2).coerceIn(0f, 1f)
        return a + ab * t
    }
}
