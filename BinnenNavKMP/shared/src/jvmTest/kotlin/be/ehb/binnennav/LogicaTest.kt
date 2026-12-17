package be.ehb.binnennav

import be.ehb.binnennav.model.GebouwLader
import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.Gebruiker
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.model.Profiel
import be.ehb.binnennav.model.RouteOverzicht
import be.ehb.binnennav.model.Vec2
import be.ehb.binnennav.model.Verbinding
import be.ehb.binnennav.nav.Afslag
import be.ehb.binnennav.nav.PlanUitlijning
import be.ehb.binnennav.nav.Punt3
import be.ehb.binnennav.nav.RouteVolger
import be.ehb.binnennav.nav.StartpuntMeting
import java.io.File
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Eén testbestand voor de gedeelde logica: plattegrond, A*, uitlijning en instructies. */
class LogicaTest {
    private fun bijna(a: Float, b: Float) = assertTrue(abs(a - b) < 0.01f, "$a ≠ $b")

    @Test
    fun kaaiLaadtEnVindtRouteOverVerdiepingen() {
        val graaf = GebouwLader.lees(File("src/commonMain/composeResources/files/gebouw.json").readText())
        assertTrue(graaf.lokalen.size > 400)
        val start = graaf.qrKnopen.first { it.verdieping == 0 }
        val doel = graaf.lokalen.first { it.verdieping == 2 }
        val route = assertNotNull(graaf.kortsteRoute(start.id, doel.id))
        assertEquals(start.id, route.first().id)
        assertEquals(doel.id, route.last().id)
        val o = RouteOverzicht(route, graaf)
        assertEquals(2, o.verdiepingWissels)
        assertTrue(o.gebruiktTrap)
        println("${start.naam} → ${doel.naam}: ${o.meter.toInt()} m, ${o.minuten} min, ${route.size} punten")
    }

