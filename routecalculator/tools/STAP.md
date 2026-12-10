# Stap 11: leesbare kaart bij veel lokalen + benoemde ruimtes herkennen

Een gebruiker stuurde een screenshot van een geïmporteerd plan (campus Nijverheidskaai, Erasmus
Hogeschool Brussel) waarop **niemand wijs kon**: tientallen overlappende naamlabels op elkaar, en
een aantal ruimtes (de auditoria) kwamen helemaal niet overeen met wat er op het echte plan staat.
Twee aparte oorzaken, twee aparte oplossingen:

## 1. Namen pas tonen vanaf een bepaald zoomniveau (editor)

De editor tekende voorheen **altijd** de naam van elke node, op een vaste schermgrootte, ongeacht
hoe ver je uitgezoomd was. Bij "Passend" (hele verdieping in beeld) met 100+ lokalen overlapt die
tekst dan volledig tot een onleesbare kluwen.

Nu verschijnt een naam pas als je zoomniveau boven een drempel zit (`LABEL_ZOOM_DREMPEL = 0.55` in
`KaartPaneel.kt`), **behalve** voor de node die je net geselecteerd hebt — die toont zijn naam altijd,
ook helemaal uitgezoomd. Zoom je in op een deel van de kaart, dan verschijnen de namen daar vanzelf
weer. Dit is een zuiver visuele wijziging; er verandert niets aan de data of aan hoe routes berekend
worden.

## 2. Ruimtes zonder lokaalnummer herkennen bij de PDF-import ("benoemde ruimtes")

Op het echte plan staan grote ruimtes als een auditorium, een theaterzaal, de agora of een filmstudio
vaak enkel met een woord aangeduid, zonder het gebruikelijke lokaalnummer (zoals "B.012"). De import
herkende die voorheen niet: een los woord zonder cijfercode werd overgeslagen, of — erger — een los
cijfer ernaast werd wél als lokaal opgepikt, maar dan zonder het woord, wat verwarrende naamloze
duplicaten opleverde.

De import heeft nu een vaste lijst herkenbare woorden (`auditorium`, `aula`, `zaal`, `theaterzaal`,
`filmstudio`, `agora`, `refter`, `cafetaria`, `bibliotheek`, `mediatheek`, `foyer`, `inkomhal`,
`sportzaal`, `turnzaal`, `labo`, `onthaal`, `directie`, `leraarskamer`, `personeelszaal`,
`wachtzaal`). Komt zo'n woord voor op het plan, dan wordt het als lokaal (`EINDPUNT`-node) toegevoegd.
Staat er een los cijfer vlak naast (zelfde lijn, niet te ver weg), dan worden ze samengevoegd tot
één naam zoals "Auditorium 1"; staat er niets bij, dan wordt enkel het woord gebruikt ("Agora",
"Filmstudio"). De lijst kan aangepast worden via `"benoemdeRuimtes": [...]` in de instellingen.

Getest op het echte voorbeeldplan: 7 benoemde ruimtes herkend (4× auditorium, waarvan er 2 een
nummer meekregen, plus theaterzaal, filmstudio en agora). De editor meldt na de import hoeveel er
gevonden zijn, zodat je ze even kan nakijken — dit blijft een heuristiek, geen garantie dat alles
perfect benoemd wordt.

## Bestanden ten opzichte van stap 10

Enkel gewijzigd, geen nieuwe bestanden:
- `src/main/kotlin/routeberekening/editor/KaartPaneel.kt` — zoomdrempel voor naamlabels.
- `tools/importeer_pdf.py` — herkenning van benoemde ruimtes zonder lokaalnummer.
- `README.md` — stap 11 toegevoegd aan de tabel, plus uitleg bij beide wijzigingen.

## Testen

```bash
bash run.sh test
```

31/31 tests slagen, zoals bij stap 10 — deze stap wijzigt geen rekenlogica, enkel het tonen van
labels in de editor en de herkenning van extra lokaalnamen bij import.
