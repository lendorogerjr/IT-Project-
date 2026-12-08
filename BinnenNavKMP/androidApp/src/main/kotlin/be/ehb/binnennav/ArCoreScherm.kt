package be.ehb.binnennav

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.GLUtils
import android.opengl.Matrix
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Surface
import android.view.WindowManager
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import be.ehb.binnennav.nav.ArBediening
import be.ehb.binnennav.nav.ArLuisteraar
import be.ehb.binnennav.nav.Bord
import be.ehb.binnennav.nav.Chevron
import be.ehb.binnennav.nav.Punt3
import be.ehb.binnennav.nav.QrInhoud
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Coordinates2d
import com.google.ar.core.DepthPoint
import com.google.ar.core.Frame
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.google.ar.core.exceptions.NotYetAvailableException
import com.google.mlkit.vision.barcode.BarcodeScannerOptions
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * De Android-kant van de AR: ARCore-sessie, QR-codes lezen (ML Kit) en chevrons tekenen (OpenGL ES 2).
 * Alle navigatielogica zit in de gedeelde Kotlin-code; dit bestand meet en tekent enkel,
 * net zoals ArScherm.swift op de iPhone.
 */
class ArCoreScherm(private val activity: Activity) : ArBediening, GLSurfaceView.Renderer, DefaultLifecycleObserver {
    val view = GLSurfaceView(activity).apply {
        preserveEGLContextOnPause = true
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        setRenderer(this@ArCoreScherm)
        renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY
    }

    private val hoofd = Handler(Looper.getMainLooper())
    private var session: Session? = null
    private var installGevraagd = false
    private var luisteraar: ArLuisteraar? = null

    // Wat er getekend wordt; gezet op de hoofdthread, gelezen op de GL-thread.
    private val slot = Any()
    private var chevrons: List<Chevron> = emptyList()
    private var zichtbaar = BooleanArray(0)
    private var doel: Punt3? = null
    /** Bordjes (bochten + naam bij het doel): plaats en tekst. Nieuwe versie = textures opnieuw maken op de GL-thread. */
    private var borden: List<Pair<Punt3, String>> = emptyList()
    private var bordenVersie = 0

    // QR-zoeker
    private val scanner = BarcodeScanning.getClient(
        BarcodeScannerOptions.Builder().setBarcodeFormats(Barcode.FORMAT_QR_CODE).build()
    )
    @Volatile private var qrBezig = false
    private var laatsteAnalyse = 0L
    /** Gevonden code die op het volgende beeld nog naar 3D omgezet moet worden. */
    @Volatile private var qrWacht: Pair<String, List<FloatArray>>? = null

    // MARK: - ArBediening (hoofdthread)

    override fun zetLuisteraar(luisteraar: ArLuisteraar?) {
        this.luisteraar = luisteraar
    }

    override fun toonRoute(chevrons: List<Chevron>, doel: Punt3, doelNaam: String): Unit = synchronized(slot) {
        this.chevrons = chevrons
        this.zichtbaar = BooleanArray(chevrons.size) { true }
        this.doel = doel
        // Naam boven het paaltje bij het doel, zoals op de iPhone.
        this.borden = listOf(Punt3(doel.x, doel.y + NAAM_HOOGTE, doel.z) to doelNaam)
        bordenVersie++
    }

    override fun toonBorden(borden: List<Bord>): Unit = synchronized(slot) {
        this.borden = this.borden + borden.map { it.positie to it.tekst }
        bordenVersie++
    }

    override fun zetZichtbaar(index: Int, zichtbaar: Boolean) = synchronized(slot) {
        if (index in this.zichtbaar.indices) this.zichtbaar[index] = zichtbaar
    }

    override fun wis(): Unit = synchronized(slot) {
        chevrons = emptyList()
        zichtbaar = BooleanArray(0)
        doel = null
        borden = emptyList()
        bordenVersie++
    }

    // MARK: - Levenscyclus

    override fun onResume(owner: LifecycleOwner) {
        if (session == null) {
            try {
                if (ArCoreApk.getInstance().requestInstall(activity, !installGevraagd) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
                    installGevraagd = true
                    return
                }
                session = Session(activity).also { s ->
                    val config = Config(s).apply {
                        planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                        focusMode = Config.FocusMode.AUTO // scherp genoeg voor QR-codes van dichtbij
                        updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                        if (s.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) depthMode = Config.DepthMode.AUTOMATIC
                    }
                    s.configure(config)
                }
            } catch (e: Exception) {
                Log.e(TAG, "ARCore kon niet starten", e)
                return
            }
        }
        try {
            session?.resume()
        } catch (e: Exception) {
            Log.e(TAG, "Camera niet beschikbaar", e)
            return
        }
        view.onResume()
    }

