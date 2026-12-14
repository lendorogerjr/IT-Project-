package routeberekening.editor

import routeberekening.model.NodeType
import routeberekening.zoeken.Route
import java.awt.Color
import java.awt.Font
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.max

/** De uitvoer: de route getekend op de plannen (png), plus de aanwijzingen (txt) en de nodes (json). */
object Export {

    /** Plannen waarop de route echt loopt (niet de verdiepingen waar je enkel met de trap voorbijkomt). */
    fun plannenVan(project: Project, route: List<ENode>): List<Plan> {
        val plannen = route.mapNotNull { project.planVan(it) }.distinct()
        return plannen.filter { p ->
            project.opPlan(route.first(), p) || project.opPlan(route.last(), p) ||
                (0 until route.size - 1).any { project.opPlan(route[it], p) && project.opPlan(route[it + 1], p) }
        }
    }

    fun schrijf(project: Project, r: Route, route: List<ENode>, profiel: String, map: File): List<File> {
        map.mkdirs()
        val plannen = plannenVan(project, route)
        val bestanden = mutableListOf<File>()
        plannen.forEachIndexed { i, plan ->
            val f = File(map, "route_${veilig(plan.gebouw)}_v${plan.verdieping}.png")
            ImageIO.write(beeld(project, r, route, profiel, plan, i + 1, plannen.size), "png", f)
            bestanden += f
        }
        File(map, "route.txt").also { it.writeText(routeTekst(project, r, profiel)); bestanden += it }
        File(map, "route.json").also { it.writeText(json(project, r, route, profiel)); bestanden += it }
        return bestanden
    }

    private fun veilig(s: String) = s.replace(Regex("[^A-Za-z0-9_-]"), "_")

    fun beeld(project: Project, r: Route, route: List<ENode>, profiel: String, plan: Plan, blad: Int, bladen: Int): BufferedImage {
        val straal = max(6.0, max(plan.breedte, plan.hoogte) / 160.0)
        val band = (straal * 9).toInt()
        val img = BufferedImage(plan.breedte, plan.hoogte + band, BufferedImage.TYPE_INT_RGB)
        val g = img.createGraphics()
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON)
        g.color = Color.WHITE
        g.fillRect(0, 0, img.width, img.height)

        // kop met de gegevens van de route
        g.font = Font(Font.SANS_SERIF, Font.BOLD, 12).deriveFont((straal * 2.4).toFloat())
        g.color = Color(20, 20, 20)
        g.drawString("${r.nodes.first().weergavenaam}  →  ${r.nodes.last().weergavenaam}", (straal * 2).toFloat(), (straal * 3.6).toFloat())
        g.font = Font(Font.SANS_SERIF, Font.PLAIN, 12).deriveFont((straal * 1.7).toFloat())
        g.color = Color(80, 80, 80)
        g.drawString(
            "${project.planLabel(plan)}   ·   blad $blad van $bladen   ·   profiel $profiel   ·   kost ${kostTekst(r.totaleKost)}   ·   ca. ${Math.round(routeAfstand(project, r))} m",
            (straal * 2).toFloat(), (straal * 6.6).toFloat()
        )

        val vorm = g.transform
        g.translate(0, band)
        tekenAchtergrond(g, plan)
        tekenVerbindingen(g, project, plan, Color(0, 0, 0, 40), straal * 0.35)
        tekenRoute(g, project, route, plan, straal)

        // trappen, liften en ingangen op de route tonen met hun symbool
        for (n in route) if (project.opPlan(n, plan) && n.type in setOf(NodeType.TRAP, NodeType.LIFT, NodeType.INGANG))
            tekenNode(g, n, straal * 1.2)

        fun overgang(van: ENode, naar: ENode): String {
            val wat = van.naam ?: Tekenaar.typeNaam(van.type).lowercase()
            return if (van.gebouw == naar.gebouw) "$wat, verdieping ${naar.verdieping}" else project.gebouwNaam(naar.gebouw)
        }
        // waar de route dit plan verlaat en binnenkomt (trap, lift of ander gebouw)
        for (i in 0 until route.size - 1) {
            val a = route[i]
            val b = route[i + 1]
            if (project.opPlan(a, plan) && !project.opPlan(b, plan)) {
                var j = i + 1
                while (j + 1 < route.size && route[j].gebouw == route[j + 1].gebouw && route[j].verdieping != route[j + 1].verdieping) j++
                Tekenaar.label(g, "naar ${overgang(a, route[j])}", a.x + straal * 2.5, a.y + straal * 0.6, straal * 1.8, Tekenaar.routeKleur.darker())
            }
            if (!project.opPlan(a, plan) && project.opPlan(b, plan)) {
                var j = i
                while (j > 0 && route[j].gebouw == route[j - 1].gebouw && route[j].verdieping != route[j - 1].verdieping) j--
                Tekenaar.label(g, "van ${overgang(b, route[j])}", b.x + straal * 2.5, b.y + straal * 0.6, straal * 1.8, Tekenaar.routeKleur.darker())
            }
        }

        // genummerde stappen, zelfde nummers als in route.txt
        val perNode = r.aanwijzingen.withIndex().groupBy { it.value.node.sleutel }
        for ((sleutel, stappen) in perNode) {
            val n = project.node(sleutel) ?: continue
            if (!project.opPlan(n, plan)) continue
            Tekenaar.nummer(g, stappen.joinToString(",") { "${it.index + 1}" }, n.x + straal * 2.2, n.y - straal * 2.2, straal)
        }
        // naam van start en bestemming
        for (n in listOf(route.first(), route.last()))
            if (project.opPlan(n, plan)) Tekenaar.label(g, n.alias ?: n.naam ?: n.id, n.x + straal * 2.5, n.y + straal * 0.6, straal * 1.8)
        g.transform = vorm
        g.dispose()
        return img
    }

    fun json(project: Project, r: Route, route: List<ENode>, profiel: String): String {
        val r2 = { d: Double -> Math.round(d * 100) / 100.0 }
        val inhoud = linkedMapOf<String, Any?>(
            "start" to r.nodes.first().sleutel,
            "bestemming" to r.nodes.last().sleutel,
            "profiel" to profiel,
            "totaleKost" to r.totaleKost,
            "afstandMeter" to r2(routeAfstand(project, r)),
            "nodes" to r.nodes.mapIndexed { i, n ->
                linkedMapOf(
                    "sleutel" to n.sleutel, "naam" to n.naam, "alias" to n.alias, "type" to n.type.name,
                    "gebouw" to n.gebouw, "verdieping" to n.verdieping,
                    "x" to r2(n.x), "y" to r2(n.y),
                    "xPixel" to r2(route[i].x), "yPixel" to r2(route[i].y)
                )
            },
            "aanwijzingen" to r.aanwijzingen.mapIndexed { i, a ->
                linkedMapOf("nr" to i + 1, "actie" to a.actie.name, "tekst" to a.tekst, "node" to a.node.sleutel)
            }
        )
        return Json.schrijf(inhoud)
    }
}
