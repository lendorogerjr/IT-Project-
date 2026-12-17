import ARKit
import RealityKit
import Shared
import UIKit
import Vision
import simd

/// De iPhone-kant van de AR: ARKit-sessie, QR-codes en deurbordjes lezen (Vision), muren en bordjes
/// herkennen en chevrons tekenen (RealityKit). Met LiDAR (iPhone Pro) gebruiken we de dieptekaart en de
/// 3D-mesh: nauwkeurigere QR-plaats, de vloer meteen, muren na een paar beelden en pijlen achter muren verborgen.
/// Alle navigatielogica (uitlijning, route, zichtbaarheid) zit in Kotlin; dit bestand meet en tekent enkel.
final class ArScherm: NSObject, IosAr, ARSessionDelegate {
    private var arView: ARView?
    private weak var luisteraar: ArLuisteraar?
    private let wortel = AnchorEntity(world: .zero)
    private var chevrons: [Entity] = []
    /// Bordjes en de naam bij het doel: elk beeld naar de camera gedraaid (leesbaar van overal).
    private var naarCamera: [Entity] = []
    /// Bochtbordjes in de volgorde van toonBorden, en de doelmarker.
    private var borden: [Entity] = []
    private var doelMarker: Entity?
    /// Wat de gedeelde code wil tonen (niet om een verdere hoek, binnen bereik)…
    private var chevronAan: [Bool] = []
    private var bordAan: [Bool] = []
    private var doelAan = true
    /// …en wat de LiDAR-diepte verbergt (er staat iets vóór: muur, tafel, persoon).
    private var chevronVerborgen: [Bool] = []
    private var bordVerborgen: [Bool] = []
    private var doelVerborgen = false
    private var laatsteDiepteTest: TimeInterval = 0

    // QR-zoeker: om de 0,2 s één beeld analyseren op een achtergrondthread.
    private var qrBezig = false
    private var laatsteAnalyse: TimeInterval = 0
    private let wachtrij = DispatchQueue(label: "be.ehb.binnennav.qr", qos: .userInitiated)
    /// Onderweg is elke derde analyse voor deurbordjes (tekst) in plaats van QR-codes.
    private var beurt = 0

    /// LiDAR: dieptekaart per beeld (afstand in meter per pixel). Zonder LiDAR nil.
    private let heeftLidar = ARWorldTrackingConfiguration.supportsFrameSemantics(.sceneDepth)
    private var configuratie: ARWorldTrackingConfiguration?

    // Muren en vloer: niet elk beeld (de raycast en het overlopen van de vlakken kosten iets).
    private var laatsteMuren: TimeInterval = 0
    private var laatsteVloerStraal: TimeInterval = 0
    private var vloerUitStraal: Float = .nan

    // Foto's van bordjes (ARReferenceImage): naam → knoop-id, en wanneer laatst gemeld.
    private var beeldIds: [String: String] = [:]
    private var laatsteBeeld: [String: TimeInterval] = [:]

    private let armMesh = MeshResource.generateBox(size: SIMD3<Float>(0.07, 0.01, 0.32), cornerRadius: 0.005)
    /// Ondoorzichtig: RealityKit verbergt doorzichtige materialen niet achter de LiDAR-mesh (occlusie).
    private let chevronMateriaal = UnlitMaterial(color: UIColor(red: 0.12, green: 0.56, blue: 0.35, alpha: 1))

    // MARK: - IosAr (opgeroepen vanuit Kotlin)

    /// Eén ARView voor de hele app: een nieuwe sessie zou een nieuw wereldstelsel geven en de uitlijning breken.
    private var viewController: UIViewController?

