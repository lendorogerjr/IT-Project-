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
| 10 | Automatische gangdetectie bij de PDF-import: geen AI, een netwerk van gangen wordt afgeleid uit het plan zelf |
| 11 | Leesbare kaart bij veel lokalen (namen pas tonen bij voldoende zoom) + benoemde ruimtes (auditorium, zaal, agora, …) herkennen bij de PDF-import |
| 12 | Benoemde ruimtes: nummer ook herkennen als het eronder staat (niet enkel ernaast op dezelfde regel) |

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
bash run.sh installeer     # maakt .venv/ aan en installeert PyMuPDF + numpy/scipy/scikit-image
```

De drie extra pakketten (numpy, scipy, scikit-image) zijn voor de automatische gangdetectie (stap 10).
Zonder die pakketten werkt de PDF-import nog steeds, maar dan zonder automatische gangen (zoals in stap 9).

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
Namen van nodes verschijnen pas vanaf een bepaald zoomniveau (zoom in als je op een drukke kaart
de naam van een specifiek lokaal niet ziet) — zo blijft *Passend* op een kaart met veel lokalen
overzichtelijk in plaats van een kluwen van overlappende tekst. Een geselecteerde node toont zijn
naam altijd, ook uitgezoomd.

9. **Bestand > PDF-plan importeren…**: kies een vector-PDF uit het CAD-pakket. Per pagina (= verdieping) worden
   de lokaalnummers automatisch eindpunten, en herkende trappenhal-labels (bv. `II-2`) worden trappenhallen.
   Je kiest zelf welke pagina's worden ingelezen, op welke verdieping elke pagina komt, en welke CAD-lagen
   verborgen worden (arcering, daken, aanzichten…), vóór het echt wordt aangemaakt.
   De PDF zelf wordt niet gewijzigd: alles komt in een nieuwe map `<bestandsnaam>-kaart/` naast de PDF.
   **Vereist eenmalig `bash run.sh installeer`** (zie hierboven).

10. **Automatische gangdetectie** (aan te vinken bij het importeren, standaard aan): naast de lokalen en trappen
    wordt ook een netwerk van gangen afgeleid uit de plattegrond zelf — geen AI, puur beeldverwerking op de
    gerenderde kaart. De vrije vloeroppervlakte (alles behalve muren) wordt uitgedund tot een lijnenskelet;
    kruispunten en uiteinden daarvan worden gangpunten, en elk lokaal/elke trap wordt automatisch verbonden met
    het dichtstbijzijnde gangpunt. Resultaat: je hoeft normaal geen gangen meer met de hand te tekenen.
    Dit is een heuristiek op basis van het plan-beeld, geen echte CAD-interpretatie: controleer zeker drukke of
    complexe zones in de editor (grote zalen, nauwe gangen, trappenhallen) en teken zelf bij waar nodig. Een
    lokaal dat te ver van elk gangpunt ligt (bv. een andere vleugel) wordt niet automatisch gekoppeld — gebruik
    dan de bestaande "Verbinden"-werkwijze. Werkt alleen met numpy/scipy/scikit-image geïnstalleerd
    (`bash run.sh installeer`); ontbreken ze, dan valt de import terug op het gedrag van stap 9 (manueel tekenen).

11. **Benoemde ruimtes bij de PDF-import**: niet elk lokaal heeft een nummer — grote zalen, auditoria,
    een agora, een bibliotheek… staan op het plan vaak enkel met een woord. Die werden voorheen gemist
    (geen cijfercode om te herkennen) of kwamen er verkeerd in (enkel een los cijfer, zonder het woord
    ernaast). Een vaste lijst herkenbare woorden (`auditorium`, `aula`, `zaal`, `theaterzaal`,
    `filmstudio`, `agora`, `refter`, `cafetaria`, `bibliotheek`, …) wordt nu ook als lokaal herkend, en
    als er een los cijfer vlak naast staat (bv. "auditorium 1") wordt dat samengevoegd tot één naam.
    Eigen woorden toevoegen kan via `"benoemdeRuimtes": [...]` in de instellingen (standaard de lijst
    hierboven). Dit blijft een heuristiek: een ruimte zonder nummer én zonder bijpassend woord in de
    lijst wordt nog altijd gemist — kijk de melding "benoemde ruimtes herkend" na in de editor.

12. **Nummer ook onder het woord herkennen**: op sommige plannen staat het cijfer niet naast het
    woord op dezelfde regel, maar eronder (bv. "auditorium" met daaronder los een "2"). Dat werd in
    stap 11 nog gemist — enkel cijfers op dezelfde regel werden gekoppeld — waardoor meerdere
    auditoria allemaal als kale "Auditorium" (zonder nummer) binnenkwamen en als duplicaat gemeld
    werden. De koppeling houdt nu ook rekening met een cijfer net onder (of boven) het woord,
    gecentreerd eronder. Resultaat op het echte voorbeeldplan: alle 4 auditoria krijgen nu hun eigen
    nummer (1 t/m 4) in plaats van 2 van de 4.

## Pakketten

| Pakket | Inhoud |
|---|---|
| `model`, `netwerk`, `kosten`, `toegang`, `zoeken`, `aanwijzingen` | De calculator (stap 1) |
| `editor` | De interface (vanaf stap 2) |

De calculator weet niets van de interface.
`Koppeling.kt` zet de kaart (pixels) om naar een `Campus` (meter), daarna rekent `Routezoeker` zoals voorheen.
