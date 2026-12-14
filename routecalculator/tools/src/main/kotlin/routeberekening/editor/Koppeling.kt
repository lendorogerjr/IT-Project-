package routeberekening.editor

import routeberekening.model.Campus
import routeberekening.model.Gebouw
import routeberekening.model.Node
import routeberekening.model.NodeType
import routeberekening.model.Overgang
import routeberekening.model.Profiel
import routeberekening.model.Verbinding
import java.awt.BasicStroke
import java.awt.Color
import java.awt.Graphics2D
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

// De brug tussen de kaart (pixels, editor) en de calculator (meter, model).

/** Zet de kaart om naar de invoer van de calculator: coördinaten in meter. */
fun Project.naarCampus(): Campus {
    val ids = (gebouwNamen.keys + plannen.map { it.gebouw } + nodes.map { it.gebouw }).distinct()
    val gebouwen = ids.map { g ->
        val modelNodes = nodes.filter { it.gebouw == g }.map { n ->
            val mpp = planVan(n)?.metersPerPixel ?: 1.0
            Node(
                id = n.id, gebouw = g, type = n.type, verdieping = n.verdieping,
                x = n.x * mpp, y = n.y * mpp,
                toegang = n.toegang.map { Profiel(it) }.toSet(),
                naam = n.naam?.takeIf { it.isNotBlank() }, gesloten = n.gesloten,
                alias = n.alias?.takeIf { it.isNotBlank() }
            )
        }
        val binnen = verbindingen
            .filter { it.van.substringBefore('/') == g && it.naar.substringBefore('/') == g }
            .map { Verbinding(it.van.substringAfter('/'), it.naar.substringAfter('/')) }
        Gebouw(g, gebouwNaam(g), modelNodes, binnen)
    }
    val overgangen = verbindingen
        .filter { it.van.substringBefore('/') != it.naar.substringBefore('/') }
        .map { Overgang(it.van, it.naar, it.lengte ?: 0.0) }
    return Campus(gebouwen, overgangen)
}

/** Controle van de kaart: alles waardoor de calculator een verkeerde of geen route zou geven. */
fun Project.controle(): List<String> {
    val m = mutableListOf<String>()
    if (nodes.isEmpty()) return listOf("De kaart bevat nog geen nodes.")
    for (p in plannen) if (!p.schaalIngesteld) m += "${planLabel(p)}: de schaal is nog niet ingesteld."
    for (n in nodes) {
        if (n.type == NodeType.EINDPUNT && n.naam.isNullOrBlank()) m += "Eindpunt ${n.sleutel} heeft geen naam (lokaalcode)."
        if ((n.type == NodeType.TRAP || n.type == NodeType.LIFT) && n.naam.isNullOrBlank())
            m += "${Tekenaar.typeNaam(n.type)} ${n.sleutel} heeft geen naam, dus wordt niet automatisch met andere verdiepingen verbonden."
        if (n.toegang.isEmpty()) m += "Node ${n.sleutel} is voor geen enkel profiel toegankelijk."
    }
    for (v in verbindingen) {
        val a = node(v.van) ?: continue
        val b = node(v.naar) ?: continue
        if (a.gebouw != b.gebouw) {
            if (a.type != NodeType.INGANG || b.type != NodeType.INGANG)
                m += "Verbinding ${a.sleutel} – ${b.sleutel} gaat tussen gebouwen, maar niet van ingang naar ingang."
            if (v.lengte == null || v.lengte <= 0.0) m += "Verbinding ${a.sleutel} – ${b.sleutel} tussen gebouwen heeft geen lengte."
        } else if (a.verdieping != b.verdieping) {
            val zelfdeSoort = a.type == b.type && (a.type == NodeType.TRAP || a.type == NodeType.LIFT)
            if (!zelfdeSoort) m += "Verbinding ${a.sleutel} – ${b.sleutel} wisselt van verdieping, maar is geen trap–trap of lift–lift."
        }
    }
    try {
        m += naarCampus().netwerk().validatie()
    } catch (e: IllegalArgumentException) {
        m += "Het netwerk kan niet gebouwd worden: ${e.message}"
    }
    // Samenhang: liggen alle nodes in één verbonden geheel?
    val buren = HashMap<String, MutableList<String>>()
    for (v in verbindingen) {
        buren.getOrPut(v.van) { mutableListOf() } += v.naar
        buren.getOrPut(v.naar) { mutableListOf() } += v.van
    }
    val gezien = HashSet<String>()
    val groepen = mutableListOf<List<String>>()
    for (n in nodes) {
        if (n.sleutel in gezien) continue
        val groep = mutableListOf<String>()
        val stapel = ArrayDeque(listOf(n.sleutel))
        gezien += n.sleutel
        while (stapel.isNotEmpty()) {
            val s = stapel.removeLast()
            groep += s
            for (b in buren[s].orEmpty()) if (gezien.add(b)) stapel.addLast(b)
        }
        groepen += groep
    }
    if (groepen.size > 1) {
        val grootste = groepen.maxBy { it.size }
        for (g in groepen) if (g !== grootste)
            m += "Losse groep van ${g.size} node(s) zonder verbinding met de rest: ${g.take(4).joinToString()}${if (g.size > 4) ", …" else ""}"
    }
    return m
}