    func maakViewController() -> UIViewController {
        if let viewController { return viewController }
        let vc = UIViewController()
        let view = ARView(frame: .zero, cameraMode: .ar, automaticallyConfigureSession: false)
        view.scene.addAnchor(wortel)

        let configuratie = ARWorldTrackingConfiguration()
        // Verticaal ook: de QR-code hangt op een muur, een gevonden muurvlak maakt zijn 3D-plaats nauwkeuriger,
        // en de muren van de gang sturen de richting bij (zie GangMatcher.muurCorrectie).
        configuratie.planeDetection = [.horizontal, .vertical]
        // Met LiDAR (Pro-modellen): 3D-mesh van de ruimte (met soort: vloer, muur…), zodat muren de pijlen
        // erachter verbergen en raycasts het echte oppervlak raken. Vlakken worden dan ook veel sneller gevonden.
        if ARWorldTrackingConfiguration.supportsSceneReconstruction(.meshWithClassification) {
            configuratie.sceneReconstruction = .meshWithClassification
        } else if ARWorldTrackingConfiguration.supportsSceneReconstruction(.mesh) {
            configuratie.sceneReconstruction = .mesh
        }
        if configuratie.sceneReconstruction != [] {
            view.environment.sceneUnderstanding.options.insert(.occlusion)
        }
        // LiDAR-dieptekaart (afgevlakt over enkele beelden): 3D-plaats van QR-codes en bordjes zonder te gokken.
        if ARWorldTrackingConfiguration.supportsFrameSemantics(.smoothedSceneDepth) {
            configuratie.frameSemantics.insert(.smoothedSceneDepth)
        } else if heeftLidar {
            configuratie.frameSemantics.insert(.sceneDepth)
        }
        self.configuratie = configuratie
        view.session.delegate = self

        // Apple's eigen instructie ("beweeg je toestel…") tot de vloer gevonden is.
        let coaching = ARCoachingOverlayView()
        coaching.session = view.session
        coaching.goal = .horizontalPlane
        coaching.autoresizingMask = [.flexibleWidth, .flexibleHeight]
        view.addSubview(coaching)

        view.session.run(configuratie)
        vc.view = view
        arView = view
        viewController = vc
        return vc
    }

    func zetLuisteraar(luisteraar: ArLuisteraar?) {
        self.luisteraar = luisteraar
    }

    func toonRoute(chevrons lijst: [Chevron], doel: Punt3, doelNaam: String) {
        wis()
        for c in lijst {
            let e = maakChevron()
            e.position = SIMD3(c.positie.x, c.positie.y, c.positie.z)
            e.orientation = simd_quatf(angle: c.hoek, axis: [0, 1, 0])
            wortel.addChild(e)
            chevrons.append(e)
        }
        chevronAan = Array(repeating: true, count: chevrons.count)
        chevronVerborgen = Array(repeating: false, count: chevrons.count)
        let marker = maakDoelMarker(naam: doelNaam)
        marker.position = SIMD3(doel.x, doel.y, doel.z)
        wortel.addChild(marker)
        doelMarker = marker
        doelAan = true
        doelVerborgen = false
    }

    func toonBorden(borden: [Bord]) {
        for b in borden {
            let bord = maakBord(tekst: b.tekst)
            bord.position = SIMD3(b.positie.x, b.positie.y, b.positie.z)
            wortel.addChild(bord)
            naarCamera.append(bord)
            self.borden.append(bord)
        }
        bordAan = Array(repeating: true, count: self.borden.count)
        bordVerborgen = Array(repeating: false, count: self.borden.count)
    }

    func zetBordZichtbaar(index: Int32, zichtbaar: Bool) {
        let i = Int(index)
        guard bordAan.indices.contains(i) else { return }
        bordAan[i] = zichtbaar
        borden[i].isEnabled = zichtbaar && !bordVerborgen[i]
    }

    func zetDoelZichtbaar(zichtbaar: Bool) {
        doelAan = zichtbaar
        doelMarker?.isEnabled = zichtbaar && !doelVerborgen
    }

    func heeftDiepte() -> Bool { heeftLidar }

    /// Foto's van bordjes als ARReferenceImage. De sessie loopt gewoon door (geen reset: zelfde wereldstelsel).
    func zetBeeldAnkers(ankers: [BeeldAnker]) {
        var beelden = Set<ARReferenceImage>()
        var ids: [String: String] = [:]
        for a in ankers {
            let n = Int(a.beeld.size)
            var bytes = [UInt8](repeating: 0, count: n)
            for i in 0..<n { bytes[i] = UInt8(bitPattern: a.beeld.get(index: Int32(i))) }
            guard let cg = UIImage(data: Data(bytes))?.cgImage else { continue }
            let beeld = ARReferenceImage(cg, orientation: .up, physicalWidth: CGFloat(a.breedte))
            beeld.name = a.naam
            beelden.insert(beeld)
            ids[a.naam] = a.knoopId
        }
        beeldIds = ids
        guard let configuratie, let sessie = arView?.session, !beelden.isEmpty else { return }
        configuratie.detectionImages = beelden
        configuratie.maximumNumberOfTrackedImages = 1
        sessie.run(configuratie)
    }

