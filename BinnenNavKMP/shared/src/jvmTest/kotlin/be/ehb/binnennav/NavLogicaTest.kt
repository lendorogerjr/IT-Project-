package be.ehb.binnennav

import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.model.Vec2
import be.ehb.binnennav.nav.Afslag
import be.ehb.binnennav.nav.GangMatcher
import be.ehb.binnennav.nav.Instructie
import be.ehb.binnennav.nav.PlanUitlijning
import be.ehb.binnennav.nav.Punt3
import be.ehb.binnennav.nav.QrInhoud
import be.ehb.binnennav.nav.QrStabilisator
import be.ehb.binnennav.nav.RouteVolger
import be.ehb.binnennav.nav.StartpuntMeting
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

private fun ongeveer(a: Float, b: Float, marge: Float = 0.01f) = assertTrue(abs(a - b) < marge, "$a ≠ $b")
private fun rad(graden: Float) = (graden * PI / 180).toFloat()

/** Chevrons, bochten en zichtbaarheid van [RouteVolger]. */
class RouteVolgerTest {
    /** 10 m recht vooruit (−z). */
    private fun rechtdoor() = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(0f, 0f, -10f)))

    @Test
    fun routeMetEenPuntKanNiet() {
        assertFailsWith<IllegalArgumentException> { RouteVolger(listOf(Punt3(0f, 0f, 0f))) }
    }

    @Test
    fun chevronsOm70CmVanafEenHalveMeter() {
        val v = rechtdoor()
        ongeveer(v.totaal, 10f)
        assertEquals(14, v.chevrons.size)   // 0,5 · 1,2 · … · 9,6 m
        val eerste = v.chevrons.first().positie
        ongeveer(eerste.z, -0.5f); ongeveer(eerste.y, RouteVolger.HOOGTE)
        ongeveer(v.chevrons[1].positie.z - eerste.z, -RouteVolger.TUSSENAFSTAND)
    }

    @Test
    fun linksafWordtHerkend() {
        // Naar −z, dan naar −x: van bovenaf gezien linksaf.
        val v = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(0f, 0f, -10f), Punt3(-5f, 0f, -10f)))
        assertEquals(Afslag.links, v.instructie(0f).afslag)
        assertEquals(listOf(Afslag.links), v.bochtPunten.map { it.second })
        ongeveer(v.bochtPunten.single().first.z, -10f)
    }

    @Test
    fun kleineKnikIsGeenBocht() {
        // 11° afwijking: onder de drempel van 30°, dus rechtdoor tot het einde.
        val v = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(0f, 0f, -10f), Punt3(2f, 0f, -20f)))
        assertEquals(Instructie(Afslag.rechtdoor, 20), v.instructie(0f))
        assertTrue(v.bochtPunten.isEmpty())
    }

    @Test
    fun werkBijGeeftResterendeAfstandEnAfwijking() {
        val v = rechtdoor()
        val s = v.werkBij(Punt3(1f, 1.4f, -4f))
        ongeveer(s.resterend, 6f)
        ongeveer(s.afwijking, 1f)
        assertEquals(Afslag.rechtdoor, s.instructie.afslag)
        assertEquals(6, s.instructie.meter)
        ongeveer(v.afgelegd, 4f)
        // Voorbij het einde: niets meer te gaan.
        ongeveer(v.werkBij(Punt3(0f, 1.4f, -15f)).resterend, 0f)
    }

    @Test
    fun enkelChevronsBinnen8MeterEnVoorJeZijnZichtbaar() {
        val v = rechtdoor()
        val start = Punt3(0f, 1.4f, 0f)
        v.werkBij(start)
        assertTrue(v.zichtbaar(0, start))
        assertTrue(!v.zichtbaar(13, start), "chevron op 9,6 m is te ver")
        assertTrue(!v.zichtbaar(5, start, bereik = 3f), "kleiner bereik")
        // Na 6 m liggen de eerste chevrons achter je.
        val verder = Punt3(0f, 1.4f, -6f)
        v.werkBij(verder)
        assertTrue(!v.zichtbaar(0, verder))
        assertTrue(v.zichtbaar(13, verder))
    }

    @Test
    fun doelNietTonenAlsHetOmDeHoekLigt() {
        val start = Punt3(0f, 1.4f, 0f)
        val recht = rechtdoor().also { it.werkBij(start) }
        assertTrue(recht.doelZichtbaar(start))
        val omDeHoek = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(0f, 0f, -10f), Punt3(20f, 0f, -10f)))
        omDeHoek.werkBij(start)
        assertTrue(!omDeHoek.doelZichtbaar(start))
        assertTrue(omDeHoek.bordZichtbaar(0, start))
    }
}

/** Plan ↔ AR-wereld en het bijsturen van de uitlijning. */
class PlanUitlijningTest {
    private val knoop = Knoop("A1", "A1", KnoopSoort.lokaal, 4f, 7f, 0, Vec2(1f, 0f))
    private val uitlijning = PlanUitlijning(knoop, StartpuntMeting("A1", Punt3(2f, 1.3f, -3f), Punt3(0.6f, 0f, 0.8f)), 0.1f)

