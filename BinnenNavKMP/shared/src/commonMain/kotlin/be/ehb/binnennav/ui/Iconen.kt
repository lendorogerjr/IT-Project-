package be.ehb.binnennav.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp
import be.ehb.binnennav.nav.Afslag

/**
 * Eigen lijn-iconen (24×24, lijndikte 2), zodat Android en iPhone exact hetzelfde tonen.
 * Emoji (🗺 🪜 🛗 🧭) zien er op elk toestel anders uit en volgen de kleur van het thema niet.
 * De kleur komt van Icon(tint = …): de lijnen zelf zijn zwart.
 */
object Iconen {
    val Links = lijnIcoon("links", "M16,20 V11 A2,2 0 0 0 14,9 H5", "M9,5 L5,9 L9,13")
    val Rechts = lijnIcoon("rechts", "M8,20 V11 A2,2 0 0 1 10,9 H19", "M15,5 L19,9 L15,13")
    val Rechtdoor = lijnIcoon("rechtdoor", "M12,21 V4", "M7,9 L12,4 L17,9")
    val Kaart = lijnIcoon("kaart", "M9,4 L3,6 V20 L9,18 L15,20 L21,18 V4 L15,6 Z", "M9,4 V18", "M15,6 V20")
    val Trap = lijnIcoon("trap", "M3,20 H8 V15 H13 V10 H18 V5 H21")
    val Lift = lijnIcoon(
        "lift",
        "M6,3 H18 A2,2 0 0 1 20,5 V19 A2,2 0 0 1 18,21 H6 A2,2 0 0 1 4,19 V5 A2,2 0 0 1 6,3 Z",
        "M9,10 L12,7 L15,10", "M9,14 L12,17 L15,14",
    )
    val Hulp = lijnIcoon(
        "hulp",
        "M3,12 A9,9 0 1 0 21,12 A9,9 0 1 0 3,12",
        "M9.5,9.5 A2.5,2.5 0 1 1 13,11.8 C12.4,12.1 12,12.7 12,13.4 V14",
        "M12,17.5 V17.6",
    )
    val Wereld = lijnIcoon(
        "wereld",
        "M3,12 A9,9 0 1 0 21,12 A9,9 0 1 0 3,12",
        "M3,12 H21",
        "M12,3 C14.5,5.5 15.5,8.5 15.5,12 C15.5,15.5 14.5,18.5 12,21 C9.5,18.5 8.5,15.5 8.5,12 C8.5,8.5 9.5,5.5 12,3",
    )
    val Deur = lijnIcoon("deur", "M6,21 V4 A1,1 0 0 1 7,3 H17 A1,1 0 0 1 18,4 V21", "M3,21 H21", "M14,12 V12.1")
    val Klok = lijnIcoon("klok", "M3,12 A9,9 0 1 0 21,12 A9,9 0 1 0 3,12", "M12,7 V12 L15,14")
    val Rolstoel = lijnIcoon(
        "rolstoel",
        "M10,2.5 A1.5,1.5 0 1 0 10,5.5 A1.5,1.5 0 1 0 10,2.5",
        "M10,8 V14 H16 L18,19",
        "M10,11 H15",
        "M7,11.5 A5,5 0 1 0 15,17.5",
    )
    val Vlag = lijnIcoon("vlag", "M5,21 V4", "M5,4 H17 L15,8 L17,12 H5")

    fun afslag(a: Afslag) = when (a) {
        Afslag.links -> Links
        Afslag.rechts -> Rechts
        Afslag.rechtdoor -> Rechtdoor
    }

    private fun lijnIcoon(naam: String, vararg paden: String): ImageVector {
        val b = ImageVector.Builder(naam, 24.dp, 24.dp, 24f, 24f)
        for (p in paden) {
            b.addPath(
                pathData = addPathNodes(p),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
        return b.build()
    }
}
