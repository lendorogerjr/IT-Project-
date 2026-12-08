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

    /** Een QR-code ligt plat (tafel, vloer): de muurrichting is dan onbekend, dus niet uitlijnen. */
    fun opQrPlat(knoopId: String) {}

    /**
     * AR kan op dit toestel toch niet (ARCore-installatie geweigerd, camera geweigerd, sessie start niet).
     * De app gaat dan verder zonder camera: startpunt zelf kiezen en de kaart volgen.
     */
    fun opArNietBeschikbaar() {}
}

/**
 * Wat de gedeelde code aan het AR-platform vraagt. De platformen tekenen enkel;
 * waar de chevrons komen en welke zichtbaar zijn, berekent [RouteVolger].
 */
interface ArBediening {
    fun zetLuisteraar(luisteraar: ArLuisteraar?)

    /** Toont chevrons op de vloer en een paaltje met [doelNaam] op [doel]. Wist de vorige route. */
    fun toonRoute(chevrons: List<Chevron>, doel: Punt3, doelNaam: String)

    /**
     * Zwevende bordjes op ooghoogte bij elke bocht ("← A047"), altijd naar de camera gedraaid.
     * Na [toonRoute] oproepen; [wis] haalt ze weg. Standaard niets (Android tekent nog geen 3D-tekst).
     */
    fun toonBorden(borden: List<Bord>) {}

    fun zetZichtbaar(index: Int, zichtbaar: Boolean)

    fun wis()
}

/** Bordje bij een bocht: plaats in de AR-wereld (al op ooghoogte), welke kant op en de tekst. */
data class Bord(val positie: Punt3, val afslag: Afslag, val tekst: String)
