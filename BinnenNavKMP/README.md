# BinnenNav (Kotlin Multiplatform)

Binnennavigatie met AR voor de Kaai-campus van de EHB, voor Android en iPhone.
Eén gedeelde Kotlin-code (Compose-interface, graaf + A*, uitlijning, routevolger) en per platform enkel de AR:

- `shared/` – alle schermen (NL/FR/EN), `gebouw.json` (graaf Kaai v2), navigatielogica en tests.
- `androidApp/` – `ArCoreScherm.kt`: ARCore + ML Kit (QR) + OpenGL ES 2 (chevrons).
- `iosApp/` – `ArScherm.swift`: ARKit + Vision (QR) + RealityKit (chevrons).

## Starten

Vereisten: JDK 21, Android SDK, Xcode, `xcodegen`.

```bash
./gradlew :shared:jvmTest                 # tests
./gradlew :androidApp:installDebug        # Android (toestel met ARCore; zonder ARCore: route als tekst)
cd iosApp && xcodegen generate && open iosApp.xcodeproj   # iPhone (eigen Team kiezen bij Signing)
```

De build-mappen heten `build.nosync/` zodat iCloud ze niet synchroniseert.

## Hoe de AR werkt

1. Scan een QR-code `BINNENNAV:<knoop-id>` naast een deur: positie + muurrichting → uitlijning plan ↔ AR-wereld.
2. Kies een bestemming: A* over de graaf, chevrons om de 0,7 m op de vloer (enkel binnen 8 m zichtbaar).
3. Onderweg herijkt elke volgende QR-code de uitlijning; na een trap/lift opnieuw scannen.

## Plannen

Het officiële plan staat in `kaart-werk/plannen.pdf`; de app tekent zelf de vectorkaart `shared/src/commonMain/composeResources/files/kaart.json`
die daaruit gemaakt is. Hoe je die opnieuw maakt: zie `KAART_OVERDRACHT.md`.

## Profielen en toegang

In het route-overzicht kies je een profiel (Student, Docent, Rolstoel), dezelfde profielen als in de routecalculator
(branch `editor`). Het profiel blijft bewaard op het toestel.

- **Rolstoel**: de route neemt nooit een trap, enkel liften.
- **Toegang**: een knoop in `gebouw.json` kan optioneel `"toegang": ["leerkracht"]` hebben (enkel die profielen mogen erdoor)
  en `"gesloten": true` (niemand). Zonder die velden mag iedereen erdoor, dus bestaande bestanden blijven werken.
