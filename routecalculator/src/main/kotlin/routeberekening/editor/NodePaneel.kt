package routeberekening.editor

import routeberekening.model.NodeType
import java.awt.BorderLayout
import java.awt.Component
import java.awt.Dimension
import javax.swing.BoxLayout
import javax.swing.JButton
import javax.swing.JCheckBox
import javax.swing.JComboBox
import javax.swing.DefaultListCellRenderer
import javax.swing.DefaultListModel
import javax.swing.JLabel
import javax.swing.JList
import javax.swing.JPanel
import javax.swing.JScrollPane
import javax.swing.JTextField
import javax.swing.border.EmptyBorder
import javax.swing.border.TitledBorder
import javax.swing.event.DocumentEvent
import javax.swing.event.DocumentListener

/** Tabblad "Node": eigenschappen van de geselecteerde node. */
class NodePaneel(private val app: Hoofdvenster) : JPanel(BorderLayout()) {
    private val id = JLabel("–")
    private val naamLabel = JLabel("Naam")
    private val naam = JTextField()
    private val alias = JTextField()
    private val filter = JTextField()
    private val toonAlle = JCheckBox("Alles")
    private val nodesModel = DefaultListModel<ENode>()
    private val nodesLijst = JList(nodesModel)
    private val type = JComboBox(NodeType.values())
    private val gesloten = JCheckBox("Gesloten (route loopt eromheen)")
    private val toegang = JPanel()
    private val info = JLabel(" ")
    private val wis = JButton("Verwijder node")
    private var node: ENode? = null
    private var laden = false
    private var lijstBijwerken = false

    init {
        border = EmptyBorder(8, 8, 8, 8)
        toegang.layout = BoxLayout(toegang, BoxLayout.Y_AXIS)
        type.renderer = TypeWeergave()
        naam.document.addDocumentListener(object : DocumentListener {
            fun bij() {
                if (!laden) node?.let {
                    it.naam = naam.text.trim().ifBlank { null }
                    vernieuwLijst()
                    app.wijzig()
                }
            }
            override fun insertUpdate(e: DocumentEvent) = bij()
            override fun removeUpdate(e: DocumentEvent) = bij()
            override fun changedUpdate(e: DocumentEvent) = bij()
        })
        alias.document.addDocumentListener(object : DocumentListener {
            fun bij() {
                if (!laden) node?.let {
                    it.alias = alias.text.trim().ifBlank { null }
                    vernieuwLijst()
                    app.wijzig()
                }
            }
            override fun insertUpdate(e: DocumentEvent) = bij()
            override fun removeUpdate(e: DocumentEvent) = bij()
            override fun changedUpdate(e: DocumentEvent) = bij()
        })
        type.addActionListener {
            if (!laden) node?.let {
                it.type = type.selectedItem as NodeType
                toon(it)
                app.wijzig()
            }
        }
        gesloten.addActionListener { if (!laden) node?.let { it.gesloten = gesloten.isSelected; app.wijzig() } }
        wis.addActionListener { app.verwijderGeselecteerd() }
        nodesLijst.cellRenderer = object : DefaultListCellRenderer() {
            override fun getListCellRendererComponent(
                list: JList<*>?, value: Any?, index: Int, selected: Boolean, focus: Boolean
            ): Component {
                super.getListCellRendererComponent(list, value, index, selected, focus)
                text = app.project.nodeLabel(value as ENode)
                return this
            }
        }
        nodesLijst.addListSelectionListener {
            if (!it.valueIsAdjusting && !lijstBijwerken) app.selecteer(nodesLijst.selectedValue)
        }
        filter.document.addDocumentListener(object : DocumentListener {
            override fun insertUpdate(e: DocumentEvent) = vernieuwLijst()
            override fun removeUpdate(e: DocumentEvent) = vernieuwLijst()
            override fun changedUpdate(e: DocumentEvent) = vernieuwLijst()
        })
        toonAlle.toolTipText = "Toon ook route- en hulpnodes"
        toonAlle.addActionListener { vernieuwLijst() }
        val lijstPaneel = JPanel(BorderLayout(0, 4)).apply {
            border = TitledBorder("Nodes")
            add(JPanel(BorderLayout(4, 0)).apply {
                add(filter, BorderLayout.CENTER)
                add(toonAlle, BorderLayout.EAST)
            }, BorderLayout.NORTH)
            add(JScrollPane(nodesLijst).apply { preferredSize = Dimension(280, 150) }, BorderLayout.CENTER)
        }
        add(lijstPaneel, BorderLayout.NORTH)
        add(formulier("Id", id, naamLabel, naam, "Alias", alias, "Type", type, "Toegang", toegang,
            "", gesloten, "", info, "", wis), BorderLayout.CENTER)
        vernieuwLijst()
        toon(null)
    }

    fun toon(n: ENode?) {
        laden = true
        node = n
        listOf(naam, type, gesloten, wis).forEach { it.isEnabled = n != null }
        alias.isEnabled = n?.type == NodeType.EINDPUNT
        id.text = n?.id ?: "geen node geselecteerd"
        naamLabel.text = if (n?.type == NodeType.EINDPUNT) "Lokaalnummer" else "Naam"
        naam.text = n?.naam ?: ""
        alias.text = n?.alias ?: ""
        if (n != null) type.selectedItem = n.type
        gesloten.isSelected = n?.gesloten ?: false
        lijstBijwerken = true
        nodesLijst.setSelectedValue(n, true)
        lijstBijwerken = false
        toegang.removeAll()
        for (p in app.project.profielen) {
            val vak = JCheckBox(p, n?.toegang?.contains(p) ?: false)
            vak.isEnabled = n != null
            vak.addActionListener {
                if (!laden) node?.let { if (vak.isSelected) it.toegang += p else it.toegang -= p; app.wijzig() }
            }
            toegang.add(vak)
        }
        toegang.revalidate()
        toegang.repaint()
        werkInfoBij()
        laden = false
    }

    fun vernieuwLijst() {
        val sleutel = node?.sleutel
        val zoekterm = filter.text.trim().lowercase()
        lijstBijwerken = true
        nodesModel.clear()
        app.project.nodes
            .sortedWith(compareBy({ it.gebouw }, { it.verdieping }, { it.id }))
            .filter { n ->
                (toonAlle.isSelected || n.type == NodeType.EINDPUNT || !n.naam.isNullOrBlank() || !n.alias.isNullOrBlank()) &&
                    (zoekterm.isEmpty() || listOf(n.id, n.naam, n.alias, n.gebouw)
                        .filterNotNull().any { zoekterm in it.lowercase() })
            }
            .forEach { nodesModel.addElement(it) }
        nodesModel.elements().toList().firstOrNull { it.sleutel == sleutel }
            ?.let { nodesLijst.setSelectedValue(it, true) }
        lijstBijwerken = false
    }

    fun werkInfoBij() {
        val n = node
        info.text = if (n == null) " " else {
            val mpp = app.project.planVan(n)?.metersPerPixel ?: 1.0
            "<html>Positie: ${String.format("%.1f", n.x * mpp)} m, ${String.format("%.1f", n.y * mpp)} m<br>" +
                "Verbindingen: ${app.project.aantalVerbindingen(n)}</html>"
        }
    }
}
