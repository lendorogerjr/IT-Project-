package be.ehb.binnennav

import be.ehb.binnennav.model.AnkerLader
import be.ehb.binnennav.model.GebouwFout
import be.ehb.binnennav.model.GebouwLader
import be.ehb.binnennav.model.Gebruiker
import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.model.PlattegrondLader
import be.ehb.binnennav.model.Profiel
import be.ehb.binnennav.model.RouteOverzicht
import be.ehb.binnennav.model.Vec2
import be.ehb.binnennav.model.Verbinding
import java.io.File
import kotlin.coroutines.Continuation
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.coroutines.startCoroutine
import kotlin.math.abs
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun bijna(a: Float, b: Float, marge: Float = 0.01f) = assertTrue(abs(a - b) < marge, "$a ≠ $b")

/** Unit tests voor het inlezen van gebouw.json (formaat "binnennav-graaf"). */
class GebouwLaderTest {
    private val eenKnoop = """[{"id":"A","naam":"A1","soort":"lokaal","verdieping":0,"x":0,"z":0}]"""

    private fun bestand(
        knopen: String = eenKnoop,
        verbindingen: String = "[]",
        extra: String = "",
        formaat: String = "binnennav-graaf",
        versie: Int = 1,
        gebouwNaam: String = "Kaai",
    ) = """{"formaat":"$formaat","versie":$versie,"gebouw":{"id":"kaai","naam":"$gebouwNaam"},$extra
        "knopen":$knopen,"verbindingen":$verbindingen}"""

    @Test
    fun geldigBestandWordtVolledigGelezen() {
        val g = GebouwLader.lees(
            bestand(
                knopen = """[
                    {"id":"A","naam":"A1","soort":"lokaal","verdieping":0,"x":0,"z":0,"qr":{"normaal":[0,2]},"kleur":"rood"},
                    {"id":"P","naam":"Personeel","soort":"gang","verdieping":0,"x":3,"z":4,"toegang":["leerkracht","directie"],"gesloten":true}
                ]""",
                verbindingen = """[{"van":"A","naar":"P"}]""",
                extra = """"verdiepingen":[
                    {"niveau":0,"naam":"Gelijkvloers","plan":{"bestand":"k0.png","breedtePx":100,"hoogtePx":50,"meterPerPixel":0.5,"oorsprongPx":[10,20]}},
                    {"niveau":1,"naam":"Eerste","plan":{"bestand":"k1.png","breedtePx":100,"hoogtePx":50,"meterPerPixel":0}}
                ],""",
            ),
        )
        assertEquals("Kaai", g.gebouwNaam)
        assertEquals("Gelijkvloers", g.naam(0))
        assertEquals("Verdieping 5", g.naam(5))
        // De QR-richting wordt genormaliseerd.
        assertEquals(Vec2(0f, 1f), g.knopen.getValue("A").qrNormaal)
        // Onbekende profielnamen worden genegeerd, de bekende blijven.
        val p = g.knopen.getValue("P")
        assertEquals(setOf(Profiel.leerkracht), p.toegang)
        assertTrue(p.gesloten)
        // Een plan met meterPerPixel 0 is onbruikbaar en valt weg.
        assertEquals(setOf(0), g.plannen.keys)
        val plan = g.plannen.getValue(0)
        bijna(plan.pixelX(5f), 20f)   // 5 / 0,5 + 10
        bijna(plan.pixelY(5f), 30f)   // 5 / 0,5 + 20
    }

    @Test
    fun gebouwZonderNaamGebruiktHetId() {
        assertEquals("kaai", GebouwLader.lees(bestand(gebouwNaam = "")).gebouwNaam)
    }

    @Test
    fun ouderVersieWordtAanvaard() {
        assertEquals(1, GebouwLader.lees(bestand(versie = 0)).knopen.size)
    }

