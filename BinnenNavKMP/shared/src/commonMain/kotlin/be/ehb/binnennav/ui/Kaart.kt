package be.ehb.binnennav.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.model.Plan
import be.ehb.binnennav.model.Vec2
import be.ehb.binnennav.resources.Res
import org.jetbrains.compose.resources.decodeToImageBitmap
import kotlin.math.max
import kotlin.math.min

private val Blauw = Color(0xFF2F80ED)

/** Eén keer per verdieping inladen; een plan is ±1 MB in het geheugen. */
private val planCache = mutableStateMapOf<String, ImageBitmap>()

/**
 * 2D-plattegrond van één verdieping met de route, start, doel en (als gekend) waar je staat.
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
) {
    val plan = graaf.plannen[verdieping]
    if (plan == null) {
        Box(modifier.background(Color(0xFFEDEFEE)), contentAlignment = Alignment.Center) { Text("—", color = Color.Gray) }
        return
    }
    // Sleutel = bestand: bij een andere verdieping opnieuw beginnen (niet het vorige plan blijven tonen).
    val beeld by produceState(planCache[plan.bestand], plan.bestand) {
        value = planCache[plan.bestand] ?: runCatching { Res.readBytes("files/plannen/${plan.bestand}").decodeToImageBitmap() }
            .getOrNull()?.also { planCache[plan.bestand] = it }
    }
    val stuk = route.filter { it.verdieping == verdieping }

    // Extra zoom en verschuiving door de gebruiker, bovenop de automatische inzoom.
    var zoom by remember(verdieping, route) { mutableFloatStateOf(1f) }
    var schuif by remember(verdieping, route) { mutableStateOf(Offset.Zero) }

    Canvas(
        modifier.clipToBounds().background(Color.White).pointerInput(verdieping, route) {
            detectTransformGestures { _, pan, z, _ ->
                zoom = (zoom * z).coerceIn(0.3f, 8f)
                schuif += pan
            }
        }
    ) {
        // Wat in beeld moet: het routestuk (of alles) met 12 m rand, in pixels van het originele plan.
        val (min, max) = kader(plan, stuk)
        // Nooit verder inzoomen dan 25 m over de korte kant: anders wordt het plan wazig.
        val maxK = min(size.width, size.height) / (25f / plan.meterPerPixel)
        val k = min(min(size.width / (max.x - min.x), size.height / (max.z - min.z)), maxK) * zoom
        val midden = Vec2((min.x + max.x) / 2, (min.z + max.z) / 2)
        fun scherm(px: Float, py: Float) =
            Offset((px - midden.x) * k + size.width / 2 + schuif.x, (py - midden.z) * k + size.height / 2 + schuif.y)
        fun scherm(v: Vec2) = scherm(plan.pixelX(v.x), plan.pixelY(v.z))

        beeld?.let { b ->
            val o = scherm(0f, 0f)
            drawImage(b, dstOffset = IntOffset(o.x.toInt(), o.y.toInt()),
                dstSize = IntSize((plan.breedtePx * k).toInt(), (plan.hoogtePx * k).toInt()), filterQuality = FilterQuality.High)
        }

        if (stuk.size >= 2) {
            val pad = Path().apply {
                stuk.forEachIndexed { i, n -> scherm(n.positie).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
            }
            drawPath(pad, Color.White, style = Stroke(9.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            drawPath(pad, Groen, style = Stroke(5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        stuk.firstOrNull()?.let { stip(scherm(it.positie), Color.White, Groen) }
        stuk.lastOrNull()?.takeIf { stuk.size > 1 }?.let { eind ->
            val trap = eind.soort == KnoopSoort.trap || eind.soort == KnoopSoort.lift
            stip(scherm(eind.positie), if (trap) Oranje else GroenDonker, Color.White, groot = true)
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
    }
}

private fun DrawScope.stip(c: Offset, vul: Color, rand: Color, groot: Boolean = false) {
    val r = (if (groot) 9 else 7).dp.toPx()
    drawCircle(rand, r + 3.dp.toPx(), c)
    drawCircle(vul, r, c)
}

/** Kader (in planpixels) rond de punten met 12 m marge; zonder punten het hele plan. */
private fun kader(plan: Plan, punten: List<Knoop>): Pair<Vec2, Vec2> {
    if (punten.isEmpty()) return Vec2(0f, 0f) to Vec2(plan.breedtePx.toFloat(), plan.hoogtePx.toFloat())
    val marge = 12f / plan.meterPerPixel
    var x0 = Float.MAX_VALUE; var z0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
    for (p in punten) {
        val x = plan.pixelX(p.x); val z = plan.pixelY(p.z)
        x0 = min(x0, x); z0 = min(z0, z); x1 = max(x1, x); z1 = max(z1, z)
    }
    return Vec2(x0 - marge, z0 - marge) to Vec2(x1 + marge, z1 + marge)
}
