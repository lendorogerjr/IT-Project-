# Vectorkaart campus Kaai — overdracht

De app toont geen PNG-plannen meer, maar een eigen vectorkaart:
`shared/src/commonMain/composeResources/files/kaart.json` (±3 MB, verdiepingen -1 t.e.m. 5).
Stijl: donker, muren als lichte lijntekening (zoals het officiële plan), lichtgevende groene route, doellokaal groen gemarkeerd.

## Formaat (`binnennav-kaart`, versie 1)

Zelfde coördinaten als `gebouw.json`: meter, oorsprong linksboven op de A3-pagina, x naar rechts, z naar beneden.

```json
{ "formaat": "binnennav-kaart", "versie": 1, "verdiepingen": [
  { "niveau": 2,
    "omtrek":   [[x0, z0, x1, z1, ...]],
    "ruimtes":  [{ "soort": "lokaal|gang|trap|lift|ruimte", "naam": "A201", "punten": [x0, z0, ...], "label": [x, z] }],
    "ingangen": [[x, z]],
    "muren":    [[x0, z0, x1, z1, x2, z2]],
    "lijnen":   [{ "w": 0.15, "p": [x0, z0, ...] }] } ] }
```

- `muren` + `lijnen`: de muren van het PDF-plan (vlakjes en lijnen met dikte in meter); dit is wat getekend wordt.
- `ruimtes`: polygonen voor namen en het doellokaal (zelf niet ingekleurd). `omtrek`: buitenrand (momenteel niet getekend).
- `ruimte` = toiletten, technische lokalen, terrassen … (grijs, met nummer).
- `ingangen`: enkel op het gelijkvloers.

Code: `model/Plattegrond.kt` (inlezen) en `ui/Kaart.kt` (`PlanKaart`, tekenen met Compose).

## Opnieuw maken (na een nieuw PDF-plan)

Alles in `kaart-werk/`. Gebruik `xcrun swiftc` (de Swift-toolchain in de PATH kan de macOS-SDK niet laden).

```bash
cd kaart-werk
xcrun -sdk macosx swiftc -O extract.swift -o /tmp/extract
xcrun -sdk macosx swiftc -O vectorkaart.swift -o /tmp/vectorkaart
/tmp/extract plannen.pdf /tmp/vect.json            # vectoren per pagina (±230 MB)
for p in 1 2 3 4 5 6 7; do pdftotext -f $p -l $p -bbox-layout plannen.pdf /tmp/l$p.html; done
/tmp/vectorkaart /tmp/vect.json /tmp ../shared/src/commonMain/composeResources/files/gebouw.json \
  ../shared/src/commonMain/composeResources/files/kaart.json /tmp/controle_
```

`/tmp/controle_<niveau>.png` toont per verdieping wat er herkend is (rode stippen = punten van de graaf).
(`kaart2.swift` en `teken.swift` zijn de eerste poging; niet meer nodig.)

## Hoe het werkt (kort)

1. Muren = grijze muurvlakken + dikke zwarte lijnen + dunne lijnen die van muur tot muur lopen (ramen), zonder traptreden.
2. Deuren dicht door de muren 0,5 m te verdikken; alle dunne lijnen (gevels, dakranden) houden de ruimtes binnen.
3. Elke blauwe tekst van de PDF (201, VIII-2, auditorium 3 …) is een zaadje; de ruimte groeit tot tegen de muren.
4. Soort en naam uit de graaf: lokaalpunt met hetzelfde nummer → lokaal (bv. A201); 3+ deuren naar andere lokalen/trappen → gang/hal.
5. Liften = kader met een X tegen dikke muren. Ingangen = opening in de buitenmuur vanuit een gang.

## Gecontroleerd

- Alle 471 lokaalpunten liggen in of binnen 0,5 m van een ruimte (de punten staan in de deur).
- A201 (2de verdieping) valt in de ruimte A201; route A204 → A201 loopt door de gang (Android-emulator).

## Gekende beperkingen

- Automatisch herkend: sommige hallen of open ruimtes hebben een rare rand, en een paar terrassen staan als „ruimte” op de kaart.
- Ingangen: enkel wat als opening in de buitenmuur herkend wordt (4 op het gelijkvloers); niet elke ingang staat erop.
- De oude PNG's staan in `kaart-werk/oude-plannen/` (niet meer in de app). PDF en PNG's blijven buiten de repo.
- Open vraag: mag `kaart.json` (afgeleide, vereenvoudigde geometrie) in de repo van de groep?
