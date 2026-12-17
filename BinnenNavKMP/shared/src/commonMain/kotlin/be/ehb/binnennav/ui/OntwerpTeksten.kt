package be.ehb.binnennav.ui

/**
 * Teksten van de schermen uit het Figma-ontwerp (aanvulling op [Teksten]).
 * Apart bestand zodat de oorspronkelijke teksten onaangeroerd blijven.
 */
interface Ontwerp {
    val campus: String
    val gebouw: String
    val kStart: String
    val kBestemming: String
    val kZoeken: String
    val kRoute: String
    val kOnderweg: String
    val kAangekomen: String
    val kHulp: String
    val kStartlocatie: String
    val kTaal: String

    // 01 · Start
    val startTitel: String
    val startUitleg: String
    val jeStartBij: String
    val ergensAnders: String

    // 02/03 · Bestemming
    fun jeVertrektBij(naam: String, gebouw: String): String
    val kiesLokaal: String
    val zoekVoorbeeld: String
    val spatiesUitleg: String
    val suggesties: String
    fun gevonden(n: Int): String
    val weetNietTitel: String
    val weetNietUitleg: String
    fun routeNaar(naam: String): String
    val hulpNodig: String

    // 04/05 · Route
    fun routeNaarTitel(naam: String): String
    fun lopen(minuten: Int, meter: Int): String
    fun via(lift: Boolean, verdieping: String): String
    val zelfdeVerdieping: String
    val routeZonderTrappen: String
    val zonderTrappenAan: String
    fun zonderTrappenUit(heeftTrap: Boolean): String
    val startRoute: String
    val bestemmingWijzigen: String

    // 06/09 · Onderweg
    fun stap(i: Int, n: Int): String
    fun loopNaar(lift: Boolean): String
    val bijna: String
    val kijkVoorJe: String
    val nietLive: String
    val ikBenAanEinde: String
    fun ikStaBij(naam: String): String
    val verdwaald: String
    val controleerDeur: String

    // 07/08 · Lift of trap
    fun neem(lift: Boolean, verdieping: String): String
    val drukOp: String
    val gaNaar: String
    fun liftTip(verdieping: String): String
    val liftTipUitleg: String
    val trapTip: String
    val trapTipUitleg: String
    val gaPasVerder: String
    fun ikBenOp(verdieping: String): String
    val scanBoven: String

    // 10 · Aangekomen
    fun welkom(naam: String): String
    val afgerond: String
    val andersTitel: String
    val andersUitleg: String
    val nieuweRoute: String
    val routeOpnieuw: String

    // 11 · Hulp
    val hulpTitel: String
    val hulpUitleg: String
    val hulpStap1Titel: String
    val hulpStap1: String
    val hulpStap2Titel: String
    fun hulpStap2(doel: String?): String
    val hulpQr: String
    val startlocatieInvullen: String
    val terugVorige: String

    // 12 · Startlocatie
    val waarSta: String
    val neemCode: String
    val lokaalcode: String
    fun staatOpDeur(naam: String): String
    val bevestigAlleen: String
    fun bevestigStart(naam: String): String
    val annuleren: String

    // 13 · Taal
    val andereTalen: String
    val routeBewaard: String
    val routeBewaardUitleg: String
    val kiesTaal: String
    val terug: String

    // 14 · Profiel
    val kProfiel: String
    val profielUitleg: String
    val rolstoelgebruiker: String
    val laterWijzigen: String
    val laterWijzigenUitleg: String
}

object OntwerpNL : Ontwerp {
    override val campus = "CAMPUS KAAI"
    override val gebouw = "Gebouw"
    override val kStart = "START"
    override val kBestemming = "BESTEMMING"
    override val kZoeken = "ZOEKEN"
    override val kRoute = "ROUTE"
    override val kOnderweg = "ONDERWEG"
    override val kAangekomen = "AANGEKOMEN"
    override val kHulp = "HULP"
    override val kStartlocatie = "STARTLOCATIE"
    override val kTaal = "TAAL"

    override val startTitel = "Vind rustig\nje lokaal."
    override val startUitleg = "Geen app of account nodig.\nIk help je stap voor stap."
    override val jeStartBij = "JE START BIJ"
    override val ergensAnders = "Ik sta ergens anders"