    override fun onPause(owner: LifecycleOwner) {
        view.onPause()
        session?.pause()
    }

    override fun onDestroy(owner: LifecycleOwner) {
        session?.close()
        session = null
        scanner.close()
    }

    // MARK: - OpenGL (GL-thread)

    private var achtergrondProgramma = 0
    private var kleurProgramma = 0
    private var bordProgramma = 0
    private var cameraTextuur = 0
    private val quadNdc = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val quadTex = floatBuffer(FloatArray(8))
    private val chevronMesh = floatBuffer(maakChevronMesh())
    private val paalMesh = floatBuffer(maakPaalMesh())
    private val ringMesh = floatBuffer(maakRingMesh())
    private val bolMesh = floatBuffer(maakBolMesh())
    /** Vierkant van 1 × 1 (voorkant naar +z) met textuurcoördinaten; geschaald tot de maat van het bordje. */
    private val bordPos = floatBuffer(floatArrayOf(-0.5f, -0.5f, 0f, 0.5f, -0.5f, 0f, -0.5f, 0.5f, 0f, 0.5f, 0.5f, 0f))
    private val bordTex = floatBuffer(floatArrayOf(0f, 1f, 1f, 1f, 0f, 0f, 1f, 0f))

    /** Bordjes als textures (enkel op de GL-thread gebruikt). */
    private class BordTextuur(val textuur: Int, val positie: Punt3, val breedte: Float, val hoogte: Float)
    private var bordTexturen: List<BordTextuur> = emptyList()
    private var getekendeVersie = -1
    private val projectie = FloatArray(16)
    private val zicht = FloatArray(16)
    private val model = FloatArray(16)
    private val tijdelijk = FloatArray(16)
    private val mvp = FloatArray(16)