    @Test
    fun zonderTrappenVermijdtTrap() {
        val k = listOf(
            Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0),
            Knoop("T0", "Trap", KnoopSoort.trap, 5f, 0f, 0),
            Knoop("T1", "Trap", KnoopSoort.trap, 5f, 0f, 1),
            Knoop("L0", "Lift", KnoopSoort.lift, 0f, 20f, 0),
            Knoop("L1", "Lift", KnoopSoort.lift, 0f, 20f, 1),
            Knoop("B", "B", KnoopSoort.lokaal, 5f, 2f, 1),
        )
        val v = listOf(Verbinding("A", "T0"), Verbinding("T0", "T1"), Verbinding("T1", "B"),
            Verbinding("A", "L0"), Verbinding("L0", "L1"), Verbinding("L1", "B"))
        val g = Graaf(k, v)
        assertEquals(listOf("A", "T0", "T1", "B"), g.kortsteRoute("A", "B")!!.map { it.id })
        assertEquals(listOf("A", "L0", "L1", "B"), g.kortsteRoute("A", "B", zonderTrappen = true)!!.map { it.id })
        assertEquals(listOf("A", "L0", "L1", "B"), g.kortsteRoute("A", "B", gebruiker = Gebruiker(rolstoel = true))!!.map { it.id })
        // Student: geen lift; docent: mag beide (kortste = trap).
        assertEquals(listOf("A", "T0", "T1", "B"), g.kortsteRoute("A", "B", gebruiker = Gebruiker())!!.map { it.id })
        assertEquals(listOf("A", "T0", "T1", "B"), g.kortsteRoute("A", "B", gebruiker = Gebruiker(docent = true))!!.map { it.id })
        // Zonder trap (trap dicht) geraakt een student niet boven, een docent wel via de lift.
        val trapDicht = Graaf(k.map { if (it.id == "T0") it.copy(gesloten = true) else it }, v)
        assertEquals(null, trapDicht.kortsteRoute("A", "B", gebruiker = Gebruiker()))
        assertEquals(listOf("A", "L0", "L1", "B"), trapDicht.kortsteRoute("A", "B", gebruiker = Gebruiker(docent = true))!!.map { it.id })
    }

    @Test
    fun profielBepaaltToegang() {
        // Korte weg via een personeelsgang (P), lange weg via de gewone gang (G).
        val k = listOf(
            Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0),
            Knoop("P", "Personeel", KnoopSoort.gang, 5f, 0f, 0, toegang = setOf(Profiel.leerkracht)),
            Knoop("G", "Gang", KnoopSoort.gang, 5f, 10f, 0),
            Knoop("B", "B", KnoopSoort.lokaal, 10f, 0f, 0),
        )
        val v = listOf(Verbinding("A", "P"), Verbinding("P", "B"), Verbinding("A", "G"), Verbinding("G", "B"))
        val g = Graaf(k, v)
        assertEquals(listOf("A", "P", "B"), g.kortsteRoute("A", "B", gebruiker = Gebruiker(docent = true))!!.map { it.id })
        assertEquals(listOf("A", "G", "B"), g.kortsteRoute("A", "B", gebruiker = Gebruiker())!!.map { it.id })
        // Gesloten gang: ook leerkrachten moeten om.
        val dicht = Graaf(k.map { if (it.id == "P") it.copy(gesloten = true) else it }, v)
        assertEquals(listOf("A", "G", "B"), dicht.kortsteRoute("A", "B", gebruiker = Gebruiker(docent = true))!!.map { it.id })
    }

    @Test
    fun uitlijningDraaitPlanNaarWereld() {
        // QR op het plan kijkt naar +z (de gang in); in de wereld kijkt hij naar +x.
        val knoop = Knoop("B1", "B1", KnoopSoort.lokaal, 1f, -1f, 0, Vec2(0f, 1f))
        val meting = StartpuntMeting("B1", Punt3(10f, 1.4f, 5f), Punt3(1f, 0f, 0f))
        val u = PlanUitlijning(knoop, meting, vloerHoogte = 0f)
        val anker = u.wereldPunt(Vec2(1f, -1f))
        bijna(anker.x, 10f); bijna(anker.y, 0f); bijna(anker.z, 5f)
        // 2 m de gang in op het plan = 2 m langs de wereldnormaal.
        val p = u.wereldPunt(Vec2(1f, 1f))
        bijna(p.x, 12f); bijna(p.z, 5f)
        // Terug naar het plan (voor de kaart): zelfde punt, en de wereldnormaal wordt de plannormaal.
        val terug = u.planPunt(Punt3(12.3f, 1f, 4.2f))
        val heen = u.wereldPunt(terug)
        bijna(heen.x, 12.3f); bijna(heen.z, 4.2f)
        val r = u.planRichting(1f, 0f)
        bijna(r.x, 0f); bijna(r.z, 1f)
    }

    @Test
    fun kaaiHeeftEenPlanPerVerdieping() {
        val graaf = GebouwLader.lees(File("src/commonMain/composeResources/files/gebouw.json").readText())
        assertEquals((-1..5).toSet(), graaf.plannen.keys)
        val p = assertNotNull(graaf.plannen[0])
        assertEquals("kaai_0.png", p.bestand)
        // Elk lokaal ligt binnen de afbeelding van zijn verdieping.
        for (k in graaf.lokalen) {
            val plan = assertNotNull(graaf.plannen[k.verdieping])
            assertTrue(plan.pixelX(k.x) in 0f..plan.breedtePx.toFloat() && plan.pixelY(k.z) in 0f..plan.hoogtePx.toFloat(), k.id)
        }
    }

    @Test
    fun instructieZietBochtRechtsaf() {
        // Naar "boven" op het plan (−z), dan naar rechts (+x) = rechtsaf.
        val v = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(0f, 0f, -10f), Punt3(5f, 0f, -10f)))
        val i = v.instructie(0f)
        assertEquals(Afslag.rechts, i.afslag)
        assertEquals(10, i.meter)
        assertEquals(Afslag.rechtdoor, v.instructie(11f).afslag)
        // Chevron wijst langs zijn −z: de eerste moet naar −z kijken, dus hoek 0.
        bijna(v.chevrons.first().hoek, 0f)
    }

    @Test
    fun instructieKondigtKorteTweedeBochtAan() {
        // Rechtsaf na 10 m, 4 m later linksaf: die tweede bocht staat al als "daarna" in de eerste instructie.
        val v = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(0f, 0f, -10f), Punt3(4f, 0f, -10f), Punt3(4f, 0f, -20f)))
        val i = v.instructie(0f)
        assertEquals(Afslag.rechts, i.afslag)
        assertEquals(Afslag.links, i.daarna)
        // Ver uit elkaar: geen "daarna".
        val ver = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(0f, 0f, -10f), Punt3(30f, 0f, -10f), Punt3(30f, 0f, -20f)))
        assertEquals(null, ver.instructie(0f).daarna)
    }

    @Test
    fun afstandenWordenAfgerond() {
        assertEquals(7, be.ehb.binnennav.ui.afgerond(7))
        assertEquals(25, be.ehb.binnennav.ui.afgerond(23))
        assertEquals(60, be.ehb.binnennav.ui.afgerond(56))
    }
}