    func zetZichtbaar(index: Int32, zichtbaar: Bool) {
        let i = Int(index)
        guard chevrons.indices.contains(i) else { return }
        chevronAan[i] = zichtbaar
        chevrons[i].isEnabled = zichtbaar && !chevronVerborgen[i]
    }

    func wis() {
        for kind in Array(wortel.children) { kind.removeFromParent() }
        chevrons = []
        naarCamera = []
        borden = []
        doelMarker = nil
        chevronAan = []; chevronVerborgen = []
        bordAan = []; bordVerborgen = []
    }

    // MARK: - ARSessionDelegate (hoofdthread)

    func session(_ session: ARSession, didUpdate frame: ARFrame) {
        let t = frame.camera.transform
        let camera = Punt3(x: t.columns.3.x, y: t.columns.3.y, z: t.columns.3.z)
        // De camera kijkt langs haar eigen -z-as.
        let vooruit = SIMD2<Float>(-t.columns.2.x, -t.columns.2.z)
        let goed: Bool = { if case .normal = frame.camera.trackingState { return true } else { return false } }()

        // Bordjes en doelnaam met hun voorkant (+z) naar de camera, enkel rond de verticale as.
        for e in naarCamera {
            let p = e.position(relativeTo: nil)
            e.orientation = simd_quatf(angle: atan2(camera.x - p.x, camera.z - p.z), axis: [0, 1, 0])
        }

        luisteraar?.opFrame(camera: camera, vooruitX: vooruit.x, vooruitZ: vooruit.y,
                            vloerY: vloerHoogte(frame, sessie: session), trackingGoed: goed)
        zoekQr(frame, sessie: session, trackingGoed: goed)
        if goed { stuurMuren(frame) }
        verbergAchterVoorwerpen(frame)
    }

    // MARK: - Occlusie met de LiDAR-diepte

    /// Om de 0,1 s: staat er volgens de dieptekaart iets vóór een pijl, bordje of het doel (muur, tafel, rugzak,
    /// persoon)? Dan verbergen. Werkt meteen, ook waar de mesh nog niet gebouwd is; reikt ±5 m ver.
    /// Zonder LiDAR (geen dieptekaart) blijft alles zoals de gedeelde code het wil.
    private func verbergAchterVoorwerpen(_ frame: ARFrame) {
        guard heeftLidar, frame.timestamp - laatsteDiepteTest >= 0.1, let diepte = Diepte(frame) else { return }
        laatsteDiepteTest = frame.timestamp
        let camera = frame.camera.transform
        let naarCamera = camera.inverse
        let k = frame.camera.intrinsics
        let b = Float(CVPixelBufferGetWidth(frame.capturedImage)), h = Float(CVPixelBufferGetHeight(frame.capturedImage))

        /// Nieuwe toestand "verborgen" voor een punt; met speling zodat het niet knippert.
        func verborgen(_ p: SIMD3<Float>, nu: Bool) -> Bool {
            let c = naarCamera * SIMD4<Float>(p.x, p.y, p.z, 1)
            let afstand = -c.z
            guard afstand > 0.2 else { return false }   // achter of vlak bij de camera
            let u = (k.columns.2.x + k.columns.0.x * c.x / afstand) / b
            let v = (k.columns.2.y - k.columns.1.y * c.y / afstand) / h
            guard let d = diepte.afstand(u: u, v: v) else { return nu }   // buiten beeld of geen meting: niets veranderen
            return nu ? d < afstand - 0.15 : d < afstand - 0.3
        }

        for i in chevrons.indices where chevronAan[i] || chevronVerborgen[i] {
            let v = verborgen(chevrons[i].position(relativeTo: nil), nu: chevronVerborgen[i])
            if v != chevronVerborgen[i] { chevronVerborgen[i] = v; chevrons[i].isEnabled = chevronAan[i] && !v }
        }
        for i in borden.indices where bordAan[i] || bordVerborgen[i] {
            let v = verborgen(borden[i].position(relativeTo: nil), nu: bordVerborgen[i])
            if v != bordVerborgen[i] { bordVerborgen[i] = v; borden[i].isEnabled = bordAan[i] && !v }
        }
        if let marker = doelMarker {
            // De bol bovenaan de paal: als die achter iets zit, zit de hele marker erachter.
            let v = verborgen(marker.position(relativeTo: nil) + SIMD3(0, 1.1, 0), nu: doelVerborgen)
            if v != doelVerborgen { doelVerborgen = v; marker.isEnabled = doelAan && !v }
        }
    }