    override fun jeVertrektBij(naam: String, gebouw: String) = "Je vertrekt bij $naam · $gebouw"
    override val kiesLokaal = "Kies je lokaal"
    override val zoekVoorbeeld = "Bijvoorbeeld A204, a 204 of A2.04"
    override val spatiesUitleg = "Spaties en hoofdletters maken niet uit."
    override val suggesties = "ALLE LOKALEN"
    override fun gevonden(n: Int) = if (n == 1) "1 LOKAAL GEVONDEN" else "$n LOKALEN GEVONDEN"
    override val weetNietTitel = "Weet je het lokaalnummer niet?"
    override val weetNietUitleg = "Vraag het aan het onthaal of kijk op je uitnodiging."
    override fun routeNaar(naam: String) = "Route naar $naam"
    override val hulpNodig = "Hulp nodig?"

    override fun routeNaarTitel(naam: String) = "Je route naar $naam"
    override fun lopen(minuten: Int, meter: Int) = (if (minuten == 0) "< 1 min" else "$minuten min") + " lopen · $meter m"
    override fun via(lift: Boolean, verdieping: String) = "Via " + (if (lift) "de lift" else "de trap") + " naar ${verdieping.lowercase()}"
    override val zelfdeVerdieping = "Je blijft op dezelfde verdieping"
    override val routeZonderTrappen = "Route zonder trappen"
    override val zonderTrappenAan = "Aan · je neemt de lift"
    override fun zonderTrappenUit(heeftTrap: Boolean) = if (heeftTrap) "Uit · deze route bevat een trap" else "Uit"
    override val startRoute = "Start de route"
    override val bestemmingWijzigen = "Bestemming wijzigen"

    override fun stap(i: Int, n: Int) = "STAP $i VAN $n"
    override fun loopNaar(lift: Boolean) = if (lift) "Loop naar de lift" else "Loop naar de trap"
    override val bijna = "Je bent er bijna"
    override val kijkVoorJe = "Kijk voor je terwijl je loopt."
    override val nietLive = "Je positie wordt niet live gevolgd.\nTik op de knop als je er bent."
    override val ikBenAanEinde = "Ik ben aan het einde"
    override fun ikStaBij(naam: String) = "Ik sta bij $naam"
    override val verdwaald = "Ik ben verdwaald"
    override val controleerDeur = "Controleer het nummer op de deur."

    override fun neem(lift: Boolean, verdieping: String) = "Neem " + (if (lift) "de lift" else "de trap") + " naar ${verdieping.lowercase()}"
    override val drukOp = "DRUK OP"
    override val gaNaar = "GA NAAR"
    override fun liftTip(verdieping: String) = "Stap uit op ${verdieping.lowercase()}."
    override val liftTipUitleg = "Kijk na de lift naar de bordjes en volg de route verder."
    override val trapTip = "Kijk naar de treden."
    override val trapTipUitleg = "Houd de leuning vast."
    override val gaPasVerder = "Ga pas verder als je boven bent."
    override fun ikBenOp(verdieping: String) = "Ik ben op ${verdieping.lowercase()}"
    override val scanBoven = "Scan daar de QR-code naast een deur om verder te gaan."

    override fun welkom(naam: String) = "Welkom bij $naam."
    override val afgerond = "Je route is afgerond. Je kunt deze pagina nu sluiten."
    override val andersTitel = "Nog ergens anders naartoe?"
    override val andersUitleg = "Begin een nieuwe route vanaf de QR-code bij de deur."
    override val nieuweRoute = "Een nieuwe route starten"
    override val routeOpnieuw = "Route opnieuw bekijken"

    override val hulpTitel = "Geen zorgen.\nWe helpen je verder."
    override val hulpUitleg = "Blijf even stilstaan en kijk naar de dichtstbijzijnde deur."
    override val hulpStap1Titel = "Zoek de lokaalcode"
    override val hulpStap1 = "Bijvoorbeeld A101. Je vindt de code op of naast de deur."
    override val hulpStap2Titel = "Vul die code in"
    override fun hulpStap2(doel: String?) = "Zo kies je opnieuw je startpunt." + (doel?.let { " Je bestemming $it blijft behouden." } ?: "")
    override val hulpQr = "Je kunt ook de QR-code naast de deur scannen met je telefooncamera."
    override val startlocatieInvullen = "Startlocatie invullen"
    override val terugVorige = "Terug naar de vorige stap"

