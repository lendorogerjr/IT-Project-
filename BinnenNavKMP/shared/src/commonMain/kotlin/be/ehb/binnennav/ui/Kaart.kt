package be.ehb.binnennav.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.KaartVerdieping
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.model.Plattegrond
import be.ehb.binnennav.model.PlattegrondLader
import be.ehb.binnennav.model.Vec2
import be.ehb.binnennav.resources.Res
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

private val Blauw = Color(0xFF2F80ED)

// Lichte kaart in de stijl van het Figma-ontwerp: witte vloer, grijsgroene muren, donkergroene route.

/** De kaart van alle verdiepingen wordt één keer ingelezen (±0,4 MB). */
private var plattegrond by mutableStateOf<Plattegrond?>(null)

/** Vooraf opgebouwde paden van één verdieping, in meter. */
private class Getekend(v: KaartVerdieping) {
    class Ruimte(val soort: String, val naam: String, val pad: Path, val label: Offset, val kader: Rect)

    val muren = Path().apply { v.muren.forEach { veelhoek(it) } }
    /** Lijnen per dikte (afgerond op 5 cm): één pad per dikte tekent snel. */
    val lijnen: List<Pair<Float, Path>> = v.lijnen.groupBy { kotlin.math.round(it.w * 20f) / 20f }.map { (w, l) ->
        w.coerceAtLeast(0.05f) to Path().apply {
            for (lijn in l) if (lijn.p.size >= 4) {
                moveTo(lijn.p[0], lijn.p[1]); for (i in 2 until lijn.p.size step 2) lineTo(lijn.p[i], lijn.p[i + 1])
            }
        }
    }
    val ruimtes = v.ruimtes.map { r ->
        var x0 = Float.MAX_VALUE; var z0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
        for (i in r.punten.indices step 2) {
            x0 = min(x0, r.punten[i]); x1 = max(x1, r.punten[i]); z0 = min(z0, r.punten[i + 1]); z1 = max(z1, r.punten[i + 1])
        }
        Ruimte(r.soort, r.naam, Path().apply { veelhoek(r.punten) }, Offset(r.label[0], r.label[1]), Rect(x0, z0, x1, z1))
    }
    val ingangen = v.ingangen.map { Offset(it[0], it[1]) }
    val kader: Rect = ruimtes.map { it.kader }.reduceOrNull { a, b ->
        Rect(min(a.left, b.left), min(a.top, b.top), max(a.right, b.right), max(a.bottom, b.bottom))
    } ?: Rect(0f, 0f, 148f, 210f)

    private fun Path.veelhoek(p: List<Float>) {
        if (p.size < 6) return
        moveTo(p[0], p[1])
        for (i in 2 until p.size step 2) lineTo(p[i], p[i + 1])
        close()
    }
}

/**
 * 2D-plattegrond van één verdieping (vectorkaart) met de route, start, doel en (als gekend) waar je staat.
 * Begint ingezoomd op het stuk route van deze verdieping; knijpen en slepen om rond te kijken.
 */
