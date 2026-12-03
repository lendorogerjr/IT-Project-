package be.ehb.binnennav.nav

/**
 * Wat het AR-platform (ARKit op iPhone, ARCore op Android) naar de gedeelde code stuurt.
 * Altijd op de hoofdthread oproepen.
 */
interface ArLuisteraar {
    /**
     * Elk camerabeeld: positie van de camera, horizontale kijkrichting (x, z),
     * hoogte van de vloer (NaN = nog onbekend) en of de tracking goed is.
     */
    fun opFrame(camera: Punt3, vooruitX: Float, vooruitZ: Float, vloerY: Float, trackingGoed: Boolean)

    /** Eén meting van een BinnenNav-QR-code ("BINNENNAV:<id>") met zijn 3D-plaats en muurrichting. */
    fun opQr(knoopId: String, positie: Punt3, normaal: Punt3)

    /** Een QR-code is gelezen, maar de 3D-plaats kon (nog) niet bepaald worden. */
    fun opQrTeVer(knoopId: String)
}

/**
 * Wat de gedeelde code aan het AR-platform vraagt. De platformen tekenen enkel;
 * waar de chevrons komen en welke zichtbaar zijn, berekent [RouteVolger].
 */
interface ArBediening {
    fun zetLuisteraar(luisteraar: ArLuisteraar?)

    /** Toont chevrons op de vloer en een paaltje met [doelNaam] op [doel]. Wist de vorige route. */
    fun toonRoute(chevrons: List<Chevron>, doel: Punt3, doelNaam: String)

    fun zetZichtbaar(index: Int, zichtbaar: Boolean)

    fun wis()
}
