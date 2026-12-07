package be.ehb.binnennav

import androidx.compose.ui.viewinterop.UIKitViewController
import androidx.compose.ui.window.ComposeUIViewController
import be.ehb.binnennav.nav.ArBediening
import platform.Foundation.NSUserDefaults
import platform.UIKit.UIApplication
import platform.UIKit.UIUserInterfaceStyle
import platform.UIKit.UIViewController

/** In Swift geïmplementeerd (ARKit + RealityKit): de AR-sessie plus het scherm dat ze toont. */
interface IosAr : ArBediening {
    fun maakViewController(): UIViewController
}

/** Startpunt voor Swift. [ar] is nil als ARKit niet beschikbaar is (bv. in de simulator). */
fun MainViewController(ar: IosAr?): UIViewController = ComposeUIViewController {
    App(
        Platform(
            ar = ar,
            camera = { modifier ->
                if (ar != null) UIKitViewController(factory = { ar.maakViewController() }, modifier = modifier)
            },
            leesTaal = { NSUserDefaults.standardUserDefaults.stringForKey(TAAL_SLEUTEL) },
            bewaarTaal = { NSUserDefaults.standardUserDefaults.setObject(it, TAAL_SLEUTEL) },
            lees = { NSUserDefaults.standardUserDefaults.stringForKey(it) },
            bewaar = { sleutel, waarde -> NSUserDefaults.standardUserDefaults.setObject(waarde, sleutel) },
            // Statusbalk en toetsenbord volgen de gekozen weergave (licht/donker/automatisch).
            zetDonker = { donker ->
                UIApplication.sharedApplication.keyWindow?.overrideUserInterfaceStyle = when (donker) {
                    null -> UIUserInterfaceStyle.UIUserInterfaceStyleUnspecified
                    true -> UIUserInterfaceStyle.UIUserInterfaceStyleDark
                    false -> UIUserInterfaceStyle.UIUserInterfaceStyleLight
                }
            },
        )
    )
}

private const val TAAL_SLEUTEL = "taal"
