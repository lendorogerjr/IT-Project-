package routeberekening.editor

import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.GridLayout
import java.io.File
import javax.swing.BoxLayout
import javax.swing.JCheckBox
import javax.swing.JDialog
import javax.swing.JFileChooser
import javax.swing.JLabel
import javax.swing.JOptionPane
import javax.swing.JPanel
import javax.swing.JProgressBar
import javax.swing.JScrollPane
import javax.swing.JTable
import javax.swing.JTextField
import javax.swing.SwingUtilities
import javax.swing.border.EmptyBorder
import javax.swing.border.TitledBorder
import javax.swing.filechooser.FileNameExtensionFilter
import javax.swing.table.DefaultTableModel

/**
 * Bestand > PDF-plan importeren: leest een CAD-plan (vector-PDF) in via tools/importeer_pdf.py.
 * Per pagina een plan, met de verdieping en de schaal uit de titelhoek en elk lokaalnummer als eindpunt.
 */
class PdfImport(private val app: Hoofdvenster) {

    fun start() {
        val kiezer = JFileChooser()
        kiezer.dialogTitle = "Kies het plan (PDF uit CAD)"
        kiezer.fileFilter = FileNameExtensionFilter("PDF", "pdf")
        if (kiezer.showOpenDialog(app) != JFileChooser.APPROVE_OPTION) return
        val pdf = kiezer.selectedFile
        metWachten("Plan lezen…", { Python.voerUit("importeer_pdf.py", "info", pdf.path) }) { r ->
            if (!r.ok) fout(r.fout) else toonKeuze(pdf, r.json as Map<*, *>)
        }
    }