@Composable
fun PlanKaart(
    graaf: Graaf,
    verdieping: Int,
    route: List<Knoop>,
    modifier: Modifier = Modifier,
    positie: Vec2? = null,
    richting: Vec2? = null,
    /** Meebewegen: [positie] in het midden, ±12 m rond je (voor het kaartje tijdens het navigeren). */
    volg: Boolean = false,
    /** Meters die je al gelopen hebt langs het routestuk van deze verdieping: dat deel wordt grijs. */
    afgelegd: Float = 0f,
    /** Toegankelijke namen voor de kaartknoppen (in de taal van de app). */
    knoppen: KaartKnoppen? = null,
) {
    // Kleuren volgen de weergave (licht of donker).
    val palet = LocalPalet.current
    val Achtergrond = palet.kaartAchtergrond
    val MuurKleur = palet.kaartMuur
    val TekstKleur = palet.kaartTekst
    val RouteKleur = palet.kaartRoute
    val DoelKleur = palet.kaartDoel
    LaunchedEffect(Unit) {
        if (plattegrond == null) {
            plattegrond = runCatching { PlattegrondLader.lees(Res.readBytes("files/kaart.json").decodeToString()) }.getOrNull()
        }
    }
    val kaart = plattegrond?.verdieping(verdieping)
    val getekend = remember(kaart) { kaart?.let(::Getekend) }
    if (getekend == null) {
        Box(modifier.background(Achtergrond), contentAlignment = Alignment.Center) { Text(graaf.naam(verdieping), color = TekstKleur) }
        return
    }
    val stuk = route.filter { it.verdieping == verdieping }
    val meter = rememberTextMeasurer()
    val labelStijl = TextStyle(color = TekstKleur, fontSize = 10.sp, fontWeight = FontWeight.Medium)
    val doelStijl = TextStyle(color = RouteKleur, fontSize = 12.sp, fontWeight = FontWeight.Bold)
    val doel = route.lastOrNull()?.takeIf { it.verdieping == verdieping && it.soort == KnoopSoort.lokaal }
    val doelRuimte = doel?.let { d -> getekend.ruimtes.firstOrNull { it.naam == d.naam } }

    // Extra zoom en verschuiving door de gebruiker, bovenop de automatische inzoom.
    var zoom by remember(verdieping, route) { mutableFloatStateOf(1f) }
    var schuif by remember(verdieping, route) { mutableStateOf(Offset.Zero) }

    // Kaart in de looprichting (zoals een gps) of met het noorden boven; enkel als we je richting kennen.
    var meedraaien by remember { mutableStateOf(false) }
    val draait = meedraaien && richting != null && volg
    val verschoven = zoom != 1f || schuif != Offset.Zero
    val bocht = remember(stuk, afgelegd) { volgendeBocht(stuk, afgelegd) }

    Box(modifier) {
    Canvas(
        Modifier.matchParentSize().clipToBounds().background(Achtergrond).pointerInput(verdieping, route) {
            detectTransformGestures { _, pan, z, _ ->
                zoom = (zoom * z).coerceIn(0.3f, 12f)
                schuif += pan
            }
        }
    ) {
        // Wat in beeld moet: het routestuk met 12 m rand, of de hele verdieping. k = pixels per meter.
        val kader = when {
            volg && positie != null -> Rect(positie.x - 12f, positie.z - 12f, positie.x + 12f, positie.z + 12f)
            stuk.isEmpty() -> getekend.kader
            else -> kader(stuk)
        }
        val maxK = min(size.width, size.height) / 15f   // nooit meer dan 15 m over de korte kant
        val k = min(min(size.width / kader.width, size.height / kader.height), maxK) * zoom
        val dx = size.width / 2 + schuif.x - kader.center.x * k
        val dy = size.height / 2 + schuif.y - kader.center.y * k
        fun scherm(x: Float, z: Float) = Offset(x * k + dx, z * k + dy)
        fun scherm(v: Vec2) = scherm(v.x, v.z)

        // Looprichting naar boven: alles draaien rond het midden (de kijkrichting wijst dan omhoog).
        val hoek = if (draait && richting != null) -90f - atan2(richting.z, richting.x) * 180f / PI.toFloat() else 0f
        rotate(hoek, pivot = scherm(kader.center.x, kader.center.y)) {
        // Plattegrond in meter, met één transformatie getekend.
        val haar = 1.dp.toPx() / k
        withTransform({ translate(dx, dy); scale(k, k, pivot = Offset.Zero) }) {
            doelRuimte?.let { drawPath(it.pad, DoelKleur) }
            // Muurvlakken: vullen + dunne rand tegen naden tussen de driehoekjes.
            drawPath(getekend.muren, MuurKleur, style = Fill)
            drawPath(getekend.muren, MuurKleur, style = Stroke(max(haar * 0.6f, 0.03f)))
            for ((w, pad) in getekend.lijnen) drawPath(pad, MuurKleur, style = Stroke(max(w * 0.7f, haar), cap = StrokeCap.Round))
        }
        // Namen enkel als ze in de ruimte passen (zo verschijnen ze vanzelf bij het inzoomen).
        doelRuimte?.let { r ->
            val tekst = meter.measure(r.naam, doelStijl)
            val c = scherm(r.label.x, r.label.y)
            drawText(tekst, topLeft = Offset(c.x - tekst.size.width / 2, c.y - tekst.size.height - 16.dp.toPx()))
        }
        for (r in getekend.ruimtes) {
            if (r.soort == "gang" || r.naam.isEmpty() || r === doelRuimte) continue
            if (r.kader.width * k < 24.dp.toPx()) continue   // snel overslaan zonder te meten
            val tekst = meter.measure(r.naam, labelStijl)
            if (tekst.size.width + 4.dp.toPx() > r.kader.width * k || tekst.size.height > r.kader.height * k) continue
            val c = scherm(r.label.x, r.label.y)
            drawText(tekst, topLeft = Offset(c.x - tekst.size.width / 2, c.y - tekst.size.height / 2))
        }
        for (i in getekend.ingangen) ingang(scherm(i.x, i.y), Achtergrond, RouteKleur)

        if (stuk.size >= 2) {
            // Al gelopen = grijs; wat nog komt = lichtgevend (zoals een gps).
            val (gelopen, rest) = splits(stuk.map { it.positie }, afgelegd)
            fun pad(punten: List<Vec2>) = Path().apply {
                punten.forEachIndexed { i, v -> scherm(v).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            }
            if (gelopen.size >= 2) {
                drawPath(pad(gelopen), MuurKleur.copy(alpha = 0.7f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            if (rest.size >= 2) {
                val p = pad(rest)
                drawPath(p, DoelKleur.copy(alpha = 0.5f), style = Stroke(18.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, DoelKleur, style = Stroke(10.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                drawPath(p, RouteKleur, style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            // Volgende bocht: ring zodat je op het plan ziet waar je moet afslaan.
            bocht?.let { b ->
                val c = scherm(b)
                drawCircle(Achtergrond, 8.dp.toPx(), c)
                drawCircle(RouteKleur, 8.dp.toPx(), c, style = Stroke(3.dp.toPx()))
            }
        }
        stuk.firstOrNull()?.let { stip(scherm(it.positie), Achtergrond, RouteKleur) }
        stuk.lastOrNull()?.takeIf { stuk.size > 1 }?.let { eind ->
            val trap = eind.soort == KnoopSoort.trap || eind.soort == KnoopSoort.lift
            stip(scherm(eind.positie), if (trap) Oranje else RouteKleur, Achtergrond, groot = true)
        }
        positie?.let { p ->
            val c = scherm(p)
            richting?.let { r ->
                // Kegel in de kijkrichting.
                val n = Vec2(-r.z, r.x)
                val l = 28.dp.toPx(); val b = 12.dp.toPx()
                drawPath(Path().apply {
                    moveTo(c.x, c.y)
                    lineTo(c.x + r.x * l + n.x * b, c.y + r.z * l + n.z * b)
                    lineTo(c.x + r.x * l - n.x * b, c.y + r.z * l - n.z * b)
                    close()
                }, Blauw.copy(alpha = 0.3f))
            }
            stip(c, Blauw, Color.White)
        }
        } // rotate
    }
    // Knoppen rechtsonder: terug naar je positie na slepen/zoomen, en noorden boven ↔ looprichting boven.
    Column(Modifier.align(Alignment.BottomEnd).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (volg && richting != null) {
            KaartKnop(if (meedraaien) "N" else "↑", knoppen?.draai(meedraaien)) { meedraaien = !meedraaien }
        }
        if (verschoven) {
            KaartKnop("◎", knoppen?.centreer) { zoom = 1f; schuif = Offset.Zero }
        }
    }
    }
}

/** Namen van de kaartknoppen voor VoiceOver/TalkBack. */
class KaartKnoppen(val centreer: String, val noordenBoven: String, val looprichtingBoven: String) {
    fun draai(meedraaien: Boolean) = if (meedraaien) noordenBoven else looprichtingBoven
}

@Composable
private fun KaartKnop(tekst: String, label: String?, actie: () -> Unit) {
    val palet = LocalPalet.current
    Box(
        Modifier.size(48.dp).shadow(2.dp, CircleShape).clip(CircleShape).background(palet.vlak)
            .clickable(role = Role.Button, onClick = actie)
            .semantics { if (label != null) contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(tekst, color = palet.donker, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** Splits een lijn op [afstand] meter: het gelopen deel en de rest (beide met het splitspunt). */
internal fun splits(punten: List<Vec2>, afstand: Float): Pair<List<Vec2>, List<Vec2>> {
    if (afstand <= 0f) return listOf(punten.first()) to punten
    var gedaan = 0f
    for (i in 0 until punten.size - 1) {
        val a = punten[i]; val b = punten[i + 1]
        val l = (b - a).lengte
        if (gedaan + l >= afstand) {
            val t = if (l > 0f) (afstand - gedaan) / l else 0f
            val m = Vec2(a.x + (b.x - a.x) * t, a.z + (b.z - a.z) * t)
            return (punten.subList(0, i + 1) + m) to (listOf(m) + punten.subList(i + 1, punten.size))
        }
        gedaan += l
    }
    return punten to listOf(punten.last())
}

/** Eerste bocht (> 30°) na [afstand] meter langs de route, of null. */
internal fun volgendeBocht(stuk: List<Knoop>, afstand: Float): Vec2? {
    var gedaan = 0f
    for (i in 1 until stuk.size - 1) {
        val a = stuk[i - 1].positie; val b = stuk[i].positie; val c = stuk[i + 1].positie
        gedaan += (b - a).lengte
        if (gedaan < afstand + 0.5f) continue
        val u = b - a; val v = c - b
        if (u.lengte < 0.01f || v.lengte < 0.01f) continue
        if (u.genormaliseerd().dot(v.genormaliseerd()) < BOCHT_COS) return b
    }
    return null
}

/** cos(30°): kleinere hoeken tellen niet als bocht (zelfde drempel als RouteVolger). */
private const val BOCHT_COS = 0.866f

private fun DrawScope.stip(c: Offset, vul: Color, rand: Color, groot: Boolean = false) {
    val r = (if (groot) 9 else 7).dp.toPx()
    drawCircle(rand, r + 3.dp.toPx(), c)
    drawCircle(vul, r, c)
}

/** Ingang: donkergroen rondje met een pijl naar binnen. */
private fun DrawScope.ingang(c: Offset, achtergrond: Color, kleur: Color) {
    val r = 6.dp.toPx()
    drawCircle(achtergrond, r + 2.dp.toPx(), c)
    drawCircle(kleur, r, c)
    val s = r * 0.5f
    drawPath(Path().apply { moveTo(c.x - s, c.y - s * 0.6f); lineTo(c.x + s, c.y - s * 0.6f); lineTo(c.x, c.y + s); close() }, Color.White)
}

/** Kader (in meter) rond de punten met 12 m marge. */
private fun kader(punten: List<Knoop>): Rect {
    var x0 = Float.MAX_VALUE; var z0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
    for (p in punten) { x0 = min(x0, p.x); z0 = min(z0, p.z); x1 = max(x1, p.x); z1 = max(z1, p.z) }
    return Rect(x0 - 12f, z0 - 12f, x1 + 12f, z1 + 12f)
}