    // MARK: - Bordjes (ARReferenceImage)

    func session(_ session: ARSession, didAdd anchors: [ARAnchor]) { meldBeelden(anchors) }
    func session(_ session: ARSession, didUpdate anchors: [ARAnchor]) { meldBeelden(anchors) }

    /// Herkend bordje: het beeld ligt in het xz-vlak van het anker, de y-as wijst uit de muur (naar de gang).
    private func meldBeelden(_ ankers: [ARAnchor]) {
        let nu = Date().timeIntervalSince1970
        for case let anker as ARImageAnchor in ankers where anker.isTracked {
            guard let naam = anker.referenceImage.name, let id = beeldIds[naam] else { continue }
            if nu - (laatsteBeeld[naam] ?? 0) < 3 { continue }
            let t = anker.transform
            let n = SIMD2<Float>(t.columns.1.x, t.columns.1.z)
            guard simd_length(n) > 0.5 else { continue }   // bordje ligt plat
            laatsteBeeld[naam] = nu
            let r = simd_normalize(n)
            luisteraar?.opBeeldAnker(knoopId: id,
                                     positie: Punt3(x: t.columns.3.x, y: t.columns.3.y, z: t.columns.3.z),
                                     normaal: Punt3(x: r.x, y: 0, z: r.y))
        }
    }

    // MARK: - Muren

    /// Verticale vlakken binnen 5 m → muren (midden, richting langs de muur, horizontale lengte), om de 0,5 s.
    /// Met LiDAR vindt ARKit ze na een paar beelden, ook witte muren zonder textuur.
    private func stuurMuren(_ frame: ARFrame) {
        guard frame.timestamp - laatsteMuren >= 0.5 else { return }
        laatsteMuren = frame.timestamp
        let c = frame.camera.transform.columns.3
        let camera = SIMD2<Float>(c.x, c.z)
        let muren: [MuurVlak] = frame.anchors.compactMap { $0 as? ARPlaneAnchor }
            .filter { $0.alignment == .vertical }
            .compactMap { vlak -> MuurVlak? in
                let t = vlak.transform
                let normaal = SIMD3<Float>(t.columns.1.x, t.columns.1.y, t.columns.1.z)
                // Horizontaal langs de muur = omhoog × normaal.
                var r = SIMD3<Float>(normaal.z, 0, -normaal.x)
                guard simd_length(r) > 0.5 else { return nil }
                r = simd_normalize(r)
                // Dezelfde richting in het stelsel van het vlak; de rand erop projecteren = echte lengte.
                let lokaal = SIMD3<Float>(simd_dot(SIMD3(t.columns.0.x, t.columns.0.y, t.columns.0.z), r),
                                          simd_dot(normaal, r),
                                          simd_dot(SIMD3(t.columns.2.x, t.columns.2.y, t.columns.2.z), r))
                let projecties = vlak.geometry.boundaryVertices.map { simd_dot($0, lokaal) }
                guard let lo = projecties.min(), let hi = projecties.max(), hi > lo else { return nil }
                let midden = SIMD3<Float>(t.columns.3.x, t.columns.3.y, t.columns.3.z) + r * ((lo + hi) / 2)
                guard simd_distance(SIMD2(midden.x, midden.z), camera) < 5 else { return nil }
                return MuurVlak(midden: Punt3(x: midden.x, y: midden.y, z: midden.z),
                                richting: Punt3(x: r.x, y: 0, z: r.z), lengte: hi - lo)
            }
        if !muren.isEmpty { luisteraar?.opMuren(muren: muren) }
    }

