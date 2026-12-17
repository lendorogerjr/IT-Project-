package be.ehb.binnennav.ui

import be.ehb.binnennav.model.Gebruiker
import be.ehb.binnennav.nav.Afslag

/** Talen van de app. De code is ook wat we bewaren. */
enum class Taal(val code: String, val naam: String, val vlag: String) {
    NL("nl", "Nederlands", "🇳🇱"),
    FR("fr", "Français", "🇫🇷"),
    EN("en", "English", "🇬🇧");

    companion object {
        fun van(code: String?) = entries.firstOrNull { it.code == code }
    }
}

/**
 * Alle teksten van de interface. Eén object per taal; de compiler controleert dat geen tekst ontbreekt.
 * (Bewust geen resourcebestanden: de taal wordt in de app zelf gekozen, los van de taal van het toestel.)
 */
interface Teksten {
    val kiesTaal: String
    val kiesTaalUitleg: String
    val verder: String
    val scanTitel: String
    val scanUitleg: String
    val zoekQr: String
    fun qrGevonden(naam: String): String
    fun qrTeVer(naam: String): String
    fun qrPlat(naam: String): String
    /** Bevestigscherm met AR: klopt de pijl op de kaart met waar je kijkt? */
    val richtingCheck: String
    val draaiKaart: String
    fun gedraaid(kwarten: Int): String
    fun qrOnbekend(code: String): String
    val geenQr: String
    val bewegen: String
    val bevestigTitel: String
    fun staJeBij(naam: String): String
    val jaIkStaHier: String
    val neeOpnieuw: String
    val kiesLocatie: String
    val kiesLocatieUitleg: String
    val zoekLokaal: String
    val waarNaartoe: String
    fun jeStaatBij(naam: String): String
    val geenResultaten: String
    val routeTitel: String
    val afstand: String
    val tijd: String
    fun minuten(m: Int): String
    val minderDanMinuut: String
    fun verdiepingen(n: Int): String
    val zonderTrappen: String
    val zonderTrappenUitleg: String
    val geenRoute: String
    val start: String
    val terug: String
    /** Wat te doen bij de volgende bocht (zonder afstand: die staat er groot boven). */
    fun afslagTekst(afslag: Afslag, doel: String): String
    /** Afstand tot de bocht, bv. "Over 20 m". */
    fun overMeter(m: Int): String
    /** Bocht vlak voor je (≤ 3 m). */
    val nu: String
    /** Tweede bocht die kort na de eerste volgt. */
    fun daarna(afslag: Afslag): String
    val kaart: String
    val hulp: String
    val recent: String
    val alle: String
    val wissen: String
    val profielTitel: String
    /** Kop boven de tabjes per verdieping in het route-overzicht. */
    val routePerVerdieping: String
    fun profielNaam(g: Gebruiker): String
    fun profielUitleg(g: Gebruiker, routeHeeftTrap: Boolean): String
    val wijzigen: String
    // Welkom- en voorkeurenscherm
    val welkomTitel: String
    val welkomUitleg: String
    val voorkeurenTitel: String
    val gegevensKop: String
    /** De route ligt buiten beeld: naar welke kant draaien. */
    fun draai(d: be.ehb.binnennav.nav.Draai): String
    /** Na een tijd zonder QR-code: opnieuw scannen om de pijlen bij te stellen. */
    val herijkAdvies: String
    /** Indicator van hoe zeker de app is van je plaats. */
    fun betrouwbaarheid(b: be.ehb.binnennav.nav.Betrouwbaarheid): String
    val herkalibreren: String
    val herkalibrerenUitleg: String
    val geenCodeInZicht: String
    val annuleren: String
    /** Na een trap of lift: de AR is daar het minst zeker. */
    val naTrapScan: String
    fun bijgesteld(soort: be.ehb.binnennav.nav.AnkerSoort): String
    val kaartKnoppen: be.ehb.binnennav.ui.KaartKnoppen
    val recentWissen: String
    val recentLeeg: String
    val taalKop: String
    val wieBenJe: String
    val student: String
    val studentUitleg: String
    val docent: String
    val docentUitleg: String
    val rolstoel: String
    val rolstoelUitleg: String
    val weergaveKop: String
    fun weergaveNaam(w: Weergave): String
    val beginnen: String
    val klaar: String
    fun naarTrap(lift: Boolean, verdieping: String): String
    fun nogMeter(m: Int): String
    val stop: String
    val ikBenEr: String
    fun wisselTitel(lift: Boolean, verdieping: String): String
    val wisselUitleg: String
    val ikBenBoven: String
    val aangekomenTitel: String
    fun aangekomenBij(naam: String): String
    val nieuweBestemming: String
    val hulpTitel: String
    val hulpUitleg: String
    val vanRoute: String
    val opnieuwScannenKnop: String
    val sluiten: String
    val geenAr: String
}

