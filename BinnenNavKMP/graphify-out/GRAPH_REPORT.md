# Graph Report - BinnenNavKMP  (2026-12-17)

## Corpus Check
- 47 files · ~136,281 words
- Verdict: corpus is large enough that graph structure adds value.

## Summary
- 1132 nodes · 2251 edges · 99 communities (43 shown, 53 thin omitted)
- Extraction: 99% EXTRACTED · 1% INFERRED · 0% AMBIGUOUS · INFERRED: 31 edges (avg confidence: 0.85)
- Token cost: 0 input · 0 output

## Community Hubs (Navigation)
- ModelTest.kt
- Lezer
- Schermen.kt
- vectorkaart.swift
- ArScherm
- Kaart.kt
- App.kt
- AnkerSoort
- Plattegrond.kt
- KnoopSoort
- Hoofdscherm
- Scherm
- Basisplan campus Nijverheidskaai (official floor plans PDF)
- PlanKaart
- base
- ArLuisteraar
- Vak
- GangMatcher
- ArCoreScherm
- ArCoreScherm.kt
- Graaf
- Punt3
- ArBediening
- Weergave
- NavModel
- Graaf.kt
- Offset
- Vectorkaart campus Kaai — overdracht
- BinnenNav (Kotlin Multiplatform)
- GebouwBestand
- Ontwerp
- MainActivity.kt
- AangekomenScherm
- Draai
- PlattegrondTest
- OntwerpEN
- OntwerpFR
- OntwerpNL
- RondeKnop
- RouteOverzicht
- EN
- .nummerZonderGebouwletterKomtEerst
- NepAr
- FR
- NL
- Teksten
- Knoop
- afslag
- StartpuntMeting
- ankersoort
- be
- basictext
- betrouwbaarheid
- card
- carddefaults
- draai
- gebouwfout
- gebouwlader
- graaf
- hoofdscherm
- horizontaldivider
- .tekenBorden
- instructie
- Stair/lift core codes (II-x, III-x, IV-x, V-x, VII-x, VIII-x)
- Gebruiker
- kaartverdieping
- Iconen.kt
- knoop
- Afslag
- knoopsoort
- GebouwLader.kt
- QrStabilisator
- laadscherm
- locationon
- Teksten.kt
- navmodel
- GebouwLaderTest
- .onResume
- .onSurfaceCreated
- planuitlijning
- gradlew
- AnkerLaderTest
- jvmtarget
- plattegrond
- plattegrondlader
- punt3
- qrinhoud
- qrstabilisator
- routeoverzicht
- routevolger
- scanstatus
- scherm
- startpuntmeting
- taal
- textautosize
- verbinding

## God Nodes (most connected - your core abstractions)
1. `Punt3` - 101 edges
2. `NavModel` - 95 edges
3. `ArCoreScherm` - 57 edges
4. `Knoop` - 39 edges
5. `Teksten` - 38 edges
6. `ArScherm` - 36 edges
7. `Ontwerp` - 35 edges
8. `Graaf` - 34 edges
9. `Gebruiker` - 29 edges
10. `PlanUitlijning` - 28 edges

## Surprising Connections (you probably didn't know these)
- `ArCoreScherm` --references--> `ArLuisteraar`  [EXTRACTED]
  androidApp/src/main/kotlin/be/ehb/binnennav/ArCoreScherm.kt → shared/src/commonMain/kotlin/be/ehb/binnennav/nav/ArBrug.kt
- `ArCoreScherm` --references--> `BeeldAnker`  [EXTRACTED]
  androidApp/src/main/kotlin/be/ehb/binnennav/ArCoreScherm.kt → shared/src/commonMain/kotlin/be/ehb/binnennav/nav/ArBrug.kt
- `ArCoreScherm` --references--> `Chevron`  [EXTRACTED]
  androidApp/src/main/kotlin/be/ehb/binnennav/ArCoreScherm.kt → shared/src/commonMain/kotlin/be/ehb/binnennav/nav/Ruimte.kt
- `ArCoreScherm` --references--> `Punt3`  [EXTRACTED]
  androidApp/src/main/kotlin/be/ehb/binnennav/ArCoreScherm.kt → shared/src/commonMain/kotlin/be/ehb/binnennav/nav/Ruimte.kt
- `ArScherm` --implements--> `IosAr`  [EXTRACTED]
  iosApp/iosApp/ArScherm.swift → shared/src/iosMain/kotlin/be/ehb/binnennav/MainViewController.kt

## Import Cycles
- None detected.

## Communities (99 total, 53 thin omitted)

### Community 0 - "ModelTest.kt"
Cohesion: 0.14
Nodes (20): abs, assertequals, assertfailswith, assertis, assertnotnull, assertnull, asserttrue, continuation (+12 more)

### Community 1 - "Lezer"
Cohesion: 0.15
Nodes (17): Any, CGPDFContentStreamRef, CGPDFOperatorCallback, CGPDFScannerRef, Lezer, .st, M, .schaal (+9 more)

### Community 2 - "Schermen.kt"
Cohesion: 0.03
Nodes (58): animatecolorasstate, animatefloatasstate, arrowback, backhandler, border, button, buttondefaults, check (+50 more)

