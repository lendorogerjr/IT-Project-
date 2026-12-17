package be.ehb.binnennav.nav

import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort

/** Zoekt het lokaal bij de tekst van een deurbordje ("A 912", "A.912", "Lokaal A912"), per verdieping. */
class DeurbordHerkenner(graaf: Graaf) {
    /** Lokalen per verdieping, op hun genormaliseerde naam ("A.912" → "A912"). */
    private val lokalenOpNaam: Map<Int, Map<String, Knoop>> = graaf.knopen.values
        .filter { it.soort == KnoopSoort.lokaal }
        .groupBy { it.verdieping }
        .mapValues { (_, lijst) -> lijst.associateBy { normaliseer(it.naam) }.filterKeys { it.length >= 3 } }

    fun knoopId(tekst: String, verdieping: Int): String? {
        val lokalen = lokalenOpNaam[verdieping] ?: return null
        // Elk woord apart en twee woorden aan elkaar proberen.
        val woorden = tekst.split(' ', '\n', '\t').map { normaliseer(it) }.filter { it.isNotEmpty() }
        val kandidaten = listOf(normaliseer(tekst)) + woorden + woorden.zipWithNext { a, b -> a + b }
        return kandidaten.firstNotNullOfOrNull { lokalen[it] }?.id
    }

    companion object {
        /** "A.912 " → "A912": enkel letters en cijfers, hoofdletters. */
        fun normaliseer(tekst: String): String = tekst.uppercase().filter { it.isLetterOrDigit() }
    }
}