object NL : Teksten {
    override val kiesTaal = "Kies je taal"
    override val kiesTaalUitleg = "Je kan dit later nog wijzigen."
    override val verder = "Verder"
    override val scanTitel = "Waar ben je?"
    override val scanUitleg = "Richt je camera op de QR-code naast de deur van een lokaal."
    override val zoekQr = "QR-code zoeken…"
    override fun qrGevonden(naam: String) = "QR-code $naam gevonden. Houd stil…"
    override fun qrTeVer(naam: String) = "QR-code $naam gezien. Kom iets dichterbij."
    override fun qrPlat(naam: String) = "QR-code $naam ligt plat. Hang hem rechtop aan de muur naast de deur (of hou hem rechtop)."
    override val richtingCheck = "Kijk naar de kaart: wijst de blauwe kegel dezelfde kant op als jij? Zo niet, draai de kaart tot hij klopt."
    override val draaiKaart = "Draai de kaart 90°"
    override fun gedraaid(kwarten: Int) = "Kaart ${kwarten * 90}° gedraaid voor deze code (wordt onthouden)."
    override fun qrOnbekend(code: String) = "QR-code „$code” hoort niet bij dit gebouw."
    override val geenQr = "Geen QR-code? Kies je locatie"
    override val bewegen = "Beweeg je toestel langzaam rond…"
    override val bevestigTitel = "Bevestig je locatie"
    override fun staJeBij(naam: String) = "Sta je bij $naam?"
    override val jaIkStaHier = "Ja, ik sta hier"
    override val neeOpnieuw = "Nee, opnieuw scannen"
    override val kiesLocatie = "Kies je locatie"
    override val kiesLocatieUitleg = "Ga met je toestel recht voor de deur staan, camera naar de muur."
    override val zoekLokaal = "Zoek een lokaal (bv. A204)"
    override val waarNaartoe = "Waar wil je naartoe?"
    override fun jeStaatBij(naam: String) = "Je staat bij $naam"
    override val geenResultaten = "Geen lokalen gevonden."
    override val routeTitel = "Je route"
    override val afstand = "Afstand"
    override val tijd = "Tijd"
    override fun minuten(m: Int) = "± $m min"
    override val minderDanMinuut = "< 1 min"
    override fun verdiepingen(n: Int) = if (n == 1) "1 verdieping" else "$n verdiepingen"
    override val zonderTrappen = "Zonder trappen"
    override val zonderTrappenUitleg = "Enkel liften (rolstoel, kinderwagen…)"
    override val geenRoute = "Geen route gevonden. Zonder trappen is er misschien geen lift op de plannen."
    override val start = "Start"
    override val terug = "Terug"
    override fun afslagTekst(afslag: Afslag, doel: String) = when (afslag) {
        Afslag.links -> "Sla linksaf"
        Afslag.rechts -> "Sla rechtsaf"
        Afslag.rechtdoor -> "Ga rechtdoor tot $doel"
    }
    override fun overMeter(m: Int) = "Over $m m"
    override val nu = "Nu"
    override fun daarna(afslag: Afslag) = when (afslag) {
        Afslag.links -> "Daarna linksaf"
        Afslag.rechts -> "Daarna rechtsaf"
        Afslag.rechtdoor -> "Daarna rechtdoor"
    }
    override val kaart = "Kaart"
    override val hulp = "Hulp"
    override val recent = "Recent"
    override val alle = "Alle"
    override val wissen = "Wissen"
    override val profielTitel = "Jouw profiel"
    override val routePerVerdieping = "Route per verdieping · tik om de kaart te zien"
    override fun profielNaam(g: Gebruiker) = (if (g.docent) "Docent" else "Student") + (if (g.rolstoel) " · rolstoel" else "")
    override fun profielUitleg(g: Gebruiker, routeHeeftTrap: Boolean) = when {
        g.rolstoel -> "Zonder trappen: je neemt de lift."
        g.docent -> "Je mag de trap en de lift nemen."
        routeHeeftTrap -> "Deze route bevat een trap. Studenten nemen de trap; de lift is voor personeel en rolstoelgebruikers."
        else -> "Studenten nemen de trap; de lift is voor personeel en rolstoelgebruikers."
    }
    override val wijzigen = "Wijzigen"
    override val welkomTitel = "Welkom bij BinnenNav"
    override val welkomUitleg = "Stel de app in zoals het voor jou past. Je kan dit later altijd wijzigen."
    override val voorkeurenTitel = "Instellingen"
    override val gegevensKop = "Gegevens op dit toestel"
    override fun draai(d: be.ehb.binnennav.nav.Draai) = when (d) {
        be.ehb.binnennav.nav.Draai.links -> "Draai naar links"
        be.ehb.binnennav.nav.Draai.rechts -> "Draai naar rechts"
        else -> "Draai je om"
    }
    override val herijkAdvies = "Scan een QR-code naast een deur om de pijlen bij te stellen"
    override fun betrouwbaarheid(b: be.ehb.binnennav.nav.Betrouwbaarheid) = when (b) {
        be.ehb.binnennav.nav.Betrouwbaarheid.goed -> "Plaats nauwkeurig"
        be.ehb.binnennav.nav.Betrouwbaarheid.matig -> "Plaats ongeveer juist"
        be.ehb.binnennav.nav.Betrouwbaarheid.laag -> "Plaats onzeker"
    }
    override val herkalibreren = "Herkalibreren"
    override val herkalibrerenUitleg = "Richt de camera op de QR-code naast een deur, of op een deurbordje in de buurt."
    override val geenCodeInZicht = "Geen code in de buurt"
    override val annuleren = "Annuleren"
    override val naTrapScan = "Nieuwe verdieping: scan de QR-code aan de eerste deur, dan kloppen de pijlen weer."
    override fun bijgesteld(soort: be.ehb.binnennav.nav.AnkerSoort) = when (soort) {
        be.ehb.binnennav.nav.AnkerSoort.qr -> "Pijlen bijgesteld met de QR-code"
        be.ehb.binnennav.nav.AnkerSoort.deurbord -> "Pijlen bijgesteld met het deurbordje"
        be.ehb.binnennav.nav.AnkerSoort.beeld -> "Pijlen bijgesteld met het bordje"
    }
    override val kaartKnoppen = KaartKnoppen("Terug naar je positie", "Noorden boven", "Looprichting boven")
    override val recentWissen = "Recente bestemmingen wissen"
    override val recentLeeg = "Geen recente bestemmingen"
    override val taalKop = "Taal"
    override val wieBenJe = "Wie ben je?"
    override val student = "Student"
    override val studentUitleg = "Trappen; de lift is voor personeel."
    override val docent = "Docent"
    override val docentUitleg = "Trap en lift."
    override val rolstoel = "Ik gebruik een rolstoel"
    override val rolstoelUitleg = "Enkel routes zonder trappen, met de lift."
    override val weergaveKop = "Weergave"
    override fun weergaveNaam(w: Weergave) = when (w) {
        Weergave.systeem -> "Automatisch"
        Weergave.licht -> "Licht"
        Weergave.donker -> "Donker"
    }
    override val beginnen = "Beginnen"
    override val klaar = "Klaar"
    override fun naarTrap(lift: Boolean, verdieping: String) = (if (lift) "de lift" else "de trap") + " naar $verdieping"
    override fun nogMeter(m: Int) = "Nog $m m"
    override val stop = "Stop"
    override val ikBenEr = "Ik ben er"
    override fun wisselTitel(lift: Boolean, verdieping: String) = "Neem " + (if (lift) "de lift" else "de trap") + " naar $verdieping"
    override val wisselUitleg = "Scan daar de QR-code naast een deur om verder te gaan."
    override val ikBenBoven = "Ik ben op die verdieping"
    override val aangekomenTitel = "Je bent er!"
    override fun aangekomenBij(naam: String) = naam
    override val nieuweBestemming = "Nieuwe bestemming"
    override val hulpTitel = "Geen zorgen"
    override val hulpUitleg = "Scan de QR-code naast de dichtstbijzijnde deur. De app zoekt dan opnieuw de weg vanaf daar."
    override val vanRoute = "Je wijkt af van de route."
    override val opnieuwScannenKnop = "Opnieuw scannen"
    override val sluiten = "Sluiten"
    override val geenAr = "AR is niet beschikbaar op dit toestel. Je krijgt de route als tekst."
}

