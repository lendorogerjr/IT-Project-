package be.ehb.binnennav

import android.app.Activity
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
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

    override fun toonRoute(chevrons: List<Chevron>, doel: Punt3, doelNaam: String) = synchronized(slot) {
        // ponytail: geen 3D-tekst met de naam op Android; het paaltje volstaat, de naam staat op het scherm.
        this.chevrons = chevrons
        this.zichtbaar = BooleanArray(chevrons.size) { true }
        this.doel = doel
    }

    override fun zetZichtbaar(index: Int, zichtbaar: Boolean) = synchronized(slot) {
        if (index in this.zichtbaar.indices) this.zichtbaar[index] = zichtbaar
    }

    override fun wis() = synchronized(slot) {
        chevrons = emptyList()
        zichtbaar = BooleanArray(0)
        doel = null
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
    private var cameraTextuur = 0
    private val quadNdc = floatBuffer(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f))
    private val quadTex = floatBuffer(FloatArray(8))
    private val chevronMesh = floatBuffer(maakChevronMesh())
    private val paalMesh = floatBuffer(maakPaalMesh())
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
        tekenRoute()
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

    private fun tekenRoute() {
        val (lijst, aan, paal) = synchronized(slot) { Triple(chevrons, zichtbaar.copyOf(), doel) }
        if (lijst.isEmpty() && paal == null) return
        GLES20.glEnable(GLES20.GL_BLEND)
        GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
        GLES20.glUseProgram(kleurProgramma)
        val pos = GLES20.glGetAttribLocation(kleurProgramma, "a_Pos")
        val mvpLoc = GLES20.glGetUniformLocation(kleurProgramma, "u_Mvp")
        val kleurLoc = GLES20.glGetUniformLocation(kleurProgramma, "u_Kleur")
        GLES20.glUniform4f(kleurLoc, 0.12f, 0.56f, 0.35f, 0.9f)
        GLES20.glEnableVertexAttribArray(pos)

        chevronMesh.position(0)
        GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 0, chevronMesh)
        for (i in lijst.indices) {
            if (!aan.getOrElse(i) { true }) continue
            val c = lijst[i]
            zetMvp(c.positie, c.hoek)
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, chevronMesh.capacity() / 3)
        }
        if (paal != null) {
            paalMesh.position(0)
            GLES20.glVertexAttribPointer(pos, 3, GLES20.GL_FLOAT, false, 0, paalMesh)
            zetMvp(paal, 0f)
            GLES20.glUniformMatrix4fv(mvpLoc, 1, false, mvp, 0)
            GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, paalMesh.capacity() / 3)
        }
        GLES20.glDisableVertexAttribArray(pos)
        GLES20.glDisable(GLES20.GL_BLEND)
    }

    /** MVP = projectie · zicht · verschuiving · draaiing rond y (zelfde draaizin als op iOS). */
    private fun zetMvp(p: Punt3, hoek: Float) {
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, p.x, p.y, p.z)
        Matrix.rotateM(model, 0, Math.toDegrees(hoek.toDouble()).toFloat(), 0f, 1f, 0f)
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
        val treffers = (punten.indices).map { i ->
            besteTreffer(frame.hitTest(scherm[i * 2], scherm[i * 2 + 1]))?.hitPose?.let { Punt3(it.tx(), it.ty(), it.tz()) }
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
            var vz = d1.x * d2.y - d1.y * d2.x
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

        /** Of ARCore op dit toestel kan werken (ook als de app "Google Play Services voor AR" nog moet installeren). */
        fun ondersteund(activity: Activity): Boolean =
            ArCoreApk.getInstance().checkAvailability(activity).isSupported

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

        /** Paaltje van 1,2 m: twee gekruiste verticale vlakjes. */
        private fun maakPaalMesh(): FloatArray {
            val b = 0.03f; val h = 1.2f
            return floatArrayOf(
                -b, 0f, 0f, b, 0f, 0f, b, h, 0f, -b, 0f, 0f, b, h, 0f, -b, h, 0f,
                0f, 0f, -b, 0f, 0f, b, 0f, h, b, 0f, 0f, -b, 0f, h, b, 0f, h, -b,
                // "vlag" bovenaan zodat het van ver opvalt
                -0.15f, h, 0f, 0.15f, h, 0f, 0.15f, h + 0.3f, 0f, -0.15f, h, 0f, 0.15f, h + 0.3f, 0f, -0.15f, h + 0.3f, 0f,
            )
        }
    }
}
