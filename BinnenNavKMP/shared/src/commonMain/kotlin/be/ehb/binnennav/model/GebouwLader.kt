package be.ehb.binnennav.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Het JSON-bestand van een gebouw, formaat "binnennav-graaf" versie 1 (zie FORMAAT.md). */
@Serializable
private class GebouwBestand(
    val formaat: String,
    val versie: Int,
    val gebouw: GebouwInfo,
    val verdiepingen: List<VerdiepingData> = emptyList(),
    val knopen: List<KnoopData>,
    val verbindingen: List<VerbindingData>,
) {
    @Serializable class GebouwInfo(val id: String, val naam: String)
    @Serializable class VerdiepingData(val niveau: Int, val naam: String, val plan: PlanData? = null)
    @Serializable class PlanData(
        val bestand: String, val breedtePx: Int, val hoogtePx: Int,
        val meterPerPixel: Float, val oorsprongPx: List<Float> = listOf(0f, 0f),
    )
    @Serializable class QRData(val code: String? = null, val normaal: List<Float>)
    @Serializable class KnoopData(
        val id: String, val naam: String, val soort: KnoopSoort,
        val verdieping: Int, val x: Float, val z: Float, val qr: QRData? = null,
        /** Optioneel: enkel deze profielen ("leerling", "leerkracht", "rolstoel"). Ontbreekt = iedereen. */
        val toegang: List<String>? = null,
        val gesloten: Boolean = false,
    )
    @Serializable class VerbindingData(val van: String, val naar: String, val kost: Float? = null)
}

class GebouwFout(boodschap: String) : Exception(boodschap)

/** JSON → Graaf, met controles zodat een fout in het bestand geen crash geeft. */
object GebouwLader {
    const val FORMAAT = "binnennav-graaf"
    const val VERSIE = 1

    // Onbekende velden negeren: een optioneel veld toevoegen blijft versie 1.
    private val json = Json { ignoreUnknownKeys = true }

    fun lees(tekst: String): Graaf {
        val bestand = try {
            json.decodeFromString<GebouwBestand>(tekst)
        } catch (e: SerializationException) {
            throw GebouwFout("Ongeldige plattegrond: ${e.message}")
        } catch (e: IllegalArgumentException) {
            throw GebouwFout("Ongeldige plattegrond: ${e.message}")
        }
        if (bestand.formaat != FORMAAT) throw GebouwFout("Dit is geen BinnenNav-plattegrond (formaat „${bestand.formaat}”).")
        if (bestand.versie > VERSIE) throw GebouwFout("Dit bestand heeft versie ${bestand.versie}; deze app kent enkel versie $VERSIE.")

        val ids = HashSet<String>()
        val knopen = bestand.knopen.map { k ->
            if (!ids.add(k.id)) throw GebouwFout("Id „${k.id}” komt twee keer voor.")
            val normaal = k.qr?.let { qr ->
                if (qr.normaal.size != 2) throw GebouwFout("QR-richting van ${k.id} moet 2 getallen hebben.")
                val n = Vec2(qr.normaal[0], qr.normaal[1])
                if (n.lengte < 0.001f) throw GebouwFout("QR-richting van ${k.id} is nul.")
                n.genormaliseerd()
            }
            // Onbekende profielnamen negeren we (een nieuwer bestand mag profielen toevoegen).
            val toegang = k.toegang?.mapNotNull { Profiel.van(it) }?.toSet()
            Knoop(k.id, k.naam, k.soort, k.x, k.z, k.verdieping, normaal, toegang, k.gesloten)
        }
        if (knopen.isEmpty()) throw GebouwFout("Er staan geen punten in de plattegrond.")
        val verbindingen = bestand.verbindingen.map { v ->
            if (v.van !in ids || v.naar !in ids) throw GebouwFout("Verbinding ${v.van}–${v.naar} verwijst naar een onbekend punt.")
            Verbinding(v.van, v.naar, v.kost)
        }
        return Graaf(
            knopen, verbindingen,
            gebouwNaam = bestand.gebouw.naam.ifEmpty { bestand.gebouw.id },
            verdiepingNamen = bestand.verdiepingen.associate { it.niveau to it.naam },
            plannen = bestand.verdiepingen.mapNotNull { v ->
                val p = v.plan?.takeIf { it.meterPerPixel > 0f && it.breedtePx > 0 && it.hoogtePx > 0 } ?: return@mapNotNull null
                v.niveau to Plan(p.bestand, p.breedtePx, p.hoogtePx, p.meterPerPixel, p.oorsprongPx.getOrElse(0) { 0f }, p.oorsprongPx.getOrElse(1) { 0f })
            }.toMap(),
        )
    }
}

/**
 * Samenvatting van een route voor het overzichtsscherm (zelfde regels als iOS en FORMAAT.md):
 * afstand = som van de stukken op dezelfde verdieping, tijd = afstand / 1,3 m/s + 30 s per verdieping.
 */
class RouteOverzicht(val route: List<Knoop>, graaf: Graaf) {
    class Deel(val verdieping: Int, val knopen: List<Knoop>, val meter: Float)

    val delen: List<Deel>
    val meter: Float = graaf.lengte(route)
    val verdiepingWissels: Int = route.zipWithNext().sumOf { (a, b) -> kotlin.math.abs(a.verdieping - b.verdieping) }
    val seconden: Int

    init {
        val lijst = mutableListOf<Deel>()
        var huidig = mutableListOf<Knoop>()
        for (k in route) {
            val laatste = huidig.lastOrNull()
            if (laatste != null && laatste.verdieping != k.verdieping) {
                lijst.add(Deel(laatste.verdieping, huidig, graaf.lengte(huidig)))
                huidig = mutableListOf()
            }
            huidig.add(k)
        }
        huidig.lastOrNull()?.let { lijst.add(Deel(it.verdieping, huidig, graaf.lengte(huidig))) }
        delen = lijst
        seconden = kotlin.math.round(meter / LOOPSNELHEID + verdiepingWissels * SECONDEN_PER_VERDIEPING).toInt()
    }

    val gebruiktTrap: Boolean get() = route.any { it.soort == KnoopSoort.trap }
    val gebruiktLift: Boolean get() = route.any { it.soort == KnoopSoort.lift }

    /** Minuten naar boven afgerond; 0 betekent "minder dan een minuut". */
    val minuten: Int get() = if (seconden < 60) 0 else (seconden + 59) / 60

    companion object {
        const val LOOPSNELHEID = 1.3f
        const val SECONDEN_PER_VERDIEPING = 30f
    }
}
