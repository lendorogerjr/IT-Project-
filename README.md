# Indoornavigatie in AR – campus Kaai (EhB)

App om de weg te vinden binnen campus Kaai van de Erasmushogeschool Brussel, op **iPhone en Android**.
Je scant de QR-code naast een deur, kiest een lokaal en de app toont pijlen op de vloer (AR) en een plattegrond tot aan de bestemming.

De naam van de app ligt nog niet vast: "BinnenNav" is een werknaam (ook in het QR-formaat `BINNENNAV:<knoop-id>`).

## Wat zit waar

| Map | Wat | Stand |
|---|---|---|
| [`BinnenNavKMP/`](BinnenNavKMP/README.md) | **De app.** Kotlin Multiplatform: gedeelde Compose-schermen (NL/FR/EN), graaf + A*, routevolger; AR met ARKit (iPhone) en ARCore (Android). | Hoofdproject, getest op iPhone |
| [`routecalculator/`](routecalculator/README.md) | Kaarteditor + routecalculator (Kotlin, Swing) van Simon: nodes tekenen op plannen, profielen `leerling` / `leerkracht` / `rolstoel`, route-uitvoer. | Werkt op de Mac (`bash run.sh`) |
| [`editor/`](editor/index.html) | Offline webeditor voor plattegronden: plan laden, schaal, punten en verbindingen, JSON exporteren, QR-codes afdrukken. | Open `editor/index.html` in een browser |
| [`docs/FORMAAT.md`](docs/FORMAAT.md) | JSON-formaat van de graaf (`binnennav-graaf` v1): assen, velden, kost, A*, looptijd. | Referentie voor alle onderdelen |
| [`data/`](data/kaai/README.md) | Graaf van campus Kaai + QR-codes, en een klein testgebouw met 2 verdiepingen. | |
| `tools/kaai/` | Python-scripts die de graaf van Kaai opnieuw opbouwen uit de PDF met de plannen. | |
| `ios/` | Eerste prototype in Swift (ARKit, iOS 17+). Vervangen door `BinnenNavKMP/`, bewaard ter referentie. | Niet meer bijgewerkt |

## De app starten

Vereisten: JDK 21, Android SDK, Xcode, `xcodegen` (`brew install xcodegen`).

```bash
cd BinnenNavKMP
./gradlew :shared:jvmTest                 # tests van de gedeelde logica
./gradlew :androidApp:installDebug        # Android (toestel met ARCore; zonder ARCore: route als tekst)
cd iosApp && xcodegen generate && open iosApp.xcodeproj   # iPhone: eigen Team kiezen bij Signing
```

AR werkt enkel op een echt toestel, niet in de simulator.

**Automatische controle (GitHub Actions)**: bij elke push naar `main` en bij elke pull request draaien de gedeelde tests, wordt de Android-app gebouwd (de APK staat bij de run), wordt de iPhone-app gebouwd voor de simulator en draaien de tests van de routecalculator. Zie het tabblad *Actions* en `.github/workflows/ci.yml`.

## Wat de app kan

- **Eerste start**: taal (NL/FR/EN), student of docent, rolstoel aan/uit, licht of donker. Later aan te passen via het tandwiel (Instellingen).
- **Startpunt**: QR-code naast een deur scannen (of zonder AR het lokaal kiezen).
- **Bestemming**: zoeken, recente bestemmingen, filter per verdieping.
- **Route-overzicht**: afstand en looptijd, route per verdieping in genummerde stappen, profiel (trap of lift).
- **Onderweg**: pijlen op de vloer, instructie met afstand en de bocht erna, voortgang, trillen bij een bocht, hulp als je verdwaalt.
  Liggen de pijlen buiten beeld, dan zegt een grote pijl naar welke kant je moet draaien. Na 30 m zonder QR-code vraagt de app om er een te scannen (de pijlen verschuiven stilaan).
- **AR-bordjes** (iPhone): bij elke bocht zweeft een bordje op ooghoogte ("← A047") dat naar je toe draait; de bestemming heeft een lichtgevende ring op de vloer en een naambordje. Android toont voorlopig enkel de pijlen en het paaltje.
- **Kaartje**: beweegt mee (groot als je het toestel plat houdt), het gelopen stuk wordt grijs, een ring toont de volgende bocht; knoppen om terug te centreren en om de kaart in je looprichting te draaien.
- **Andere verdieping**: trap of lift nemen en daar opnieuw een QR-code scannen.
- **Profielen**: student neemt de trap, docent mag trap en lift, rolstoel enkel de lift. Knopen in de graaf kunnen `"toegang"` en `"gesloten"` hebben.
- **Toegankelijkheid**: VoiceOver/TalkBack lezen instructies voor, knoppen van minstens 48 dp.

## Hoe de AR werkt

1. De QR-code `BINNENNAV:<knoop-id>` naast een deur geeft de positie en de richting van de muur: zo wordt het plan uitgelijnd op de AR-wereld.
2. A* zoekt de kortste route in de graaf; om de 0,7 m komt een pijl op de vloer (zichtbaar tot 8 m ver).
3. Elke volgende QR-code onderweg stelt de uitlijning bij; na een trap of lift scan je opnieuw.

## Branches

Werk gebeurt op branches; `main` bevat de versie die werkt.

| Branch | Inhoud |
|---|---|
| `main` | Alles samen (deze stand). |
| `ui-ux-figma` | Verdere verbeteringen aan de app (Figma-ontwerp + UX); wordt in `main` gemerged als ze getest zijn. |
| `kotlin-app` | Eerste versie van de Kotlin-app (nu in `main`). |
| `android-figma-ui` | Schermen volgens het Figma-ontwerp (Roger, nu in `main`). |
| `editor` | Routecalculator met kaarteditor (Simon, nu in `main`). |
| `routeberekening` | Eerste versie van de routecalculator (Simon); vervangen door `editor`. |
| `kaai-plannen` | Webeditor, formaat, graaf Kaai en Swift-prototype (nu in `main`). |
| `ui-ux` | Verlaten variant met enkel een donker thema. |

## Plannen van de school

Het officiële plan van Kaai staat in `BinnenNavKMP/kaart-werk/plannen.pdf`; de app tekent er zelf een vectorkaart van (zie `BinnenNavKMP/KAART_OVERDRACHT.md`).
Losse plannen en afbeeldingen per verdieping horen in de map `plannen/`, die git negeert.

## Team

Ayoub, Roger, Simon – IT-project EhB, 2026–2027.