    @Test
    fun foutInBestandGeeftGebouwFoutEnGeenCrash() {
        val fouten = listOf(
            "{ dit is geen json",
            bestand(formaat = "iets-anders"),
            bestand(versie = 2),
            bestand(knopen = "[]"),
            bestand(knopen = """[{"id":"A","naam":"A","soort":"kantoor","verdieping":0,"x":0,"z":0}]"""),
            bestand(knopen = """[{"id":"A","naam":"A","soort":"lokaal","verdieping":0,"x":0,"z":0},
                                 {"id":"A","naam":"B","soort":"lokaal","verdieping":0,"x":1,"z":0}]"""),
            bestand(verbindingen = """[{"van":"A","naar":"Z"}]"""),
            bestand(knopen = """[{"id":"A","naam":"A","soort":"lokaal","verdieping":0,"x":0,"z":0,"qr":{"normaal":[1,0,0]}}]"""),
            bestand(knopen = """[{"id":"A","naam":"A","soort":"lokaal","verdieping":0,"x":0,"z":0,"qr":{"normaal":[0,0]}}]"""),
            """{"formaat":"binnennav-graaf","versie":1,"knopen":[],"verbindingen":[]}""",
        )
        for (tekst in fouten) assertFailsWith<GebouwFout>(tekst) { GebouwLader.lees(tekst) }
    }
}

/** A* en zoeken op de graaf, met kleine graafjes waarvan we de uitkomst met de hand kennen. */
class GraafTest {
    private fun k(id: String, x: Float, z: Float, v: Int = 0, soort: KnoopSoort = KnoopSoort.gang) =
        Knoop(id, id, soort, x, z, v)

    @Test
    fun aSterKiestDeKortsteEnNietDeEersteWeg() {
        val g = Graaf(
            listOf(k("A", 0f, 0f), k("B", 10f, 0f), k("C", 5f, 1f), k("D", 5f, -8f)),
            listOf(Verbinding("A", "D"), Verbinding("D", "B"), Verbinding("A", "C"), Verbinding("C", "B"),
                Verbinding("A", "B", kost = 50f)),
        )
        val route = assertNotNull(g.kortsteRoute("A", "B"))
        assertEquals(listOf("A", "C", "B"), route.map { it.id })
        bijna(g.lengte(route), 2 * sqrt(26f))
    }

    @Test
    fun expliciteKostWintVanDeAfstand() {
        val g = Graaf(
            listOf(k("A", 0f, 0f), k("B", 10f, 0f), k("C", 5f, 0f)),
            listOf(Verbinding("A", "C"), Verbinding("C", "B"), Verbinding("A", "B", kost = 1f)),
        )
        assertEquals(listOf("A", "B"), g.kortsteRoute("A", "B")!!.map { it.id })
    }

    @Test
    fun randgevallenGevenNullOfEenPunt() {
        val g = Graaf(listOf(k("A", 0f, 0f), k("B", 1f, 0f), k("Eiland", 5f, 5f)), listOf(Verbinding("A", "B")))
        assertNull(g.kortsteRoute("A", "Eiland"))
        assertNull(g.kortsteRoute("A", "bestaat-niet"))
        assertNull(g.kortsteRoute("bestaat-niet", "A"))
        assertEquals(listOf("A"), g.kortsteRoute("A", "A")!!.map { it.id })
    }

    @Test
    fun verbindingNaarOnbekendeKnoopWordtGenegeerd() {
        val g = Graaf(listOf(k("A", 0f, 0f), k("B", 1f, 0f)), listOf(Verbinding("A", "X"), Verbinding("A", "B")))
        assertEquals(listOf("A", "B"), g.kortsteRoute("A", "B")!!.map { it.id })
    }

    @Test
    fun geslotenKnoopWordtOokZonderGebruikerVermeden() {
        // Knoop.gesloten: "geen enkele route gaat erdoor", ook als er geen gebruiker wordt meegegeven.
        val g = Graaf(
            listOf(k("A", 0f, 0f), k("Dicht", 5f, 0f).copy(gesloten = true), k("Om", 5f, 10f), k("B", 10f, 0f)),
            listOf(Verbinding("A", "Dicht"), Verbinding("Dicht", "B"), Verbinding("A", "Om"), Verbinding("Om", "B")),
        )
        assertEquals(listOf("A", "Om", "B"), g.kortsteRoute("A", "B")!!.map { it.id })
    }

