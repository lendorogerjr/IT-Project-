package be.ehb.binnennav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import be.ehb.binnennav.model.GebouwLader
import be.ehb.binnennav.nav.ArBediening
import be.ehb.binnennav.nav.NavModel
import be.ehb.binnennav.resources.Res
import be.ehb.binnennav.ui.Hoofdscherm
import be.ehb.binnennav.ui.Laadscherm
import be.ehb.binnennav.ui.Taal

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
)

@Composable
fun App(platform: Platform) {
    var model by remember { mutableStateOf<NavModel?>(null) }
    var fout by remember { mutableStateOf<String?>(null) }
    var taal by remember { mutableStateOf(Taal.van(platform.leesTaal()) ?: Taal.NL) }

    LaunchedEffect(Unit) {
        try {
            val graaf = GebouwLader.lees(Res.readBytes("files/gebouw.json").decodeToString())
            model = NavModel(graaf, platform.ar, platform.lees, platform.bewaar).also {
                // Eerste keer: eerst de taal kiezen (scherm uit het ontwerp).
                if (platform.leesTaal() == null) it.toonTaalKeuze()
            }
        } catch (e: Exception) {
            fout = e.message ?: e.toString()
        }
    }

    val m = model
    if (m == null) {
        Laadscherm(fout)
    } else {
        Hoofdscherm(
            model = m,
            taal = taal,
            camera = platform.camera,
            kiesTaal = {
                taal = it
                platform.bewaarTaal(it.code)
            },
        )
    }
}
