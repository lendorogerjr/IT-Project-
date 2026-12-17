package be.ehb.binnennav.nav

import be.ehb.binnennav.model.Knoop
import be.ehb.binnennav.model.RouteOverzicht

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

/**
 * Hoe zeker zijn we van je plaats en richting? Bepaalt de kleur van het indicatortje, hoe ver de pijlen
 * reiken en of we om een QR-code vragen.
 */
enum class Betrouwbaarheid { goed, matig, laag }

/** Waarmee de pijlen het laatst opnieuw zijn uitgelijnd (voor de korte melding). */
enum class AnkerSoort { qr, deurbord, beeld }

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
