# Stap 6: Routeberekening op basis van de calculator

De kaart wordt gekoppeld aan de calculator.

- `Koppeling.kt` (nieuw): `naarCampus()` zet de kaart (pixels) om naar de invoer van de calculator (meter),
  `controle()` zoekt fouten in de kaart, `tekenRoute()` tekent de route met pijlen op het plan.
- `Hoofdvenster.kt`: `berekenRoute()` laat `Routezoeker` rekenen en toont de route; menu en knop *Controleer*;
  de plannenlijst toont waar de route loopt. Tijdelijk: Kaart > *Route testen…* om namen in te tikken
  (stap 7 vervangt dit).

**Testen:** Bestand > Voorbeeld openen, Kaart > Route testen… (Lokaal A naar Lokaal G).
`bash run.sh test` (28 geslaagd).

## Bestanden ten opzichte van stap 5

Nieuw:
- `src/main/kotlin/routeberekening/editor/Koppeling.kt`

Gewijzigd:
- `README.md`
- `src/main/kotlin/routeberekening/editor/Hoofdvenster.kt`
- `src/main/kotlin/routeberekening/editor/KaartPaneel.kt`
- `src/test/kotlin/routeberekening/EditorTests.kt`
- `src/test/kotlin/routeberekening/Tests.kt`