    /// Hoogste horizontale vlak minstens 80 cm onder de camera (NaN = nog geen vloer).
    /// Nog geen vloervlak? Dan een straal recht naar beneden: met LiDAR raakt die meteen de echte vloer.
    private func vloerHoogte(_ frame: ARFrame, sessie: ARSession) -> Float {
        let vlak = vloerUitVlakken(frame)
        if !vlak.isNaN { return vlak }
        if frame.timestamp - laatsteVloerStraal >= 0.5 {
            laatsteVloerStraal = frame.timestamp
            let c = frame.camera.transform.columns.3
            let straal = ARRaycastQuery(origin: SIMD3(c.x, c.y, c.z), direction: [0, -1, 0],
                                        allowing: .estimatedPlane, alignment: .horizontal)
            let y = sessie.raycast(straal).first.map { $0.worldTransform.columns.3.y } ?? .nan
            vloerUitStraal = (y < c.y - 0.8) ? y : .nan
        }
        return vloerUitStraal
    }

    private func vloerUitVlakken(_ frame: ARFrame) -> Float {
        let cameraY = frame.camera.transform.columns.3.y
        let hoogtes = frame.anchors.compactMap { $0 as? ARPlaneAnchor }
            .filter { vlak in
                guard vlak.alignment == .horizontal else { return false }
                guard ARPlaneAnchor.isClassificationSupported else { return true }
                if case .floor = vlak.classification { return true }
                return false
            }
            .map { $0.transform.columns.3.y }
            .filter { $0 < cameraY - 0.8 }
        return hoogtes.max() ?? .nan
    }

    // MARK: - QR-codes

    private func zoekQr(_ frame: ARFrame, sessie: ARSession, trackingGoed: Bool) {
        guard trackingGoed, !qrBezig, frame.timestamp - laatsteAnalyse >= 0.2 else { return }
        // Onderweg: om de beurt deurbordjes lezen (tekst), anders QR-codes.
        let tekst = luisteraar?.wilTekst() == true
        beurt += 1
        if tekst && beurt % 3 == 0 {
            zoekTekst(frame, sessie: sessie)
            return
        }
        qrBezig = true
        laatsteAnalyse = frame.timestamp
        // Nooit het ARFrame zelf vasthouden (blokkeert de camera), enkel wat we nodig hebben.
        let pixels = frame.capturedImage
        let cameraTransform = frame.camera.transform
        let intrinsics = frame.camera.intrinsics
        let breedte = Float(CVPixelBufferGetWidth(pixels))
        let hoogte = Float(CVPixelBufferGetHeight(pixels))
        let diepte = Diepte(frame)

        wachtrij.async { [weak self] in
            let verzoek = VNDetectBarcodesRequest()
            verzoek.symbologies = [.qr]
            try? VNImageRequestHandler(cvPixelBuffer: pixels, orientation: .up).perform([verzoek])
            let gevonden = (verzoek.results ?? []).lazy.compactMap { w -> (String, VNBarcodeObservation)? in
                guard let tekst = w.payloadStringValue, let id = QrInhoud.shared.knoopId(tekst: tekst) else { return nil }
                return (id, w)
            }.first

            DispatchQueue.main.async {
                guard let self else { return }
                self.qrBezig = false
                guard let (id, w) = gevonden else { return }
                let straal = { (p: CGPoint) in
                    self.raak(p, transform: cameraTransform, k: intrinsics, breedte: breedte, hoogte: hoogte,
                              sessie: sessie, diepte: diepte)
                }
                self.verwerk(id: id,
                             midden: straal(CGPoint(x: w.boundingBox.midX, y: w.boundingBox.midY)),
                             hoeken: [w.topLeft, w.topRight, w.bottomRight, w.bottomLeft].compactMap(straal),
                             camera: SIMD3(cameraTransform.columns.3.x, cameraTransform.columns.3.y, cameraTransform.columns.3.z))
            }
        }
    }