### Community 3 - "vectorkaart.swift"
Cohesion: 0.09
Nodes (44): CGContext, CoreGraphics, Foundation, ImageIO, cel(), rechthoeken(), rond(), Bool (+36 more)

### Community 4 - "ArScherm"
Cohesion: 0.06
Nodes (41): App, ARAnchor, ARFrame, ARKit, ARSession, ARSessionDelegate, ARView, ARWorldTrackingConfiguration (+33 more)

### Community 5 - "Kaart.kt"
Cohesion: 0.06
Nodes (31): alignment, arrangement, background, box, circleshape, clickable, clip, cliptobounds (+23 more)

### Community 6 - "App.kt"
Cohesion: 0.06
Nodes (38): composable, composeuiviewcontroller, compositionlocalprovider, darkcolorscheme, donkerpalet, getvalue, issystemindarktheme, jsonarray (+30 more)

### Community 7 - "AnkerSoort"
Cohesion: 0.13
Nodes (14): AnkerSoort, beeld, deurbord, qr, Betrouwbaarheid, goed, laag, matig (+6 more)

### Community 8 - "Plattegrond.kt"
Cohesion: 0.28
Nodes (6): json, KaartLijn, KaartRuimte, KaartVerdieping, Plattegrond, PlattegrondLader

### Community 9 - "KnoopSoort"
Cohesion: 0.20
Nodes (7): KnoopSoort, gang, lift, lokaal, trap, DeurbordHerkenner, Knoop

### Community 10 - "Hoofdscherm"
Cohesion: 0.34
Nodes (23): BestemmingScherm(), BevestigScherm(), Chip(), Etiket(), GroteKnop(), Hoofdscherm(), HulpScherm(), Kop (+15 more)

### Community 11 - "Scherm"
Cohesion: 0.18
Nodes (11): Aangekomen, Bestemming, Bevestigen, Navigeren, Overzicht, Profiel, Scannen, Scherm (+3 more)

### Community 12 - "Basisplan campus Nijverheidskaai (official floor plans PDF)"
Cohesion: 0.13
Nodes (15): Agora 025 and zalen 1-8 (ground floor), Auditoria 1-8 (wing A), Basisplan campus Nijverheidskaai (official floor plans PDF), Blue room number labels, Niveau dak (roof), Niveau derde verdieping (3), Niveau eerste verdieping (1), Erasmus Hogeschool Brussel (EHB) (+7 more)

### Community 13 - "PlanKaart"
Cohesion: 0.31
Nodes (9): KaartKnop(), KaartKnoppen, kader(), Knoop, Modifier, Vec2, PlanKaart(), splits() (+1 more)

### Community 14 - "base"
Cohesion: 0.05
Nodes (36): CODE_SIGN_STYLE, CURRENT_PROJECT_VERSION, DEVELOPMENT_TEAM, ENABLE_USER_SCRIPT_SANDBOXING, FRAMEWORK_SEARCH_PATHS, GENERATE_INFOPLIST_FILE, INFOPLIST_KEY_CFBundleDisplayName, INFOPLIST_KEY_NSCameraUsageDescription (+28 more)

### Community 15 - "ArLuisteraar"
Cohesion: 0.11
Nodes (4): Plane, ArLuisteraar, BeeldAnker, MuurVlak

### Community 16 - "Vak"
Cohesion: 0.33
Nodes (9): HapticFeedbackType, afgerond(), ArNavigatieScherm(), InstructieVak(), Color, Modifier, Tril(), Vak() (+1 more)

### Community 17 - "GangMatcher"
Cohesion: 0.41
Nodes (4): GangMatcher, Vec2, MuurCorrectie, PlanMuur

### Community 18 - "ArCoreScherm"
Cohesion: 0.13
Nodes (8): ArCoreScherm, ArBediening, FloatArray, FloatBuffer, Frame, HitResult, Renderer, Session

### Community 19 - "ArCoreScherm.kt"
Cohesion: 0.07
Nodes (28): augmentedimage, augmentedimagedatabase, barcode, barcodescanneroptions, barcodescanning, bitmapfactory, bytebuffer, byteorder (+20 more)

### Community 20 - "Graaf"
Cohesion: 0.23
Nodes (5): Graaf, Verbinding, bijna(), GraafTest, RouteOverzichtTest

### Community 21 - "Punt3"
Cohesion: 0.05
Nodes (16): acos, atan2, max, Instructie, RouteVolger, Stand, Vec2, PlanUitlijning (+8 more)

### Community 22 - "ArBediening"
Cohesion: 0.14
Nodes (4): BooleanArray, ArBediening, Bord, Chevron

### Community 23 - "Weergave"
Cohesion: 0.22
Nodes (4): Weergave, donker, licht, systeem

### Community 25 - "Graaf.kt"
Cohesion: 0.22
Nodes (7): Buur, kortsteRoute(), naam(), Profiel, leerkracht, leerling, rolstoel

### Community 26 - "Offset"
Cohesion: 0.29
Nodes (7): Offset, Rect, Getekend, ingang(), Color, Ruimte, stip()

