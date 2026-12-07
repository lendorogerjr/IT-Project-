# Stap 8: Uitvoer

De uitvoer: de route als bestanden.

- `Export.kt` (nieuw): per verdieping waar de route loopt een png met de plattegrond, de route, pijlen,
  genummerde stappen en "naar Trap A, verdieping 2"; `route.txt` met dezelfde nummers;
  `route.json` met alle nodes in volgorde (voor de pijlen in de latere app).
- `RoutePaneel.kt`: knop *Exporteer route…*.
- `Hoofdvenster.kt`: map kiezen en de bestanden schrijven.

**Testen:** route berekenen, *Exporteer route…*, map kiezen. `bash run.sh test` (31 geslaagd).

## Bestanden ten opzichte van stap 7

Nieuw:
- `src/main/kotlin/routeberekening/editor/Export.kt`

Gewijzigd:
- `README.md`
- `src/main/kotlin/routeberekening/editor/Hoofdvenster.kt`
- `src/main/kotlin/routeberekening/editor/RoutePaneel.kt`
- `src/test/kotlin/routeberekening/EditorTests.kt`
- `src/test/kotlin/routeberekening/Tests.kt`
