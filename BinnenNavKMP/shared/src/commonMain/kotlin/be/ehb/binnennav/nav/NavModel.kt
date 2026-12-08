package be.ehb.binnennav.nav

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import be.ehb.binnennav.model.Graaf
import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.KnoopSoort
import be.ehb.binnennav.model.Gebruiker
import be.ehb.binnennav.model.RouteOverzicht
import be.ehb.binnennav.model.Vec2

/** De schermen van de app, in de volgorde van het ontwerp. */
sealed interface Scherm {
    /** Instellingen (tandwiel): taal, student/docent, rolstoel, weergave. */
    data object Taal : Scherm
    /** 13 · Kies je taal: bij de eerste start, en via de knop NL · FR · EN. */
    data object TaalKiezen : Scherm
    /** 14 · Wie ben je? Enkel bij de eerste start; later wijzigen kan via Instellingen. */
    data object Profiel : Scherm
    data object Scannen : Scherm
    /** "Sta je hier?" Zonder AR is [meting] null. */
    data class Bevestigen(val knoop: Knoop, val meting: StartpuntMeting?) : Scherm
    data object Bestemming : Scherm
    data class Overzicht(val doel: Knoop, val overzicht: RouteOverzicht?, val zonderTrappen: Boolean) : Scherm
    data object Navigeren : Scherm
    /** Trap of lift nemen naar een andere verdieping, daar opnieuw scannen. */
    data class VerdiepingWissel(val via: Knoop, val naarVerdieping: Int) : Scherm
    data class Aangekomen(val doel: Knoop) : Scherm
}

/** Naar waar je moet draaien als de route buiten beeld ligt. */
enum class Draai { geen, links, rechts, om }

/** Wat de QR-zoeker op dit moment ziet (voor de tekst op het scanscherm). */
sealed interface ScanStatus {
    data object Zoeken : ScanStatus
    data class Gevonden(val naam: String, val aantal: Int, val nodig: Int) : ScanStatus
    data class TeVer(val naam: String) : ScanStatus
    /** De code ligt plat: hij moet rechtop aan de muur naast de deur hangen. */
    data class Plat(val naam: String) : ScanStatus
    data class Onbekend(val code: String) : ScanStatus
}

/**
 * Hart van de app: de toestand van alle schermen + de koppeling met AR.
 * Geen platformcode hier, zodat Android en iPhone zich precies hetzelfde gedragen.
 */