object FR : Teksten {
    override val kiesTaal = "Choisis ta langue"
    override val kiesTaalUitleg = "Tu pourras la changer plus tard."
    override val verder = "Continuer"
    override val scanTitel = "Où es-tu ?"
    override val scanUitleg = "Vise le QR code à côté de la porte d'un local."
    override val zoekQr = "Recherche du QR code…"
    override fun qrGevonden(naam: String) = "QR code $naam trouvé. Ne bouge pas…"
    override fun qrTeVer(naam: String) = "QR code $naam vu. Approche-toi un peu."
    override fun qrPlat(naam: String) = "Le QR code $naam est à plat. Accroche-le droit au mur à côté de la porte (ou tiens-le droit)."
    override val richtingCheck = "Regarde le plan : le cône bleu pointe-t-il dans la même direction que toi ? Sinon, tourne le plan jusqu'à ce que ce soit juste."
    override val draaiKaart = "Tourner le plan de 90°"
    override fun gedraaid(kwarten: Int) = "Plan tourné de ${kwarten * 90}° pour ce code (mémorisé)."
    override fun qrOnbekend(code: String) = "Le QR code « $code » n'appartient pas à ce bâtiment."
    override val geenQr = "Pas de QR code ? Choisis ta position"
    override val bewegen = "Déplace lentement ton appareil…"
    override val bevestigTitel = "Confirme ta position"
    override fun staJeBij(naam: String) = "Es-tu devant $naam ?"
    override val jaIkStaHier = "Oui, je suis ici"
    override val neeOpnieuw = "Non, scanner à nouveau"
    override val kiesLocatie = "Choisis ta position"
    override val kiesLocatieUitleg = "Mets-toi bien en face de la porte, caméra vers le mur."
    override val zoekLokaal = "Cherche un local (ex. A204)"
    override val waarNaartoe = "Où veux-tu aller ?"
    override fun jeStaatBij(naam: String) = "Tu es devant $naam"
    override val geenResultaten = "Aucun local trouvé."
    override val routeTitel = "Ton itinéraire"
    override val afstand = "Distance"
    override val tijd = "Temps"
    override fun minuten(m: Int) = "± $m min"
    override val minderDanMinuut = "< 1 min"
    override fun verdiepingen(n: Int) = if (n == 1) "1 étage" else "$n étages"
    override val zonderTrappen = "Sans escaliers"
    override val zonderTrappenUitleg = "Ascenseurs uniquement (fauteuil, poussette…)"
    override val geenRoute = "Aucun itinéraire. Sans escaliers, il n'y a peut-être pas d'ascenseur sur les plans."
    override val start = "Démarrer"
    override val terug = "Retour"
    override fun afslagTekst(afslag: Afslag, doel: String) = when (afslag) {
        Afslag.links -> "Tourne à gauche"
        Afslag.rechts -> "Tourne à droite"
        Afslag.rechtdoor -> "Continue jusqu'à $doel"
    }
    override fun overMeter(m: Int) = "Dans $m m"
    override val nu = "Maintenant"
    override fun daarna(afslag: Afslag) = when (afslag) {
        Afslag.links -> "Puis à gauche"
        Afslag.rechts -> "Puis à droite"
        Afslag.rechtdoor -> "Puis tout droit"
    }
    override val kaart = "Carte"
    override val hulp = "Aide"
    override val recent = "Récents"
    override val alle = "Tous"
    override val wissen = "Effacer"
    override val profielTitel = "Ton profil"
    override val routePerVerdieping = "Trajet par étage · touche pour voir le plan"
    override fun profielNaam(g: Gebruiker) = (if (g.docent) "Enseignant" else "Étudiant") + (if (g.rolstoel) " · fauteuil roulant" else "")
    override fun profielUitleg(g: Gebruiker, routeHeeftTrap: Boolean) = when {
        g.rolstoel -> "Sans escaliers : tu prends l'ascenseur."
        g.docent -> "Tu peux prendre l'escalier et l'ascenseur."
        routeHeeftTrap -> "Cet itinéraire contient un escalier. Les étudiants prennent l'escalier ; l'ascenseur est réservé au personnel et aux personnes en fauteuil."
        else -> "Les étudiants prennent l'escalier ; l'ascenseur est réservé au personnel et aux personnes en fauteuil."
    }
    override val wijzigen = "Modifier"
    override val welkomTitel = "Bienvenue sur BinnenNav"
    override val welkomUitleg = "Règle l'app comme tu préfères. Tu pourras toujours changer plus tard."
    override val voorkeurenTitel = "Paramètres"
    override val gegevensKop = "Données sur cet appareil"
    override fun draai(d: be.ehb.binnennav.nav.Draai) = when (d) {
        be.ehb.binnennav.nav.Draai.links -> "Tourne à gauche"
        be.ehb.binnennav.nav.Draai.rechts -> "Tourne à droite"
        else -> "Fais demi-tour"
    }
    override val herijkAdvies = "Scanne un QR code près d'une porte pour réajuster les flèches"
    override fun betrouwbaarheid(b: be.ehb.binnennav.nav.Betrouwbaarheid) = when (b) {
        be.ehb.binnennav.nav.Betrouwbaarheid.goed -> "Position précise"
        be.ehb.binnennav.nav.Betrouwbaarheid.matig -> "Position approximative"
        be.ehb.binnennav.nav.Betrouwbaarheid.laag -> "Position incertaine"
    }
    override val herkalibreren = "Recalibrer"
    override val herkalibrerenUitleg = "Vise le QR code à côté d'une porte, ou une plaque de porte proche."
    override val geenCodeInZicht = "Aucun code à proximité"
    override val annuleren = "Annuler"
    override val naTrapScan = "Nouvel étage : scanne le QR code de la première porte pour réajuster les flèches."
    override fun bijgesteld(soort: be.ehb.binnennav.nav.AnkerSoort) = when (soort) {
        be.ehb.binnennav.nav.AnkerSoort.qr -> "Flèches réajustées avec le QR code"
        be.ehb.binnennav.nav.AnkerSoort.deurbord -> "Flèches réajustées avec la plaque de porte"
        be.ehb.binnennav.nav.AnkerSoort.beeld -> "Flèches réajustées avec le panneau"
    }
    override val kaartKnoppen = KaartKnoppen("Revenir à ta position", "Nord en haut", "Direction de marche en haut")
    override val recentWissen = "Effacer les destinations récentes"
    override val recentLeeg = "Aucune destination récente"
    override val taalKop = "Langue"
    override val wieBenJe = "Qui es-tu ?"
    override val student = "Étudiant"
    override val studentUitleg = "Escaliers ; l'ascenseur est pour le personnel."
    override val docent = "Enseignant"
    override val docentUitleg = "Escalier et ascenseur."
    override val rolstoel = "J'utilise un fauteuil roulant"
    override val rolstoelUitleg = "Uniquement des itinéraires sans escaliers, avec l'ascenseur."
    override val weergaveKop = "Affichage"
    override fun weergaveNaam(w: Weergave) = when (w) {
        Weergave.systeem -> "Automatique"
        Weergave.licht -> "Clair"
        Weergave.donker -> "Sombre"
    }
    override val beginnen = "Commencer"
    override val klaar = "Terminé"
    override fun naarTrap(lift: Boolean, verdieping: String) = (if (lift) "l'ascenseur" else "l'escalier") + " vers $verdieping"
    override fun nogMeter(m: Int) = "Encore $m m"
    override val stop = "Arrêter"
    override val ikBenEr = "J'y suis"
    override fun wisselTitel(lift: Boolean, verdieping: String) = "Prends " + (if (lift) "l'ascenseur" else "l'escalier") + " vers $verdieping"
    override val wisselUitleg = "Là-bas, scanne le QR code à côté d'une porte pour continuer."
    override val ikBenBoven = "Je suis à cet étage"
    override val aangekomenTitel = "Tu es arrivé !"
    override fun aangekomenBij(naam: String) = naam
    override val nieuweBestemming = "Nouvelle destination"
    override val hulpTitel = "Pas de souci"
    override val hulpUitleg = "Scanne le QR code de la porte la plus proche. L'app recalcule le chemin à partir de là."
    override val vanRoute = "Tu t'écartes de l'itinéraire."
    override val opnieuwScannenKnop = "Scanner à nouveau"
    override val sluiten = "Fermer"
    override val geenAr = "La RA n'est pas disponible sur cet appareil. L'itinéraire s'affiche en texte."
}

