package be.ehb.binnennav.nav

import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.Vec2
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Punt of richting in de AR-wereld (meter). Y wijst omhoog, zowel bij ARKit als bij ARCore,
 * en beide zijn rechtshandig: dezelfde wiskunde werkt op de twee platformen.
 */
data class Punt3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Punt3) = Punt3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Punt3) = Punt3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Punt3(x * s, y * s, z * s)
    val lengte: Float get() = sqrt(x * x + y * y + z * z)
    /** Afstand enkel horizontaal (x/z). */
    fun vlakAfstand(o: Punt3) = hypot(x - o.x, z - o.z)
}

/**
 * Een chevron op de vloer. Het 3D-model wijst langs zijn lokale -z-as;
 * de renderer draait het [hoek] radialen rond de y-as (rechtshandig).
 */
data class Chevron(val positie: Punt3, val hoek: Float)

/** Een gemeten startpunt: welke QR-code, waar hij hangt en de richting van de muur de gang in. */
data class StartpuntMeting(val knoopId: String, val positie: Punt3, val normaal: Punt3)

/**
 * Zet punten van het plan (meter, x/z) om naar de AR-wereld.
 * Na een QR-scan kennen we in beide stelsels dezelfde twee dingen: de plaats van de code en
 * de richting van de muur. Eén draaiing rond de verticale as + één verschuiving volstaat.
 */
class PlanUitlijning private constructor(
    /** Draaiing plan → wereld rond de verticale as (radialen). */
    val hoek: Float,
    private val planAnker: Vec2,
    private val wereldAnker: Punt3,
    val vloerHoogte: Float,
) {
    constructor(knoop: Knoop, meting: StartpuntMeting, vloerHoogte: Float) : this(
        hoekVan(meting.normaal.x, meting.normaal.z) -
            requireNotNull(knoop.qrNormaal) { "Knoop ${knoop.id} heeft geen QR-richting." }.let { hoekVan(it.x, it.z) },
        knoop.positie,
        Punt3(meting.positie.x, vloerHoogte, meting.positie.z),
        vloerHoogte,
    )

    /** Zelfde uitlijning op een andere vloerhoogte (echte vloer gevonden, of na een trap: de plannen liggen op elkaar). */
    fun metVloer(vloer: Float) = PlanUitlijning(hoek, planAnker, Punt3(wereldAnker.x, vloer, wereldAnker.z), vloer)

    /**
     * Richting bijsturen (drift van de AR-kompas): na de correctie wordt de gelopen richting [gelopen]
     * op het plan gelijk aan [gang]. Draait rond [spil] (de camera), zodat je plaats op het plan niet verspringt.
     */
    fun bijgestuurd(gelopen: Vec2, gang: Vec2, spil: Punt3): PlanUitlijning {
        val nieuweHoek = hoek + hoekVan(gelopen.x, gelopen.z) - hoekVan(gang.x, gang.z)
        return PlanUitlijning(nieuweHoek, planPunt(spil), Punt3(spil.x, vloerHoogte, spil.z), vloerHoogte)
    }

    /** Richting bijsturen met [delta] radialen, rond [spil] (je plaats op het plan blijft dezelfde). */
    fun gedraaid(delta: Float, spil: Punt3): PlanUitlijning =
        PlanUitlijning(hoek + delta, planPunt(spil), Punt3(spil.x, vloerHoogte, spil.z), vloerHoogte)

    /** Alles op het plan [delta] meter verschuiven (bv. je stip terug naar het midden van de gang). */
    fun verschoven(delta: Vec2): PlanUitlijning = PlanUitlijning(hoek, planAnker + delta, wereldAnker, vloerHoogte)

    /**
     * Een deel van de weg naar een andere uitlijning [doel] (bv. uit een deurbordje): [hoekDeel] van het
     * hoekverschil en [plaatsDeel] van het verschil in plaats bij [spil]. 1 en 1 = helemaal [doel].
     * Zo vertrouwen we een minder zekere meting maar half, en verspringen de pijlen niet.
     */
    fun deelsNaar(doel: PlanUitlijning, spil: Punt3, hoekDeel: Float, plaatsDeel: Float): PlanUitlijning {
        val nu = planPunt(spil)
        val daar = doel.planPunt(spil)
        return PlanUitlijning(
            hoek + hoekVerschil(doel.hoek, hoek) * hoekDeel,
            nu + (daar - nu) * plaatsDeel,
            Punt3(spil.x, vloerHoogte, spil.z),
            vloerHoogte,
        )
    }

    /** Plan → wereld, op [hoogte] boven de vloer. */
    fun wereldPunt(plan: Vec2, hoogte: Float = 0f): Punt3 {
        val dx = plan.x - planAnker.x
        val dz = plan.z - planAnker.z
        val c = cos(hoek); val s = sin(hoek)
        // Draaiing rond +y: x' = x·cos + z·sin, z' = −x·sin + z·cos
        return Punt3(wereldAnker.x + dx * c + dz * s, vloerHoogte + hoogte, wereldAnker.z - dx * s + dz * c)
    }

    /** Wereld → plan (omgekeerde van [wereldPunt]): waar sta ik op de kaart? */
    fun planPunt(w: Punt3): Vec2 = Vec2(wereldAnker.x, wereldAnker.z).let { a ->
        planAnker + planRichting(w.x - a.x, w.z - a.z)
    }

    /** Een richting in de wereld (bv. waar de camera naartoe kijkt) → richting op het plan. */
    fun planRichting(x: Float, z: Float): Vec2 {
        val c = cos(hoek); val s = sin(hoek)
        return Vec2(x * c - z * s, x * s + z * c)
    }

    companion object {
        /** Hoek van een horizontale richting, in dezelfde draaizin als de draaiing hierboven. */
        fun hoekVan(x: Float, z: Float): Float = atan2(-z, x)

        /** a − b, teruggebracht tot −π…π. */
        fun hoekVerschil(a: Float, b: Float): Float {
            var d = a - b
            val pi = kotlin.math.PI.toFloat()
            while (d > pi) d -= 2 * pi
            while (d < -pi) d += 2 * pi
            return d
        }
    }
}

