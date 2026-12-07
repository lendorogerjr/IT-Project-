package be.ehb.binnennav

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.edit

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            // Na "toestaan" komt onResume opnieuw en start ArCoreScherm de sessie.
            requestPermissions(arrayOf(Manifest.permission.CAMERA), 0)
        }
        // ponytail: enkel "ondersteund" als ARCore het meteen weet; anders zonder AR (handmatige startkeuze).
        val ar = if (ArCoreScherm.ondersteund(this)) ArCoreScherm(this).also { lifecycle.addObserver(it) } else null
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