    /// Deurbordjes: tekst in het beeld herkennen (Vision). Elke regel die de gedeelde code als lokaal op deze
    /// verdieping herkent ("A.912" → A912) meten we zoals een QR-code: midden + 4 hoeken → plaats en muurrichting.
    private func zoekTekst(_ frame: ARFrame, sessie: ARSession) {
        qrBezig = true
        laatsteAnalyse = frame.timestamp
        let pixels = frame.capturedImage
        let cameraTransform = frame.camera.transform
        let intrinsics = frame.camera.intrinsics
        let breedte = Float(CVPixelBufferGetWidth(pixels))
        let hoogte = Float(CVPixelBufferGetHeight(pixels))
        let diepte = Diepte(frame)

        wachtrij.async { [weak self] in
            let verzoek = VNRecognizeTextRequest()
            verzoek.recognitionLevel = .accurate
            verzoek.usesLanguageCorrection = false   // lokaalnummers zijn geen woorden
            verzoek.minimumTextHeight = 0.015
            // Het camerabeeld ligt liggend; rechtop gehouden toestel = beeld 90° gedraaid.
            try? VNImageRequestHandler(cvPixelBuffer: pixels, orientation: .right).perform([verzoek])
            let regels = (verzoek.results ?? []).compactMap { w -> (String, VNRecognizedTextObservation)? in
                guard let tekst = w.topCandidates(1).first?.string else { return nil }
                return (tekst, w)
            }

            DispatchQueue.main.async {
                guard let self else { return }
                self.qrBezig = false
                guard let luisteraar = self.luisteraar else { return }
                // Hoofdthread: deurbordId leest de toestand van de app.
                guard let (id, w) = regels.lazy.compactMap({ r in luisteraar.deurbordId(tekst: r.0).map { ($0, r.1) } }).first
                else { return }
                // Vision-coördinaten van het gedraaide beeld (.right) terug naar het liggende camerabeeld.
                let terug = { (p: CGPoint) in CGPoint(x: 1 - p.y, y: p.x) }
                let straal = { (p: CGPoint) in
                    self.raak(terug(p), transform: cameraTransform, k: intrinsics, breedte: breedte, hoogte: hoogte,
                              sessie: sessie, diepte: diepte)
                }
                let camera = SIMD3(cameraTransform.columns.3.x, cameraTransform.columns.3.y, cameraTransform.columns.3.z)
                let punt = { (v: SIMD3<Float>) in Punt3(x: v.x, y: v.y, z: v.z) }
                let uitkomst = QrPositie.shared.bepaal(
                    camera: punt(camera),
                    midden: straal(CGPoint(x: w.boundingBox.midX, y: w.boundingBox.midY)).map(punt),
                    hoeken: [w.topLeft, w.topRight, w.bottomRight, w.bottomLeft].compactMap(straal).map(punt),
                    middenOpLiggendVlak: false)
                if let muur = uitkomst as? QrMetingMuur {
                    luisteraar.opDeurbord(knoopId: id, positie: muur.positie, normaal: muur.normaal)
                }
            }
        }
    }

    /// 2D-QR-code → 3D-plaats + richting van de muur (van de muur naar de gang).
    /// De beslissing (muur, plat, te ver) zit in gedeelde Kotlin-code (QrPositie), dezelfde als op Android.
    private func verwerk(id: String, midden: SIMD3<Float>?, hoeken: [SIMD3<Float>], camera: SIMD3<Float>) {
        let punt = { (v: SIMD3<Float>) in Punt3(x: v.x, y: v.y, z: v.z) }
        let uitkomst = QrPositie.shared.bepaal(camera: punt(camera), midden: midden.map(punt),
                                               hoeken: hoeken.map(punt), middenOpLiggendVlak: false)
        if let muur = uitkomst as? QrMetingMuur {
            luisteraar?.opQr(knoopId: id, positie: muur.positie, normaal: muur.normaal)
        } else if uitkomst is QrMetingPlat {
            // Code ligt plat (tafel, vloer, liggend scherm): niet uitlijnen, wel zeggen dat hij rechtop moet.
            luisteraar?.opQrPlat(knoopId: id)
        } else if uitkomst is QrMetingTeVer {
            luisteraar?.opQrTeVer(knoopId: id)
        }
    }

