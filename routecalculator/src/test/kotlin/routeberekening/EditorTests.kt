package routeberekening

import routeberekening.editor.Json
import routeberekening.editor.Plan
import routeberekening.editor.Project
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import routeberekening.editor.ENode
import routeberekening.editor.EVerbinding
import routeberekening.editor.Voorbeeld
import routeberekening.editor.nieuweId
import routeberekening.editor.verbindTrappenEnLiften
import routeberekening.model.NodeType
import routeberekening.editor.controle
import routeberekening.editor.naarCampus
import routeberekening.editor.node
import routeberekening.model.Profiel
import routeberekening.zoeken.Routezoeker
import routeberekening.editor.routeTekst
import routeberekening.editor.Export

// Testen voor de editor, per stap.

fun kaartTests() {
    println("--- Stap 4: kaarten inladen en opslaan")
    val json = mapOf("a" to listOf(1.0, "twee \"x\"", null, true), "b" to mapOf("c" to 2.5))
    controleer("Json heen en terug", Json.lees(Json.schrijf(json)) == json)

    val map = kotlin.io.path.createTempDirectory("kaart").toFile()
    ImageIO.write(BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB), "png", File(map, "plan0.png"))
    val p = Project()
    p.gebouwNamen["B"] = "Blok B"
    val plan = Plan("B", 0, File(map, "plan0.png"), 0, 0, 0.025, true)
    controleer("Afbeelding inladen", plan.laadBeeld() && plan.breedte == 400 && plan.hoogte == 300)
    p.plannen += plan
    val f = File(map, "kaart.json")
    p.opslaan(f)
    controleer("Afbeelding relatief opgeslagen", f.readText().contains("\"afbeelding\":\"plan0.png\""))
    val (terug, waarschuwingen) = Project.open(f)
    val t = terug.plannen.single()
    controleer("Plan terug geopend", waarschuwingen.isEmpty() && t.beeld != null && t.metersPerPixel == 0.025 && terug.gebouwNaam("B") == "Blok B")
    map.deleteRecursively()
}

fun nodeTests() {
    println("--- Stap 5: nodes")
    val v = Voorbeeld.project()
    controleer("Voorbeeld: 26 nodes en 28 verbindingen", v.nodes.size == 26 && v.verbindingen.size == 28)
    controleer("Nieuwe id", v.nieuweId("kaai", 1, NodeType.ROUTE) == "1_r1")

    val p = Project()
    p.plannen += Plan("A", 0, null, 100, 100, 0.1, true)
    for (vd in 0..2) p.nodes += ENode(p.nieuweId("A", vd, NodeType.TRAP), "A", NodeType.TRAP, vd, 10.0, 10.0, "Trap A")
    controleer("Trappen met dezelfde naam verbinden", p.verbindTrappenEnLiften() == 2 && p.verbindTrappenEnLiften() == 0)

    val f = File.createTempFile("kaart", ".json")
    v.nodes.first { it.id == "0_deurB" }.gesloten = true
    v.opslaan(f)
    val (terug, _) = Project.open(f)
    controleer("Nodes opslaan en openen", terug.nodes.size == 26 && terug.verbindingen.size == 28 &&
        terug.nodes.first { it.id == "0_lokF" }.toegang == setOf("leerkracht") && terug.nodes.first { it.id == "0_deurB" }.gesloten)
    f.delete()
}

fun koppelingTests() {
    println("--- Stap 6: kaart naar calculator")
    val v = Voorbeeld.project()
    val z = Routezoeker(v.naarCampus().netwerk())
    controleer("Voorbeeld via kaart: A -> B (14)", z.zoek("kaai/0_lokA", "kaai/0_lokB", Profiel.LEERLING), 14.0,
        listOf("0_lokA", "0_deurA", "0_g1", "0_g2", "0_deurB", "0_lokB"))
    controleer("Voorbeeld via kaart: A -> G (59)", z.zoek("kaai/0_lokA", "kaai/2_lokG", Profiel.LEERLING), 59.0,
        listOf("0_lokA", "0_deurA", "0_g1", "0_trapA", "1_trapA", "2_trapA", "2_g1", "2_g3", "2_deurG", "2_lokG"))
    controleer("Voorbeeld via kaart: rolstoel (84)", z.zoek("kaai/0_lokA", "kaai/1_lokE", Profiel.ROLSTOEL)?.totaleKost == 84.0)
    controleer("Controle voorbeeld: geen fouten", v.controle().isEmpty(), v.controle().toString())
    v.verbindingen += EVerbinding("kaai/0_lokA", "kaai/0_g1")
    v.nodes += ENode("9_r1", "kaai", NodeType.ROUTE, 0, 1.0, 1.0)
    val m = v.controle()
    controleer("Controle vindt fouten", m.any { "0_lokA" in it } && m.any { "Losse groep" in it }, m.toString())
}

fun routeTests() {
    println("--- Stap 7: route-invoer en aanwijzingen")
    val v = Voorbeeld.project()
    val r = Routezoeker(v.naarCampus().netwerk()).zoek("kaai/0_lokA", "kaai/2_lokG", Profiel.LEERLING)!!
    val tekst = routeTekst(v, r, "leerling")
    controleer("Routetekst", "3. Neem Trap A naar verdieping 2" in tekst && "ca. 90 m" in tekst, "\n$tekst")
}

fun exportTests() {
    println("--- Stap 8: uitvoer")
    val v = Voorbeeld.project()
    val r = Routezoeker(v.naarCampus().netwerk()).zoek("kaai/0_lokA", "kaai/2_lokG", Profiel.LEERLING)!!
    val map = kotlin.io.path.createTempDirectory("route").toFile()
    val bestanden = Export.schrijf(v, r, r.nodes.map { v.node(it.sleutel)!! }, "leerling", map)
    controleer("Export: png per verdieping, txt en json",
        bestanden.map { it.name } == listOf("route_kaai_v0.png", "route_kaai_v2.png", "route.txt", "route.json"),
        "(${bestanden.map { it.name }})")
    controleer("Export: json leesbaar", (Json.lees(File(map, "route.json").readText()) as Map<*, *>)["totaleKost"] == 59.0)
    map.deleteRecursively()
}
