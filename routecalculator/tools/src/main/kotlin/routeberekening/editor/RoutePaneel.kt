package routeberekening.editor

import routeberekening.model.NodeType
import routeberekening.zoeken.Route
import java.awt.BorderLayout
import java.awt.FlowLayout
import java.awt.Font
import javax.swing.DefaultComboBoxModel
import javax.swing.JButton
import javax.swing.JComboBox
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextArea
import javax.swing.border.EmptyBorder
import kotlin.math.hypot

class Keuze(val nodes: List<ENode>, private val tekst: String) {
    val node get() = nodes.first()
    override fun toString() = tekst
}

/** Tabblad "Route": de tweede invoer van de calculator, vertrek, bestemming en profiel. */
class RoutePaneel(private val app: Hoofdvenster) : JPanel(BorderLayout()) {
    private val start = JComboBox<Keuze>()
    private val doel = JComboBox<Keuze>()
    private val profiel = JComboBox<String>()
    private val uitvoer = JTextArea()
    private val exporteer = JButton("Exporteer route…")

    init {
        border = EmptyBorder(8, 8, 8, 8)
        uitvoer.isEditable = false
        uitvoer.lineWrap = true
        uitvoer.wrapStyleWord = true
        uitvoer.font = Font(Font.SANS_SERIF, Font.PLAIN, 13)
        uitvoer.border = EmptyBorder(6, 6, 6, 6)
        exporteer.isEnabled = false
        val startSel = JButton("Geselecteerde node").apply {
            toolTipText = "Gebruik de geselecteerde node (bv. de deur met de QR-code) als vertrek"
            addActionListener { kiesSelectie(start) }
        }
        val doelSel = JButton("Geselecteerde node").apply { addActionListener { kiesSelectie(doel) } }
        val omdraaien = JButton("Omdraaien").apply {
            addActionListener { val a = start.selectedItem; start.selectedItem = doel.selectedItem; doel.selectedItem = a }
        }
        val bereken = JButton("Bereken route").apply { addActionListener { bereken() } }
        exporteer.addActionListener { app.exporteer() }
        val knoppen = JPanel(FlowLayout(FlowLayout.LEFT, 4, 6)).apply {
            add(bereken)
            add(exporteer)
            add(omdraaien)
        }
        val boven = JPanel(BorderLayout())
        boven.add(formulier("Vertrek", start, "", startSel, "Bestemming", doel, "", doelSel, "Profiel", profiel), BorderLayout.NORTH)
        boven.add(knoppen, BorderLayout.SOUTH)
        add(boven, BorderLayout.NORTH)
        add(JScrollPane(uitvoer), BorderLayout.CENTER)
    }

    /** Eindpunten, ingangen en alle nodes met een naam (zoals een deur met een QR-code). */
    private fun kiesbaar(n: ENode) = n.type == NodeType.EINDPUNT || n.type == NodeType.INGANG || !n.naam.isNullOrBlank()

    fun vernieuw() {
        val s = (start.selectedItem as? Keuze)?.nodes?.map { it.sleutel }?.toSet()
        val d = (doel.selectedItem as? Keuze)?.nodes?.map { it.sleutel }?.toSet()
        val p = profiel.selectedItem as? String
        val keuzes = keuzes()
        start.model = DefaultComboBoxModel(keuzes.toTypedArray())
        doel.model = DefaultComboBoxModel(keuzes.toTypedArray())
        keuzes.firstOrNull { it.nodes.map { n -> n.sleutel }.toSet() == s }
            ?.let { start.selectedItem = it }
            ?: keuzes.firstOrNull { choice -> choice.nodes.any { it.sleutel in s.orEmpty() } }
                ?.let { start.selectedItem = it }
        keuzes.firstOrNull { it.nodes.map { n -> n.sleutel }.toSet() == d }
            ?.let { doel.selectedItem = it }
            ?: keuzes.firstOrNull { choice -> choice.nodes.any { it.sleutel in d.orEmpty() } }
                ?.let { doel.selectedItem = it }
            ?: keuzes.getOrNull(1)?.let { if (d == null) doel.selectedItem = it }
        profiel.model = DefaultComboBoxModel(app.project.profielen.toTypedArray())
        if (p != null && p in app.project.profielen) profiel.selectedItem = p
    }

