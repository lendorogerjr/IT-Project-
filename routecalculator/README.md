# Routecalculator met kaarteditor

Kotlin-desktopvenster (Swing) rond de routecalculator, zonder HTML en zonder extra bibliotheken.
Het project is in stappen opgebouwd. Elke zip is een volledig, werkend project; `STAP.md` zegt wat er in deze stap bijkwam.

| Stap | Inhoud |
|---|---|
| 1 | Opzet: calculator, bouwen met `run.sh`, testen |
| 2 | Editor, basisopmaak: venster, werkbalk, lijst, kaart, tabbladen, statusbalk |
| 3 | Opmaak van de editor: stijl, symbolen, legende |
| 4 | Kaarten inladen: plannen, afbeelding, schaal, zoomen, opslaan en openen |
| 5 | Nodes toevoegen: plaatsen, verbinden, eigenschappen, trappen en liften |
| 6 | Routeberekening: kaart omzetten naar de calculator, controle, route op de kaart |
| 7 | Tweede invoer: vertrek, bestemming en profiel, aanwijzingen |
| 8 | Uitvoer: route als png per verdieping, `route.txt` en `route.json` |
| 9 | PDF-import: een CAD-plan rechtstreeks inlezen in plaats van met de hand te tekenen |

## Installeren en starten (Mac)

```
brew install openjdk kotlin
bash run.sh          # de interface starten
bash run.sh test     # de testen draaien
```

De eerste keer bouwen duurt een halve minuut. In VS Code kan het ook via Terminal > Taak uitvoeren.

Voor de PDF-import is Python nodig (eenmalig, los van de Kotlin-build):

```
brew install python
bash run.sh installeer     # maakt .venv/ aan en installeert PyMuPDF
```

## Werkwijze

1. **Kaart > Plan toevoegen**: gebouwcode (bv. `B`), gebouwnaam, verdieping en de plattegrond (png of jpg).
   Een pdf zet je eerst om naar png (Voorvertoning > Archief > Exporteer). Zonder afbeelding krijg je een leeg raster.
2. **Schaal instellen**: klik twee punten waarvan je de echte afstand kent en geef die in meter.
3. **Nodes plaatsen**: kies het type in de werkbalk en klik op de kaart.
   - Met *Automatisch verbinden* wordt elke nieuwe node verbonden met de geselecteerde node: zo teken je een gang in één keer.
   - Een nieuwe node lijnt uit op de geselecteerde node (rechte gangen). Shift = altijd een rechte hoek.
   - Een eindpunt vraagt een lokaalcode. Een trap of lift vraagt een naam: geef op elke verdieping dezelfde naam
     (bv. `Trap A`), dan worden de verdiepingen automatisch verbonden. Een trap is standaard niet voor `rolstoel`.
4. **Verbinden**: klik twee nodes; twee verbonden nodes aanklikken wist de verbinding.
   Tussen gebouwen: ingang aanklikken, ander plan kiezen, andere ingang aanklikken, afstand in meter ingeven.
5. **Selecteren**: node verslepen, eigenschappen aanpassen in het tabblad *Node*. Delete verwijdert.
6. **Controleer**: meldt fouten zoals een eindpunt zonder naam of met twee verbindingen, een plan zonder schaal
   of losse delen van het netwerk.
7. **Route**: kies vertrek, bestemming en profiel, klik *Bereken route*. *Geselecteerde node* neemt de node die je
   op de kaart aanklikte, bv. de deur waar de QR-code hangt.
8. **Exporteer route…**: per verdieping een png met de route en genummerde stappen, `route.txt` met dezelfde
   nummers, en `route.json` met alle nodes in volgorde (voor de pijlen in de latere app).

Zoomen met het scrollwiel, schuiven met de rechtermuisknop, *Passend* toont het hele plan.
**Bestand > Voorbeeld openen** laadt het testnetwerk (3 verdiepingen, 2 trappen, 1 lift).

9. **Bestand > PDF-plan importeren…**: kies een vector-PDF uit het CAD-pakket. Per pagina (= verdieping) worden
   de lokaalnummers automatisch eindpunten, en herkende trappenhal-labels (bv. `II-2`) worden trappenhallen.
   Je kiest zelf welke pagina's worden ingelezen, op welke verdieping elke pagina komt, en welke CAD-lagen
   verborgen worden (arcering, daken, aanzichten…), vóór het echt wordt aangemaakt.
   De PDF zelf wordt niet gewijzigd: alles komt in een nieuwe map `<bestandsnaam>-kaart/` naast de PDF.
   Na het importeren moet je nog zelf de gangen tekenen en elk lokaal met een deur verbinden — dat automatiseren
   zit niet in deze stap. **Vereist eenmalig `bash run.sh installeer`** (zie hierboven).

## Pakketten

| Pakket | Inhoud |
|---|---|
| `model`, `netwerk`, `kosten`, `toegang`, `zoeken`, `aanwijzingen` | De calculator (stap 1) |
| `editor` | De interface (vanaf stap 2) |

De calculator weet niets van de interface.
`Koppeling.kt` zet de kaart (pixels) om naar een `Campus` (meter), daarna rekent `Routezoeker` zoals voorheen.
