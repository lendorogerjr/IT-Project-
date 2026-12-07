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

## Zelf testen (voor het hele team)

### QR-codes om te testen

- `docs/QR_test.pdf`: zes codes (A002, A204, B101, A005, A007, A011). Afdrukken of op een tweede scherm openen en scannen met de app.
- `data/kaai/QR_kaai.pdf`: alle codes van campus Kaai, om naast de deuren te hangen.
- Een code bevat gewoon de tekst `BINNENNAV:<id>` (bv. `BINNENNAV:A002`); met elke QR-generator kan je er zelf een maken.

Tip: hou de telefoon 30 à 80 cm van de code en beweeg hem eerst even rond, zodat de AR de vloer en de muur vindt.

### iPhone (Mac met Xcode nodig)

1. Installeer Xcode (App Store) en `xcodegen`: `brew install xcodegen`. Installeer ook JDK 21 (`brew install openjdk@21`).
2. Clone de repo en open een terminal in `BinnenNavKMP/iosApp`.
3. Zet in `project.yml` je eigen gegevens (anders weigert Xcode te ondertekenen):
   - `DEVELOPMENT_TEAM`: je eigen Team ID, of laat leeg en kies het team in Xcode;
   - `PRODUCT_BUNDLE_IDENTIFIER`: iets unieks, bv. `be.ehb.<jouwnaam>.binnennav`.
4. `xcodegen generate && open iosApp.xcodeproj`
5. In Xcode: target **iosApp** > *Signing & Capabilities* > *Team*: kies je Apple-ID (*Add an Account…*; een gratis account geeft een "Personal Team").
6. Sluit je iPhone aan met een kabel, ontgrendel hem en kies hem bovenaan als bestemming. Druk op ▶︎ (Run). De eerste build duurt een paar minuten (Gradle bouwt de gedeelde Kotlin-code).
7. Eerste keer op de iPhone:
   - *Instellingen > Privacy en beveiliging > Ontwikkelaarsmodus* aanzetten en herstarten (iOS 16+);
   - *Instellingen > Algemeen > VPN en apparaatbeheer*: je ontwikkelaarsprofiel vertrouwen.
8. Met een gratis account blijft de app 7 dagen werken; daarna gewoon opnieuw op ▶︎ drukken.

AR werkt niet in de simulator: test op een echte iPhone (iPhone XS of nieuwer).

### Android

**Snelst: APK van GitHub downloaden**

1. Ga naar het tabblad *Actions* van de repo, open de laatste groene run van **CI** op `main`.
2. Download onderaan bij *Artifacts* het bestand `android-debug-apk` (je moet aangemeld zijn op GitHub) en pak de zip uit.
3. Zet de `.apk` op je telefoon (kabel, Drive, mail…) en open hem. Sta "installeren uit onbekende bronnen" toe als Android dat vraagt.
4. De telefoon moet ARCore ondersteunen (*Google Play Services voor AR* wordt zo nodig gevraagd). Zonder ARCore toont de app de route als tekst en kaart.

**Of zelf bouwen met Android Studio**

1. Installeer Android Studio (met de Android SDK) en JDK 21.
2. Open de map `BinnenNavKMP` in Android Studio en wacht tot Gradle klaar is.
3. Op de telefoon: *Instellingen > Over de telefoon* > 7 keer op *Buildnummer* tikken, dan bij *Ontwikkelaarsopties* *USB-foutopsporing* aanzetten.
4. Sluit de telefoon aan, kies de configuratie **androidApp** en druk op ▶︎. Of in een terminal: `./gradlew :androidApp:installDebug`.

### Wat je kan testen

1. Bij de eerste start: taal, student of docent, rolstoel, licht of donker.
2. Scan een test-QR-code, bevestig het startpunt en kies een bestemming (bv. A204: andere verdieping, dus met trap).
3. Bekijk het route-overzicht, start de route en volg de pijlen. Draai je eens om: de app zegt naar welke kant je moet draaien.
4. Bij een trap: neem hem en scan op de andere verdieping een nieuwe code.
5. Instellingen via het tandwiel bovenaan.

Problemen of ideeën? Maak een issue aan op GitHub met een schermafbeelding en welk toestel je gebruikt.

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

Binnen werkt gps niet (geen signaal door het dak, en hooguit op 5–10 m nauwkeurig). De app combineert daarom:

1. **QR-code** `BINNENNAV:<knoop-id>` rechtop naast een deur: positie en richting van de muur leggen het plan op de AR-wereld.
   Op het bevestigscherm toont de kaart je kijkrichting; klopt die niet, dan draai je de kaart per code een kwartslag (onthouden).
2. **AR-tracking** (camera + versnellingsmeter + gyroscoop, ARKit/ARCore) volgt elke stap op enkele centimeters.
3. **Map matching**: je loopt altijd in een gang, dus je stip wordt op de route gelegd (binnen 2,5 m), en loop je recht door een gang
   terwijl de AR een paar graden afwijkt, dan wordt de richting bijgestuurd.
4. **Hoogte**: de AR meet hoeveel je stijgt of daalt; na ±2,4 m per verdieping gaat de app op de trap vanzelf verder op het nieuwe plan.
5. Elke volgende QR-code zet alles weer exact; na 30 m zonder code stelt de app voor er een te scannen.

A* zoekt de kortste route in de graaf; om de 0,7 m komt een pijl op de vloer (zichtbaar tot 8 m ver).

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