    /// Straal door een punt van het camerabeeld (Vision-coördinaten) → 3D-punt op een geschat oppervlak.
    /// Met LiDAR eerst de dieptekaart: die geeft de afstand tot het echte oppervlak, ook zonder gevonden vlak.
    private func raak(_ punt: CGPoint, transform: simd_float4x4, k: simd_float3x3,
                      breedte: Float, hoogte: Float, sessie: ARSession, diepte: Diepte?) -> SIMD3<Float>? {
        let px = Float(punt.x) * breedte
        let py = Float(1 - punt.y) * hoogte   // Vision: oorsprong linksonder
        let lokaal = SIMD4<Float>((px - k.columns.2.x) / k.columns.0.x, -(py - k.columns.2.y) / k.columns.1.y, -1, 0)
        if let d = diepte?.afstand(u: px / breedte, v: py / hoogte) {
            // Diepte = afstand langs de kijkas: punt in het camerastelsel = straal × diepte.
            let p = transform * SIMD4<Float>(lokaal.x * d, lokaal.y * d, -d, 1)
            return SIMD3(p.x, p.y, p.z)
        }
        let w = transform * lokaal
        let oorsprong = SIMD3(transform.columns.3.x, transform.columns.3.y, transform.columns.3.z)
        let richting = simd_normalize(SIMD3(w.x, w.y, w.z))
        // Eerst een echt gevonden muurvlak (nauwkeurig), anders een schatting uit de kenmerkpunten.
        let muur = ARRaycastQuery(origin: oorsprong, direction: richting, allowing: .existingPlaneGeometry, alignment: .vertical)
        let schatting = ARRaycastQuery(origin: oorsprong, direction: richting, allowing: .estimatedPlane, alignment: .any)
        guard let treffer = sessie.raycast(muur).first ?? sessie.raycast(schatting).first else { return nil }
        let t = treffer.worldTransform.columns.3
        return SIMD3(t.x, t.y, t.z)
    }

    // MARK: - 3D-modellen

    /// Chevron "^" met de punt naar lokale -z: twee platte balkjes onder ±45°.
    private func maakChevron() -> Entity {
        let chevron = Entity()
        for teken: Float in [-1, 1] {
            let hoek = teken * Float.pi / 4
            let arm = ModelEntity(mesh: armMesh, materials: [chevronMateriaal])
            arm.orientation = simd_quatf(angle: hoek, axis: [0, 1, 0])
            arm.position = SIMD3<Float>(0, 0, -0.15) + SIMD3<Float>(sin(hoek), 0, cos(hoek)) * 0.16
            chevron.addChild(arm)
        }
        return chevron
    }

    /// Bij de bestemming (of de trap): lichtgevende ring op de vloer, paaltje met bol en de naam,
    /// die altijd naar je toe gedraaid staat. Zo zie je van ver waar je moet zijn.
    private func maakDoelMarker(naam: String) -> Entity {
        let marker = Entity()
        let kleur = UIColor(red: 0.12, green: 0.56, blue: 0.35, alpha: 1)
        let limoen = UIColor(red: 0.87, green: 0.98, blue: 0.58, alpha: 1)

        // Ring van 1,2 m doorsnede uit 24 korte balkjes, net boven de vloer.
        let ringMateriaal = UnlitMaterial(color: limoen)
        let stukjes = 24, straal: Float = 0.6
        let stuk = MeshResource.generateBox(size: [2 * Float.pi * straal / Float(stukjes) + 0.01, 0.01, 0.06])
        for i in 0..<stukjes {
            let hoek = Float(i) / Float(stukjes) * 2 * Float.pi
            let e = ModelEntity(mesh: stuk, materials: [ringMateriaal])
            e.position = [sin(hoek) * straal, 0.02, cos(hoek) * straal]
            e.orientation = simd_quatf(angle: hoek, axis: [0, 1, 0])
            marker.addChild(e)
        }

        let paal = ModelEntity(mesh: .generateBox(size: [0.04, 1.0, 0.04]), materials: [UnlitMaterial(color: kleur)])
        paal.position = [0, 0.5, 0]
        marker.addChild(paal)
        let bol = ModelEntity(mesh: .generateSphere(radius: 0.12), materials: [UnlitMaterial(color: kleur)])
        bol.position = [0, 1.1, 0]
        marker.addChild(bol)

        let naamBord = maakBord(tekst: naam)
        naamBord.position = [0, 1.45, 0]
        marker.addChild(naamBord)
        naarCamera.append(naamBord)
        return marker
    }