    @Test
    fun doelVoorPersoneelEnkelVoorDocent() {
        val g = Graaf(
            listOf(k("A", 0f, 0f), Knoop("Lerarenkamer", "L", KnoopSoort.lokaal, 5f, 0f, 0, toegang = setOf(Profiel.leerkracht))),
            listOf(Verbinding("A", "Lerarenkamer")),
        )
        assertNull(g.kortsteRoute("A", "Lerarenkamer", gebruiker = Gebruiker()))
        assertNotNull(g.kortsteRoute("A", "Lerarenkamer", gebruiker = Gebruiker(docent = true)))
    }

    @Test
    fun verdiepingWisselKostEnTrapTeltNietInDeLengte() {
        val a = k("A", 0f, 0f, 0); val t0 = k("T0", 3f, 4f, 0, KnoopSoort.trap)
        val t1 = k("T1", 3f, 4f, 2, KnoopSoort.trap); val b = k("B", 3f, 10f, 2)
        assertEquals(2 * Graaf.KOST_PER_VERDIEPING, Graaf.afstand(t0, t1))
        assertEquals(11f, Graaf(listOf(a, t0, t1, b), emptyList()).lengte(listOf(a, t0, t1, b)))
    }

    @Test
    fun gebruikerProfielen() {
        assertEquals(setOf(Profiel.leerling), Gebruiker().profielen)
        assertEquals(setOf(Profiel.leerkracht, Profiel.rolstoel), Gebruiker(docent = true, rolstoel = true).profielen)
        assertTrue(Gebruiker().magTrap && !Gebruiker().magLift)
        assertTrue(!Gebruiker(rolstoel = true).magTrap && Gebruiker(rolstoel = true).magLift)
        assertNull(Profiel.van("directie"))
    }

    @Test
    fun natuurlijkeSorteringZoalsFinder() {
        val namen = listOf("B10", "B2", "b1", "A100", "A20")
        assertEquals(
            listOf("A20", "A100", "b1", "B2", "B10"),
            namen.sortedWith { x, y -> Graaf.natuurlijkeVergelijking(x, y) },
        )
        assertEquals(0, Graaf.natuurlijkeVergelijking("B02", "B2"))
    }

    @Test
    fun zoekenNegeertSpatiesPuntenEnHoofdletters() {
        val g = Graaf(
            listOf(
                Knoop("x1", "B40", KnoopSoort.lokaal, 0f, 0f, 0),
                Knoop("x2", "B4", KnoopSoort.lokaal, 0f, 0f, 0),
                Knoop("x3", "A14", KnoopSoort.lokaal, 0f, 0f, 0),
                Knoop("x4", "B4 gang", KnoopSoort.gang, 0f, 0f, 0),
            ),
            emptyList(),
        )
        for (zoek in listOf("b 4", "B4", "b.4")) assertEquals(listOf("B4", "B40"), g.zoekLokalen(zoek).map { it.naam }, zoek)
        // Leeg zoekveld: alle lokalen (geen gangen), natuurlijk gesorteerd.
        assertEquals(listOf("A14", "B4", "B40"), g.zoekLokalen(" ").map { it.naam })
        assertTrue(g.zoekLokalen("Z99").isEmpty())
    }

    @Test
    fun enkelKnopenMetQrZijnStartpunten() {
        val g = Graaf(
            listOf(Knoop("A", "A2", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(1f, 0f)), Knoop("B", "A1", KnoopSoort.lokaal, 0f, 0f, 0)),
            emptyList(),
        )
        assertEquals(listOf("A"), g.qrKnopen.map { it.id })
    }
}

/** Afstand, tijd en verdiepingen op het overzichtsscherm. */
class RouteOverzichtTest {
    private fun k(id: String, z: Float, v: Int, soort: KnoopSoort = KnoopSoort.gang) = Knoop(id, id, soort, 0f, z, v)

    @Test
    fun routeOverDrieVerdiepingen() {
        val route = listOf(
            k("A", 0f, 0), k("T0", 13f, 0, KnoopSoort.trap), k("T1", 13f, 1, KnoopSoort.trap),
            k("T2", 13f, 2, KnoopSoort.trap), k("B", 26f, 2),
        )
        val o = RouteOverzicht(route, Graaf(route, emptyList()))
        bijna(o.meter, 26f)
        assertEquals(2, o.verdiepingWissels)
        assertEquals(80, o.seconden)        // 26 m / 1,3 m/s + 2 × 30 s
        assertEquals(2, o.minuten)          // naar boven afgerond
        assertEquals(listOf(0, 1, 2), o.delen.map { it.verdieping })
        assertEquals(listOf(2, 1, 2), o.delen.map { it.knopen.size })
        assertTrue(o.gebruiktTrap)
        assertTrue(!o.gebruiktLift)
    }