class QrTest {
    @Test
    fun leestQrInhoud() {
        assertEquals("A204", be.ehb.binnennav.nav.QrInhoud.knoopId(" binnennav:A204 "))
        assertEquals(null, be.ehb.binnennav.nav.QrInhoud.knoopId("https://ehb.be"))
        assertEquals(null, be.ehb.binnennav.nav.QrInhoud.knoopId("BINNENNAV:"))
    }
}

/** Hele AR-keten zonder toestel: QR-scan → bevestigen → route → pijlen → vloer gecorrigeerd → aankomst. */
class ArKetenTest {
    class NepAr : be.ehb.binnennav.nav.ArBediening {
        var routes = mutableListOf<List<be.ehb.binnennav.nav.Chevron>>()
        override fun zetLuisteraar(luisteraar: be.ehb.binnennav.nav.ArLuisteraar?) {}
        override fun toonRoute(chevrons: List<be.ehb.binnennav.nav.Chevron>, doel: Punt3, doelNaam: String) { routes.add(chevrons) }
        override fun zetZichtbaar(index: Int, zichtbaar: Boolean) {}
        override fun wis() {}
    }

    @Test
    fun pijlenVolgenDeVloerEnAankomstWerkt() {
        // Gang langs +x; de QR-code bij A kijkt de gang in (+z op het plan).
        val g = Graaf(
            listOf(
                Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(0f, 1f)),
                Knoop("G", "G", KnoopSoort.gang, 0f, 2f, 0),
                Knoop("B", "B", KnoopSoort.lokaal, 10f, 2f, 0),
            ),
            listOf(Verbinding("A", "G"), Verbinding("G", "B")),
        )
        val ar = NepAr()
        val m = be.ehb.binnennav.nav.NavModel(g, ar)
        // Wereld: QR op 1,4 m hoogte, muur kijkt naar +z; vloer nog onbekend.
        repeat(4) { m.opQr("A", Punt3(0f, 1.4f, 0f), Punt3(0f, 0f, 1f)) }
        assertTrue(m.scherm is be.ehb.binnennav.nav.Scherm.Bevestigen)
        m.bevestig()
        m.kiesBestemming(g.knopen.getValue("B"))
        m.startNavigatie()
        assertEquals(be.ehb.binnennav.nav.Scherm.Navigeren, m.scherm)
        bijna(ar.routes.last().first().positie.y, 0.04f) // geschat: 1,4 m onder de code

        // ARCore/ARKit vindt de vloer 10 cm lager: pijlen opnieuw, op de echte vloer.
        m.opFrame(Punt3(0f, 1.3f, 1f), 0f, 1f, -0.1f, true)
        assertEquals(2, ar.routes.size)
        bijna(ar.routes.last().first().positie.y, -0.06f)
        // Kleine ruis tekent niet opnieuw.
        m.opFrame(Punt3(0f, 1.3f, 1f), 0f, 1f, -0.12f, true)
        assertEquals(2, ar.routes.size)

        // Toestel naar de vloer kantelen = grote kaart; pas bij duidelijk rechtop weer camera.
        assertTrue(!m.toestelPlat)
        m.opFrame(Punt3(0f, 1.3f, 1f), 0f, 0.2f, -0.1f, true)
        assertTrue(m.toestelPlat)
        m.opFrame(Punt3(0f, 1.3f, 1f), 0f, 0.55f, -0.1f, true)
        assertTrue(m.toestelPlat)
        m.opFrame(Punt3(0f, 1.3f, 1f), 0f, 0.9f, -0.1f, true)
        assertTrue(!m.toestelPlat)

