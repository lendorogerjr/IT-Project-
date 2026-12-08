package be.ehb.binnennav.nav

import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sqrt

/** Wat de gebruiker nu moet doen. */
enum class Afslag { rechtdoor, links, rechts }

/**
 * Volgende instructie: [afslag] over [meter] meter (rechtdoor = tot het einde van dit stuk).
 * [daarna] = de bocht die kort na deze volgt (binnen [DAARNA_BINNEN] m), om die al aan te kondigen; anders null.
 */
data class Instructie(val afslag: Afslag, val meter: Int, val daarna: Afslag? = null)

/** Stand van de gebruiker op de route, per camerabeeld. */
data class Stand(val resterend: Float, val afwijking: Float, val instructie: Instructie)

/**
 * Volgt de gebruiker langs een route in de AR-wereld (punten op vloerhoogte).
 * Berekent waar de chevrons komen en welke zichtbaar zijn; de platformen tekenen ze enkel.
 * Dezelfde regels als RouteRenderer.swift: om de 0,7 m een chevron, enkel binnen 8 m en vóór je.
 */
class RouteVolger(punten: List<Punt3>) {
    private val p = punten
    private val cumulatief: List<Float>
    val totaal: Float

    /** Chevrons met hun afstand langs de route. */
    val chevrons: List<Chevron>
    private val chevronBoog: List<Float>
    /** Bochten: afstand langs de route + richting. */
    private val bochten: List<Pair<Float, Afslag>>

    init {
        require(p.size >= 2) { "Een route heeft minstens 2 punten nodig." }
        val c = mutableListOf(0f)
        for (i in 1 until p.size) c.add(c[i - 1] + p[i - 1].vlakAfstand(p[i]))
        cumulatief = c
        totaal = c.last()

        val lijst = mutableListOf<Chevron>()
        val bogen = mutableListOf<Float>()
        var boog = 0.5f
        while (boog < totaal - 0.3f) {
            val (pos, dx, dz) = puntOp(boog)
            lijst.add(Chevron(Punt3(pos.x, pos.y + HOOGTE, pos.z), atan2(-dx, -dz)))
            bogen.add(boog)
            boog += TUSSENAFSTAND
        }
        chevrons = lijst
        chevronBoog = bogen

        val b = mutableListOf<Pair<Float, Afslag>>()
        for (i in 1 until p.size - 1) {
            val ax = p[i].x - p[i - 1].x; val az = p[i].z - p[i - 1].z
            val bx = p[i + 1].x - p[i].x; val bz = p[i + 1].z - p[i].z
            val la = sqrt(ax * ax + az * az); val lb = sqrt(bx * bx + bz * bz)
            if (la < 0.01f || lb < 0.01f) continue
            val hoek = acos(((ax * bx + az * bz) / (la * lb)).coerceIn(-1f, 1f))
            if (hoek < BOCHT_DREMPEL) continue
            // Van bovenaf gezien (x rechts, z naar je toe = "naar beneden" op het plan):
            // positief kruisproduct = met de klok mee = rechtsaf.
            val kruis = ax * bz - az * bx
            b.add(cumulatief[i] to if (kruis > 0) Afslag.rechts else Afslag.links)
        }
        bochten = b
    }

    /** Laatste bekende afstand langs de route (voor de zichtbaarheid). */
    private var gebruikerBoog = 0f

    /** Per camerabeeld: waar sta je op de route? */
    fun werkBij(camera: Punt3): Stand {
        var besteAfstand = Float.POSITIVE_INFINITY
        var besteBoog = 0f
        for (i in 0 until p.size - 1) {
            val ax = p[i].x; val az = p[i].z
            val abx = p[i + 1].x - ax; val abz = p[i + 1].z - az
            val l2 = abx * abx + abz * abz
            val t = if (l2 > 0) ((((camera.x - ax) * abx + (camera.z - az) * abz) / l2).coerceIn(0f, 1f)) else 0f
            val qx = ax + abx * t; val qz = az + abz * t
            val d = sqrt((camera.x - qx) * (camera.x - qx) + (camera.z - qz) * (camera.z - qz))
            if (d < besteAfstand) {
                besteAfstand = d
                besteBoog = cumulatief[i] + sqrt(l2) * t
            }
        }
        gebruikerBoog = besteBoog
        zichtGrens = berekenZichtGrens()
        return Stand(max(0f, totaal - besteBoog), besteAfstand, instructie(besteBoog))
    }

    /**
     * Tot hoever langs de route (boog) je in werkelijkheid kan kijken: in een gang tot net om de volgende bocht.
     * Daarachter staan muren; pijlen en bordjes daar zou je "door de muur" zien. Vlak bij de bocht (of net
     * erdoor) schuift de grens door naar de bocht daarna.
     */
    private var zichtGrens = Float.MAX_VALUE

    private fun berekenZichtGrens(): Float {
        val komend = bochten.map { it.first }.filter { it > gebruikerBoog - NA_BOCHT }
        val eerste = komend.firstOrNull() ?: return totaal + 1f
        if (eerste - gebruikerBoog > BIJNA_BOCHT) return eerste + NA_BOCHT
        return (komend.getOrNull(1) ?: return totaal + 1f) + NA_BOCHT
    }