    /// Bordje zoals bewegwijzering: donkergroen vlak met witte tekst, voorkant naar +z.
    private func maakBord(tekst: String) -> Entity {
        let bord = Entity()
        let tekstMesh = MeshResource.generateText(tekst, extrusionDepth: 0.005,
                                                  font: .systemFont(ofSize: 0.16, weight: .bold),
                                                  containerFrame: .zero, alignment: .center,
                                                  lineBreakMode: .byTruncatingTail)
        let grootte = tekstMesh.bounds.extents
        let achtergrond = ModelEntity(
            mesh: .generatePlane(width: grootte.x + 0.16, height: grootte.y + 0.1, cornerRadius: 0.05),
            materials: [UnlitMaterial(color: UIColor(red: 0.09, green: 0.33, blue: 0.27, alpha: 1))]
        )
        bord.addChild(achtergrond)
        let tekstEntiteit = ModelEntity(mesh: tekstMesh, materials: [UnlitMaterial(color: .white)])
        // Tekst gecentreerd op het vlak, iets ervoor zodat hij niet flikkert.
        tekstEntiteit.position = [-tekstMesh.bounds.center.x, -tekstMesh.bounds.center.y, 0.01]
        bord.addChild(tekstEntiteit)
        return bord
    }
}

/// LiDAR-dieptekaart van één beeld (256 × 192, meter) met de betrouwbaarheid per pixel.
/// Houdt enkel de pixelbuffers vast, niet het ARFrame (dat zou de camera ophouden).
struct Diepte {
    let kaart: CVPixelBuffer
    let zekerheid: CVPixelBuffer?

    init?(_ frame: ARFrame) {
        guard let d = frame.smoothedSceneDepth ?? frame.sceneDepth else { return nil }
        kaart = d.depthMap
        zekerheid = d.confidenceMap
    }

    /// Diepte op een plaats van het camerabeeld (u, v van 0 tot 1, oorsprong linksboven); nil als onzeker.
    func afstand(u: Float, v: Float) -> Float? {
        guard (0...1).contains(u), (0...1).contains(v) else { return nil }
        let b = CVPixelBufferGetWidth(kaart), h = CVPixelBufferGetHeight(kaart)
        let x = min(b - 1, Int(u * Float(b))), y = min(h - 1, Int(v * Float(h)))
        CVPixelBufferLockBaseAddress(kaart, .readOnly)
        defer { CVPixelBufferUnlockBaseAddress(kaart, .readOnly) }
        guard let basis = CVPixelBufferGetBaseAddress(kaart) else { return nil }
        let rij = basis.advanced(by: y * CVPixelBufferGetBytesPerRow(kaart)).assumingMemoryBound(to: Float32.self)
        let d = rij[x]
        if let zekerheid {
            CVPixelBufferLockBaseAddress(zekerheid, .readOnly)
            defer { CVPixelBufferUnlockBaseAddress(zekerheid, .readOnly) }
            if let zb = CVPixelBufferGetBaseAddress(zekerheid) {
                let zx = min(CVPixelBufferGetWidth(zekerheid) - 1, x), zy = min(CVPixelBufferGetHeight(zekerheid) - 1, y)
                let z = zb.advanced(by: zy * CVPixelBufferGetBytesPerRow(zekerheid)).assumingMemoryBound(to: UInt8.self)[zx]
                // ARConfidenceLevel: 0 laag, 1 middel, 2 hoog. Laag = rand van een voorwerp of te ver: niet gebruiken.
                if z < UInt8(ARConfidenceLevel.medium.rawValue) { return nil }
            }
        }
        // LiDAR reikt ±5 m; verder of 0 = geen meting.
        return (d > 0.1 && d < 5) ? d : nil
    }
}
