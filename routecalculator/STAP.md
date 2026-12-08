# Stap 9: PDF-import

Een CAD-plan (vector-PDF) rechtstreeks inlezen in plaats van elk lokaal met de hand te tekenen.
Dit stuk draait in Python (via PyMuPDF), omdat het de PDF-structuur (tekst, posities, CAD-lagen) moet lezen;
Kotlin roept het aan als een los proces en leest het resultaat terug als JSON.

- `tools/importeer_pdf.py` (nieuw, Python): leest per pagina de titelhoek (niveau, schaal), herkent lokaalnummers
  (`A.012`) en trappenhal-labels (`II-2`) op hun tekstpositie, en kan daarna per gekozen pagina een plan-PNG
  renderen (met gekozen CAD-lagen verborgen) en een `kaart.json` wegschrijven in hetzelfde formaat als de editor
  al gebruikt. Twee acties: `info` (alles opzoeken, niets aanmaken) en `maak` (de map echt vullen).
- `Python.kt` (nieuw): start `tools/<script>` als los proces, met `.venv/bin/python3` als die bestaat
  (via `bash run.sh installeer`) anders het systeem-`python3`, en leest de laatste regel van de uitvoer als JSON.
- `PdfImport.kt` (nieuw): **Bestand > PDF-plan importeren…** — kiest de PDF, toont de pagina's (met instelbare
  verdieping) en de CAD-lagen in twee tabellen, vraagt een gebouwcode/-naam, en roept dan `maak` aan. Opent
  nadien de nieuwe kaart automatisch.
- `Hoofdvenster.kt`: het menu-item, en `openKaart(f: File)` — dezelfde opening als *Bestand > Openen…*, maar
  met een bestand dat al gekozen is (zodat `PdfImport` de nieuwe kaart kan tonen zonder een extra dialoog).
- `run.sh`: subcommando `installeer` (maakt `.venv/` aan, installeert PyMuPDF). Enkel nodig voor de import zelf;
  de editor en de calculator blijven zonder Python werken.

**Let op:** deze stap plaatst enkel de lokalen en trappenhallen als nodes. De gangen teken je zelf nog
(zoals in stap 5), en elk lokaal verbind je zelf met een deur naar de dichtstbijzijnde gang — dat automatisch
aansluiten is geen onderdeel van deze stap.

**Testen:**
- `bash run.sh test` (31 geslaagd — ongewijzigd, deze stap voegt geen nieuwe calculator-tests toe).
- `bash run.sh installeer`, dan **Bestand > PDF-plan importeren…** met een echt CAD-plan: pagina's en lagen
  moeten herkend worden, en na bevestigen opent de nieuwe kaart met de lokalen als eindpunten.
- Zonder `bash run.sh installeer` geeft de import een duidelijke foutmelding die daarnaar verwijst, in plaats
  van vast te lopen.

## Bestanden ten opzichte van stap 8

Nieuw:
- `tools/importeer_pdf.py`
- `src/main/kotlin/routeberekening/editor/Python.kt`
- `src/main/kotlin/routeberekening/editor/PdfImport.kt`

Gewijzigd:
- `README.md`
- `run.sh`
- `.gitignore`
- `src/main/kotlin/routeberekening/editor/Hoofdvenster.kt`
