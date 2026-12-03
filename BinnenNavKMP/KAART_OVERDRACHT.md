# Overdracht vectorkaart (stand van zaken)

Doel: de PNG-plannen vervangen door een eigen, eenvoudige vectorkaart die de app zelf tekent.

## Wat er al is (map `kaart-werk/`)
- `extract.swift`: leest alle vectoren uit `kaai/plannen_v2/2025_plannen_RITCS_kaai.pdf` (CGPDFScanner, met CTM en Form XObjects).
  `xcrun swiftc -O extract.swift -o extract && ./extract kaai.pdf vect.json` (228 MB). Splits per pagina naar `p0.json`..`p7.json`
  (pagina i = verdieping i-1). Elk item: `p` punten in pt (oorsprong linksboven), `z` gesloten, `w`/`s` lijndikte/kleur, `f` vulkleur.
- `kaart2.swift`: maakt `kaart.json`. `./kaart2 <map met pN.json> gebouw.json kaart.json controle_`
  - muren = grijze vlakken (0.33) + zwarte lijnen met w >= 0.3; logo linksboven overgeslagen.
  - raster 0.1 m; "binnen" = niet bereikbaar van de paginarand na 1.5 m verdikken, daarna 16 stappen teruggegroeid (halo weg).
  - vloer = binnen minus muren, als rechthoeken.
- `kaart.json` (3.1 MB, coördinaten in meter = zelfde x/z als de knopen in gebouw.json, oorsprong 0):
  `{"formaat":"binnennav-kaart","versie":1,"verdiepingen":{"<niveau>":{"vloer":[x,z,b,h, ...],"muurvlakken":[[x,z,x,z,...]],"muurlijnen":[{"p":[x,z,...],"w":dikte}]}}}`
- `controle_0.png`: controlebeeld gelijkvloers (muren zien er proper uit).
- `teken.swift`: debugrenderer per categorie.

## Wat niet lukte
- Lokalen apart vullen (flood fill vanaf de deurknoop): maar ±15% lukt, deuren lekken. Daarom geschrapt.
  Voorstel: labels van lokalen gewoon op de `lokaal`-knopen uit gebouw.json zetten, trappen als icoon op `trap`-knopen.

## Nog te doen
- `kaart.json` in `shared/src/commonMain/composeResources/files/` zetten (afgeleide geometrie; vraag Ayoub of dat in de repo mag, de PDF/PNG niet).
- `shared/.../ui/Kaart.kt` (`PlanKaart`) herschrijven: vloer lichtgroen, muren donkergroen, labels, route, positie. Zoom-limiet van 25 m kan dan weg.
- PNG's in `files/plannen/` + PNG-laden verwijderen; `plan` in gebouw.json mag blijven voor meterPerPixel of weg.
- Grootte: muurvlakken kunnen nog sterk vereenvoudigd worden (Douglas-Peucker) als 3 MB te veel is.