    /** Bordje [j] (zelfde volgorde als [bochtPunten]) tonen? Enkel de bocht(en) die je vanaf hier kan zien. */
    fun bordZichtbaar(j: Int, camera: Punt3): Boolean {
        val boog = bochten[j].first
        return boog > gebruikerBoog - 1f && boog <= zichtGrens && puntOp(boog).first.vlakAfstand(camera) < BORD_AFSTAND
    }

    /** Doel (paal, ring, naam) tonen? Pas als het op het stuk ligt dat je kan zien. */
    fun doelZichtbaar(camera: Punt3): Boolean = totaal <= zichtGrens && p.last().vlakAfstand(camera) < DOEL_AFSTAND

    /** Plaats (op de vloer) en richting van elke bocht, voor de bordjes in AR. */
    val bochtPunten: List<Pair<Punt3, Afslag>> get() = bochten.map { (boog, afslag) -> puntOp(boog).first to afslag }

    /** Afgelegde meters langs dit stuk route (na [werkBij]), voor de grijze lijn op de kaart. */
    val afgelegd: Float get() = gebruikerBoog

    /**
     * Hoek (radialen, positief = rechts) tussen je kijkrichting en de route [VOORUIT_KIJKEN] m voor je.
     * Zo zie je ook als de pijlen buiten beeld liggen naar welke kant je moet draaien. Na [werkBij] oproepen.
     */
    fun draaiNaarRoute(camera: Punt3, vooruitX: Float, vooruitZ: Float): Float {
        val (doel, _, _) = puntOp(kotlin.math.min(gebruikerBoog + VOORUIT_KIJKEN, totaal))
        val dx = doel.x - camera.x; val dz = doel.z - camera.z
        if (dx * dx + dz * dz < 0.25f || vooruitX * vooruitX + vooruitZ * vooruitZ < 1e-4f) return 0f
        // Zelfde afspraak als de bochten: positief kruisproduct = met de klok mee = rechts.
        return atan2(vooruitX * dz - vooruitZ * dx, vooruitX * dx + vooruitZ * dz)
    }

    /**
     * Is chevron [i] zichtbaar vanaf de camera? Binnen [bereik] (hoogstens 8 m) en nog vóór de gebruiker.
     * Verder dan 8 m tonen we nooit: een kleine richtingsfout wordt daar al een halve meter.
     */
    fun zichtbaar(i: Int, camera: Punt3, bereik: Float = ZICHTBARE_AFSTAND): Boolean =
        chevrons[i].positie.vlakAfstand(camera) < kotlin.math.min(bereik, ZICHTBARE_AFSTAND) &&
            chevronBoog[i] > gebruikerBoog - 0.3f && chevronBoog[i] <= zichtGrens

    /** Instructie vanaf een plaats op de route (ook zonder AR bruikbaar, met boog 0). */
    fun instructie(boog: Float): Instructie {
        val i = bochten.indexOfFirst { it.first > boog + 0.5f }
        return if (i >= 0) {
            val (plaats, afslag) = bochten[i]
            val daarna = bochten.getOrNull(i + 1)?.takeIf { it.first - plaats < DAARNA_BINNEN }?.second
            Instructie(afslag, (plaats - boog).toInt().coerceAtLeast(0), daarna)
        } else Instructie(Afslag.rechtdoor, (totaal - boog).toInt().coerceAtLeast(0))
    }

    private fun puntOp(boog: Float): Triple<Punt3, Float, Float> {
        for (i in 0 until p.size - 1) {
            if (boog <= cumulatief[i + 1]) {
                val l = cumulatief[i + 1] - cumulatief[i]
                val t = if (l > 0) (boog - cumulatief[i]) / l else 0f
                val dx = p[i + 1].x - p[i].x; val dz = p[i + 1].z - p[i].z
                return Triple(Punt3(p[i].x + dx * t, p[i].y + (p[i + 1].y - p[i].y) * t, p[i].z + dz * t), dx, dz)
            }
        }
        val n = p.size
        return Triple(p[n - 1], p[n - 1].x - p[n - 2].x, p[n - 1].z - p[n - 2].z)
    }

    companion object {
        const val ZICHTBARE_AFSTAND = 8f
        /** Na een bocht tonen we nog zoveel meter (de pijl die de hoek om wijst). */
        const val NA_BOCHT = 1f
        /** Binnen zoveel meter voor de bocht kijk je al om de hoek: het volgende stuk wordt zichtbaar. */
        const val BIJNA_BOCHT = 3f
        const val BORD_AFSTAND = 20f
        const val DOEL_AFSTAND = 30f
        const val TUSSENAFSTAND = 0.7f
        /** Voor de draaipijl: kijk zoveel meter vooruit langs de route. */
        const val VOORUIT_KIJKEN = 3f
        /** Een tweede bocht binnen zoveel meter na de eerste wordt al samen aangekondigd ("daarna rechtsaf"). */
        const val DAARNA_BINNEN = 12f
        /** Iets boven de vloer zodat de pijlen niet in het vloervlak (of de LiDAR-mesh) flikkeren. */
        const val HOOGTE = 0.04f
        /** Kleinere hoeken (radialen, ±30°) tellen niet als bocht. */
        val BOCHT_DREMPEL = (30 * kotlin.math.PI / 180).toFloat()
    }
}
