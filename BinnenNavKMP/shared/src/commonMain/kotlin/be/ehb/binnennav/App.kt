package be.ehb.binnennav

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import be.ehb.binnennav.model.AnkerLader
import be.ehb.binnennav.model.GebouwLader
import be.ehb.binnennav.nav.ArBediening
import be.ehb.binnennav.nav.NavModel
import be.ehb.binnennav.resources.Res
import be.ehb.binnennav.ui.Hoofdscherm
import be.ehb.binnennav.ui.Laadscherm
import be.ehb.binnennav.ui.DonkerPalet
import be.ehb.binnennav.ui.LichtPalet
import be.ehb.binnennav.ui.LocalPalet
import be.ehb.binnennav.ui.Taal
import be.ehb.binnennav.ui.Weergave

/**
 * Wat elk platform aan de gedeelde app geeft.
 * @param ar de AR-sessie, of null als AR niet kan (simulator, toestel zonder ARCore).
 * @param camera tekent het camerabeeld met de 3D-pijlen (leeg zonder AR).
 */
class Platform(
    val ar: ArBediening?,
    val camera: @Composable (Modifier) -> Unit,
    val leesTaal: () -> String?,
    val bewaarTaal: (String) -> Unit,
    /** Kleine instellingen bewaren tussen twee keer openen (bv. recente bestemmingen). */
    val lees: (sleutel: String) -> String? = { null },
    val bewaar: (sleutel: String, waarde: String) -> Unit = { _, _ -> },
    /** Statusbalk/systeembalken aanpassen: true = donker, false = licht, null = zoals het toestel. */
    val zetDonker: (Boolean?) -> Unit = {},
)

@Composable
fun App(platform: Platform) {
    var model by remember { mutableStateOf<NavModel?>(null) }
    var fout by remember { mutableStateOf<String?>(null) }
    var taal by remember { mutableStateOf(Taal.van(platform.leesTaal()) ?: Taal.NL) }
    var weergave by remember { mutableStateOf(Weergave.van(platform.lees(WEERGAVE_SLEUTEL)) ?: Weergave.systeem) }
    val donker = when (weergave) {
        Weergave.systeem -> isSystemInDarkTheme()
        Weergave.licht -> false
        Weergave.donker -> true
    }
    LaunchedEffect(weergave) {
        platform.zetDonker(when (weergave) { Weergave.systeem -> null; Weergave.licht -> false; Weergave.donker -> true })
    }

    LaunchedEffect(Unit) {
        try {
            val graaf = GebouwLader.lees(Res.readBytes("files/gebouw.json").decodeToString())
            model = NavModel(graaf, platform.ar, platform.lees, platform.bewaar).also {
                // Eerste keer: eerst de taal, dan het profiel (zoals in Figma, schermen 13 en 14).
                if (it.eersteStart) it.toonTaalKiezen()
            }
            // Foto's van bordjes als extra AR-ankers (optioneel; zonder bestand of foto's gewoon niets).
            platform.ar?.let { ar ->
                runCatching {
                    val ankers = AnkerLader.laad(Res.readBytes("files/ankers/ankers.json").decodeToString(), graaf) {
                        Res.readBytes("files/ankers/$it")
                    }
                    if (ankers.isNotEmpty()) ar.zetBeeldAnkers(ankers)
                }
            }
        } catch (e: Exception) {
            fout = e.message ?: e.toString()
        }
    }

    CompositionLocalProvider(LocalPalet provides if (donker) DonkerPalet else LichtPalet) {
        Inhoud(model, fout, taal, weergave, platform,
            kiesTaal = { taal = it; platform.bewaarTaal(it.code) },
            kiesWeergave = { weergave = it; platform.bewaar(WEERGAVE_SLEUTEL, it.name) },
        )
    }
}

private const val WEERGAVE_SLEUTEL = "weergave"

@Composable
private fun Inhoud(
    m: NavModel?, fout: String?, taal: Taal, weergave: Weergave, platform: Platform,
    kiesTaal: (Taal) -> Unit, kiesWeergave: (Weergave) -> Unit,
) {
    if (m == null) {
        Laadscherm(fout)
    } else {
        Hoofdscherm(
            model = m, taal = taal, weergave = weergave, camera = platform.camera,
            kiesTaal = kiesTaal, kiesWeergave = kiesWeergave,
        )
    }
}
