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

    /**
     * Een deurbordje gelezen (tekstherkenning) met de 3D-plaats van de tekst en de muurrichting.
     * [knoopId] komt uit [deurbordId]; het platform meldt enkel teksten die daar een id voor gaven.
     */
    fun opDeurbord(knoopId: String, positie: Punt3, normaal: Punt3) {}

    /** Een bekend beeld (foto van een bordje, zie [BeeldAnker]) gevonden: exacte plaats en muurrichting. */
    fun opBeeldAnker(knoopId: String, positie: Punt3, normaal: Punt3) {}

    /**
     * Muren die de AR rond je ziet (verticale vlakken; met LiDAR veel sneller en nauwkeuriger).
     * Zo om de halve seconde; gebruikt om de richting en je plaats in de gang bij te sturen.
     */
    fun opMuren(muren: List<MuurVlak>) {}

    /** Moet het platform nu tekst (deurbordjes) zoeken? Tekstherkenning kost batterij: enkel onderweg. */
    fun wilTekst(): Boolean = false

    /** Herkende tekst van een bordje ("A.912", "a 912") → id van het lokaal op deze verdieping, of null. */
    fun deurbordId(tekst: String): String? = null
}

/**
 * Een verticaal vlak (muur) uit ARKit/ARCore: [midden] op de muur, [richting] horizontaal langs de muur
 * (lengte 1) en [lengte] de horizontale lengte in meter.
 */
data class MuurVlak(val midden: Punt3, val richting: Punt3, val lengte: Float)

/**
 * Foto van een bordje dat de AR herkent (ARReferenceImage op iPhone, Augmented Images op Android).
 * Het bordje hangt naast de deur van [knoopId]; [breedte] is de echte breedte in meter.
 * Enkel bruikbaar voor bordjes die er verschillend uitzien: gewone deurbordjes lijken te veel op elkaar,
 * die lezen we met tekstherkenning.
 */
class BeeldAnker(val knoopId: String, val naam: String, val beeld: ByteArray, val breedte: Float)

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

    /** Bordje [index] (volgorde van [toonBorden]) tonen of verbergen: enkel bochten die je echt kan zien. */
    fun zetBordZichtbaar(index: Int, zichtbaar: Boolean) {}

    /** Doelmarker (ring, paal, naam) tonen of verbergen: pas als het doel niet meer achter een muur ligt. */
    fun zetDoelZichtbaar(zichtbaar: Boolean) {}

    fun wis()

    /** Foto's van bordjes om te herkennen (zie [BeeldAnker]). Standaard niets. */
    fun zetBeeldAnkers(ankers: List<BeeldAnker>) {}

    /** Heeft dit toestel een dieptesensor (LiDAR op iPhone Pro, Depth API op Android)? Dan drijft de AR minder. */
    fun heeftDiepte(): Boolean = false
}

/** Bordje bij een bocht: plaats in de AR-wereld (al op ooghoogte), welke kant op en de tekst. */
data class Bord(val positie: Punt3, val afslag: Afslag, val tekst: String)