/** Tekent het deel van de route dat op dit plan ligt, met pijlen in de looprichting. */
fun tekenRoute(g: Graphics2D, project: Project, route: List<ENode>, plan: Plan, r: Double) {
    if (route.isEmpty()) return
    g.color = Tekenaar.routeKleur
    g.stroke = BasicStroke((r * 0.9).toFloat(), BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
    for (i in 0 until route.size - 1) {
        val a = route[i]; val b = route[i + 1]
        if (project.opPlan(a, plan) && project.opPlan(b, plan)) g.draw(Line2D.Double(a.x, a.y, b.x, b.y))
    }
    g.color = Tekenaar.routeKleur.darker()
    for (i in 0 until route.size - 1) {
        val a = route[i]; val b = route[i + 1]
        if (project.opPlan(a, plan) && project.opPlan(b, plan) && hypot(b.x - a.x, b.y - a.y) > r * 5) pijl(g, a, b, r)
    }
    val start = route.first()
    if (project.opPlan(start, plan)) {
        g.color = Tekenaar.startKleur
        g.stroke = BasicStroke((r * 0.6).toFloat())
        g.draw(Ellipse2D.Double(start.x - r * 2, start.y - r * 2, 4 * r, 4 * r))
    }
    val doel = route.last()
    if (project.opPlan(doel, plan)) {
        g.color = Tekenaar.routeKleur
        g.fill(Ellipse2D.Double(doel.x - r * 1.8, doel.y - r * 1.8, 3.6 * r, 3.6 * r))
        g.color = Color.WHITE
        g.fill(Ellipse2D.Double(doel.x - r * 0.7, doel.y - r * 0.7, 1.4 * r, 1.4 * r))
    }
}

private fun pijl(g: Graphics2D, a: ENode, b: ENode, r: Double) {
    val hoek = atan2(b.y - a.y, b.x - a.x)
    val mx = (a.x + b.x) / 2; val my = (a.y + b.y) / 2
    val dx = cos(hoek); val dy = sin(hoek)
    val p = Path2D.Double()
    p.moveTo(mx + dx * r * 1.4, my + dy * r * 1.4)
    p.lineTo(mx - dx * r * 0.9 - dy * r * 1.1, my - dy * r * 0.9 + dx * r * 1.1)
    p.lineTo(mx - dx * r * 0.9 + dy * r * 1.1, my - dy * r * 0.9 - dx * r * 1.1)
    p.closePath()
    g.fill(p)
}