/**
 * Stabiliseert QR-metingen: pas na [nodig] opeenvolgende metingen van dezelfde code
 * geven we een gemiddeld startpunt door (één beeld is te onrustig).
 */
class QrStabilisator(private val nodig: Int = 4) {
    private val reeks = mutableListOf<StartpuntMeting>()

    /** Geeft het gemiddelde terug zodra er genoeg metingen zijn, anders null. */
    fun voegToe(m: StartpuntMeting): StartpuntMeting? {
        if (reeks.firstOrNull()?.knoopId != m.knoopId) reeks.clear()
        reeks.add(m)
        if (reeks.size < nodig) return null
        val n = reeks.size.toFloat()
        val pos = reeks.fold(Punt3(0f, 0f, 0f)) { a, b -> a + b.positie } * (1f / n)
        val som = reeks.fold(Punt3(0f, 0f, 0f)) { a, b -> a + b.normaal }
        reeks.clear()
        if (som.lengte < 1e-3f) return null
        return StartpuntMeting(m.knoopId, pos, som * (1f / som.lengte))
    }

    val aantal: Int get() = reeks.size

    fun wis() = reeks.clear()
}

/** Inhoud van een BinnenNav-QR-code: "BINNENNAV:<knoop-id>", bv. "BINNENNAV:A204". */
object QrInhoud {
    const val VOORVOEGSEL = "BINNENNAV:"

    fun knoopId(tekst: String): String? {
        val t = tekst.trim()
        if (!t.uppercase().startsWith(VOORVOEGSEL)) return null
        return t.substring(VOORVOEGSEL.length).trim().ifEmpty { null }
    }
}