    private fun toonKeuze(pdf: File, info: Map<*, *>) {
        val paginas = info["paginas"] as List<*>
        val lagen = info["lagen"] as List<*>

        val paginaModel = object : DefaultTableModel(arrayOf("Importeren", "Pagina", "Niveau", "Verdieping", "Lokalen", "Trappen", "Vleugels", "Schaal"), 0) {
            override fun getColumnClass(c: Int) = when (c) { 0 -> java.lang.Boolean::class.java; 3 -> Integer::class.java; else -> String::class.java }
            override fun isCellEditable(r: Int, c: Int) = c == 0 || c == 3
        }
        for (p in paginas) {
            p as Map<*, *>
            paginaModel.addRow(arrayOf(
                p["importeren"] == true, "${(p["nr"] as Double).toInt() + 1}", p["niveau"], (p["verdieping"] as? Double)?.toInt() ?: 0,
                "${(p["lokalen"] as Double).toInt()}", "${(p["trappenhallen"] as Double).toInt()}", p["vleugels"] ?: "", p["schaal"]
            ))
        }
        val laagModel = object : DefaultTableModel(arrayOf("Verbergen", "CAD-laag"), 0) {
            override fun getColumnClass(c: Int) = if (c == 0) java.lang.Boolean::class.java else String::class.java
            override fun isCellEditable(r: Int, c: Int) = c == 0
        }
        for (l in lagen) { l as Map<*, *>; laagModel.addRow(arrayOf(l["standaardUit"] == true, l["naam"])) }

        val code = JTextField(app.project.gebouwNamen.keys.firstOrNull() ?: "A", 8)
        val naam = JTextField(pdf.nameWithoutExtension, 22)
        val trappen = JCheckBox("Labels zoals II-2 worden een trappenhal \"Trap II\" (nakijken)", true)
        val vleugels = JCheckBox("Vleugelletter voor elk lokaalnummer (bv. C.212), als het plan vleugels heeft", true)
        val gangen = JCheckBox("Gangen automatisch herkennen uit het plan (geen AI; vereist numpy/scipy/scikit-image)", true)

        val paginaTabel = JTable(paginaModel).apply { preferredScrollableViewportSize = Dimension(640, 170) }
        val laagTabel = JTable(laagModel).apply { preferredScrollableViewportSize = Dimension(640, 150) }
        laagTabel.columnModel.getColumn(0).maxWidth = 80
        paginaTabel.columnModel.getColumn(0).maxWidth = 80

        val paneel = JPanel()
        paneel.layout = BoxLayout(paneel, BoxLayout.Y_AXIS)
        paneel.add(formulier("Gebouwcode", code, "Gebouwnaam", naam))
        paneel.add(JScrollPane(paginaTabel).apply { border = TitledBorder("Pagina's (verdieping aanpasbaar)") })
        paneel.add(JScrollPane(laagTabel).apply { border = TitledBorder("CAD-lagen: verberg wat geen deel van de verdieping is (arcering, daken, aanzichten…)") })
        paneel.add(JPanel(GridLayout(0, 1)).apply { add(trappen); add(vleugels); add(gangen) })

        if (JOptionPane.showConfirmDialog(app, paneel, "PDF-plan importeren: ${pdf.name}", JOptionPane.OK_CANCEL_OPTION, JOptionPane.PLAIN_MESSAGE) != JOptionPane.OK_OPTION) return
        val g = code.text.trim()
        if (g.isBlank() || '/' in g) { fout("Geef een gebouwcode zonder \"/\"."); return }
        val gekozen = (0 until paginaModel.rowCount).filter { paginaModel.getValueAt(it, 0) == true }
        if (gekozen.isEmpty()) { fout("Kies minstens één pagina."); return }
        val verdiepingen = gekozen.map { paginaModel.getValueAt(it, 3) as Int }
        if (verdiepingen.toSet().size != verdiepingen.size) { fout("Twee pagina's hebben dezelfde verdieping."); return }

        val instellingen = linkedMapOf<String, Any?>(
            "gebouw" to g, "gebouwNaam" to naam.text.trim().ifBlank { g },
            "paginas" to gekozen.map { linkedMapOf("nr" to (paginaModel.getValueAt(it, 1) as String).toInt() - 1, "verdieping" to paginaModel.getValueAt(it, 3) as Int) },
            "lagenUit" to (0 until laagModel.rowCount).filter { laagModel.getValueAt(it, 0) == true }.map { laagModel.getValueAt(it, 1) },
            "trappenhallen" to trappen.isSelected, "vleugels" to vleugels.isSelected, "gangen" to gangen.isSelected,
            "profielen" to app.project.profielen.toList(), "dpi" to 150
        )
        val uitmap = File(pdf.absoluteFile.parentFile, "${pdf.nameWithoutExtension}-kaart")
        if (File(uitmap, "kaart.json").exists() &&
            JOptionPane.showConfirmDialog(app, "${uitmap.path} bestaat al. Overschrijven?", "Importeren", JOptionPane.YES_NO_OPTION) != JOptionPane.YES_OPTION) return
        uitmap.mkdirs()
        val instBestand = File.createTempFile("import", ".json").apply { writeText(Json.schrijf(instellingen)); deleteOnExit() }

        metWachten("Plannen renderen en lokalen zoeken…", { Python.voerUit("importeer_pdf.py", "maak", pdf.path, uitmap.path, instBestand.path) }) { r ->
            if (!r.ok) { fout(r.fout); return@metWachten }
            val res = r.json as Map<*, *>
            if (!app.openKaart(File(res["kaart"] as String))) return@metWachten
            val meldingen = (res["meldingen"] as List<*>).joinToString("\n") { "• $it" }
            JOptionPane.showMessageDialog(app,
                "${(res["plannen"] as Double).toInt()} verdieping(en), ${(res["lokalen"] as Double).toInt()} lokalen en ${(res["trappen"] as Double).toInt()} trappenhallen ingelezen.\n" +
                    "Opgeslagen in ${uitmap.path}\n\n" +
                    (if (meldingen.isNotEmpty()) "$meldingen\n\n" else "") +
                    "Volgende stappen:\n" +
                    "1. Kijk de lokalen na (verwijder labels op daken, pas namen aan in het tabblad Node).\n" +
                    "2. Kijk de automatisch herkende gangen na (vooral drukke zones); teken zelf bij waar nodig.\n" +
                    "3. Kies \"Kaart > Controleer netwerk\" en werk de meldingen af voor je opslaat.",
                "PDF geïmporteerd", JOptionPane.INFORMATION_MESSAGE)
        }
    }

    private fun fout(s: String) = JOptionPane.showMessageDialog(app, s, "PDF importeren", JOptionPane.ERROR_MESSAGE)

    /** Voert [werk] uit in de achtergrond met een wachtvenster, daarna [klaar] in het venster. */
    private fun <T> metWachten(titel: String, werk: () -> T, klaar: (T) -> Unit) = wachtend(app, titel, werk, klaar)
}

fun <T> wachtend(app: Hoofdvenster, titel: String, werk: () -> T, klaar: (T) -> Unit) {
    val venster = JDialog(app, titel, true)
    venster.add(JPanel(BorderLayout(0, 8)).apply {
        border = EmptyBorder(14, 18, 14, 18)
        add(JLabel(titel), BorderLayout.NORTH)
        add(JProgressBar().apply { isIndeterminate = true }, BorderLayout.CENTER)
    })
    venster.pack()
    venster.setLocationRelativeTo(app)
    venster.defaultCloseOperation = JDialog.DO_NOTHING_ON_CLOSE
    Thread {
        val resultaat = try { Result.success(werk()) } catch (e: Exception) { Result.failure(e) }
        SwingUtilities.invokeLater {
            venster.dispose()
            resultaat.onSuccess(klaar).onFailure {
                JOptionPane.showMessageDialog(app, "Fout: ${it.message}", titel, JOptionPane.ERROR_MESSAGE)
            }
        }
    }.start()
    venster.isVisible = true
}
