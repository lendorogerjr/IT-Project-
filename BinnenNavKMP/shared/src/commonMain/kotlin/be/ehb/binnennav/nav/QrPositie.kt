package be.ehb.binnennav.nav

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sqrt

/** Uitkomst van één QR-meting in 3D (zie [QrPositie.bepaal]). */
sealed interface QrMeting {
    /** Bruikbaar: plaats van de code en horizontale richting van de muur de gang in. */
    data class Muur(val positie: Punt3, val normaal: Punt3) : QrMeting
    /** De code ligt plat (tafel, vloer, liggend scherm): muurrichting onbekend, niet uitlijnen. */
    data object Plat : QrMeting
    /** Geen 3D-plaats gevonden, of verder dan [QrPositie.MAX_AFSTAND]. */
    data object TeVer : QrMeting
    /** Camera recht boven of onder de code: geen horizontale richting te bepalen. */
    data object Onbruikbaar : QrMeting
}

/**
 * Van een QR-code in het camerabeeld (al omgezet naar 3D-punten door ARKit of ARCore) naar
 * plaats + muurrichting. Gedeeld, zodat Android en iPhone precies hetzelfde beslissen
 * en de wiskunde zonder toestel getest kan worden.
 */
object QrPositie {
    /** Verder dan dit (meter) is de 3D-plaats te onnauwkeurig. */
    const val MAX_AFSTAND = 3f
    /** Normaal met meer dan dit aandeel verticaal (|y| > 0,7 ≈ minder dan 45° van horizontaal) = code ligt plat. */
    const val PLAT_GRENS = 0.7f
    /** Wijkt de richting uit de 4 hoeken meer dan 50° af van "naar de camera", dan is het ruis (glanzend papier). */
    private val MAX_AFWIJKING = cos(50.0 * kotlin.math.PI / 180.0).toFloat()

    /**
     * @param camera plaats van de camera
     * @param midden 3D-punt in het midden van de code (null = geen treffer)
     * @param hoeken 3D-punten van de 4 hoeken in volgorde linksboven, rechtsboven, rechtsonder, linksonder
     *   (zoals ML Kit en Vision ze geven); minder dan 4 = enkel de ruwe schatting
     * @param middenOpLiggendVlak het midden raakt enkel een horizontaal vlak (tafel, vloer)
     */
    fun bepaal(camera: Punt3, midden: Punt3?, hoeken: List<Punt3>, middenOpLiggendVlak: Boolean = false): QrMeting {
        if (middenOpLiggendVlak) return QrMeting.Plat
        if (midden == null || (midden - camera).lengte > MAX_AFSTAND) return QrMeting.TeVer
        // Ruwe schatting: van de muur naar de camera.
        var nx = camera.x - midden.x
        var nz = camera.z - midden.z
        val l = sqrt(nx * nx + nz * nz)
        if (l < 0.05f) return QrMeting.Onbruikbaar
        nx /= l; nz /= l
        // Nauwkeuriger: het vlak door de 4 hoeken (werkt ook als je schuin voor de code staat).
        if (hoeken.size == 4) {
            val d1 = hoeken[2] - hoeken[0]
            val d2 = hoeken[3] - hoeken[1]
            var vx = d1.y * d2.z - d1.z * d2.y
            val vy = d1.z * d2.x - d1.x * d2.z
            var vz = d1.x * d2.y - d1.y * d2.x
            val totaal = sqrt(vx * vx + vy * vy + vz * vz)
            if (totaal > 1e-6f && abs(vy) / totaal > PLAT_GRENS) return QrMeting.Plat
            val vl = sqrt(vx * vx + vz * vz)
            if (vl > 1e-6f) {
                vx /= vl; vz /= vl
                if (vx * nx + vz * nz < 0) { vx = -vx; vz = -vz }
                if (vx * nx + vz * nz > MAX_AFWIJKING) { nx = vx; nz = vz }
            }
        }
        return QrMeting.Muur(midden, Punt3(nx, 0f, nz))
    }
}