### Community 27 - "Vectorkaart campus Kaai — overdracht"
Cohesion: 0.29
Nodes (6): Formaat (`binnennav-kaart`, versie 1), Gecontroleerd, Gekende beperkingen, Hoe het werkt (kort), Opnieuw maken (na een nieuw PDF-plan), Vectorkaart campus Kaai — overdracht

### Community 28 - "BinnenNav (Kotlin Multiplatform)"
Cohesion: 0.29
Nodes (6): BinnenNav (Kotlin Multiplatform), Eerste start: voorkeuren, Hoe de AR werkt, Plannen, Profielen en toegang, Starten

### Community 29 - "GebouwBestand"
Cohesion: 0.29
Nodes (7): GebouwBestand, GebouwInfo, KnoopData, PlanData, QRData, VerbindingData, VerdiepingData

### Community 31 - "MainActivity.kt"
Cohesion: 0.17
Nodes (13): MainActivity, androidview, arcoreapk, Bundle, ComponentActivity, edit, enableedgetoedge, handler (+5 more)

### Community 32 - "AangekomenScherm"
Cohesion: 0.40
Nodes (6): Dp, AangekomenScherm(), KaartVak(), be, Knoop, plek()

### Community 33 - "Draai"
Cohesion: 0.40
Nodes (5): Draai, geen, links, om, rechts

### Community 38 - "RondeKnop"
Cohesion: 0.67
Nodes (3): ImageVector, PijlKeuze(), RondeKnop()

### Community 39 - "RouteOverzicht"
Cohesion: 0.22
Nodes (3): Deel, RouteOverzicht, LogicaTest

### Community 42 - "NepAr"
Cohesion: 0.15
Nodes (5): ArBediening, be, ArBediening, NepAr, ArBediening

### Community 46 - "Knoop"
Cohesion: 0.17
Nodes (7): Knoop, Vec2, ArKetenTest, Vec2, LokalisatieTest, NavigatieHulpTest, RichtingCorrectieTest

### Community 65 - "Gebruiker"
Cohesion: 0.12
Nodes (3): Gebruiker, Knoop, Voorkeuren

### Community 67 - "Iconen.kt"
Cohesion: 0.22
Nodes (7): addpathnodes, color, Iconen, ImageVector, solidcolor, strokecap, strokejoin

### Community 69 - "Afslag"
Cohesion: 0.17
Nodes (4): Afslag, links, rechtdoor, rechts

### Community 71 - "GebouwLader.kt"
Cohesion: 0.25
Nodes (5): Exception, serializationexception, GebouwFout, GebouwLader, Plan

### Community 75 - "Teksten.kt"
Cohesion: 0.33
Nodes (4): Taal, EN, FR, NL

### Community 79 - ".onSurfaceCreated"
Cohesion: 0.33
Nodes (3): EGLConfig, GL10, IntArray

### Community 81 - "gradlew"
Cohesion: 0.83
Nodes (3): gradlew script, die(), warn()

## Knowledge Gaps
- **112 isolated node(s):** `RealityKit`, `UIKit`, `Vision`, `simd`, `SwiftUI` (+107 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 493 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **53 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `Punt3` connect `Punt3` to `ModelTest.kt`, `ArScherm`, `RouteOverzicht`, `QrStabilisator`, `NepAr`, `Knoop`, `ArLuisteraar`, `StartpuntMeting`, `.tekenRoute`, `ArCoreScherm`, `ArCoreScherm.kt`, `ArBediening`, `NavModel`, `.tekenBorden`?**
  _High betweenness centrality (0.287) - this node is a cross-community bridge._
- **Why does `NavModel` connect `NavModel` to `ModelTest.kt`, `Schermen.kt`, `App.kt`, `AnkerSoort`, `KnoopSoort`, `Hoofdscherm`, `Scherm`, `ArLuisteraar`, `Vak`, `Punt3`, `ArBediening`, `AangekomenScherm`, `Draai`, `Teksten`, `Knoop`, `StartpuntMeting`, `.tekenRoute`, `Gebruiker`, `QrStabilisator`?**
  _High betweenness centrality (0.273) - this node is a cross-community bridge._
- **Why does `Ontwerp` connect `Ontwerp` to `AangekomenScherm`, `OntwerpEN`, `OntwerpFR`, `OntwerpNL`, `Hoofdscherm`, `Vak`?**
  _High betweenness centrality (0.108) - this node is a cross-community bridge._
- **Are the 4 inferred relationships involving `NavModel` (e.g. with `BooleanArray` and `DeurbordHerkenner`) actually correct?**
  _`NavModel` has 4 INFERRED edges - model-reasoned connections that need verification._
- **What connects `RealityKit`, `UIKit`, `Vision` to the rest of the system?**
  _112 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `ModelTest.kt` be split into smaller, more focused modules?**
  _Cohesion score 0.14285714285714285 - nodes in this community are weakly interconnected._
- **Should `Lezer` be split into smaller, more focused modules?**
  _Cohesion score 0.14666666666666667 - nodes in this community are weakly interconnected._