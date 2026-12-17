package be.ehb.binnennav

import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.model.Vec2
import be.ehb.binnennav.model.Verbinding
import be.ehb.binnennav.nav.AnkerSoort
import be.ehb.binnennav.nav.Betrouwbaarheid
import be.ehb.binnennav.nav.GangMatcher
import be.ehb.binnennav.nav.MuurVlak
import be.ehb.binnennav.nav.NavModel
import be.ehb.binnennav.nav.PlanUitlijning
import be.ehb.binnennav.nav.Punt3
import be.ehb.binnennav.nav.RouteVolger
import be.ehb.binnennav.nav.Scherm
import be.ehb.binnennav.nav.StartpuntMeting
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Recalage onderweg: muren, deurbordjes, beeldankers, betrouwbaarheid en "Herkalibreren". Zonder toestel. */
class HerijkTest {
    private fun bijna(a: Float, b: Float, marge: Float = 0.02f) = assertTrue(abs(a - b) < marge, "$a ≠ $b")
    private fun rad(g: Float) = (g * PI / 180).toFloat()

    /** Lange gang langs +x (plan = wereld na de QR-code bij A), lokaal A912 halverwege, doel B aan het einde. */
    private fun gang(): Graaf = Graaf(
        listOf(
            Knoop("A", "A900", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(0f, 1f)),
            Knoop("G1", "G", KnoopSoort.gang, 0f, 2f, 0),
            Knoop("A912", "A.912", KnoopSoort.lokaal, 20f, 0f, 0, Vec2(0f, 1f)),
            Knoop("G2", "G", KnoopSoort.gang, 20f, 2f, 0),
            Knoop("C5", "C5", KnoopSoort.lokaal, 30f, 0f, 0),   // te korte naam voor een bordje, geen QR
            Knoop("B", "B999", KnoopSoort.lokaal, 60f, 2f, 0),
            Knoop("X", "A912", KnoopSoort.lokaal, 5f, 5f, 1),  // zelfde naam, andere verdieping
        ),
        listOf(Verbinding("A", "G1"), Verbinding("G1", "G2"), Verbinding("G2", "A912"), Verbinding("G2", "B"), Verbinding("G2", "C5")),
    )

    private fun onderweg(g: Graaf = gang()): NavModel {
        val m = NavModel(g, ArKetenTest.NepAr())
        // QR bij A: in de wereld op dezelfde plaats en richting als op het plan.
        repeat(4) { m.opQr("A", Punt3(0f, 1.4f, 0f), Punt3(0f, 0f, 1f)) }
        m.bevestig()
        m.kiesBestemming(g.knopen.getValue("B"))
        m.startNavigatie()
        assertEquals(Scherm.Navigeren, m.scherm)
        return m
    }

    /** Wandelen langs de gang (z = 2) in stapjes van een halve meter. */
    private fun wandel(m: NavModel, vanX: Float, totX: Float) {
        var x = vanX
        while (x <= totX) {
            m.opFrame(Punt3(x, 1.4f, 2f), 1f, 0f, 0f, true)
            x += 0.5f
        }
    }

    @Test
    fun murenGevenDeHoekEnHetMiddenVanDeGang() {
        val gang = listOf(Vec2(0f, 0f), Vec2(20f, 0f))
        val r = Vec2(cos(rad(4f)), sin(rad(4f)))
        val muren = listOf(
            GangMatcher.PlanMuur(Vec2(8f, -1f), r, 3f),
            GangMatcher.PlanMuur(Vec2(8f, 2f), r * -1f, 2f), // richting omgekeerd: maakt niet uit
            GangMatcher.PlanMuur(Vec2(9f, 0.5f), Vec2(0f, 1f), 3f), // dwarse muur: genegeerd
        )
        val c = assertNotNull(GangMatcher.muurCorrectie(muren, Vec2(8f, 0.5f), gang))
        bijna(c.hoek, -rad(4f), 0.002f)
        // Gang loopt van z = −1 tot 2: midden op 0,5 in plaats van 0 → alles 0,5 m terugschuiven.
        bijna(c.verschuiving.x, 0f); bijna(c.verschuiving.z, -0.5f)
        // Bij een bocht (begin van het stuk) of met te weinig muur: niets.
        assertNull(GangMatcher.muurCorrectie(muren, Vec2(0.5f, 0.5f), gang))
        assertNull(GangMatcher.muurCorrectie(listOf(GangMatcher.PlanMuur(Vec2(8f, -1f), r, 1f)), Vec2(8f, 0.5f), gang))
    }

