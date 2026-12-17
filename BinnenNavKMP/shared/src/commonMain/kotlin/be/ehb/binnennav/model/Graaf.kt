package be.ehb.binnennav.model

import kotlin.math.abs
import kotlin.math.hypot

/** Soort punt op de plattegrond (zie FORMAAT.md). */
enum class KnoopSoort { lokaal, gang, trap, lift }

/** Profielnamen zoals in de routecalculator van Simon (ook de namen in "toegang" van gebouw.json). */
enum class Profiel { leerling, leerkracht, rolstoel;
    companion object {
        fun van(naam: String?) = entries.firstOrNull { it.name == naam }
    }
}

/**
 * Wie de route volgt, gekozen bij de eerste start.
 * - Student: trappen, geen lift (op school is de lift voor personeel en rolstoelgebruikers).
 * - Docent: trap en lift.
 * - Rolstoel (student of docent): enkel lift, nooit een trap.
 */
data class Gebruiker(val docent: Boolean = false, val rolstoel: Boolean = false) {
    val profielen: Set<Profiel> = buildSet {
        add(if (docent) Profiel.leerkracht else Profiel.leerling)
        if (rolstoel) add(Profiel.rolstoel)
    }
    val magTrap: Boolean get() = !rolstoel
    val magLift: Boolean get() = docent || rolstoel
}

/**
 * Eén punt van de navigatiegraaf.
 * Coördinaten in meter op het plan: x naar rechts, z naar beneden (bovenaanzicht).
 * [qrNormaal] bestaat enkel als er een QR-code naast deze deur hangt: de richting
 * loodrecht op de muur, van de muur de gang in.
 */
data class Knoop(
    val id: String,
    val naam: String,
    val soort: KnoopSoort,
    val x: Float,
    val z: Float,
    val verdieping: Int,
    val qrNormaal: Vec2? = null,
    /** Wie hier mag komen; null = iedereen. */
    val toegang: Set<Profiel>? = null,
    /** Tijdelijk dicht (werken, afgesloten deur): geen enkele route gaat erdoor. */
    val gesloten: Boolean = false,
) {
    fun mag(gebruiker: Gebruiker): Boolean = !gesloten && (toegang == null || toegang.any { it in gebruiker.profielen })

    val positie: Vec2 get() = Vec2(x, z)
}

/** Een gang tussen twee knopen. Zonder [kost] telt de lengte in meter. */
data class Verbinding(val van: String, val naar: String, val kost: Float? = null)

/** Graaf van het gebouw met A* voor de kortste route. Zelfde regels als de iOS-app en de editor. */
/**
 * Afbeelding van een verdieping. Een punt (x, z) in meter staat op pixel
 * (x / meterPerPixel + oorsprongX, z / meterPerPixel + oorsprongY) van de originele afbeelding.
 */
data class Plan(
    val bestand: String,
    val breedtePx: Int,
    val hoogtePx: Int,
    val meterPerPixel: Float,
    val oorsprongX: Float = 0f,
    val oorsprongY: Float = 0f,
) {
    fun pixelX(x: Float) = x / meterPerPixel + oorsprongX
    fun pixelY(z: Float) = z / meterPerPixel + oorsprongY
}