        // Gewandeld tot bij B (plan x=10, z=2 = wereld x=10, z=2).
        m.opFrame(Punt3(9.5f, 1.3f, 2f), 1f, 0f, -0.1f, true)
        assertTrue(m.scherm is be.ehb.binnennav.nav.Scherm.Aangekomen)
    }

    private fun bijna(a: Float, b: Float) = assertTrue(abs(a - b) < 0.01f, "$a ≠ $b")
}

/** Navigatiehulp: draaipijl als de route buiten beeld is, gelopen deel en volgende bocht op de kaart. */
class NavigatieHulpTest {
    @Test
    fun draaipijlWijstNaarDeRoute() {
        // Route recht vooruit (-z), camera in het begin.
        val v = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(0f, 0f, -10f)))
        val camera = Punt3(0f, 1.4f, 0f)
        v.werkBij(camera)
        assertTrue(abs(v.draaiNaarRoute(camera, 0f, -1f)) < 0.05f, "recht vooruit")
        // Je kijkt naar rechts (+x): de route ligt links van je → negatief.
        assertTrue(v.draaiNaarRoute(camera, 1f, 0f) < -1.4f, "naar links draaien")
        assertTrue(v.draaiNaarRoute(camera, -1f, 0f) > 1.4f, "naar rechts draaien")
        assertTrue(abs(v.draaiNaarRoute(camera, 0f, 1f)) > 3f, "omdraaien")
    }

    @Test
    fun gelopenDeelWordtGesplitst() {
        val lijn = listOf(Vec2(0f, 0f), Vec2(10f, 0f), Vec2(10f, 10f))
        val (gelopen, rest) = be.ehb.binnennav.ui.splits(lijn, 12f)
        assertEquals(listOf(Vec2(0f, 0f), Vec2(10f, 0f), Vec2(10f, 2f)), gelopen)
        assertEquals(listOf(Vec2(10f, 2f), Vec2(10f, 10f)), rest)
        assertEquals(lijn, be.ehb.binnennav.ui.splits(lijn, 0f).second)
    }

    @Test
    fun volgendeBochtSlaatGedaneBochtenOver() {
        val k = listOf(
            Knoop("a", "a", KnoopSoort.gang, 0f, 0f, 0),
            Knoop("b", "b", KnoopSoort.gang, 10f, 0f, 0),
            Knoop("c", "c", KnoopSoort.gang, 10f, 10f, 0),
            Knoop("d", "d", KnoopSoort.gang, 20f, 10f, 0),
        )
        assertEquals(Vec2(10f, 0f), be.ehb.binnennav.ui.volgendeBocht(k, 0f))
        assertEquals(Vec2(10f, 10f), be.ehb.binnennav.ui.volgendeBocht(k, 12f))
        assertEquals(null, be.ehb.binnennav.ui.volgendeBocht(k, 25f))
    }
}

class ZoekTest {
    @Test
    fun nummerZonderGebouwletterKomtEerst() {
        val g = Graaf(
            listOf(
                Knoop("X1101", "B1101", KnoopSoort.lokaal, 0f, 0f, 0),
                Knoop("X101", "A101", KnoopSoort.lokaal, 1f, 0f, 0),
                Knoop("X1010", "C1010", KnoopSoort.lokaal, 2f, 0f, 0),
            ),
            emptyList(),
        )
        assertEquals(listOf("A101", "C1010", "B1101"), g.zoekLokalen("101").map { it.naam })
    }
}

/** Bevestigscherm: kijkrichting op de kaart en de kwartdraai per QR-code (als het plan de muur verkeerd heeft). */
class RichtingCorrectieTest {
    @Test
    fun kwartdraaiWordtToegepastEnOnthouden() {
        val g = Graaf(
            listOf(
                Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(0f, 1f)),
                Knoop("B", "B", KnoopSoort.lokaal, 10f, 0f, 0),
            ),
            listOf(Verbinding("A", "B")),
        )
        val opslag = mutableMapOf<String, String>()
        val ar = object : be.ehb.binnennav.nav.ArBediening {
            override fun zetLuisteraar(luisteraar: be.ehb.binnennav.nav.ArLuisteraar?) {}
            override fun toonRoute(chevrons: List<be.ehb.binnennav.nav.Chevron>, doel: Punt3, doelNaam: String) {}
            override fun zetZichtbaar(index: Int, zichtbaar: Boolean) {}
            override fun wis() {}
        }
        val m = be.ehb.binnennav.nav.NavModel(g, ar, { opslag[it] }, { k, v -> opslag[k] = v })
        repeat(4) { m.opQr("A", Punt3(0f, 1.4f, 0f), Punt3(0f, 0f, 1f)) }
        // Weg van de muur kijken (+z in de wereld) = de gang in = +z op het plan.
        m.opFrame(Punt3(0f, 1.3f, 1f), 0f, 1f, Float.NaN, true)
        val r = assertNotNull(m.kaartRichting)
        assertTrue(abs(r.x) < 0.01f && abs(r.z - 1f) < 0.01f, "$r")