    override val waarSta = "Waar sta je nu?"
    override val neemCode = "Neem de lokaalcode over van de deur naast je."
    override val lokaalcode = "LOKAALCODE"
    override fun staatOpDeur(naam: String) = "Staat $naam op de deur?"
    override val bevestigAlleen = "Bevestig dit alleen als je naast dat lokaal staat."
    override fun bevestigStart(naam: String) = "Bevestig startlocatie $naam"
    override val annuleren = "Annuleren"

    override val andereTalen = "Choisissez votre langue\nChoose your language"
    override val routeBewaard = "Je route blijft bewaard."
    override val routeBewaardUitleg = "Alleen de taal van de uitleg verandert."
    override val kiesTaal = "Kies je taal"
    override val terug = "Terug"

    override val kProfiel = "PROFIEL"
    override val profielUitleg = "Zo tonen we meteen de juiste route voor jou."
    override val rolstoelgebruiker = "Rolstoelgebruiker"
    override val laterWijzigen = "Je kan dit later wijzigen."
    override val laterWijzigenUitleg = "Automatisch passende instellingen (bv. zonder trappen)."
}

object OntwerpFR : Ontwerp {
    override val campus = "CAMPUS KAAI"
    override val gebouw = "Bâtiment"
    override val kStart = "DÉPART"
    override val kBestemming = "DESTINATION"
    override val kZoeken = "RECHERCHE"
    override val kRoute = "ITINÉRAIRE"
    override val kOnderweg = "EN ROUTE"
    override val kAangekomen = "ARRIVÉE"
    override val kHulp = "AIDE"
    override val kStartlocatie = "POINT DE DÉPART"
    override val kTaal = "LANGUE"

    override val startTitel = "Trouvez votre\nlocal sans stress."
    override val startUitleg = "Pas d'app ni de compte.\nJe vous guide pas à pas."
    override val jeStartBij = "VOUS PARTEZ DE"
    override val ergensAnders = "Je suis ailleurs"

    override fun jeVertrektBij(naam: String, gebouw: String) = "Vous partez de $naam · $gebouw"
    override val kiesLokaal = "Choisissez votre local"
    override val zoekVoorbeeld = "Par exemple A204, a 204 ou A2.04"
    override val spatiesUitleg = "Les espaces et majuscules n'ont pas d'importance."
    override val suggesties = "TOUS LES LOCAUX"
    override fun gevonden(n: Int) = if (n == 1) "1 LOCAL TROUVÉ" else "$n LOCAUX TROUVÉS"
    override val weetNietTitel = "Vous ne connaissez pas le numéro ?"
    override val weetNietUitleg = "Demandez à l'accueil ou regardez votre invitation."
    override fun routeNaar(naam: String) = "Itinéraire vers $naam"
    override val hulpNodig = "Besoin d'aide ?"

    override fun routeNaarTitel(naam: String) = "Votre itinéraire vers $naam"
    override fun lopen(minuten: Int, meter: Int) = (if (minuten == 0) "< 1 min" else "$minuten min") + " à pied · $meter m"
    override fun via(lift: Boolean, verdieping: String) = "Par " + (if (lift) "l'ascenseur" else "l'escalier") + " vers ${verdieping.lowercase()}"
    override val zelfdeVerdieping = "Vous restez au même étage"
    override val routeZonderTrappen = "Itinéraire sans escaliers"
    override val zonderTrappenAan = "Activé · vous prenez l'ascenseur"
    override fun zonderTrappenUit(heeftTrap: Boolean) = if (heeftTrap) "Désactivé · cet itinéraire contient un escalier" else "Désactivé"
    override val startRoute = "Commencer l'itinéraire"
    override val bestemmingWijzigen = "Changer de destination"

    override fun stap(i: Int, n: Int) = "ÉTAPE $i SUR $n"
    override fun loopNaar(lift: Boolean) = if (lift) "Allez jusqu'à l'ascenseur" else "Allez jusqu'à l'escalier"
    override val bijna = "Vous y êtes presque"
    override val kijkVoorJe = "Regardez devant vous en marchant."
    override val nietLive = "Votre position n'est pas suivie en direct.\nAppuyez sur le bouton une fois arrivé."
    override val ikBenAanEinde = "Je suis au bout"
    override fun ikStaBij(naam: String) = "Je suis devant $naam"
    override val verdwaald = "Je suis perdu"
    override val controleerDeur = "Vérifiez le numéro sur la porte."

