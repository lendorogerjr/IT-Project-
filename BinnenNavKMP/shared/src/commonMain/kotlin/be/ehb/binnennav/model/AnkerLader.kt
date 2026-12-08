package be.ehb.binnennav.model

import be.ehb.binnennav.nav.BeeldAnker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.float
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Leest files/ankers/ankers.json: welke foto's van bordjes de AR moet herkennen.
 * Zie de "uitleg" in dat bestand. Ontbrekende of onleesbare items worden overgeslagen.
 */
object AnkerLader {
    /** Lijst van (knoop, bestand, breedte in meter) uit de JSON-tekst. */
    fun lees(json: String): List<Triple<String, String, Float>> =
        Json.parseToJsonElement(json).jsonObject["ankers"]?.jsonArray.orEmpty().mapNotNull { e ->
            runCatching {
                val o = e.jsonObject
                val breedte = o.getValue("breedte").jsonPrimitive.float
                require(breedte in 0.03f..3f) { "breedte in meter" }
                Triple(o.getValue("knoop").jsonPrimitive.content, o.getValue("bestand").jsonPrimitive.content, breedte)
            }.getOrNull()
        }

    /** Laadt de foto's met [leesBestand] (pad onder files/ankers/) en maakt er [BeeldAnker]s van. */
    suspend fun laad(json: String, graaf: Graaf, leesBestand: suspend (String) -> ByteArray): List<BeeldAnker> =
        lees(json).mapNotNull { (knoop, bestand, breedte) ->
            if (graaf.knopen[knoop] == null) return@mapNotNull null
            runCatching { BeeldAnker(knoop, "$knoop:$bestand", leesBestand(bestand), breedte) }.getOrNull()
        }
}
