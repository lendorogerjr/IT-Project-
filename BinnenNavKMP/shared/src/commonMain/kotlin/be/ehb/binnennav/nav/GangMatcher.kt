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