    @Test
    fun heenEnTerugGeeftHetzelfdePunt() {
        for (p in listOf(Vec2(0f, 0f), Vec2(4f, 7f), Vec2(-12.5f, 30f), Vec2(100f, -3f))) {
            val w = uitlijning.wereldPunt(p, hoogte = 1f)
            ongeveer(w.y, 1.1f)
            val terug = uitlijning.planPunt(w)
            ongeveer(terug.x, p.x, 0.001f * (1 + p.lengte)); ongeveer(terug.z, p.z, 0.001f * (1 + p.lengte))
        }
        // De QR-code zelf komt op de gemeten plaats, op vloerhoogte.
        val qr = uitlijning.wereldPunt(knoop.positie)
        ongeveer(qr.x, 2f); ongeveer(qr.y, 0.1f); ongeveer(qr.z, -3f)
    }

    @Test
    fun afstandenBlijvenGelijk() {
        val a = uitlijning.wereldPunt(Vec2(0f, 0f)); val b = uitlijning.wereldPunt(Vec2(3f, 4f))
        ongeveer(a.vlakAfstand(b), 5f)
    }

    @Test
    fun knoopZonderQrRichtingKanNietUitlijnen() {
        val zonder = knoop.copy(qrNormaal = null)
        assertFailsWith<IllegalArgumentException> {
            PlanUitlijning(zonder, StartpuntMeting("A1", Punt3(0f, 0f, 0f), Punt3(1f, 0f, 0f)), 0f)
        }
    }

    @Test
    fun andereVloerVerandertEnkelDeHoogte() {
        val p = Vec2(10f, 2f)
        val boven = uitlijning.metVloer(3.5f).wereldPunt(p)
        val beneden = uitlijning.wereldPunt(p)
        ongeveer(boven.y, 3.5f); ongeveer(boven.x, beneden.x); ongeveer(boven.z, beneden.z)
    }

    @Test
    fun verschuivenEnDeelsBijsturen() {
        val w = Punt3(5f, 0f, 5f)
        val verschoven = uitlijning.verschoven(Vec2(1f, -2f)).planPunt(w)
        val origineel = uitlijning.planPunt(w)
        ongeveer(verschoven.x - origineel.x, 1f); ongeveer(verschoven.z - origineel.z, -2f)

        val ander = uitlijning.gedraaid(rad(20f), Punt3(0f, 0f, 0f)).verschoven(Vec2(0.5f, 0.5f))
        val spil = Punt3(1f, 1.4f, 1f)
        val p = Vec2(8f, 9f)
        val helemaal = uitlijning.deelsNaar(ander, spil, 1f, 1f).wereldPunt(p)
        ongeveer(helemaal.x, ander.wereldPunt(p).x); ongeveer(helemaal.z, ander.wereldPunt(p).z)
        val niets = uitlijning.deelsNaar(ander, spil, 0f, 0f).wereldPunt(p)
        ongeveer(niets.x, uitlijning.wereldPunt(p).x); ongeveer(niets.z, uitlijning.wereldPunt(p).z)
        ongeveer(PlanUitlijning.hoekVerschil(uitlijning.deelsNaar(ander, spil, 0.5f, 0f).hoek, uitlijning.hoek), rad(10f))
    }

    @Test
    fun gedraaidHoudtJePlaatsOpHetPlan() {
        val spil = Punt3(3f, 1.4f, -1f)
        val voor = uitlijning.planPunt(spil)
        val na = uitlijning.gedraaid(rad(7f), spil).planPunt(spil)
        ongeveer(na.x, voor.x); ongeveer(na.z, voor.z)
    }

    @Test
    fun hoekVerschilBlijftTussenMinPiEnPi() {
        val pi = PI.toFloat()
        ongeveer(PlanUitlijning.hoekVerschil(3f, -3f), 6f - 2 * pi)
        ongeveer(PlanUitlijning.hoekVerschil(0.1f, 0.1f + 4 * pi), 0f, 0.001f)
        ongeveer(PlanUitlijning.hoekVerschil(1f, 0.5f), 0.5f)
    }
}

/** Middelen van QR-metingen. */
class QrStabilisatorTest {
    private fun m(id: String, x: Float, z: Float, nx: Float, nz: Float) = StartpuntMeting(id, Punt3(x, 1f, z), Punt3(nx, 0f, nz))

    @Test
    fun pasNaVierMetingenEenGemiddelde() {
        val s = QrStabilisator()
        assertNull(s.voegToe(m("A", 0f, 0f, 1f, 0f)))
        assertNull(s.voegToe(m("A", 2f, 0f, 1f, 0f)))
        assertNull(s.voegToe(m("A", 0f, 2f, 0f, 1f)))
        assertEquals(3, s.aantal)
        val gemiddeld = assertNotNull(s.voegToe(m("A", 2f, 2f, 0f, 1f)))
        ongeveer(gemiddeld.positie.x, 1f); ongeveer(gemiddeld.positie.z, 1f)
        ongeveer(gemiddeld.normaal.lengte, 1f)
        ongeveer(gemiddeld.normaal.x, gemiddeld.normaal.z)
        assertEquals(0, s.aantal)
    }