    override fun neem(lift: Boolean, verdieping: String) = "Prenez " + (if (lift) "l'ascenseur" else "l'escalier") + " vers ${verdieping.lowercase()}"
    override val drukOp = "APPUYEZ SUR"
    override val gaNaar = "MONTEZ AU"
    override fun liftTip(verdieping: String) = "Sortez à ${verdieping.lowercase()}."
    override val liftTipUitleg = "Après l'ascenseur, suivez les panneaux et l'itinéraire."
    override val trapTip = "Regardez les marches."
    override val trapTipUitleg = "Tenez la rampe."
    override val gaPasVerder = "Continuez seulement une fois en haut."
    override fun ikBenOp(verdieping: String) = "Je suis à ${verdieping.lowercase()}"
    override val scanBoven = "Scannez-y le code QR à côté d'une porte pour continuer."

    override fun welkom(naam: String) = "Bienvenue à $naam."
    override val afgerond = "Votre itinéraire est terminé. Vous pouvez fermer cette page."
    override val andersTitel = "Envie d'aller ailleurs ?"
    override val andersUitleg = "Commencez un nouvel itinéraire depuis le code QR à la porte."
    override val nieuweRoute = "Nouvel itinéraire"
    override val routeOpnieuw = "Revoir l'itinéraire"

    override val hulpTitel = "Pas de souci.\nOn vous aide."
    override val hulpUitleg = "Arrêtez-vous un instant et regardez la porte la plus proche."
    override val hulpStap1Titel = "Trouvez le code du local"
    override val hulpStap1 = "Par exemple A101. Le code est sur ou à côté de la porte."
    override val hulpStap2Titel = "Saisissez ce code"
    override fun hulpStap2(doel: String?) = "Vous choisissez ainsi un nouveau point de départ." + (doel?.let { " Votre destination $it est conservée." } ?: "")
    override val hulpQr = "Vous pouvez aussi scanner le code QR à côté de la porte."
    override val startlocatieInvullen = "Saisir le point de départ"
    override val terugVorige = "Retour à l'étape précédente"

    override val waarSta = "Où êtes-vous ?"
    override val neemCode = "Recopiez le code du local à côté de vous."
    override val lokaalcode = "CODE DU LOCAL"
    override fun staatOpDeur(naam: String) = "$naam est-il sur la porte ?"
    override val bevestigAlleen = "Confirmez seulement si vous êtes à côté de ce local."
    override fun bevestigStart(naam: String) = "Confirmer le départ $naam"
    override val annuleren = "Annuler"

    override val andereTalen = "Kies je taal\nChoose your language"
    override val routeBewaard = "Votre itinéraire est conservé."
    override val routeBewaardUitleg = "Seule la langue des explications change."
    override val kiesTaal = "Choisissez votre langue"
    override val terug = "Retour"

    override val kProfiel = "PROFIL"
    override val profielUitleg = "Ainsi, nous vous montrons tout de suite le bon itinéraire."
    override val rolstoelgebruiker = "En fauteuil roulant"
    override val laterWijzigen = "Vous pourrez changer cela plus tard."
    override val laterWijzigenUitleg = "Réglages adaptés automatiquement (p. ex. sans escaliers)."
}

object OntwerpEN : Ontwerp {
    override val campus = "CAMPUS KAAI"
    override val gebouw = "Building"
    override val kStart = "START"
    override val kBestemming = "DESTINATION"
    override val kZoeken = "SEARCH"
    override val kRoute = "ROUTE"
    override val kOnderweg = "ON THE WAY"
    override val kAangekomen = "ARRIVED"
    override val kHulp = "HELP"
    override val kStartlocatie = "STARTING POINT"
    override val kTaal = "LANGUAGE"

    override val startTitel = "Find your\nroom calmly."
    override val startUitleg = "No app or account needed.\nI'll guide you step by step."
    override val jeStartBij = "YOU START AT"
    override val ergensAnders = "I'm somewhere else"

    override fun jeVertrektBij(naam: String, gebouw: String) = "You leave from $naam · $gebouw"
    override val kiesLokaal = "Choose your room"
    override val zoekVoorbeeld = "For example A204, a 204 or A2.04"
    override val spatiesUitleg = "Spaces and capitals don't matter."
    override val suggesties = "ALL ROOMS"
    override fun gevonden(n: Int) = if (n == 1) "1 ROOM FOUND" else "$n ROOMS FOUND"
    override val weetNietTitel = "Don't know the room number?"
    override val weetNietUitleg = "Ask at the reception desk or check your invitation."
    override fun routeNaar(naam: String) = "Route to $naam"
    override val hulpNodig = "Need help?"

