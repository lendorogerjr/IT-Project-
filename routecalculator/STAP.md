# Stap 12: nummer ook onder het woord herkennen bij benoemde ruimtes

Na stap 11 stuurde de gebruiker een close-up van het echte plan: "auditorium 1", "auditorium 2" en
"auditorium 4" staan er duidelijk op, met het cijfer **onder** het woord "auditorium" in plaats van
ernaast op dezelfde regel. Stap 11's koppeling keek enkel naast het woord (zelfde regel), dus deze
opstelling werd gemist — de 4 auditoria kwamen allemaal als kale "Auditorium" (zonder nummer) binnen
en werden samen als "komt meer dan eens voor"-duplicaat gemeld, in plaats van als 4 apart herkenbare
ruimtes.

## De fix

`tools/importeer_pdf.py`, in `labels_van()`: de koppeling van een benoemde-ruimte-woord met een los
cijfer kijkt nu naar **twee** mogelijke opstellingen in plaats van één:
1. het cijfer naast het woord, op dezelfde regel (de bestaande stap-11-opstelling: "zaal 3");
2. **nieuw**: het cijfer op de regel eronder (of erboven), horizontaal ongeveer gecentreerd onder
   het woord (de opstelling uit het echte plan: "auditorium" met "2" eronder).

Een paar op dezelfde regel weegt nog steeds zwaarder (dat is de meest voorkomende en minst
dubbelzinnige opstelling); het gestapelde paar wordt enkel gebruikt als er geen beter paar op
dezelfde regel gevonden wordt.

Getest op het echte voorbeeldplan (`labels_van()` rechtstreeks aangeroepen op pagina 1): voorheen
2 van de 4 auditoria met nummer, nu alle 4 (`Auditorium 1`, `Auditorium 2`, `Auditorium 3`,
`Auditorium 4`). De volledige `maak()`-aanroep meldt "Auditorium" niet langer als duplicaat.

## Bestanden ten opzichte van stap 11

Enkel gewijzigd, geen nieuwe bestanden:
- `tools/importeer_pdf.py` — gestapelde woord/cijfer-koppeling toegevoegd.
- `README.md` — stap 12 toegevoegd aan de tabel en uitleg.

## Testen

```bash
bash run.sh test
```

31/31 tests slagen — deze stap wijzigt enkel de PDF-import, geen rekenlogica.
