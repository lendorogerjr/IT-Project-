package routeberekening.editor

import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Roept de hulpscripts in tools/ aan (voorlopig enkel de PDF-import).
 * Gebruikt .venv/ in de projectmap als die bestaat (aangemaakt door "bash run.sh installeer"), anders python3.
 */
object Python {
    val projectMap: File = File(System.getProperty("routecalculator.map") ?: ".").absoluteFile

    private fun python(): String {
        val kandidaten = listOf(File(projectMap, ".venv/bin/python3"), File(projectMap, ".venv/Scripts/python.exe"))
        return kandidaten.firstOrNull { it.exists() }?.path ?: "python3"
    }

    class Resultaat(val ok: Boolean, val json: Any?, val fout: String)

    /** Voert tools/[script] uit en leest de laatste regel van de uitvoer als JSON. */
    fun voerUit(script: String, vararg argumenten: String, tijdslimietSeconden: Long = 600): Resultaat {
        val pad = File(projectMap, "tools/$script")
        if (!pad.exists()) return Resultaat(false, null, "Script niet gevonden: $pad")
        val proces = try {
            ProcessBuilder(listOf(python(), pad.path) + argumenten).redirectErrorStream(false).start()
        } catch (e: Exception) {
            return Resultaat(false, null, "Python kon niet gestart worden (${e.message}).\nVoer eerst uit: bash run.sh installeer")
        }
        val uit = StringBuilder()
        val lezer = Thread { uit.append(proces.inputStream.bufferedReader().readText()) }.apply { start() }
        val fouten = StringBuilder()
        val foutLezer = Thread { fouten.append(proces.errorStream.bufferedReader().readText()) }.apply { start() }
        if (!proces.waitFor(tijdslimietSeconden, TimeUnit.SECONDS)) {
            proces.destroyForcibly()
            return Resultaat(false, null, "Het script duurde te lang.")
        }
        lezer.join(); foutLezer.join()
        val laatste = uit.lines().lastOrNull { it.isNotBlank() }
        val json = try { laatste?.let { Json.lees(it) } } catch (e: Exception) { null }
        val melding = (json as? Map<*, *>)?.get("fout") as? String
        return when {
            melding != null -> Resultaat(false, null, melding + if ("ontbreekt" in melding) "\nVoer eerst uit: bash run.sh installeer" else "")
            proces.exitValue() != 0 || json == null -> Resultaat(false, null, (fouten.toString() + uit.toString()).trim().takeLast(1500).ifBlank { "Onbekende fout in $script" })
            else -> Resultaat(true, json, "")
        }
    }
}
