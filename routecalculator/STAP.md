# Stap 7: Tweede invoer: vertrek, bestemming en profiel

De tweede invoer van de calculator krijgt een eigen tabblad.

- `RoutePaneel.kt` (nieuw): tabblad Route met vertrek, bestemming en profiel, *Geselecteerde node* (bv. de deur met
  de QR-code), *Omdraaien*, *Bereken route*, en de aanwijzingen als tekst (`routeTekst()`, `routeAfstand()`).
- `Hoofdvenster.kt`: het tijdelijke menu *Route testen…* is weg; een wijziging aan de kaart maakt de route ongeldig.

**Testen:** Voorbeeld openen, tabblad Route, kies Lokaal A, Lokaal G, leerling en daarna rolstoel.
`bash run.sh test` (29 geslaagd).

## Bestanden ten opzichte van stap 6

Nieuw:
- `src/main/kotlin/routeberekening/editor/RoutePaneel.kt`

Gewijzigd:
- `README.md`
- `src/main/kotlin/routeberekening/editor/Hoofdvenster.kt`
- `src/test/kotlin/routeberekening/EditorTests.kt`
- `src/test/kotlin/routeberekening/Tests.kt`
