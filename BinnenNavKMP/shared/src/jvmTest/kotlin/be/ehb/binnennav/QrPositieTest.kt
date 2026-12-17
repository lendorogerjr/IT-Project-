package be.ehb.binnennav

import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.model.Vec2
import be.ehb.binnennav.nav.PlanUitlijning
import be.ehb.binnennav.nav.Punt3
import be.ehb.binnennav.nav.QrMeting
import be.ehb.binnennav.nav.QrPositie
import be.ehb.binnennav.nav.StartpuntMeting
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

/**
 * QR-code → plaats + muurrichting, zonder toestel getest (zelfde code op Android en iPhone).
 * Hoeken altijd linksboven, rechtsboven, rechtsonder, linksonder, zoals ML Kit en Vision ze geven.
 */
class QrPositieTest {
    private fun bijna(a: Float, b: Float, marge: Float = 0.02f) = assertTrue(abs(a - b) < marge, "$a ≠ $b")

    /** Code van 20 cm op een muur in het vlak z = 0, voorkant naar +z, midden op 1,40 m. */
    private val muurHoeken = listOf(
        Punt3(-0.1f, 1.5f, 0f), Punt3(0.1f, 1.5f, 0f), Punt3(0.1f, 1.3f, 0f), Punt3(-0.1f, 1.3f, 0f),
    )
    private val muurMidden = Punt3(0f, 1.4f, 0f)

    @Test
    fun rechtVoorDeMuur() {
        val m = assertIs<QrMeting.Muur>(QrPositie.bepaal(Punt3(0f, 1.4f, 0.6f), muurMidden, muurHoeken))
        bijna(m.normaal.x, 0f); bijna(m.normaal.z, 1f); assertEquals(0f, m.normaal.y)
    }

    @Test
    fun schuinVoorDeMuurGebruiktDeHoeken() {
        // Camera 45° opzij: de ruwe schatting zou (0,7; 0,7) geven, de hoeken geven de echte muur.
        val m = assertIs<QrMeting.Muur>(QrPositie.bepaal(Punt3(0.6f, 1.4f, 0.6f), muurMidden, muurHoeken))
        bijna(m.normaal.x, 0f); bijna(m.normaal.z, 1f)
    }

    @Test
    fun hoekvolgordeOmgekeerdMaaktNietsUit() {
        val m = assertIs<QrMeting.Muur>(QrPositie.bepaal(Punt3(0f, 1.4f, 0.6f), muurMidden, muurHoeken.reversed()))
        bijna(m.normaal.z, 1f)
    }

    @Test
    fun codeOpEenTafelIsPlat() {
        // Code plat op een tafel van 80 cm, camera erboven en iets ervoor.
        val tafel = listOf(
            Punt3(-0.1f, 0.8f, -0.1f), Punt3(0.1f, 0.8f, -0.1f), Punt3(0.1f, 0.8f, 0.1f), Punt3(-0.1f, 0.8f, 0.1f),
        )
        assertIs<QrMeting.Plat>(QrPositie.bepaal(Punt3(0f, 1.3f, 0.4f), Punt3(0f, 0.8f, 0f), tafel))
    }

    @Test
    fun middenEnkelOpLiggendVlakIsPlat() {
        assertIs<QrMeting.Plat>(QrPositie.bepaal(Punt3(0f, 1.3f, 0.4f), Punt3(0f, 0.8f, 0f), emptyList(), middenOpLiggendVlak = true))
    }

    @Test
    fun lichtSchuinHangendeAfficheIsNogEenMuur() {
        // Affiche 20° achterover gekanteld: nog geen "plat".
        val k = 20.0 * Math.PI / 180
        val dy = (0.1 * cos(k)).toFloat(); val dz = (0.1 * sin(k)).toFloat()
        val hoeken = listOf(
            Punt3(-0.1f, 1.4f + dy, -dz), Punt3(0.1f, 1.4f + dy, -dz), Punt3(0.1f, 1.4f - dy, dz), Punt3(-0.1f, 1.4f - dy, dz),
        )
        val m = assertIs<QrMeting.Muur>(QrPositie.bepaal(Punt3(0f, 1.4f, 0.6f), muurMidden, hoeken))
        bijna(m.normaal.z, 1f)
    }

    @Test
    fun teVerOfNietGevonden() {
        assertIs<QrMeting.TeVer>(QrPositie.bepaal(Punt3(0f, 1.4f, 4f), muurMidden, muurHoeken))
        assertIs<QrMeting.TeVer>(QrPositie.bepaal(Punt3(0f, 1.4f, 0.6f), null, emptyList()))
    }

    @Test
    fun cameraRechtBovenDeCode() {
        assertIs<QrMeting.Onbruikbaar>(QrPositie.bepaal(Punt3(0.01f, 2f, 0.01f), muurMidden, emptyList()))
    }

    @Test
    fun ruisInDeHoekenWordtGenegeerd() {
        // Hoeken die een muur 80° opzij suggereren (glanzend papier): ruwe schatting naar de camera blijft.
        val vreemd = listOf(
            Punt3(0f, 1.5f, -0.1f), Punt3(0f, 1.5f, 0.1f), Punt3(0f, 1.3f, 0.1f), Punt3(0f, 1.3f, -0.1f),
        )
        val m = assertIs<QrMeting.Muur>(QrPositie.bepaal(Punt3(0.1f, 1.4f, 0.6f), muurMidden, vreemd))
        bijna(m.normaal.z, 0.986f)
    }

    @Test
    fun uitlijningNaMetingKlopt() {
        // Op het plan hangt de code op (5, 2) en kijkt de muur naar +x; in de AR-wereld naar +z.
        val knoop = Knoop("A1", "A1", KnoopSoort.lokaal, 5f, 2f, 0, qrNormaal = Vec2(1f, 0f))
        val m = assertIs<QrMeting.Muur>(QrPositie.bepaal(Punt3(0f, 1.4f, 0.6f), muurMidden, muurHoeken))
        val u = PlanUitlijning(knoop, StartpuntMeting("A1", m.positie, m.normaal), vloerHoogte = 0f)
        // 2 m de gang in op het plan = 2 m voor de muur in de wereld, op de vloer.
        val w = u.wereldPunt(Vec2(7f, 2f))
        bijna(w.x, 0f); bijna(w.y, 0f); bijna(w.z, 2f)
        // En terug.
        val p = u.planPunt(Punt3(0f, 1.4f, 2f))
        bijna(p.x, 7f); bijna(p.z, 2f)
    }
}
