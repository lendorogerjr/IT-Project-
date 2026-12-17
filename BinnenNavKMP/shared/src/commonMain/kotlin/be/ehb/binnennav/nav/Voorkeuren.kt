package be.ehb.binnennav.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import be.ehb.binnennav.model.Gebruiker
import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop

/**
 * Wat op het toestel bewaard blijft: profiel (docent, rolstoel), recente bestemmingen, of de app al
 * ingesteld is, en de draaicorrectie per QR-code.
 */
class Voorkeuren(
    graaf: Graaf,
    private val lees: (String) -> String?,
    private val bewaar: (String, String) -> Unit,
) {
    /** Laatst gekozen bestemmingen (nieuwste eerst). */
    var recent: List<Knoop> by mutableStateOf(
        lees(RECENT_SLEUTEL).orEmpty().split(',').mapNotNull { graaf.knopen[it] }.take(MAX_RECENT)
    )
        private set

    /** Wie de route volgt (docent? rolstoel?), gekozen bij de eerste start. */
    var gebruiker: Gebruiker by mutableStateOf(
        Gebruiker(docent = lees(DOCENT_SLEUTEL) == "1", rolstoel = lees(ROLSTOEL_SLEUTEL) == "1")
    )
        private set

    /** Is de app al eens ingesteld? Zo niet, dan eerst het welkomscherm. */
    val eersteStart: Boolean get() = lees(INGESTELD_SLEUTEL) == null

    /** Welkomscherm afgerond: niet meer tonen bij de volgende start. */
    fun ingesteld() = bewaar(INGESTELD_SLEUTEL, "1")

    fun onthoud(doel: Knoop) {
        recent = (listOf(doel) + recent.filter { it.id != doel.id }).take(MAX_RECENT)
        bewaar(RECENT_SLEUTEL, recent.joinToString(",") { it.id })
    }

    fun wisRecent() {
        recent = emptyList()
        bewaar(RECENT_SLEUTEL, "")
    }

    fun zetGebruiker(g: Gebruiker) {
        gebruiker = g
        bewaar(DOCENT_SLEUTEL, if (g.docent) "1" else "0")
        bewaar(ROLSTOEL_SLEUTEL, if (g.rolstoel) "1" else "0")
    }

    /**
     * Correctie per QR-code in kwarten (0–3 × 90°), als de muurrichting in het plan niet klopt met de werkelijkheid.
     * Eén keer ingesteld op het bevestigscherm, daarna bewaard.
     */
    fun correctie(knoopId: String): Int = lees(CORRECTIE_SLEUTEL + knoopId)?.toIntOrNull() ?: 0

    fun zetCorrectie(knoopId: String, kwarten: Int) = bewaar(CORRECTIE_SLEUTEL + knoopId, kwarten.toString())

    companion object {
        private const val RECENT_SLEUTEL = "recent"
        private const val DOCENT_SLEUTEL = "docent"
        private const val ROLSTOEL_SLEUTEL = "rolstoel"
        private const val INGESTELD_SLEUTEL = "ingesteld"
        private const val CORRECTIE_SLEUTEL = "qrdraai."
        const val MAX_RECENT = 4
    }
}