    @Test
    fun andereCodeBegintOpnieuw() {
        val s = QrStabilisator()
        repeat(3) { s.voegToe(m("A", 0f, 0f, 1f, 0f)) }
        assertNull(s.voegToe(m("B", 0f, 0f, 1f, 0f)))
        assertEquals(1, s.aantal)
        s.wis()
        assertEquals(0, s.aantal)
    }

    @Test
    fun tegengesteldeRichtingenGevenNiets() {
        val s = QrStabilisator()
        s.voegToe(m("A", 0f, 0f, 1f, 0f)); s.voegToe(m("A", 0f, 0f, -1f, 0f))
        s.voegToe(m("A", 0f, 0f, 1f, 0f))
        assertNull(s.voegToe(m("A", 0f, 0f, -1f, 0f)))
    }

    @Test
    fun qrInhoudRandgevallen() {
        assertEquals("B7", QrInhoud.knoopId("BINNENNAV:  B7 "))
        assertEquals("a204", QrInhoud.knoopId("binnennav:a204"))
        assertNull(QrInhoud.knoopId("X-BINNENNAV:A1"))
        assertNull(QrInhoud.knoopId(""))
    }
}

/** "Map matching": stip op de gang en richting bijsturen. */
class GangMatcherTest {
    private val gang = listOf(Vec2(0f, 0f), Vec2(20f, 0f))

    /** Spoor van [meter] m vanaf (4, 0) onder een hoek van [graden] met de gang. */
    private fun spoor(graden: Float, meter: Int) =
        (0..meter).map { Vec2(4f + it * cos(rad(graden)), it * sin(rad(graden))) }

    @Test
    fun stipWordtOpDeGangGelegdAlsHijDichtbijIs() {
        assertEquals(Vec2(5f, 0f), GangMatcher.vastzetten(Vec2(5f, 1f), gang))
        assertEquals(Vec2(5f, 3f), GangMatcher.vastzetten(Vec2(5f, 3f), gang))
        assertEquals(Vec2(5f, 1f), GangMatcher.vastzetten(Vec2(5f, 1f), listOf(Vec2(0f, 0f))))
    }

    @Test
    fun tussenpuntenVanEenRechteGangVallenWeg() {
        val punten = listOf(Vec2(0f, 0f), Vec2(1f, 0f), Vec2(2f, 0.05f), Vec2(3f, 0f), Vec2(3f, 5f))
        assertEquals(listOf(Vec2(0f, 0f), Vec2(3f, 0f), Vec2(3f, 5f)), GangMatcher.rechteStukken(punten))
    }

    @Test
    fun kleineRichtingsfoutWordtGevonden() {
        val (gelopen, gangRichting) = assertNotNull(GangMatcher.richtingsfout(spoor(5f, 8), gang))
        ongeveer(gelopen.x, cos(rad(5f))); ongeveer(gelopen.z, sin(rad(5f)))
        ongeveer(gangRichting.x, 1f); ongeveer(gangRichting.z, 0f)
    }

    @Test
    fun geenBijsturingBijRuisTeKortOfAfslaan() {
        assertNull(GangMatcher.richtingsfout(spoor(1f, 8), gang), "1° is ruis")
        assertNull(GangMatcher.richtingsfout(spoor(5f, 4), gang), "4 m is te kort")
        assertNull(GangMatcher.richtingsfout(spoor(20f, 8), gang), "20° is geen drift")
    }

    @Test
    fun murenGevenHoekEnMiddenVanDeGang() {
        // Muren 3° schuin, op 1 m links en 2 m rechts van de route; jij staat op 0,5 m.
        val w = Vec2(cos(rad(3f)), sin(rad(3f)))
        val muren = listOf(
            GangMatcher.PlanMuur(Vec2(10f, -1f), w, 3f),
            GangMatcher.PlanMuur(Vec2(10f, 2f), w, 3f),
        )
        val c = assertNotNull(GangMatcher.muurCorrectie(muren, Vec2(10f, 0.5f), gang))
        ongeveer(c.hoek, -rad(3f), 0.002f)
        ongeveer(c.verschuiving.x, 0f); ongeveer(c.verschuiving.z, -0.5f)
    }

    @Test
    fun geenMuurCorrectieBijEenBochtOfTeWeinigMuur() {
        val muur = GangMatcher.PlanMuur(Vec2(10f, -1f), Vec2(1f, 0.05f), 3f)
        assertNull(GangMatcher.muurCorrectie(listOf(muur), Vec2(0.5f, 0f), gang), "vlak bij het begin")
        assertNull(GangMatcher.muurCorrectie(listOf(muur.copy(lengte = 2f)), Vec2(10f, 0f), gang), "2 m muur")
        assertNull(GangMatcher.muurCorrectie(listOf(muur.copy(lengte = 1f), muur.copy(lengte = 1f), muur.copy(lengte = 1f)), Vec2(10f, 0f), gang), "korte stukjes")
    }
}