class Graaf(
    lijst: List<Knoop>,
    verbindingen: List<Verbinding>,
    val gebouwNaam: String = "Gebouw",
    val verdiepingNamen: Map<Int, String> = emptyMap(),
    /** Plattegrond (afbeelding) per verdieping, als het bestand er een opgeeft. */
    val plannen: Map<Int, Plan> = emptyMap(),
) {
    private class Buur(val id: String, val kost: Float)

    val knopen: Map<String, Knoop> = lijst.associateBy { it.id }
    private val buren: Map<String, List<Buur>>

    init {
        val b = HashMap<String, MutableList<Buur>>()
        for (v in verbindingen) {
            val ka = knopen[v.van] ?: continue
            val kb = knopen[v.naar] ?: continue
            val kost = v.kost ?: afstand(ka, kb)
            b.getOrPut(v.van) { mutableListOf() }.add(Buur(v.naar, kost))
            b.getOrPut(v.naar) { mutableListOf() }.add(Buur(v.van, kost))
        }
        buren = b
    }

    fun naam(verdieping: Int): String = verdiepingNamen[verdieping] ?: "Verdieping $verdieping"

    /**
     * Kortste route met A*. De heuristiek (rechte lijn op de verdieping van het doel, 0 elders)
     * overschat nooit, dus de route is optimaal.
     * Trappen en liften volgen de [gebruiker] (zie [Gebruiker]); [zonderTrappen] verbiedt trappen extra.
     * Knopen waar de gebruiker niet mag komen of die gesloten zijn, worden overgeslagen (het startpunt niet: daar sta je al).
     * Zonder gebruiker: iedereen, trap en lift toegelaten (zoals vroeger).
     */
    fun kortsteRoute(startId: String, doelId: String, zonderTrappen: Boolean = false, gebruiker: Gebruiker? = null): List<Knoop>? {
        val geenTrap = zonderTrappen || gebruiker?.magTrap == false
        val geenLift = gebruiker?.magLift == false
        val start = knopen[startId] ?: return null
        val doel = knopen[doelId] ?: return null
        if (startId == doelId) return listOf(start)

        fun h(id: String): Float {
            val k = knopen[id] ?: return Float.POSITIVE_INFINITY
            return if (k.verdieping == doel.verdieping) k.positie.afstand(doel.positie) else 0f
        }

        val open = hashSetOf(startId)
        val komtVan = HashMap<String, String>()
        val g = hashMapOf(startId to 0f)
        val f = hashMapOf(startId to h(startId))

        while (open.isNotEmpty()) {
            // ponytail: lineaire zoektocht naar het minimum; ok voor ~3500 knopen, binaire heap als het traag wordt.
            val huidig = open.minBy { f[it] ?: Float.POSITIVE_INFINITY }
            if (huidig == doelId) {
                val pad = mutableListOf(huidig)
                var stap = huidig
                while (true) {
                    stap = komtVan[stap] ?: break
                    pad.add(stap)
                }
                return pad.asReversed().mapNotNull { knopen[it] }
            }
            open.remove(huidig)
            val gHuidig = g[huidig] ?: Float.POSITIVE_INFINITY
            for (buur in buren[huidig].orEmpty()) {
                val k = knopen[buur.id] ?: continue
                // Gesloten = voor niemand, ook zonder gebruiker.
                if (k.gesloten) continue
                if (geenTrap && k.soort == KnoopSoort.trap) continue
                if (geenLift && k.soort == KnoopSoort.lift) continue
                if (gebruiker != null && !k.mag(gebruiker)) continue
                val nieuweG = gHuidig + buur.kost
                if (nieuweG < (g[buur.id] ?: Float.POSITIVE_INFINITY)) {
                    komtVan[buur.id] = huidig
                    g[buur.id] = nieuweG
                    f[buur.id] = nieuweG + h(buur.id)
                    open.add(buur.id)
                }
            }
        }
        return null
    }

    /** Lengte van een route in meter (trap of lift telt als 0 m). */
    fun lengte(route: List<Knoop>): Float =
        route.zipWithNext().sumOf { (a, b) ->
            if (a.verdieping == b.verdieping) a.positie.afstand(b.positie).toDouble() else 0.0
        }.toFloat()

    /** Alle lokalen, "natuurlijk" gesorteerd (B2 voor B10). */
    val lokalen: List<Knoop> by lazy {
        knopen.values.filter { it.soort == KnoopSoort.lokaal }.sortedWith(natuurlijk)
    }

    /** Alle knopen met een QR-code (mogelijke startpunten). */
    val qrKnopen: List<Knoop> by lazy {
        knopen.values.filter { it.qrNormaal != null }.sortedWith(natuurlijk)
    }

    /** "b 4", "B4" en "b.4" geven hetzelfde. */
    fun zoekLokalen(tekst: String): List<Knoop> {
        val sleutel = normaliseer(tekst)
        if (sleutel.isEmpty()) return lokalen
        // Beste eerst: exact ("a101"), dan het nummer zonder gebouwletter ("101" → A101, B101), dan begint ermee, dan de rest.
        fun rang(k: Knoop): Int {
            val n = normaliseer(k.naam)
            return when {
                n == sleutel -> 0
                n.trimStart { it.isLetter() } == sleutel -> 1
                n.startsWith(sleutel) || n.trimStart { it.isLetter() }.startsWith(sleutel) -> 2
                else -> 3
            }
        }
        return lokalen.filter { normaliseer(it.naam).contains(sleutel) || normaliseer(it.id).contains(sleutel) }.sortedBy(::rang)
    }

    companion object {
        /** Kost (in "meter") om één verdieping te wisselen als het bestand niets opgeeft. */
        const val KOST_PER_VERDIEPING = 10f

        fun afstand(a: Knoop, b: Knoop): Float =
            if (a.verdieping != b.verdieping) abs(a.verdieping - b.verdieping) * KOST_PER_VERDIEPING
            else a.positie.afstand(b.positie)

        fun normaliseer(tekst: String) = tekst.lowercase().filter { it.isLetterOrDigit() }

        /** Vergelijkt namen zoals Finder: cijferreeksen als getal. */
        val natuurlijk = Comparator<Knoop> { a, b -> natuurlijkeVergelijking(a.naam, b.naam) }

        fun natuurlijkeVergelijking(a: String, b: String): Int {
            val regex = Regex("\\d+|\\D+")
            val da = regex.findAll(a.lowercase()).map { it.value }.toList()
            val db = regex.findAll(b.lowercase()).map { it.value }.toList()
            for (i in 0 until minOf(da.size, db.size)) {
                val x = da[i]; val y = db[i]
                val c = if (x[0].isDigit() && y[0].isDigit()) {
                    x.getalVergelijk(y)
                } else x.compareTo(y)
                if (c != 0) return c
            }
            return da.size - db.size
        }

        private fun String.getalVergelijk(o: String): Int {
            val a = trimStart('0'); val b = o.trimStart('0')
            return if (a.length != b.length) a.length - b.length else a.compareTo(b)
        }
    }
}

/** Klein 2D-vectortje (plan: x, z). */
data class Vec2(val x: Float, val z: Float) {
    operator fun minus(o: Vec2) = Vec2(x - o.x, z - o.z)
    operator fun plus(o: Vec2) = Vec2(x + o.x, z + o.z)
    operator fun times(s: Float) = Vec2(x * s, z * s)
    val lengte: Float get() = hypot(x, z)
    fun afstand(o: Vec2) = (this - o).lengte
    fun genormaliseerd() = Vec2(x / lengte, z / lengte)
    infix fun dot(o: Vec2) = x * o.x + z * o.z
}