        m.draaiStart()
        assertEquals("1", opslag["qrdraai.A"])
        m.opFrame(Punt3(0f, 1.3f, 1.1f), 0f, 1f, Float.NaN, true)
        val r2 = assertNotNull(m.kaartRichting)
        assertTrue(abs(r2.x + 1f) < 0.01f && abs(r2.z) < 0.01f, "$r2")
    }

    @Test
    fun platteCodeLijntNietUit() {
        val g = Graaf(listOf(Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(0f, 1f))), emptyList())
        val m = be.ehb.binnennav.nav.NavModel(g, null)
        m.opQrPlat("A")
        assertEquals(be.ehb.binnennav.nav.ScanStatus.Plat("A"), m.scanStatus)
    }
}

/** Map matching: stip op de gang, drift van de richting bijsturen, verdieping wisselen zonder nieuwe scan. */
class LokalisatieTest {
    private fun bijna(a: Float, b: Float, marge: Float = 0.02f) = assertTrue(abs(a - b) < marge, "$a ≠ $b")
    private fun rond(graden: Float, l: Float = 1f): Vec2 {
        val r = graden * kotlin.math.PI.toFloat() / 180f
        return Vec2(kotlin.math.cos(r) * l, kotlin.math.sin(r) * l)
    }

    @Test
    fun stipGaatOpDeGang() {
        val gang = listOf(Vec2(0f, 0f), Vec2(20f, 0f))
        assertEquals(Vec2(5f, 0f), be.ehb.binnennav.nav.GangMatcher.vastzetten(Vec2(5f, 1.5f), gang))
        assertEquals(Vec2(5f, 4f), be.ehb.binnennav.nav.GangMatcher.vastzetten(Vec2(5f, 4f), gang))
    }

    @Test
    fun kleineRichtingsfoutWordtGevonden() {
        // Gang langs x in stukjes van 2 m (zoals in de graaf); je loopt 8 m onder 5° ernaast.
        val gang = (0..10).map { Vec2(it * 2f, 0f) }
        val schuin = (0..16).map { rond(5f, it * 0.5f) + Vec2(2f, 0f) }
        val fout = assertNotNull(be.ehb.binnennav.nav.GangMatcher.richtingsfout(schuin, gang))
        bijna(fout.second.x, 1f); bijna(fout.second.z, 0f)
        // 25° is geen drift maar een andere weg; 3 m is te kort.
        assertEquals(null, be.ehb.binnennav.nav.GangMatcher.richtingsfout((0..16).map { rond(25f, it * 0.5f) + Vec2(2f, 0f) }, gang))
        assertEquals(null, be.ehb.binnennav.nav.GangMatcher.richtingsfout(schuin.take(6), gang))
    }

    @Test
    fun bijsturenMaaktGelopenRichtingGelijkAanGang() {
        val knoop = Knoop("A", "A", KnoopSoort.lokaal, 3f, 4f, 0, Vec2(0f, 1f))
        val u = PlanUitlijning(knoop, StartpuntMeting("A", Punt3(1f, 1.4f, 2f), Punt3(1f, 0f, 0f)), 0f)
        val wereld = Punt3(0.3f, 0f, 1f)   // een gelopen richting in de AR-wereld
        val gelopen = u.planRichting(wereld.x, wereld.z).genormaliseerd()
        val gang = Vec2(1f, 0f)
        val camera = Punt3(2f, 1.3f, 5f)
        val v = u.bijgestuurd(gelopen, gang, camera)
        val nu = v.planRichting(wereld.x, wereld.z).genormaliseerd()
        bijna(nu.x, gang.x); bijna(nu.z, gang.z)
        // Je plaats op het plan verspringt niet.
        val voor = u.planPunt(camera); val na = v.planPunt(camera)
        bijna(voor.x, na.x); bijna(voor.z, na.z)
    }

