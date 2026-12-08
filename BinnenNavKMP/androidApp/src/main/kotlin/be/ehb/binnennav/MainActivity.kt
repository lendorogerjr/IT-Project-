package be.ehb.binnennav

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit
import com.google.ar.core.ArCoreApk

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            // Na "toestaan" komt onResume opnieuw en start ArCoreScherm de sessie.
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 0)
        }
        // ARCore weet bij de eerste start soms nog niet of het toestel AR kan (UNKNOWN_CHECKING):
        // even wachten in plaats van meteen zonder AR te starten.
        wachtOpArCore { metAr -> start(metAr) }
    }

    /** Vraagt tot 3 s lang om de 0,2 s of ARCore het al weet; daarna ja (ook "nog te installeren") of nee. */
    private fun wachtOpArCore(poging: Int = 0, klaar: (Boolean) -> Unit) {
        if (isFinishing || isDestroyed) return
        val beschikbaar = ArCoreApk.getInstance().checkAvailability(this)
        if (beschikbaar.isTransient && poging < 15) {
            Handler(Looper.getMainLooper()).postDelayed({ wachtOpArCore(poging + 1, klaar) }, 200)
            return
        }
        klaar(beschikbaar.isSupported)
    }

    private var ar: ArCoreScherm? = null

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        // Camera geweigerd: zonder AR verder (startpunt zelf kiezen), in plaats van een zwart scherm.
        if (grantResults.firstOrNull() == PackageManager.PERMISSION_DENIED) {
            geenCamera = true
            ar?.nietBeschikbaar()
        }
    }
    private var geenCamera = false

    private fun start(metAr: Boolean) {
        if (isFinishing || isDestroyed) return
        // Zonder ARCore (te oud of niet-ondersteund toestel): de app werkt met de handmatige startkeuze en de kaart.
        val ar = if (metAr) ArCoreScherm(this).also {
            lifecycle.addObserver(it)
            if (geenCamera) it.nietBeschikbaar()
        } else null
        this.ar = ar
        val voorkeuren = getSharedPreferences("binnennav", Context.MODE_PRIVATE)
        val platform = Platform(
            ar = ar,
            camera = { modifier -> if (ar != null) AndroidView(factory = { ar.view }, modifier = modifier) },
            leesTaal = { voorkeuren.getString("taal", null) },
            bewaarTaal = { voorkeuren.edit { putString("taal", it) } },
            lees = { voorkeuren.getString(it, null) },
            bewaar = { sleutel, waarde -> voorkeuren.edit { putString(sleutel, waarde) } },
            // Iconen in de status- en navigatiebalk volgen de gekozen weergave.
            zetDonker = { donker ->
                val t = android.graphics.Color.TRANSPARENT
                val stijl = when (donker) {
                    null -> SystemBarStyle.auto(t, t)
                    true -> SystemBarStyle.dark(t)
                    false -> SystemBarStyle.light(t, t)
                }
                enableEdgeToEdge(statusBarStyle = stijl, navigationBarStyle = stijl)
            },
        )
        setContent { App(platform) }
    }
}
