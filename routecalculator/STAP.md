# Stap 10: automatische gangdetectie bij de PDF-import

Stap 9 maakte van elk lokaalnummer en elke trappenhal-label al een node — maar de gangen zelf (de
corridors die alles verbinden) moesten daarna nog volledig met de hand getekend worden. Deze stap
leidt die gangen automatisch af uit het plan zelf, **zonder AI**: puur beeldverwerking op de al
gerenderde plan-afbeelding.

## Hoe het werkt

1. De plan-PNG (die `maak` toch al rendert) wordt gelezen als een pixel-raster.
2. Donkere pixels (< drempel) = "inkt" (muren, lijnwerk). De rest is kandidaat-vloeroppervlakte.
3. Kleine gaten in die vloeroppervlakte (tekst, meubel-hatch, kruisjes) worden opgevuld, en te kleine
   losse stukjes (ruis) genegeerd, zodat alleen echte, bruikbare vloerdelen overblijven.
4. Die vloeroppervlakte wordt uitgedund tot een **skelet** (medial axis) — een dunne lijn door het
   midden van elke gang en elke kamer.
5. Van dat skelet wordt een graaf gemaakt: kruispunten en uiteinden worden knopen, de paden
   daartussen worden randen (met hun lengte in pixels). Korte, dode zijtakjes (ruis) worden eerst
   weggesnoeid; knopen die vlak bij elkaar liggen worden samengevoegd tot één logisch gangpunt.
6. Elk lokaal en elke trap (al herkend in stap 9) wordt gekoppeld aan het dichtstbijzijnde gangpunt.
   Ligt niets dichtbij genoeg (> ~34 m, typisch een andere vleugel), dan wordt dat gemeld in plaats
   van een onzinnige verbinding te maken.
7. Alles komt in dezelfde `kaart.json` terecht: gangpunten als `ROUTE`-nodes (type dat "Gang tekenen"
   in de editor ook gebruikt) en de verbindingen erbij — precies wat je anders met de hand zou tekenen.

Getest op een echt CAD-plan (een schoolcampus, 8 verdiepingen, 50-200 lokalen per verdieping):
100% van de lokalen en trappen op de geteste verdiepingen werd automatisch aan het gangennet
gekoppeld, zonder foutmeldingen bij het openen in de editor.

**Belangrijk:** dit is een heuristiek op het plan-*beeld*, geen echte CAD/vector-interpretatie. Het
geeft een volledig verbonden, bruikbaar startpunt — geen perfect minimaal gangennet. Vooral drukke
of complexe zones (grote zalen, nauwe trappenhallen) verdienen een korte controle in de editor
nadien; dat was al zo voor stap 9 en blijft de aanbevolen werkwijze.

- `tools/importeer_pdf.py` (gewijzigd): nieuwe functies `_gangdetectie_beschikbaar`, `_vloermasker`,
  `_skeletgraaf`, `_cluster_knopen` en `genereer_gangen`; `maak()` roept die per verdieping aan
  (instelling `"gangen"`, standaard aan) en voegt de gangpunten/verbindingen toe aan de kaart.
  Ontbreken numpy/scipy/scikit-image, dan wordt deze stap overgeslagen met een duidelijke melding —
  de rest van de import (lokalen, trappen) blijft gewoon werken, zoals in stap 9.
- `PdfImport.kt` (gewijzigd): extra aanvinkbare optie "Gangen automatisch herkennen…" in het
  import-dialoogvenster, en een aangepaste tekst in het "volgende stappen"-bericht na het importeren.
- `run.sh` (gewijzigd): `installeer` installeert nu ook `numpy`, `scipy` en `scikit-image`.
- `README.md` (gewijzigd): stap 10 in de tabel, uitleg bij de werkwijze en de installatie.

**Testen:**
- `bash run.sh test` (31 geslaagd — ongewijzigd, deze stap voegt geen nieuwe calculator-tests toe;
  de gangdetectie zit in het Python-hulpmiddel, niet in de Kotlin-calculator).
- `bash run.sh installeer` (haalt nu ook numpy/scipy/scikit-image op), dan **Bestand > PDF-plan
  importeren…** met een echt CAD-plan: naast de lokalen en trappen verschijnen nu ook de automatisch
  herkende gangpunten en -verbindingen, en openen zonder foutmelding.
- Zonder numpy/scipy/scikit-image (of met het vinkje uit): de import werkt nog steeds, exact zoals in
  stap 9, met een melding dat gangdetectie werd overgeslagen.

## Bestanden ten opzichte van stap 9

Gewijzigd:
- `tools/importeer_pdf.py`
- `src/main/kotlin/routeberekening/editor/PdfImport.kt`
- `run.sh`
- `README.md`

Geen nieuwe bestanden deze stap.