    override fun routeNaarTitel(naam: String) = "Your route to $naam"
    override fun lopen(minuten: Int, meter: Int) = (if (minuten == 0) "< 1 min" else "$minuten min") + " walk · $meter m"
    override fun via(lift: Boolean, verdieping: String) = "Take the " + (if (lift) "lift" else "stairs") + " to ${verdieping.lowercase()}"
    override val zelfdeVerdieping = "You stay on the same floor"
    override val routeZonderTrappen = "Step-free route"
    override val zonderTrappenAan = "On · you take the lift"
    override fun zonderTrappenUit(heeftTrap: Boolean) = if (heeftTrap) "Off · this route has stairs" else "Off"
    override val startRoute = "Start the route"
    override val bestemmingWijzigen = "Change destination"

    override fun stap(i: Int, n: Int) = "STEP $i OF $n"
    override fun loopNaar(lift: Boolean) = if (lift) "Walk to the lift" else "Walk to the stairs"
    override val bijna = "Almost there"
    override val kijkVoorJe = "Look ahead while you walk."
    override val nietLive = "Your position isn't tracked live.\nTap the button when you get there."
    override val ikBenAanEinde = "I'm at the end"
    override fun ikStaBij(naam: String) = "I'm at $naam"
    override val verdwaald = "I'm lost"
    override val controleerDeur = "Check the number on the door."

    override fun neem(lift: Boolean, verdieping: String) = "Take the " + (if (lift) "lift" else "stairs") + " to ${verdieping.lowercase()}"
    override val drukOp = "PRESS"
    override val gaNaar = "GO TO"
    override fun liftTip(verdieping: String) = "Get out at ${verdieping.lowercase()}."
    override val liftTipUitleg = "After the lift, follow the signs and the route."
    override val trapTip = "Watch your step."
    override val trapTipUitleg = "Hold the handrail."
    override val gaPasVerder = "Only continue once you're upstairs."
    override fun ikBenOp(verdieping: String) = "I'm on ${verdieping.lowercase()}"
    override val scanBoven = "Scan the QR code next to a door there to continue."

    override fun welkom(naam: String) = "Welcome to $naam."
    override val afgerond = "Your route is complete. You can close this page."
    override val andersTitel = "Going somewhere else?"
    override val andersUitleg = "Start a new route from the QR code at the door."
    override val nieuweRoute = "Start a new route"
    override val routeOpnieuw = "View the route again"

    override val hulpTitel = "No worries.\nWe'll help you."
    override val hulpUitleg = "Stand still for a moment and look at the nearest door."
    override val hulpStap1Titel = "Find the room code"
    override val hulpStap1 = "For example A101. The code is on or next to the door."
    override val hulpStap2Titel = "Enter that code"
    override fun hulpStap2(doel: String?) = "That sets your new starting point." + (doel?.let { " Your destination $it is kept." } ?: "")
    override val hulpQr = "You can also scan the QR code next to the door."
    override val startlocatieInvullen = "Enter starting point"
    override val terugVorige = "Back to the previous step"

    override val waarSta = "Where are you now?"
    override val neemCode = "Copy the room code from the door next to you."
    override val lokaalcode = "ROOM CODE"
    override fun staatOpDeur(naam: String) = "Does the door say $naam?"
    override val bevestigAlleen = "Only confirm if you're standing next to that room."
    override fun bevestigStart(naam: String) = "Confirm starting point $naam"
    override val annuleren = "Cancel"

    override val andereTalen = "Kies je taal\nChoisissez votre langue"
    override val routeBewaard = "Your route is kept."
    override val routeBewaardUitleg = "Only the language of the instructions changes."
    override val kiesTaal = "Choose your language"
    override val terug = "Back"

    override val kProfiel = "PROFILE"
    override val profielUitleg = "So we can show you the right route straight away."
    override val rolstoelgebruiker = "Wheelchair user"
    override val laterWijzigen = "You can change this later."
    override val laterWijzigenUitleg = "Settings adapt automatically (e.g. no stairs)."
}

fun Taal.ontwerp(): Ontwerp = when (this) {
    Taal.NL -> OntwerpNL
    Taal.FR -> OntwerpFR
    Taal.EN -> OntwerpEN
}