    @Test
    fun murenDraaienDeUitlijningDeGoedeKantOp() {
        val knoop = Knoop("A", "A", KnoopSoort.lokaal, 0f, 0f, 0, Vec2(0f, 1f))
        // Meting 5° verdraaid: de muren van de gang (in de wereld langs x) lijken op het plan schuin te lopen.
        val n = Punt3(sin(rad(5f)), 0f, cos(rad(5f)))
        val u = PlanUitlijning(knoop, StartpuntMeting("A", Punt3(0f, 1.4f, 0f), n), 0f)
        val camera = Punt3(8f, 1.4f, 1f)
        val wereldMuur = Punt3(1f, 0f, 0f)
        val muren = listOf(-0.5f, 3.5f).map { z ->
            val p = u.planPunt(Punt3(8f, 0f, z))
            GangMatcher.PlanMuur(p, u.planRichting(wereldMuur.x, wereldMuur.z), 4f)
        }
        val c = assertNotNull(GangMatcher.muurCorrectie(muren, u.planPunt(camera), listOf(Vec2(0f, 1.5f), Vec2(20f, 1.5f))))
        val v = u.gedraaid(c.hoek, camera)
        val nu = v.planRichting(wereldMuur.x, wereldMuur.z)
        bijna(nu.z, 0f, 0.005f)
        // Je plaats op het plan verspringt niet door het draaien.
        bijna(u.planPunt(camera).x, v.planPunt(camera).x); bijna(u.planPunt(camera).z, v.planPunt(camera).z)
    }

    @Test
    fun murenOnderwegSturenBij() {
        val m = onderweg()
        wandel(m, 0.5f, 8f)
        // Muren langs de gang, 3° gedraaid (de uitlijning zelf is perfect, dus de muren "zien" een fout).
        val r = Punt3(cos(rad(3f)), 0f, -sin(rad(3f)))
        m.opMuren(listOf(MuurVlak(Punt3(8f, 1f, 0.5f), r, 4f), MuurVlak(Punt3(8f, 1f, 3.5f), r, 4f)))
        // Daarna: nog altijd op de route, geen sprong.
        assertTrue(!m.vanRoute)
    }

    @Test
    fun deurbordjesHerkennen() {
        val m = onderweg()
        assertTrue(m.wilTekst())
        assertEquals("A912", m.deurbordId("A.912"))
        assertEquals("A912", m.deurbordId("Lokaal A 912"))
        assertEquals("A912", m.deurbordId("a912 "))
        assertNull(m.deurbordId("B912"))
        assertNull(m.deurbordId("C5"))
        // Voor de navigatie: nog niets te lezen.
        val stil = NavModel(gang(), ArKetenTest.NepAr())
        assertTrue(!stil.wilTekst())
        assertNull(stil.deurbordId("A912"))
    }

    @Test
    fun deurbordjeStuurtBijMaarNietBijEenVergissing() {
        val m = onderweg()
        wandel(m, 0.5f, 18f)
        val voor = m.bijgesteld
        // Bordje van A912 een halve meter verder dan op het plan: wordt gebruikt.
        repeat(3) { m.opDeurbord("A912", Punt3(20.5f, 1.5f, 0f), Punt3(0f, 0f, 1f)) }
        assertEquals(voor + 1, m.bijgesteld)
        assertEquals(AnkerSoort.deurbord, m.laatsteAnker)
        // Meteen nog eens hetzelfde bordje: genegeerd (pas na een paar meter opnieuw).
        repeat(3) { m.opDeurbord("A912", Punt3(20.5f, 1.5f, 0f), Punt3(0f, 0f, 1f)) }
        assertEquals(voor + 1, m.bijgesteld)
        // Een "A912" 20 m verder dan verwacht is een leesfout of een ander gebouw: genegeerd.
        val m2 = onderweg()
        wandel(m2, 0.5f, 18f)
        repeat(3) { m2.opDeurbord("A912", Punt3(40f, 1.5f, 0f), Punt3(0f, 0f, 1f)) }
        assertEquals(0, m2.bijgesteld)
    }