object EN : Teksten {
    override val kiesTaal = "Choose your language"
    override val kiesTaalUitleg = "You can change this later."
    override val verder = "Continue"
    override val scanTitel = "Where are you?"
    override val scanUitleg = "Point your camera at the QR code next to a room's door."
    override val zoekQr = "Looking for a QR code…"
    override fun qrGevonden(naam: String) = "QR code $naam found. Hold still…"
    override fun qrTeVer(naam: String) = "QR code $naam seen. Move a bit closer."
    override fun qrPlat(naam: String) = "QR code $naam is lying flat. Hang it upright on the wall next to the door (or hold it upright)."
    override val richtingCheck = "Look at the map: does the blue cone point the same way you face? If not, rotate the map until it does."
    override val draaiKaart = "Rotate map 90°"
    override fun gedraaid(kwarten: Int) = "Map rotated ${kwarten * 90}° for this code (remembered)."
    override fun qrOnbekend(code: String) = "QR code “$code” doesn't belong to this building."
    override val geenQr = "No QR code? Choose your location"
    override val bewegen = "Move your device around slowly…"
    override val bevestigTitel = "Confirm your location"
    override fun staJeBij(naam: String) = "Are you at $naam?"
    override val jaIkStaHier = "Yes, I'm here"
    override val neeOpnieuw = "No, scan again"
    override val kiesLocatie = "Choose your location"
    override val kiesLocatieUitleg = "Stand right in front of the door, camera facing the wall."
    override val zoekLokaal = "Search a room (e.g. A204)"
    override val waarNaartoe = "Where do you want to go?"
    override fun jeStaatBij(naam: String) = "You're at $naam"
    override val geenResultaten = "No rooms found."
    override val routeTitel = "Your route"
    override val afstand = "Distance"
    override val tijd = "Time"
    override fun minuten(m: Int) = "± $m min"
    override val minderDanMinuut = "< 1 min"
    override fun verdiepingen(n: Int) = if (n == 1) "1 floor" else "$n floors"
    override val zonderTrappen = "Step-free"
    override val zonderTrappenUitleg = "Lifts only (wheelchair, stroller…)"
    override val geenRoute = "No route found. Step-free, there may be no lift on the plans."
    override val start = "Start"
    override val terug = "Back"
    override fun afslagTekst(afslag: Afslag, doel: String) = when (afslag) {
        Afslag.links -> "Turn left"
        Afslag.rechts -> "Turn right"
        Afslag.rechtdoor -> "Continue to $doel"
    }
    override fun overMeter(m: Int) = "In $m m"
    override val nu = "Now"
    override fun daarna(afslag: Afslag) = when (afslag) {
        Afslag.links -> "Then turn left"
        Afslag.rechts -> "Then turn right"
        Afslag.rechtdoor -> "Then straight on"
    }
    override val kaart = "Map"
    override val hulp = "Help"
    override val recent = "Recent"
    override val alle = "All"
    override val wissen = "Clear"
    override val profielTitel = "Your profile"
    override val routePerVerdieping = "Route per floor · tap to see the map"
    override fun profielNaam(g: Gebruiker) = (if (g.docent) "Teacher" else "Student") + (if (g.rolstoel) " · wheelchair" else "")
    override fun profielUitleg(g: Gebruiker, routeHeeftTrap: Boolean) = when {
        g.rolstoel -> "Step-free: you take the lift."
        g.docent -> "You can take the stairs and the lift."
        routeHeeftTrap -> "This route has stairs. Students take the stairs; the lift is for staff and wheelchair users."
        else -> "Students take the stairs; the lift is for staff and wheelchair users."
    }
    override val wijzigen = "Change"
    override val welkomTitel = "Welcome to BinnenNav"
    override val welkomUitleg = "Set up the app the way that suits you. You can always change this later."
    override val voorkeurenTitel = "Settings"
    override val gegevensKop = "Data on this device"
    override fun draai(d: be.ehb.binnennav.nav.Draai) = when (d) {
        be.ehb.binnennav.nav.Draai.links -> "Turn left"
        be.ehb.binnennav.nav.Draai.rechts -> "Turn right"
        else -> "Turn around"
    }
    override val herijkAdvies = "Scan a QR code next to a door to realign the arrows"
    override fun betrouwbaarheid(b: be.ehb.binnennav.nav.Betrouwbaarheid) = when (b) {
        be.ehb.binnennav.nav.Betrouwbaarheid.goed -> "Position accurate"
        be.ehb.binnennav.nav.Betrouwbaarheid.matig -> "Position approximate"
        be.ehb.binnennav.nav.Betrouwbaarheid.laag -> "Position uncertain"
    }
    override val herkalibreren = "Recalibrate"
    override val herkalibrerenUitleg = "Point the camera at the QR code next to a door, or at a nearby door sign."
    override val geenCodeInZicht = "No code nearby"
    override val annuleren = "Cancel"
    override val naTrapScan = "New floor: scan the QR code at the first door to realign the arrows."
    override fun bijgesteld(soort: be.ehb.binnennav.nav.AnkerSoort) = when (soort) {
        be.ehb.binnennav.nav.AnkerSoort.qr -> "Arrows realigned with the QR code"
        be.ehb.binnennav.nav.AnkerSoort.deurbord -> "Arrows realigned with the door sign"
        be.ehb.binnennav.nav.AnkerSoort.beeld -> "Arrows realigned with the sign"
    }
    override val kaartKnoppen = KaartKnoppen("Back to your position", "North up", "Heading up")
    override val recentWissen = "Clear recent destinations"
    override val recentLeeg = "No recent destinations"
    override val taalKop = "Language"
    override val wieBenJe = "Who are you?"
    override val student = "Student"
    override val studentUitleg = "Stairs; the lift is for staff."
    override val docent = "Teacher"
    override val docentUitleg = "Stairs and lift."
    override val rolstoel = "I use a wheelchair"
    override val rolstoelUitleg = "Only step-free routes, using the lift."
    override val weergaveKop = "Appearance"
    override fun weergaveNaam(w: Weergave) = when (w) {
        Weergave.systeem -> "Automatic"
        Weergave.licht -> "Light"
        Weergave.donker -> "Dark"
    }
    override val beginnen = "Get started"
    override val klaar = "Done"
    override fun naarTrap(lift: Boolean, verdieping: String) = (if (lift) "the lift" else "the stairs") + " to $verdieping"
    override fun nogMeter(m: Int) = "$m m to go"
    override val stop = "Stop"
    override val ikBenEr = "I'm there"
    override fun wisselTitel(lift: Boolean, verdieping: String) = "Take " + (if (lift) "the lift" else "the stairs") + " to $verdieping"
    override val wisselUitleg = "There, scan the QR code next to a door to continue."
    override val ikBenBoven = "I'm on that floor"
    override val aangekomenTitel = "You're there!"
    override fun aangekomenBij(naam: String) = naam
    override val nieuweBestemming = "New destination"
    override val hulpTitel = "Don't worry"
    override val hulpUitleg = "Scan the QR code next to the nearest door. The app will find the way again from there."
    override val vanRoute = "You're leaving the route."
    override val opnieuwScannenKnop = "Scan again"
    override val sluiten = "Close"
    override val geenAr = "AR isn't available on this device. You'll get the route as text."
}

fun Taal.teksten(): Teksten = when (this) {
    Taal.NL -> NL
    Taal.FR -> FR
    Taal.EN -> EN
}
