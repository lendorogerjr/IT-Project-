package be.ehb.binnennav.model

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * Vereenvoudigde vectorplattegrond (bestand kaart.json, formaat "binnennav-kaart" versie 1).
 * Zelfde coördinaten als gebouw.json: meter, x naar rechts, z naar beneden.
 * Gemaakt uit de officiële PDF met kaart-werk/vectorkaart.swift (zie KAART_OVERDRACHT.md).
 */
@Serializable
class Plattegrond(val formaat: String, val versie: Int, val verdiepingen: List<KaartVerdieping>) {
    fun verdieping(niveau: Int): KaartVerdieping? = verdiepingen.firstOrNull { it.niveau == niveau }
}

@Serializable
class KaartVerdieping(
    val niveau: Int,
    /** Buitenomtrek van de gebouwdelen, elk als x0,z0,x1,z1,... */
    val omtrek: List<List<Float>> = emptyList(),
    val ruimtes: List<KaartRuimte> = emptyList(),
    /** Ingangen (enkel gelijkvloers), elk als [x, z]. */
    val ingangen: List<List<Float>> = emptyList(),
    /** Muurvlakken van het officiële plan (meestal driehoeken), elk als x0,z0,x1,z1,... */
    val muren: List<List<Float>> = emptyList(),
    /** Muurlijnen met hun dikte in meter. */
    val lijnen: List<KaartLijn> = emptyList(),
)

@Serializable
class KaartLijn(val w: Float, val p: List<Float>)

@Serializable
class KaartRuimte(
    /** lokaal, gang, trap, lift of ruimte (toiletten, technische lokalen, terrassen ...). */
    val soort: String,
    val naam: String = "",
    /** Polygoon als x0,z0,x1,z1,... */
    val punten: List<Float>,
    /** Plaats voor de naam (binnen de ruimte). */
    val label: List<Float>,
)

object PlattegrondLader {
    private val json = Json { ignoreUnknownKeys = true }

    fun lees(tekst: String): Plattegrond {
        val p = try {
            json.decodeFromString<Plattegrond>(tekst)
        } catch (e: Exception) {
            throw GebouwFout("Ongeldige kaart: ${e.message}")
        }
        if (p.formaat != "binnennav-kaart") throw GebouwFout("Dit is geen BinnenNav-kaart (formaat „${p.formaat}”).")
        if (p.versie > 1) throw GebouwFout("Deze kaart heeft versie ${p.versie}; deze app kent enkel versie 1.")
        return p
    }
}