    @Test
    fun naDeTrapVerderZonderNieuweScan() {
        val g = Graaf(
            listOf(
                Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(0f, 1f)),
                Knoop("T0", "Trap", KnoopSoort.trap, 6f, 0f, 0),
                Knoop("T1", "Trap", KnoopSoort.trap, 6f, 0f, 1),
                Knoop("B", "B", KnoopSoort.lokaal, 12f, 0f, 1),
            ),
            listOf(Verbinding("A", "T0"), Verbinding("T0", "T1"), Verbinding("T1", "B")),
        )
        val ar = object : be.ehb.binnennav.nav.ArBediening {
            override fun zetLuisteraar(luisteraar: be.ehb.binnennav.nav.ArLuisteraar?) {}
            override fun toonRoute(chevrons: List<be.ehb.binnennav.nav.Chevron>, doel: Punt3, doelNaam: String) {}
            override fun zetZichtbaar(index: Int, zichtbaar: Boolean) {}
            override fun wis() {}
        }
        val m = be.ehb.binnennav.nav.NavModel(g, ar)
        repeat(4) { m.opQr("A", Punt3(0f, 1.4f, 0f), Punt3(0f, 0f, 1f)) }
        m.bevestig()
        m.kiesBestemming(g.knopen.getValue("B"))
        m.startNavigatie()
        assertEquals(be.ehb.binnennav.nav.Scherm.Navigeren, m.scherm)
        // Tot bij de trap wandelen.
        m.opFrame(Punt3(5.5f, 1.4f, 0f), 1f, 0f, Float.NaN, true)
        assertTrue(m.scherm is be.ehb.binnennav.nav.Scherm.VerdiepingWissel)
        // Halverwege de trap: nog niet.
        m.opFrame(Punt3(6f, 3.0f, 0f), 1f, 0f, Float.NaN, true)
        assertTrue(m.scherm is be.ehb.binnennav.nav.Scherm.VerdiepingWissel)
        // Boven (3,6 m hoger): vanzelf verder op de 1ste verdieping.
        m.opFrame(Punt3(6f, 5.0f, 0f), 1f, 0f, Float.NaN, true)
        assertEquals(be.ehb.binnennav.nav.Scherm.Navigeren, m.scherm)
        assertEquals("T1", m.startKnoop?.id)
        assertTrue(m.herijkAdvies)
    }

    @Test
    fun zonderArVerderAlsArCoreWeigert() {
        // Android: ARCore-installatie of camera geweigerd → app gaat verder zonder camera (handmatige start).
        val g = Graaf(listOf(Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(0f, 1f))), emptyList())
        val m = be.ehb.binnennav.nav.NavModel(g, ArKetenTest.NepAr())
        assertTrue(m.heeftAr)
        m.opArNietBeschikbaar()
        assertTrue(!m.heeftAr)
    }

    @Test
    fun eersteStartEerstTaalDanProfiel() {
        // Figma 13 en 14: eerst de taal, dan het profiel; daarna naar het scanscherm en niet opnieuw tonen.
        val g = Graaf(listOf(Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(0f, 1f))), emptyList())
        val opslag = mutableMapOf<String, String>()
        val m = be.ehb.binnennav.nav.NavModel(g, null, { opslag[it] }, { k, v -> opslag[k] = v })
        assertTrue(m.eersteStart)
        m.toonTaalKiezen()
        assertEquals(be.ehb.binnennav.nav.Scherm.TaalKiezen, m.scherm)
        m.toonProfiel()
        assertEquals(be.ehb.binnennav.nav.Scherm.Profiel, m.scherm)
        m.profielGekozen(be.ehb.binnennav.model.Gebruiker(rolstoel = true))
        assertEquals(be.ehb.binnennav.nav.Scherm.Scannen, m.scherm)
        assertTrue(m.gebruiker.rolstoel)
        assertTrue(!m.eersteStart)
        // Later: NL · FR · EN opent enkel de taalkeuze en keert terug naar waar je was.
        m.toonTaalKiezen()
        m.taalGekozen()
        assertEquals(be.ehb.binnennav.nav.Scherm.Scannen, m.scherm)
    }
}