    @Test
    fun betrouwbaarheidZaktMetDeAfstandEnHerstelt() {
        val m = onderweg()
        // Nog geen camerabeeld = tracking nog niet goed = laag; vanaf het eerste goede beeld: goed.
        assertEquals(Betrouwbaarheid.laag, m.betrouwbaarheid)
        m.opFrame(Punt3(0f, 1.4f, 2f), 1f, 0f, 0f, true)
        assertEquals(Betrouwbaarheid.goed, m.betrouwbaarheid)
        wandel(m, 0.5f, 45f)   // ±45 m zonder code: 0,3 + 0,9 m
        assertEquals(Betrouwbaarheid.matig, m.betrouwbaarheid)
        assertTrue(!m.herijkAdvies)
        // Tracking kwijt = meteen laag.
        m.opFrame(Punt3(45f, 1.4f, 2f), 1f, 0f, 0f, false)
        assertEquals(Betrouwbaarheid.laag, m.betrouwbaarheid)
        m.opFrame(Punt3(45f, 1.4f, 2f), 1f, 0f, 0f, true)
        // QR-code onderweg (A912, nu in de wereld op 20,0): weer goed.
        repeat(4) { m.opQr("A912", Punt3(20f, 1.4f, 0f), Punt3(0f, 0f, 1f)) }
        assertEquals(Betrouwbaarheid.goed, m.betrouwbaarheid)
        assertEquals(AnkerSoort.qr, m.laatsteAnker)
    }

    @Test
    fun herkalibrerenWachtOpEenCodeEnVertrouwtHemVolledig() {
        val m = onderweg()
        wandel(m, 0.5f, 18f)
        m.herkalibreer()
        assertTrue(m.herkalibreren)
        // Bordje 10 m van de schatting: zonder herkalibreren te ver, nu wel aanvaard.
        repeat(3) { m.opDeurbord("A912", Punt3(28f, 1.5f, 0f), Punt3(0f, 0f, 1f)) }
        assertTrue(!m.herkalibreren)
        assertEquals(1, m.bijgesteld)
        m.herkalibreer()
        m.stopHerkalibreren()
        assertTrue(!m.herkalibreren)
    }

    @Test
    fun beeldAnkerZonderMuurrichtingVerschuiftEnkel() {
        val m = onderweg()
        wandel(m, 0.5f, 25f)
        m.opBeeldAnker("C5", Punt3(31f, 1.5f, 0f), Punt3(0f, 0f, 1f))
        assertEquals(AnkerSoort.beeld, m.laatsteAnker)
        assertEquals(1, m.bijgesteld)
    }

    @Test
    fun pijlenReikenNooitVerderDan8Meter() {
        val v = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(20f, 0f, 0f)))
        v.werkBij(Punt3(0f, 1.4f, 0f))
        val camera = Punt3(0f, 1.4f, 0f)
        val zichtbaar = { bereik: Float -> v.chevrons.indices.count { v.zichtbaar(it, camera, bereik) } }
        assertTrue(zichtbaar(20f) == zichtbaar(8f))
        assertTrue(zichtbaar(4f) < zichtbaar(8f))
    }

    @Test
    fun nietsTonenOmDeHoek() {
        // Gang 5 m rechtdoor, dan linksaf 6 m: wat om de hoek ligt, zit achter de muur.
        val v = RouteVolger(listOf(Punt3(0f, 0f, 0f), Punt3(5f, 0f, 0f), Punt3(5f, 0f, -6f)))
        val begin = Punt3(0f, 1.4f, 0f)
        v.werkBij(begin)
        val omDeHoek = v.chevrons.indices.filter { v.chevrons[it].positie.z < -1.2f }
        assertTrue(omDeHoek.isNotEmpty())
        assertTrue(omDeHoek.none { v.zichtbaar(it, begin) })
        assertTrue(v.bordZichtbaar(0, begin))
        assertTrue(!v.doelZichtbaar(begin))
        // Vlak bij de bocht kijk je om de hoek: alles zichtbaar, ook het doel.
        val bijBocht = Punt3(3f, 1.4f, 0f)
        v.werkBij(bijBocht)
        assertTrue(omDeHoek.any { v.zichtbaar(it, bijBocht) })
        assertTrue(v.doelZichtbaar(bijBocht))
    }
}