class NavModel(
    val graaf: Graaf,
    private val ar: ArBediening?,
    private val lees: (String) -> String? = { null },
    private val bewaar: (String, String) -> Unit = { _, _ -> },
) : ArLuisteraar {
    private var _scherm: Scherm by mutableStateOf(Scherm.Scannen)
    var scherm: Scherm
        get() = _scherm
        private set(nieuw) {
            // Stapteller voor "STAP x VAN y": elke wissel tussen lopen en trap/lift is een volgende stap.
            val oud = _scherm
            if ((oud == Scherm.Navigeren && nieuw is Scherm.VerdiepingWissel) || (oud is Scherm.VerdiepingWissel && nieuw == Scherm.Navigeren)) {
                stap = (stap + 1).coerceAtMost(stappen)
            }
            _scherm = nieuw
        }
    /** Huidige stap van de route (1-based) en het totaal; lopen en elke trap/lift tellen elk als stap. */
    var stap: Int by mutableStateOf(1)
        private set
    var stappen: Int by mutableStateOf(1)
        private set
    /** Bestemming die bewaard blijft als je onderweg via "Hulp" een nieuwe startplek kiest. */
    private var bewaardDoel: Knoop? = null
    var scanStatus: ScanStatus by mutableStateOf(ScanStatus.Zoeken)
        private set
    var startKnoop: Knoop? by mutableStateOf(null)
        private set
    var doel: Knoop? by mutableStateOf(null)
        private set
    /** Resterende meters tot het doel (hele meters, zodat niet elk beeld hertekent). */
    var resterend: Int by mutableStateOf(0)
        private set
    var instructie: Instructie? by mutableStateOf(null)
        private set
    /** Lengte van de hele tocht bij de start (meter), voor de voortgangsbalk. Herijken onderweg verandert hem niet. */
    var routeTotaal: Int by mutableStateOf(0)
        private set
    /** Volgende trap/lift als de route van verdieping wisselt. */
    var tussenDoel: Knoop? by mutableStateOf(null)
        private set
    /** Verdieping na die trap/lift. */
    var volgendeVerdieping: Int? by mutableStateOf(null)
        private set
    var vanRoute: Boolean by mutableStateOf(false)
        private set
    var hulpOpen: Boolean by mutableStateOf(false)
    var trackingGoed: Boolean by mutableStateOf(false)
        private set
    var geenRoute: Boolean by mutableStateOf(false)
        private set

    /** Volledige route van de huidige navigatie (voor de kaart). */
    var route: List<Knoop> by mutableStateOf(emptyList())
        private set
    /** Waar je op het plan staat en waar je naartoe kijkt (null = onbekend, dan toont de kaart het startpunt). */
    var kaartPositie: Vec2? by mutableStateOf(null)
        private set
    var kaartRichting: Vec2? by mutableStateOf(null)
        private set

    /** Route buiten beeld: draai links, rechts of om (enkel met AR). */
    var draai: Draai by mutableStateOf(Draai.geen)
        private set
    /** Na [HERIJK_NA] m zonder QR-code verschuiven de pijlen merkbaar: vraag om een QR-code bij een deur te scannen. */
    var herijkAdvies: Boolean by mutableStateOf(false)
        private set
    /** Gelopen meters langs het stuk route van deze verdieping (hele halve meters), voor de grijze lijn op de kaart. */
    var afgelegd: Float by mutableStateOf(0f)
        private set
    /** Meters gestapt sinds de laatste QR-code. */
    private var sindsQr = 0f
    private var vorigeCamera: Punt3? = null

    /**
     * Correctie per QR-code in kwarten (0–3 × 90°), als de muurrichting in het plan niet klopt met de werkelijkheid.
     * Gekozen op het bevestigscherm en bewaard op het toestel, zodat je ze maar één keer moet instellen.
     */
    private fun correctie(id: String): Int = lees(CORRECTIE_SLEUTEL + id)?.toIntOrNull() ?: 0

    /** Kwartdraai van het startpunt op het bevestigscherm (voor de tekst "gedraaid"). */
    var startCorrectie: Int by mutableStateOf(0)
        private set

    /** Het plan een kwartslag draaien rond de QR-code van het startpunt (pijl op de kaart klopt niet). */
    fun draaiStart() {
        val b = scherm as? Scherm.Bevestigen ?: return
        val nieuw = (correctie(b.knoop.id) + 1) % 4
        bewaar(CORRECTIE_SLEUTEL + b.knoop.id, nieuw.toString())
        startCorrectie = nieuw
        voorbeeld = b.meting?.let { m -> gecorrigeerd(b.knoop).takeIf { it.qrNormaal != null }?.let { PlanUitlijning(it, m, vloerVoor(m)) } }
    }

    /** Knoop met de muurrichting na de correctie van de gebruiker. */
    private fun gecorrigeerd(k: Knoop): Knoop {
        var n = k.qrNormaal ?: return k
        repeat(correctie(k.id)) { n = Vec2(-n.z, n.x) }   // 90° met de klok mee op het plan
        return k.copy(qrNormaal = n)
    }

    /** Voorlopige uitlijning op het bevestigscherm, om je positie en kijkrichting op de kaart te tonen. */
    private var voorbeeld: PlanUitlijning? = null

    /** Toestel plat (naar de vloer gericht): dan is de kaart handiger dan de camera. */
    var toestelPlat: Boolean by mutableStateOf(false)
        private set

    /** AR bleek bij het starten toch niet te werken (enkel Android: ARCore of camera geweigerd). */
    private var arMislukt: Boolean by mutableStateOf(false)

    val heeftAr: Boolean get() = ar != null && !arMislukt

    /** Laatst gekozen bestemmingen (nieuwste eerst), bewaard op het toestel. */
    var recent: List<Knoop> by mutableStateOf(
        lees(RECENT_SLEUTEL).orEmpty().split(',').mapNotNull { graaf.knopen[it] }.take(MAX_RECENT)
    )
        private set

    private fun onthoud(doel: Knoop) {
        recent = (listOf(doel) + recent.filter { it.id != doel.id }).take(MAX_RECENT)
        bewaar(RECENT_SLEUTEL, recent.joinToString(",") { it.id })
    }

    /** Recente bestemmingen vergeten (via Instellingen). */
    fun wisRecent() {
        recent = emptyList()
        bewaar(RECENT_SLEUTEL, "")
    }

    /** Voortgang van 0 (vertrek) tot 1 (aangekomen). */
    val voortgang: Float
        get() = if (routeTotaal <= 0) 0f else (1f - resterend.toFloat() / routeTotaal).coerceIn(0f, 1f)

    private val stabilisator = QrStabilisator()
    private var uitlijning: PlanUitlijning? = null
    /** QR-code + meting van de huidige uitlijning, om ze te herberekenen als de vloer beter gekend is. */
    private var anker: Pair<Knoop, StartpuntMeting>? = null
    private var volger: RouteVolger? = null
    private var zichtbaar = BooleanArray(0)
    /** Wie de route volgt (docent? rolstoel?), gekozen bij de eerste start en bewaard op het toestel. */
    var gebruiker: Gebruiker by mutableStateOf(
        Gebruiker(docent = lees(DOCENT_SLEUTEL) == "1", rolstoel = lees(ROLSTOEL_SLEUTEL) == "1")
    )
        private set
    private val zonderTrappen: Boolean get() = gebruiker.rolstoel

    /** Is de app al eens ingesteld? Zo niet, dan eerst het welkomscherm. */
    val eersteStart: Boolean get() = lees(INGESTELD_SLEUTEL) == null
    private var restNaTussenDoel = 0f
    /** Eerste punt op de verdieping waar de route na de trap/lift verdergaat. */
    private var landing: Knoop? = null
    private var camera: Punt3? = null
    private var vooruit: Pair<Float, Float>? = null
    private var vloerY = Float.NaN

    init {
        ar?.zetLuisteraar(this)
    }

    /** Scherm van vóór de taalkeuze: na het kiezen ga je daar verder (je route blijft bewaard). */
    private var voorTaal: Scherm? = null

    private val opVoorkeur: Boolean
        get() = scherm == Scherm.Taal || scherm == Scherm.TaalKiezen || scherm == Scherm.Profiel

    /** Instellingen openen (tandwiel). */
    fun toonTaalKeuze() {
        if (!opVoorkeur) voorTaal = scherm
        scherm = Scherm.Taal
    }

    /** Enkel de taal kiezen (knop NL · FR · EN, en eerste scherm bij de eerste start). */
    fun toonTaalKiezen() {
        if (!opVoorkeur) voorTaal = scherm
        scherm = Scherm.TaalKiezen
    }

    /** Na de taal bij de eerste start: profiel kiezen. */
    fun toonProfiel() {
        if (!opVoorkeur) voorTaal = scherm
        scherm = Scherm.Profiel
    }

    /** Profiel gekozen bij de eerste start: bewaren en naar het scanscherm. */
    fun profielGekozen(g: Gebruiker) {
        zetGebruiker(g)
        ingesteld()
        taalGekozen()
    }

    // MARK: acties vanuit de interface

    fun taalGekozen() {
        val vorig = voorTaal
        voorTaal = null
        scherm = vorig ?: if (startKnoop == null) Scherm.Scannen else Scherm.Bestemming
    }

    private fun toonBevestigen(knoop: Knoop, meting: StartpuntMeting?) {
        startCorrectie = correctie(knoop.id)
        val k = gecorrigeerd(knoop)
        voorbeeld = if (meting != null && k.qrNormaal != null) PlanUitlijning(k, meting, vloerVoor(meting)) else null
        kaartPositie = knoop.positie
        kaartRichting = null
        scherm = Scherm.Bevestigen(knoop, meting)
    }

    /** "Ja, ik sta hier". */
    fun bevestig() {
        val b = scherm as? Scherm.Bevestigen ?: return
        if (b.meting != null) lijnUit(b.knoop, b.meting)
        startKnoop = b.knoop
        doel = null
        val bewaard = bewaardDoel
        bewaardDoel = null
        if (bewaard != null && bewaard.id != b.knoop.id) kiesBestemming(bewaard) else scherm = Scherm.Bestemming
    }

    fun opnieuwScannen() {
        ar?.wis()
        volger = null
        uitlijning = null
        anker = null
        startKnoop = null
        doel = null
        bewaardDoel = null
        tussenDoel = null
        volgendeVerdieping = null
        hulpOpen = false
        vanRoute = false
        stabilisator.wis()
        scanStatus = ScanStatus.Zoeken
        scherm = Scherm.Scannen
    }

    /**
     * Zonder QR-code: de gebruiker kiest zelf de deur waar hij voor staat.
     * Met AR nemen we aan dat het toestel naar de muur kijkt, ±50 cm ervoor.
     */
    fun kiesStartHandmatig(knoop: Knoop) {
        val c = camera
        val v = vooruit
        val meting = if (ar != null && c != null && v != null && knoop.qrNormaal != null) {
            val l = kotlin.math.hypot(v.first, v.second)
            if (l < 0.2f) null else {
                val r = Punt3(v.first / l, 0f, v.second / l)
                StartpuntMeting(knoop.id, c + r * 0.5f, r * -1f)
            }
        } else null
        bewaardDoel = doel
        hulpOpen = false
        toonBevestigen(knoop, meting)
    }

    fun kiesBestemming(doel: Knoop) {
        val start = startKnoop ?: return
        this.doel = doel
        val route = graaf.kortsteRoute(start.id, doel.id, gebruiker = gebruiker)
        geenRoute = route == null
        scherm = Scherm.Overzicht(doel, route?.let { RouteOverzicht(it, graaf) }, zonderTrappen)
    }

    /** Docent/student en rolstoel wijzigen; een open route-overzicht wordt meteen herberekend. */
    fun zetGebruiker(g: Gebruiker) {
        gebruiker = g
        bewaar(DOCENT_SLEUTEL, if (g.docent) "1" else "0")
        bewaar(ROLSTOEL_SLEUTEL, if (g.rolstoel) "1" else "0")
        val d = doel
        if (d != null && scherm is Scherm.Overzicht) kiesBestemming(d)
        // Achter het voorkeurenscherm: het overzicht waar je naar terugkeert, ook herberekenen.
        if (d != null && voorTaal is Scherm.Overzicht) {
            val route = startKnoop?.let { graaf.kortsteRoute(it.id, d.id, gebruiker = g) }
            voorTaal = Scherm.Overzicht(d, route?.let { RouteOverzicht(it, graaf) }, g.rolstoel)
        }
    }

    /** Welkomscherm afgerond: niet meer tonen bij de volgende start. */
    fun ingesteld() = bewaar(INGESTELD_SLEUTEL, "1")

    fun terugNaarBestemming() {
        ar?.wis()
        volger = null
        tussenDoel = null
        volgendeVerdieping = null
        vanRoute = false
        scherm = Scherm.Bestemming
    }

    fun startNavigatie() {
        val d = doel ?: return
        val overzicht = (scherm as? Scherm.Overzicht)?.overzicht
        // Zelfde stukken als de tabjes in het overzicht: trappenhuizen zonder looproute tellen niet.
        val delen = overzicht?.delen?.count { it.knopen.size > 1 || it === overzicht.delen.first() || it === overzicht.delen.last() } ?: 1
        stappen = (2 * delen - 1).coerceAtLeast(1)
        stap = 1
        onthoud(d)
        if (tekenRoute(d)) {
            routeTotaal = resterend
            scherm = Scherm.Navigeren
        }
    }

    /** Zonder AR (simulator): handmatig verder naar de volgende verdieping. */
    fun opVolgendeVerdieping() {
        if (scherm !is Scherm.VerdiepingWissel) return
        val d = doel ?: return
        startKnoop = landing ?: return
        uitlijning = null
        anker = null
        if (tekenRoute(d)) scherm = Scherm.Navigeren
    }

    /** Zonder AR: "Ik ben er". */
    fun handmatigAangekomen() {
        val d = doel ?: return
        val tussen = tussenDoel
        val volgende = volgendeVerdieping
        if (tussen != null && volgende != null) {
            ar?.wis()
            trapStartY = camera?.y
            scherm = Scherm.VerdiepingWissel(tussen, volgende)
        } else {
            ar?.wis()
            scherm = Scherm.Aangekomen(d)
        }
    }

    /** Terugknop van Android (of veeggebaar): één scherm terug; false = niets te doen, app mag sluiten. */
    fun terug(): Boolean {
        if (hulpOpen) { hulpOpen = false; return true }
        when (scherm) {
            is Scherm.Bevestigen, Scherm.Bestemming -> opnieuwScannen()
            is Scherm.Overzicht, Scherm.Navigeren, is Scherm.VerdiepingWissel -> terugNaarBestemming()
            is Scherm.Aangekomen -> nieuweBestemming()
            Scherm.Taal, Scherm.TaalKiezen, Scherm.Profiel, Scherm.Scannen -> return false
        }
        return true
    }

    /** Na aankomst: de doeldeur wordt het nieuwe startpunt (zelfde uitlijning). */
    fun nieuweBestemming() {
        ar?.wis()
        doel?.let { startKnoop = it }
        doel = null
        volger = null
        tussenDoel = null
        volgendeVerdieping = null
        scherm = Scherm.Bestemming
    }

    // MARK: ArLuisteraar

    override fun opFrame(camera: Punt3, vooruitX: Float, vooruitZ: Float, vloerY: Float, trackingGoed: Boolean) {
        this.camera = camera
        this.vooruit = vooruitX to vooruitZ
        // Enkel een vloer die bij deze hoogte past (na een trap ziet de AR soms nog de vloer van de vorige verdieping).
        if (!vloerY.isNaN() && camera.y - vloerY < MAX_TOESTEL_HOOGTE) {
            this.vloerY = vloerY
            corrigeerVloer(vloerY)
        }
        if (this.trackingGoed != trackingGoed) this.trackingGoed = trackingGoed
        // Horizontale lengte van de kijkrichting = cos(kanteling). Met speling, zodat het niet heen en weer springt.
        val horizontaal = kotlin.math.hypot(vooruitX, vooruitZ)
        val plat = if (toestelPlat) horizontaal < PLAT_UIT else horizontaal < PLAT_AAN
        if (plat != toestelPlat) toestelPlat = plat

        // Afstand sinds de laatste QR-code: kleine stapjes optellen, sprongen (herijking, tracking) niet.
        vorigeCamera?.let { v -> camera.vlakAfstand(v).takeIf { it < 1f }?.let { sindsQr += it } }
        vorigeCamera = camera
        val advies = sindsQr > HERIJK_NA
        if (advies != herijkAdvies) herijkAdvies = advies

        if (scherm is Scherm.Bevestigen) {
            voorbeeld?.let { werkKaartBij(it, camera, vooruitX, vooruitZ) }
            return
        }
        (scherm as? Scherm.VerdiepingWissel)?.let { w ->
            if (trackingGoed) volgTrap(w, camera)
            return
        }
        if (scherm != Scherm.Navigeren) return
        uitlijning?.let { u ->
            werkKaartBij(u, camera, vooruitX, vooruitZ, opGang = true)
            stuurRichtingBij(u, camera)
        }
        val v = volger ?: return
        val stand = v.werkBij(camera)
        for (i in zichtbaar.indices) {
            val z = v.zichtbaar(i, camera)
            if (z != zichtbaar[i]) {
                zichtbaar[i] = z
                ar?.zetZichtbaar(i, z)
            }
        }
        val gelopen = kotlin.math.floor(v.afgelegd * 2f) / 2f
        if (gelopen != afgelegd) afgelegd = gelopen
        // Draaipijl met speling, zodat hij niet knippert rond de grens.
        val hoek = v.draaiNaarRoute(camera, vooruitX, vooruitZ)
        val graden = kotlin.math.abs(hoek) * 180f / kotlin.math.PI.toFloat()
        val nieuweDraai = when {
            graden > 135f -> Draai.om
            graden > (if (draai == Draai.geen) 60f else 40f) -> if (hoek > 0) Draai.rechts else Draai.links
            else -> Draai.geen
        }
        if (nieuweDraai != draai) draai = nieuweDraai
        val r = (stand.resterend + restNaTussenDoel).toInt()
        if (r != resterend) resterend = r
        if (stand.instructie != instructie) instructie = stand.instructie

        if (stand.resterend < AANKOMST_AFSTAND) {
            handmatigAangekomen()
            return
        }
        val nuVanRoute = stand.afwijking > AFWIJKING_MAX
        if (nuVanRoute != vanRoute) vanRoute = nuVanRoute
    }

    override fun opQr(knoopId: String, positie: Punt3, normaal: Punt3) {
        val knoop = graaf.knopen[knoopId]
        if (knoop == null) {
            if (scherm == Scherm.Scannen) scanStatus = ScanStatus.Onbekend(knoopId)
            return
        }
        val meting = stabilisator.voegToe(StartpuntMeting(knoopId, positie, normaal))
        if (meting == null) {
            if (scherm == Scherm.Scannen) scanStatus = ScanStatus.Gevonden(knoop.naam, stabilisator.aantal, 4)
            return
        }
        when (scherm) {
            Scherm.Scannen -> {
                scanStatus = ScanStatus.Zoeken
                toonBevestigen(knoop, meting)
            }
            // Onderweg of na een trap: een QR-code herijkt meteen, zonder vraag.
            Scherm.Navigeren, is Scherm.VerdiepingWissel -> herijk(knoop, meting)
            else -> Unit
        }
    }

    override fun opQrPlat(knoopId: String) {
        if (scherm == Scherm.Scannen) scanStatus = ScanStatus.Plat(graaf.knopen[knoopId]?.naam ?: knoopId)
    }

    override fun opArNietBeschikbaar() {
        arMislukt = true
    }

    override fun opQrTeVer(knoopId: String) {
        if (scherm == Scherm.Scannen) scanStatus = ScanStatus.TeVer(graaf.knopen[knoopId]?.naam ?: knoopId)
    }

    // MARK: intern

    /** Positie op de kaart bijwerken, maar enkel bij een merkbare verandering (anders hertekent Compose elk beeld). */
    private fun werkKaartBij(u: PlanUitlijning, camera: Punt3, vooruitX: Float, vooruitZ: Float, opGang: Boolean = false) {
        // Onderweg: de stip op de route leggen als je er dichtbij bent (je loopt in de gang, niet door muren).
        val p = u.planPunt(camera).let { if (opGang) GangMatcher.vastzetten(it, routeStuk()) else it }
        val oud = kaartPositie
        if (oud == null || (p - oud).lengte > 0.15f) kaartPositie = p
        val r = u.planRichting(vooruitX, vooruitZ)
        if (r.lengte < 0.1f) return
        val rn = r.genormaliseerd()
        val oudR = kaartRichting
        if (oudR == null || rn.dot(oudR) < 0.996f) kaartRichting = rn // ±5°
    }

    /** Punten van de route op de huidige verdieping (plan). */
    private fun routeStuk(): List<Vec2> {
        val v = startKnoop?.verdieping ?: return emptyList()
        return route.filter { it.verdieping == v }.map { it.positie }
    }

    /** Gelopen spoor op het plan (zonder vastzetten), voor de richtingcorrectie. */
    private val spoor = mutableListOf<Vec2>()

    /**
     * Drift van de AR-richting bijsturen: loop je een stuk recht door een gang en wijkt je gelopen richting
     * een paar graden af van die gang, dan draaien we de uitlijning zodat ze weer samenvallen.
     */
    private fun stuurRichtingBij(u: PlanUitlijning, camera: Punt3) {
        val p = u.planPunt(camera)
        if (spoor.isEmpty() || (p - spoor.last()).lengte >= 0.5f) spoor.add(p)
        if (spoor.size > 30) spoor.removeAt(0)
        val correctie = GangMatcher.richtingsfout(spoor, routeStuk()) ?: return
        uitlijning = u.bijgestuurd(correctie.first, correctie.second, camera)
        spoor.clear()
        doel?.let { tekenRoute(it, kaartBehouden = true) }
    }

    /** Hoogte van de camera toen je aan de trap/lift begon. */
    private var trapStartY: Float? = null

    /**
     * Trap of lift: de AR meet hoeveel je stijgt of daalt. Na genoeg hoogteverschil voor de doelverdieping
     * ga je vanzelf verder op het nieuwe plan (de plannen liggen exact op elkaar), zonder opnieuw te scannen.
     */
    private fun volgTrap(w: Scherm.VerdiepingWissel, camera: Punt3) {
        val u = uitlijning ?: return
        val start = trapStartY ?: camera.y.also { trapStartY = it }
        val verdiepingen = w.naarVerdieping - w.via.verdieping
        if (verdiepingen == 0) return
        val gestegen = camera.y - start
        if (gestegen * (if (verdiepingen > 0) 1 else -1) < kotlin.math.abs(verdiepingen) * HOOGTE_PER_VERDIEPING) return
        val d = doel ?: return
        startKnoop = landing ?: return
        trapStartY = null
        // Vloer van de nieuwe verdieping: geschat op toestelhoogte, de AR verbetert hem zodra ze de vloer ziet.
        uitlijning = u.metVloer(camera.y - TOESTEL_HOOGTE)
        if (tekenRoute(d)) {
            // Een QR-code op de nieuwe verdieping maakt het weer nauwkeurig: meteen voorstellen.
            sindsQr = HERIJK_NA + 1f
            herijkAdvies = true
            scherm = Scherm.Navigeren
        }
    }

    private fun lijnUit(knoop: Knoop, meting: StartpuntMeting) {
        if (knoop.qrNormaal == null) return
        uitlijning = PlanUitlijning(gecorrigeerd(knoop), meting, vloerVoor(meting))
        anker = knoop to meting
        spoor.clear()
        trapStartY = null
        sindsQr = 0f
        herijkAdvies = false
    }

    /**
     * Bij de scan is de vloer vaak nog niet gevonden (geschat op 1,40 m onder de QR-code).
     * Zodra ARKit/ARCore de echte vloer kent en die merkbaar anders ligt: uitlijning en pijlen opnieuw,
     * anders zweven de chevrons of zakken ze door de vloer.
     */
    private fun corrigeerVloer(vloer: Float) {
        val u = uitlijning ?: return
        if (kotlin.math.abs(vloer - u.vloerHoogte) < VLOER_MARGE) return
        uitlijning = u.metVloer(vloer)
        val d = doel
        if (scherm == Scherm.Navigeren && d != null) tekenRoute(d)
    }

    private fun herijk(knoop: Knoop, meting: StartpuntMeting) {
        if (knoop.qrNormaal == null) return
        lijnUit(knoop, meting)
        startKnoop = knoop
        hulpOpen = false
        val d = doel ?: return
        if (knoop.id == d.id) {
            ar?.wis()
            scherm = Scherm.Aangekomen(d)
        } else if (tekenRoute(d)) {
            scherm = Scherm.Navigeren
        }
    }

    /** De QR-code hangt op ±1,40 m; zolang de vloer niet gevonden is, schatten we hem zo. */
    private fun vloerVoor(m: StartpuntMeting) = if (vloerY.isNaN()) m.positie.y - 1.4f else vloerY

    private fun tekenRoute(doel: Knoop, kaartBehouden: Boolean = false): Boolean {
        val start = startKnoop ?: return false
        val route = graaf.kortsteRoute(start.id, doel.id, gebruiker = gebruiker)
        if (route == null) {
            geenRoute = true
            return false
        }
        this.route = route
        if (!kaartBehouden) {
            kaartPositie = start.positie
            kaartRichting = null
            spoor.clear()
        }
        // Enkel het stuk op de huidige verdieping: de uitlijning geldt maar voor dit plan.
        val stuk = route.takeWhile { it.verdieping == start.verdieping }
        if (stuk.size < route.size) {
            tussenDoel = stuk.last()
            // Een trap over meerdere verdiepingen in één keer: tot waar je echt verder wandelt.
            var i = stuk.size
            while (i + 1 < route.size && route[i + 1].verdieping != route[i].verdieping) i++
            landing = route[i]
            volgendeVerdieping = route[i].verdieping
            restNaTussenDoel = graaf.lengte(route.drop(stuk.size))
        } else {
            tussenDoel = null
            volgendeVerdieping = null
            restNaTussenDoel = 0f
        }
        vanRoute = false
        draai = Draai.geen
        afgelegd = 0f
        resterend = graaf.lengte(route).toInt()
        if (stuk.size < 2) {
            // Je staat al bij de trap of lift.
            ar?.wis()
            volger = null
            scherm = Scherm.VerdiepingWissel(stuk.last(), volgendeVerdieping ?: start.verdieping)
            return false
        }

        val u = uitlijning
        val punten = stuk.map { k -> u?.wereldPunt(k.positie) ?: Punt3(k.x, 0f, k.z) }
        val v = RouteVolger(punten)
        volger = v
        instructie = v.instructie(0f)
        if (u != null && ar != null) {
            zichtbaar = BooleanArray(v.chevrons.size) { true }
            val tussen = tussenDoel
            val label = if (tussen != null) {
                (if (tussen.soort == KnoopSoort.lift) "Lift" else "Trap") + " → " + graaf.naam(volgendeVerdieping ?: 0)
            } else doel.naam
            ar.toonRoute(v.chevrons, punten.last(), label)
            // Bordje bij elke bocht: pijl + waar je naartoe gaat, op ooghoogte (zoals bewegwijzering in een gebouw).
            val kort = tussen?.let { if (it.soort == KnoopSoort.lift) "Lift" else "Trap" } ?: doel.naam
            ar.toonBorden(v.bochtPunten.map { (p, afslag) ->
                val tekst = when (afslag) {
                    Afslag.links -> "← $kort"
                    Afslag.rechts -> "$kort →"
                    Afslag.rechtdoor -> "↑ $kort"
                }
                Bord(Punt3(p.x, p.y + BORD_HOOGTE, p.z), afslag, tekst)
            })
        } else {
            zichtbaar = BooleanArray(0)
        }
        return true
    }

    companion object {
        private const val RECENT_SLEUTEL = "recent"
        private const val DOCENT_SLEUTEL = "docent"
        private const val ROLSTOEL_SLEUTEL = "rolstoel"
        private const val INGESTELD_SLEUTEL = "ingesteld"
        private const val CORRECTIE_SLEUTEL = "qrdraai."
        const val MAX_RECENT = 4
        const val AANKOMST_AFSTAND = 1.5f
        const val AFWIJKING_MAX = 3f
        /** Na zoveel meter zonder QR-code stellen we voor om opnieuw te scannen (AR-drift ±1–2 %). */
        const val HERIJK_NA = 30f
        /** Bordjes bij de bochten: zoveel meter boven de vloer (iets onder ooghoogte). */
        const val BORD_HOOGTE = 1.5f
        /** Zoveel stijgen/dalen per verdieping telt als "aangekomen" (een verdieping is ±3,5 m; tussenbordes ±1,7 m). */
        const val HOOGTE_PER_VERDIEPING = 2.4f
        /** Gewone hoogte van het toestel boven de vloer tijdens het wandelen. */
        const val TOESTEL_HOOGTE = 1.4f
        /** Een "vloer" meer dan zoveel onder de camera hoort bij een andere verdieping. */
        const val MAX_TOESTEL_HOOGTE = 2.2f
        /** Kleinere verschillen in vloerhoogte (meter) zijn meetruis, geen nieuwe vloer. */
        const val VLOER_MARGE = 0.08f
        /** Plat vanaf ±63° naar beneden, weer rechtop onder ±50°. */
        const val PLAT_AAN = 0.45f
        const val PLAT_UIT = 0.65f
    }
}
