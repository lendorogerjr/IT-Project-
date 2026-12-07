package be.ehb.binnennav.ui

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Licht, donker of zoals het toestel ingesteld is. De code is wat we bewaren. */
enum class Weergave { systeem, licht, donker;
    companion object {
        fun van(naam: String?) = entries.firstOrNull { it.name == naam }
    }
}

/**
 * Kleuren van het Figma-ontwerp, in een lichte en een donkere versie.
 * Dezelfde namen in beide, zodat de schermen niet weten welke versie actief is.
 * In het donker wordt [donker] een lichte muntkleur en [limoen] een donkergroen vlak,
 * zodat "tekst in [inkt] op [limoen]" en "[opDonker] op [donker]" in beide leesbaar blijven.
 */
class Palet(
    val donker: Color,
    /** Tekst en iconen op een [donker] vlak. */
    val opDonker: Color,
    val limoen: Color,
    val zacht: Color,
    val papier: Color,
    /** Kaarten, rijen en invoervelden. */
    val vlak: Color,
    val inkt: Color,
    val grijs: Color,
    val rand: Color,
    val rood: Color,
    // Plattegrond
    val kaartAchtergrond: Color,
    val kaartMuur: Color,
    val kaartTekst: Color,
    val kaartRoute: Color,
    val kaartDoel: Color,
    val isDonker: Boolean,
)

val LichtPalet = Palet(
    donker = Color(0xFF185446), opDonker = Color.White, limoen = Color(0xFFDFFA94), zacht = Color(0xFFEAF0E9),
    papier = Color(0xFFF7F8F5), vlak = Color.White, inkt = Color(0xFF16302A), grijs = Color(0xFF5E6B65),
    rand = Color(0xFFDCE3DD), rood = Color(0xFFD64545),
    kaartAchtergrond = Color.White, kaartMuur = Color(0xFFA9B5AE), kaartTekst = Color(0xFF6B7871),
    kaartRoute = Color(0xFF185446), kaartDoel = Color(0xFFDFFA94),
    isDonker = false,
)

val DonkerPalet = Palet(
    donker = Color(0xFFA8E6C4), opDonker = Color(0xFF0E1F18), limoen = Color(0xFF233F30), zacht = Color(0xFF18221E),
    papier = Color(0xFF0F1513), vlak = Color(0xFF1A2320), inkt = Color(0xFFE6EEEA), grijs = Color(0xFF9AA8A1),
    rand = Color(0xFF2A3531), rood = Color(0xFFE06060),
    kaartAchtergrond = Color(0xFF1B1F21), kaartMuur = Color(0xFF7D8783), kaartTekst = Color(0xFF8E9A95),
    kaartRoute = Color(0xFF4BE3A0), kaartDoel = Color(0xFF2B5A43),
    isDonker = true,
)

val LocalPalet = staticCompositionLocalOf { LichtPalet }

// Korte namen voor de schermen (zoals vroeger de vaste kleuren).
internal val Donker: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.donker
internal val OpDonker: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.opDonker
internal val Limoen: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.limoen
internal val Zacht: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.zacht
internal val Papier: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.papier
internal val Vlak: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.vlak
internal val Inkt: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.inkt
internal val Grijs: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.grijs
internal val Rand: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.rand
internal val Rood: Color @Composable @ReadOnlyComposable get() = LocalPalet.current.rood
internal val Oranje = Color(0xFFE8892B)
/** Fel limoen voor kaders boven het camerabeeld (in beide weergaven). */
internal val LimoenFel = Color(0xFFDFFA94)

internal fun kleurenSchema(p: Palet) = if (p.isDonker) {
    darkColorScheme(
        primary = p.donker, onPrimary = p.opDonker, primaryContainer = p.limoen, onPrimaryContainer = p.inkt,
        secondary = p.donker, background = p.papier, onBackground = p.inkt, surface = p.vlak, onSurface = p.inkt,
        surfaceVariant = p.vlak, onSurfaceVariant = p.grijs, outline = p.rand, outlineVariant = p.rand, error = p.rood,
    )
} else {
    lightColorScheme(
        primary = p.donker, onPrimary = p.opDonker, primaryContainer = p.limoen, onPrimaryContainer = p.inkt,
        secondary = p.donker, background = p.papier, onBackground = p.inkt, surface = p.vlak, onSurface = p.inkt,
    )
}