    private fun keuzes(): List<Keuze> {
        val nodes = app.project.nodes.filter(::kiesbaar)
        val gegroepeerde = nodes.filter { it.type == NodeType.EINDPUNT && !it.alias.isNullOrBlank() }
            .groupBy { it.gebouw to it.alias!!.trim().lowercase() }
        val groepen = gegroepeerde.map { (_, groep) ->
            val label = groep.first().alias!!.trim()
            val lokalen = groep.map { it.naam ?: it.id }.distinct().sorted().joinToString(", ")
            val verdiepingen = groep.map { it.verdieping }.distinct().sorted().joinToString(", ")
            Keuze(groep, "$label — $lokalen (verdieping $verdiepingen)")
        }
        val enkel = nodes.filter { it.type != NodeType.EINDPUNT || it.alias.isNullOrBlank() }
            .map { Keuze(listOf(it), app.project.nodeLabel(it)) }
        return (groepen + enkel).sortedBy { it.toString().lowercase() }
    }

    private fun kiesSelectie(veld: JComboBox<Keuze>) {
        val n = app.geselecteerd ?: run {
            JOptionPane.showMessageDialog(this, "Selecteer eerst een node op de kaart.")
            return
        }
        val model = veld.model as DefaultComboBoxModel<Keuze>
        val bestaand = (0 until model.size).map { model.getElementAt(it) }.firstOrNull { choice -> choice.nodes.any { it === n } }
        val keuze = bestaand ?: Keuze(listOf(n), app.project.nodeLabel(n)).also { model.addElement(it) }
        veld.selectedItem = keuze
    }

    private fun bereken() {
        val a = start.selectedItem as? Keuze
        val b = doel.selectedItem as? Keuze
        val p = profiel.selectedItem as? String
        if (a == null || b == null || p == null) {
            uitvoer.text = "Kies een vertrek, een bestemming en een profiel."
            return
        }
        uitvoer.text = app.berekenRoute(a.nodes.toSet(), b.nodes.toSet(), p)
        uitvoer.caretPosition = 0
        exporteer.isEnabled = app.laatsteRoute != null
    }

    fun routeVervallen() {
        exporteer.isEnabled = false
        if (uitvoer.text.isNotEmpty()) uitvoer.text = "De kaart is gewijzigd. Bereken de route opnieuw."
    }
}

/** Ongeveer gelopen meters: horizontale stukken plus de lengte van overgangen tussen gebouwen. */
fun routeAfstand(project: Project, r: Route): Double {
    var m = 0.0
    for (i in 0 until r.nodes.size - 1) {
        val a = r.nodes[i]; val b = r.nodes[i + 1]
        m += when {
            a.gebouw != b.gebouw -> project.verbindingen.firstOrNull { it.verbindt(a.sleutel, b.sleutel) }?.lengte ?: 0.0
            a.verdieping == b.verdieping -> hypot(a.x - b.x, a.y - b.y)
            else -> 0.0
        }
    }
    return m
}

fun kostTekst(d: Double) = if (d == Math.rint(d)) d.toLong().toString() else String.format("%.1f", d)

/** De route als tekst: samenvatting en genummerde aanwijzingen per verdieping. */
fun routeTekst(project: Project, r: Route, profiel: String): String {
    val sb = StringBuilder()
    sb.appendLine("Van:        ${r.nodes.first().weergavenaam}")
    sb.appendLine("Naar:       ${r.nodes.last().weergavenaam}")
    sb.appendLine("Profiel:    $profiel")
    sb.appendLine("Kost:       ${kostTekst(r.totaleKost)}")
    sb.appendLine("Afstand:    ca. ${Math.round(routeAfstand(project, r))} m")
    var plan = ""
    r.aanwijzingen.forEachIndexed { i, a ->
        val hier = "${project.gebouwNaam(a.node.gebouw)} – verdieping ${a.node.verdieping}"
        if (hier != plan) { sb.appendLine(); sb.appendLine("[$hier]"); plan = hier }
        sb.appendLine("${i + 1}. ${a.tekst}")
    }
    return sb.toString()
}