    override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        val t = IntArray(1)
        GLES20.glGenTextures(1, t, 0)
        cameraTextuur = t[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextuur)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        achtergrondProgramma = programma(
            "attribute vec4 a_Pos; attribute vec2 a_Tex; varying vec2 v_Tex; void main(){ gl_Position=a_Pos; v_Tex=a_Tex; }",
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 v_Tex; uniform samplerExternalOES u_Tex; void main(){ gl_FragColor=texture2D(u_Tex,v_Tex); }",
        )
        kleurProgramma = programma(
            "uniform mat4 u_Mvp; attribute vec4 a_Pos; void main(){ gl_Position=u_Mvp*a_Pos; }",
            "precision mediump float; uniform vec4 u_Kleur; void main(){ gl_FragColor=u_Kleur; }",
        )
        bordProgramma = programma(
            "uniform mat4 u_Mvp; attribute vec4 a_Pos; attribute vec2 a_Tex; varying vec2 v_Tex; void main(){ gl_Position=u_Mvp*a_Pos; v_Tex=a_Tex; }",
            "precision mediump float; varying vec2 v_Tex; uniform sampler2D u_Tex; void main(){ gl_FragColor=texture2D(u_Tex,v_Tex); }",
        )
        // Na een nieuwe GL-context zijn de oude textures weg.
        bordTexturen = emptyList()
        getekendeVersie = -1
    }

    override fun onSurfaceChanged(gl: GL10?, breedte: Int, hoogte: Int) {
        GLES20.glViewport(0, 0, breedte, hoogte)
        @Suppress("DEPRECATION")
        val rotatie = (activity.getSystemService(Activity.WINDOW_SERVICE) as WindowManager).defaultDisplay.rotation
        session?.setDisplayGeometry(rotatie, breedte, hoogte)
    }

    override fun onDrawFrame(gl: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val s = session ?: return
        s.setCameraTextureName(cameraTextuur)
        val frame = try { s.update() } catch (e: Exception) { return }

        if (frame.hasDisplayGeometryChanged()) {
            quadNdc.position(0); quadTex.position(0)
            frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quadNdc, Coordinates2d.TEXTURE_NORMALIZED, quadTex)
        }
        tekenAchtergrond()

        val camera = frame.camera
        val goed = camera.trackingState == TrackingState.TRACKING
        val pose = camera.pose
        val cam = Punt3(pose.tx(), pose.ty(), pose.tz())
        val z = pose.zAxis // de camera kijkt langs haar eigen -z
        val vloer = vloerHoogte(s, pose.ty())
        hoofd.post { luisteraar?.opFrame(cam, -z[0], -z[2], vloer, goed) }

        if (!goed) return
        verwerkWachtendeQr(frame, cam)
        zoekQr(frame)

        camera.getProjectionMatrix(projectie, 0, 0.05f, 100f)
        camera.getViewMatrix(zicht, 0)
        tekenRoute(cam)
    }

    private fun tekenAchtergrond() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(achtergrondProgramma)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, cameraTextuur)
        val pos = GLES20.glGetAttribLocation(achtergrondProgramma, "a_Pos")
        val tex = GLES20.glGetAttribLocation(achtergrondProgramma, "a_Tex")
        quadNdc.position(0); quadTex.position(0)
        GLES20.glVertexAttribPointer(pos, 2, GLES20.GL_FLOAT, false, 0, quadNdc)
        GLES20.glVertexAttribPointer(tex, 2, GLES20.GL_FLOAT, false, 0, quadTex)
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glEnableVertexAttribArray(tex)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(pos)
        GLES20.glDisableVertexAttribArray(tex)
        GLES20.glDepthMask(true)
    }

    private fun tekenRoute(camera: Punt3) {
        val (lijst, aan, paal) = synchronized(slot) { Triple(chevrons, zichtbaar.copyOf(), doel) }
        werkBordenBij()
        if (lijst.isEmpty() && paal == null && bordTexturen.isEmpty()) return
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(kleurProgramma)
        val pos = GLES20.glGetAttribLocation(kleurProgramma, "a_Pos")
        val mvpLoc = GLES20.glGetUniformLocation(kleurProgramma, "u_Mvp")
        val kleurLoc = GLES20.glGetUniformLocation(kleurProgramma, "u_Kleur")
        GLES20.glEnableVertexAttribArray(pos)

        fun teken(mesh: FloatBuffer, plaats: Punt3, hoek: Float) {
            mesh.position(0)
            GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 0, mesh)
            zetMvp(plaats, hoek)
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, mesh.capacity() / 3)
        }

        GLES20.glUniform4f(kleurLoc, GROEN[0], GROEN[1], GROEN[2], 0.9f)
        for (i in lijst.indices) {
            if (!aan.getOrElse(i) { true }) continue
            teken(chevronMesh, lijst[i].positie, lijst[i].hoek)
        }
        if (paal != null) {
            // Doel (of trap/lift): paaltje met bol in het groen, lichtgevende ring op de vloer in limoen.
            GLES20.glUniform4f(kleurLoc, GROEN[0], GROEN[1], GROEN[2], 1f)
            teken(paalMesh, paal, 0f)
            teken(bolMesh, paal, 0f)
            GLES20.glUniform4f(kleurLoc, LIMOEN[0], LIMOEN[1], LIMOEN[2], 0.9f)
            teken(ringMesh, paal, 0f)
        }
        GLES20.glDisableVertexAttribArray(pos)
        tekenBorden(camera)
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDisable(GLES20.GL_DEPTH_TEST)
    }

    /** Nieuwe bordjes van de hoofdthread: oude textures weggooien, nieuwe maken (tekst via Android Canvas). */
    private fun werkBordenBij() {
        val (lijst, versie) = synchronized(slot) { borden to bordenVersie }
        if (versie == getekendeVersie) return
        getekendeVersie = versie
        if (bordTexturen.isNotEmpty()) {
            GLES20.glDeleteTextures(bordTexturen.size, bordTexturen.map { it.textuur }.toIntArray(), 0)
        }
        bordTexturen = lijst.map { (p, tekst) ->
            val bitmap = maakBordBitmap(tekst)
            val t = IntArray(1)
            GLES20.glGenTextures(1, t, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, t[0])
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, bitmap, 0)
            BordTextuur(t[0], p, bitmap.width * METER_PER_PIXEL, bitmap.height * METER_PER_PIXEL)
                .also { bitmap.recycle() }
        }
    }

    /** Bordjes altijd met hun voorkant naar de camera gedraaid (enkel rond de verticale as), net als op iOS. */
    private fun tekenBorden(camera: Punt3) {
        if (bordTexturen.isEmpty()) return
        // Android-bitmaps hebben voorvermenigvuldigde alfa.
        GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glDepthMask(false)
        GLES20.glUseProgram(bordProgramma)
        val pos = GLES20.glGetAttribLocation(bordProgramma, "a_Pos")
        val tex = GLES20.glGetAttribLocation(bordProgramma, "a_Tex")
        val mvpLoc = GLES20.glGetUniformLocation(bordProgramma, "u_Mvp")
        GLES20.glUniform1i(GLES20.glGetUniformLocation(bordProgramma, "u_Tex"), 0)
        bordPos.position(0); bordTex.position(0)
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 0, bordPos)
        GLES20.glVertexAttribPointer(tex, 2, GLES20.GL_FLOAT, false, 0, bordTex)
        GLES20.glEnableVertexAttribArray(pos)
        GLES20.glEnableVertexAttribArray(tex)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
        for (b in bordTexturen) {
            val hoek = atan2(camera.x - b.positie.x, camera.z - b.positie.z)
            zetMvp(b.positie, hoek, b.breedte, b.hoogte)
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, b.textuur)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        }
        GLES20.glDisableVertexAttribArray(pos)
        GLES20.glDisableVertexAttribArray(tex)
        GLES20.glDepthMask(true)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
    }

    /** MVP = projectie · zicht · verschuiving · draaiing rond y (zelfde draaizin als op iOS). */
    private fun zetMvp(p: Punt3, hoek: Float, sx: Float = 1f, sy: Float = 1f) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, p.x, p.y, p.z)
        Matrix.rotateM(model, 0, Math.toDegrees(hoek.toDouble()).toFloat(), 0f, 1f, 0f)
        if (sx != 1f || sy != 1f) Matrix.scaleM(model, 0, sx, sy, 1f)
        Matrix.multiplyMM(tijdelijk, 0, zicht, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, projectie, 0, tijdelijk, 0)
    }

    /** Hoogste horizontale vlak (naar boven gericht) minstens 80 cm onder de camera; NaN = nog geen vloer. */
    private fun vloerHoogte(s: Session, cameraY: Float): Float =
        s.getAllTrackables(Plane::class.java)
            .filter { it.trackingState == TrackingState.TRACKING && it.type == Plane.Type.HORIZONTAL_UPWARD_FACING && it.subsumedBy == null }
            .map { it.centerPose.ty() }
            .filter { it < cameraY - 0.8f }
            .maxOrNull() ?: Float.NaN

    // MARK: - QR-codes

    /** Om de 0,2 s een camerabeeld naar ML Kit sturen (op de achtergrond). */
    private fun zoekQr(frame: Frame) {
        val nu = System.currentTimeMillis()
        if (qrBezig || nu - laatsteAnalyse < 200) return
        val beeld = try { frame.acquireCameraImage() } catch (e: NotYetAvailableException) { return } catch (e: Exception) { return }
        qrBezig = true
        laatsteAnalyse = nu
        // Rotatie 0: de hoekpunten komen terug in pixels van het ruwe camerabeeld.
        scanner.process(InputImage.fromMediaImage(beeld, 0))
            .addOnSuccessListener { codes ->
                for (code in codes) {
                    val id = code.rawValue?.let { QrInhoud.knoopId(it) } ?: continue
                    val doos = code.boundingBox ?: continue
                    val punten = mutableListOf(floatArrayOf(doos.exactCenterX(), doos.exactCenterY()))
                    code.cornerPoints?.takeIf { it.size == 4 }?.forEach { punten.add(floatArrayOf(it.x.toFloat(), it.y.toFloat())) }
                    qrWacht = id to punten
                    break
                }
            }
            .addOnCompleteListener {
                beeld.close()
                qrBezig = false
            }
    }

    /**
     * 2D-QR-code → 3D-plaats + muurrichting. We gebruiken het nieuwste beeld (de gebruiker houdt stil;
     * de gedeelde code middelt toch 4 metingen).
     */
    private fun verwerkWachtendeQr(frame: Frame, camera: Punt3) {
        val (id, punten) = qrWacht ?: return
        qrWacht = null
        val beeld = FloatArray(punten.size * 2)
        punten.forEachIndexed { i, p -> beeld[i * 2] = p[0]; beeld[i * 2 + 1] = p[1] }
        val scherm = FloatArray(beeld.size)
        frame.transformCoordinates2d(Coordinates2d.IMAGE_PIXELS, beeld, Coordinates2d.VIEW, scherm)
        val alleTreffers = punten.indices.map { i -> frame.hitTest(scherm[i * 2], scherm[i * 2 + 1]) }
        // Het midden raakt enkel een liggend vlak (tafel, vloer): de code ligt plat, muurrichting onbekend.
        if (besteTreffer(alleTreffers[0]) == null && alleTreffers[0].any { liggendVlak(it) }) {
            hoofd.post { luisteraar?.opQrPlat(id) }
            return
        }
        val treffers = alleTreffers.map { lijst ->
            (besteTreffer(lijst) ?: lijst.firstOrNull { liggendVlak(it) })?.hitPose?.let { Punt3(it.tx(), it.ty(), it.tz()) }
        }
        val midden = treffers[0]
        if (midden == null || (midden - camera).lengte > MAX_AFSTAND) {
            hoofd.post { luisteraar?.opQrTeVer(id) }
            return
        }
        // Ruwe schatting: van de muur naar de camera.
        var nx = camera.x - midden.x
        var nz = camera.z - midden.z
        val l = sqrt(nx * nx + nz * nz)
        if (l < 0.05f) return
        nx /= l; nz /= l
        // Nauwkeuriger: het vlak door de 4 hoeken (linksboven, rechtsboven, rechtsonder, linksonder).
        val h = treffers.drop(1).filterNotNull()
        if (h.size == 4) {
            val d1 = h[2] - h[0]
            val d2 = h[3] - h[1]
            var vx = d1.y * d2.z - d1.z * d2.y
            val vy = d1.z * d2.x - d1.x * d2.z
            var vz = d1.x * d2.y - d1.y * d2.x
            // Normaal van de code wijst (bijna) recht omhoog of omlaag: hij ligt plat. Niet uitlijnen,
            // anders wijzen de pijlen een willekeurige kant op. Zelfde grens als op de iPhone.
            val totaal = sqrt(vx * vx + vy * vy + vz * vz)
            if (totaal > 1e-6f && abs(vy) / totaal > 0.7f) {
                hoofd.post { luisteraar?.opQrPlat(id) }
                return
            }
            val vl = sqrt(vx * vx + vz * vz)
            if (vl > 1e-6f) {
                vx /= vl; vz /= vl
                if (vx * nx + vz * nz < 0) { vx = -vx; vz = -vz }
                if (vx * nx + vz * nz > cos(Math.toRadians(50.0)).toFloat()) { nx = vx; nz = vz }
            }
        }
        val normaal = Punt3(nx, 0f, nz)
        hoofd.post { luisteraar?.opQr(id, midden, normaal) }
    }

    private fun liggendVlak(t: HitResult): Boolean {
        val vlak = t.trackable
        return vlak is Plane && vlak.type != Plane.Type.VERTICAL && vlak.isPoseInPolygon(t.hitPose)
    }

    /** Eerst een gevonden muurvlak, dan een dieptepunt, dan een kenmerkpunt: nooit de vloer of een tafel. */
    private fun besteTreffer(treffers: List<HitResult>): HitResult? =
        treffers.firstOrNull { val t = it.trackable; t is Plane && t.type == Plane.Type.VERTICAL && t.isPoseInPolygon(it.hitPose) }
            ?: treffers.firstOrNull { it.trackable is DepthPoint }
            ?: treffers.firstOrNull { it.trackable is Point }

    // MARK: - Hulpfuncties

    private fun programma(vertex: String, fragment: String): Int {
        fun shader(type: Int, bron: String) = GLES20.glCreateShader(type).also {
            GLES20.glShaderSource(it, bron)
            GLES20.glCompileShader(it)
        }
        return GLES20.glCreateProgram().also {
            GLES20.glAttachShader(it, shader(GLES20.GL_VERTEX_SHADER, vertex))
            GLES20.glAttachShader(it, shader(GLES20.GL_FRAGMENT_SHADER, fragment))
            GLES20.glLinkProgram(it)
        }
    }

    companion object {
        private const val TAG = "BinnenNav"
        private const val MAX_AFSTAND = 3f
        /** Naam boven het paaltje bij het doel (m boven de vloer), zoals op de iPhone. */
        private const val NAAM_HOOGTE = 1.45f
        /** Tekst van 64 px ≈ 16 cm hoog in de ruimte. */
        private const val METER_PER_PIXEL = 0.0025f
        private val GROEN = floatArrayOf(0.12f, 0.56f, 0.35f)
        private val LIMOEN = floatArrayOf(0.87f, 0.98f, 0.58f)

        /** Bordje zoals bewegwijzering: donkergroen met afgeronde hoeken en witte vette tekst. */
        private fun maakBordBitmap(tekst: String): Bitmap {
            val letters = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 64f
                typeface = Typeface.DEFAULT_BOLD
            }
            val marge = 32f
            val breedte = (letters.measureText(tekst) + 2 * marge).toInt().coerceIn(64, 2048)
            val hoogte = 112
            val bitmap = Bitmap.createBitmap(breedte, hoogte, Bitmap.Config.ARGB_8888)
            val doek = Canvas(bitmap)
            val vlak = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(242, 23, 84, 69) }
            doek.drawRoundRect(0f, 0f, breedte.toFloat(), hoogte.toFloat(), 28f, 28f, vlak)
            val m = letters.fontMetrics
            letters.textAlign = Paint.Align.CENTER
            doek.drawText(tekst, breedte / 2f, hoogte / 2f - (m.ascent + m.descent) / 2f, letters)
            return bitmap
        }

        private fun floatBuffer(data: FloatArray): FloatBuffer =
            ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
                put(data); position(0)
            }

        /** Chevron "^" met de punt naar lokale -z: twee platte armen onder ±45°, in het vloervlak. */
        private fun maakChevronMesh(): FloatArray {
            val lijst = mutableListOf<Float>()
            for (teken in listOf(-1f, 1f)) {
                val hoek = teken * Math.PI.toFloat() / 4
                val c = cos(hoek); val s = sin(hoek)
                val mx = 0.16f * s; val mz = -0.15f + 0.16f * c
                // Rechthoek 0,07 × 0,32 m, gedraaid rond y en verschoven naar zijn plaats.
                val hoeken = listOf(-0.035f to -0.16f, 0.035f to -0.16f, 0.035f to 0.16f, -0.035f to 0.16f)
                    .map { (x, z) -> floatArrayOf(mx + x * c + z * s, 0f, mz - x * s + z * c) }
                for (i in listOf(0, 1, 2, 0, 2, 3)) lijst.addAll(hoeken[i].toList())
            }
            return lijst.toFloatArray()
        }

        /** Paaltje van 1 m: twee gekruiste verticale vlakjes van 4 cm breed. */
        private fun maakPaalMesh(): FloatArray {
            val b = 0.02f; val h = 1.0f
            return floatArrayOf(
                -b, 0f, 0f, b, 0f, 0f, b, h, 0f, -b, 0f, 0f, b, h, 0f, -b, h, 0f,
                0f, 0f, -b, 0f, 0f, b, 0f, h, b, 0f, 0f, -b, 0f, h, b, 0f, h, -b,
            )
        }

        /** Bol van 12 cm straal bovenaan het paaltje (op 1,1 m), zodat het van ver opvalt. */
        private fun maakBolMesh(): FloatArray {
            val r = 0.12f; val midden = 1.1f
            val ringen = 8; val stappen = 12
            fun punt(i: Int, j: Int): FloatArray {
                val theta = Math.PI * i / ringen
                val phi = 2 * Math.PI * j / stappen
                return floatArrayOf(
                    (r * sin(theta) * cos(phi)).toFloat(),
                    midden + (r * cos(theta)).toFloat(),
                    (r * sin(theta) * sin(phi)).toFloat(),
                )
            }
            val lijst = mutableListOf<Float>()
            for (i in 0 until ringen) for (j in 0 until stappen) {
                val a = punt(i, j); val b = punt(i + 1, j); val c = punt(i + 1, j + 1); val d = punt(i, j + 1)
                for (p in listOf(a, b, c, a, c, d)) lijst.addAll(p.toList())
            }
            return lijst.toFloatArray()
        }

        /** Ring van 1,2 m doorsnede op de vloer: 24 platte stukjes van 6 cm breed, net boven de vloer. */
        private fun maakRingMesh(): FloatArray {
            val stukjes = 24; val straal = 0.6f; val y = 0.02f
            val lengte = 2 * Math.PI.toFloat() * straal / stukjes + 0.01f
            val lijst = mutableListOf<Float>()
            for (i in 0 until stukjes) {
                val hoek = i.toFloat() / stukjes * 2 * Math.PI.toFloat()
                val c = cos(hoek); val s = sin(hoek)
                val mx = s * straal; val mz = c * straal
                // Rechthoek lengte × 6 cm, langs de raaklijn (lokale x), gedraaid rond y.
                val hoeken = listOf(-lengte / 2 to -0.03f, lengte / 2 to -0.03f, lengte / 2 to 0.03f, -lengte / 2 to 0.03f)
                    .map { (x, z) -> floatArrayOf(mx + x * c + z * s, y, mz - x * s + z * c) }
                for (k in listOf(0, 1, 2, 0, 2, 3)) lijst.addAll(hoeken[k].toList())
            }
            return lijst.toFloatArray()
        }
    }
}