    @Test
    fun minutenWordenNaarBovenAfgerond() {
        fun minuten(meter: Float): Int {
            val r = listOf(k("A", 0f, 0), k("B", meter, 0))
            return RouteOverzicht(r, Graaf(r, emptyList())).minuten
        }
        assertEquals(0, minuten(13f))   // 10 s: "minder dan een minuut"
        assertEquals(1, minuten(78f))   // 60 s
        assertEquals(2, minuten(80f))   // 62 s
    }
}

/** Vectorkaart kaart.json (formaat "binnennav-kaart"). */
class PlattegrondTest {
    @Test
    fun kaartWordtGelezen() {
        val p = PlattegrondLader.lees(
            """{"formaat":"binnennav-kaart","versie":1,"nieuw":true,"verdiepingen":[{"niveau":0,
                "ruimtes":[{"soort":"lokaal","naam":"A1","punten":[0,0,1,0,1,1],"label":[0.5,0.5]}]}]}""",
        )
        assertEquals("A1", p.verdieping(0)!!.ruimtes.single().naam)
        assertNull(p.verdieping(3))
    }

    @Test
    fun foutieveKaartGeeftGebouwFout() {
        for (tekst in listOf(
            "niet json",
            """{"formaat":"binnennav-graaf","versie":1,"verdiepingen":[]}""",
            """{"formaat":"binnennav-kaart","versie":2,"verdiepingen":[]}""",
        )) assertFailsWith<GebouwFout>(tekst) { PlattegrondLader.lees(tekst) }
    }

    @Test
    fun echteKaartVanDeKaaiLaadt() {
        val p = PlattegrondLader.lees(File("src/commonMain/composeResources/files/kaart.json").readText())
        assertTrue(p.verdiepingen.isNotEmpty())
        assertNotNull(p.verdieping(0))
    }
}

/** ankers.json: foto's van bordjes voor de AR. */
class AnkerLaderTest {
    /** Voert een suspend-functie uit die nooit echt wacht (genoeg voor [AnkerLader.laad]). */
    private fun <T> direct(blok: suspend () -> T): T {
        var uitkomst: Result<T>? = null
        blok.startCoroutine(Continuation(EmptyCoroutineContext) { uitkomst = it })
        return uitkomst!!.getOrThrow()
    }

    private val json = """{"ankers":[
        {"knoop":"A","bestand":"a.png","breedte":0.3},
        {"knoop":"B","bestand":"b.png","breedte":5},
        {"bestand":"c.png","breedte":0.3},
        {"knoop":"D","bestand":"d.png","breedte":"breed"},
        {"knoop":"Onbekend","bestand":"e.png","breedte":0.3},
        {"knoop":"Kapot","bestand":"kapot.png","breedte":0.3}
    ]}"""

    @Test
    fun ongeldigeAnkersWordenOvergeslagen() {
        assertEquals(
            listOf(Triple("A", "a.png", 0.3f), Triple("Onbekend", "e.png", 0.3f), Triple("Kapot", "kapot.png", 0.3f)),
            AnkerLader.lees(json),
        )
        assertTrue(AnkerLader.lees("""{"uitleg":"leeg"}""").isEmpty())
        assertTrue(AnkerLader.lees(File("src/commonMain/composeResources/files/ankers/ankers.json").readText()).isEmpty())
    }

    @Test
    fun ladenSlaatOnbekendeKnopenEnOnleesbareBestandenOver() {
        val graaf = Graaf(listOf("A", "Kapot").map { Knoop(it, it, KnoopSoort.lokaal, 0f, 0f, 0) }, emptyList())
        val ankers = direct {
            AnkerLader.laad(json, graaf) { bestand ->
                if (bestand == "kapot.png") error("bestand ontbreekt") else byteArrayOf(1, 2, 3)
            }
        }
        assertEquals(listOf("A:a.png"), ankers.map { it.naam })
        assertEquals(3, ankers.single().beeld.size)
    }
}
