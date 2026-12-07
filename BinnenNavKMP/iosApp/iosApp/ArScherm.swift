import ARKit
import RealityKit
import Shared
import UIKit
import Vision
import simd

/// De iPhone-kant van de AR: ARKit-sessie, QR-codes lezen (Vision) en chevrons tekenen (RealityKit).
/// Alle navigatielogica (uitlijning, route, zichtbaarheid) zit in Kotlin; dit bestand meet en tekent enkel.
final class ArScherm: NSObject, IosAr, ARSessionDelegate {
    private var arView: ARView?
    private weak var luisteraar: ArLuisteraar?
    private let wortel = AnchorEntity(world: .zero)
    private var chevrons: [Entity] = []
    /// Bordjes en de naam bij het doel: elk beeld naar de camera gedraaid (leesbaar van overal).
    private var naarCamera: [Entity] = []

    // QR-zoeker: om de 0,2 s één beeld analyseren op een achtergrondthread.
    private var qrBezig = false
    private var laatsteAnalyse: TimeInterval = 0
    private let wachtrij = DispatchQueue(label: "be.ehb.binnennav.qr", qos: .userInitiated)
    private let maxAfstand: Float = 3.0

    private let armMesh = MeshResource.generateBox(size: SIMD3<Float>(0.07, 0.01, 0.32), cornerRadius: 0.005)
    private let chevronMateriaal: UnlitMaterial = {
        var m = UnlitMaterial(color: UIColor(red: 0.12, green: 0.56, blue: 0.35, alpha: 1))
        m.blending = .transparent(opacity: 0.9)
        return m
    }()

    // MARK: - IosAr (opgeroepen vanuit Kotlin)

    /// Eén ARView voor de hele app: een nieuwe sessie zou een nieuw wereldstelsel geven en de uitlijning breken.
    private var viewController: UIViewController?

    func maakViewController() -> UIViewController {
        if let viewController { return viewController }
        let vc = UIViewController()
        let view = ARView(frame: .zero, cameraMode: .ar, automaticallyConfigureSession: false)
        view.scene.addAnchor(wortel)

        let configuratie = ARWorldTrackingConfiguration()
        // Verticaal ook: de QR-code hangt op een muur, een gevonden muurvlak maakt zijn 3D-plaats nauwkeuriger.
        configuratie.planeDetection = [.horizontal, .vertical]
        // Met LiDAR (Pro-modellen): 3D-mesh van de ruimte, zodat muren de pijlen erachter verbergen.
        if ARWorldTrackingConfiguration.supportsSceneReconstruction(.mesh) {
            configuratie.sceneReconstruction = .mesh
            view.environment.sceneUnderstanding.options.insert(.occlusion)
        }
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
        let marker = maakDoelMarker(naam: doelNaam)
        marker.position = SIMD3(doel.x, doel.y, doel.z)
        wortel.addChild(marker)
    }

    func toonBorden(borden: [Bord]) {
        for b in borden {
            let bord = maakBord(tekst: b.tekst)
            bord.position = SIMD3(b.positie.x, b.positie.y, b.positie.z)
            wortel.addChild(bord)
            naarCamera.append(bord)
        }
    }

    func zetZichtbaar(index: Int32, zichtbaar: Bool) {
        let i = Int(index)
        guard chevrons.indices.contains(i) else { return }
        chevrons[i].isEnabled = zichtbaar
    }

    func wis() {
        for kind in Array(wortel.children) { kind.removeFromParent() }
        chevrons = []
        naarCamera = []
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
                            vloerY: vloerHoogte(frame), trackingGoed: goed)
        zoekQr(frame, sessie: session, trackingGoed: goed)
    }

    /// Hoogste horizontale vlak minstens 80 cm onder de camera (NaN = nog geen vloer).
    private func vloerHoogte(_ frame: ARFrame) -> Float {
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
        qrBezig = true
        laatsteAnalyse = frame.timestamp
        // Nooit het ARFrame zelf vasthouden (blokkeert de camera), enkel wat we nodig hebben.
        let pixels = frame.capturedImage
        let cameraTransform = frame.camera.transform
        let intrinsics = frame.camera.intrinsics
        let breedte = Float(CVPixelBufferGetWidth(pixels))
        let hoogte = Float(CVPixelBufferGetHeight(pixels))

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
                    self.raak(p, transform: cameraTransform, k: intrinsics, breedte: breedte, hoogte: hoogte, sessie: sessie)
                }
                self.verwerk(id: id,
                             midden: straal(CGPoint(x: w.boundingBox.midX, y: w.boundingBox.midY)),
                             hoeken: [w.topLeft, w.topRight, w.bottomRight, w.bottomLeft].compactMap(straal),
                             camera: SIMD3(cameraTransform.columns.3.x, cameraTransform.columns.3.y, cameraTransform.columns.3.z))
            }
        }
    }

    /// 2D-QR-code → 3D-plaats + richting van de muur (van de muur naar de gang).
    private func verwerk(id: String, midden: SIMD3<Float>?, hoeken: [SIMD3<Float>], camera: SIMD3<Float>) {
        guard let midden, simd_distance(midden, camera) <= maxAfstand else {
            luisteraar?.opQrTeVer(knoopId: id)
            return
        }
        // Ruwe schatting: van de muur naar de camera.
        let naarCamera = SIMD3<Float>(camera.x - midden.x, 0, camera.z - midden.z)
        guard simd_length(naarCamera) > 0.05 else { return }
        var normaal = simd_normalize(naarCamera)

        // Nauwkeuriger: het vlak door de 4 hoeken (werkt ook als je schuin staat).
        if hoeken.count == 4 {
            var vlak = simd_cross(hoeken[2] - hoeken[0], hoeken[3] - hoeken[1])
            // Code ligt plat (tafel, vloer, liggend scherm): de muurrichting is dan onbekend en de pijlen
            // zouden een willekeurige kant op wijzen. Niet uitlijnen, wel zeggen dat hij rechtop moet.
            if simd_length(vlak) > 1e-6, abs(simd_normalize(vlak).y) > 0.7 {
                luisteraar?.opQrPlat(knoopId: id)
                return
            }
            vlak.y = 0
            if simd_length(vlak) > 1e-6 {
                vlak = simd_normalize(vlak)
                if simd_dot(vlak, normaal) < 0 { vlak = -vlak }
                // Te grote afwijking = waarschijnlijk ruis (glanzend papier).
                if simd_dot(vlak, normaal) > cos(Float.pi * 50 / 180) { normaal = vlak }
            }
        }
        luisteraar?.opQr(knoopId: id,
                         positie: Punt3(x: midden.x, y: midden.y, z: midden.z),
                         normaal: Punt3(x: normaal.x, y: 0, z: normaal.z))
    }

    /// Straal door een punt van het camerabeeld (Vision-coördinaten) → 3D-punt op een geschat oppervlak.
    private func raak(_ punt: CGPoint, transform: simd_float4x4, k: simd_float3x3,
                      breedte: Float, hoogte: Float, sessie: ARSession) -> SIMD3<Float>? {
        let px = Float(punt.x) * breedte
        let py = Float(1 - punt.y) * hoogte   // Vision: oorsprong linksonder
        let lokaal = SIMD4<Float>((px - k.columns.2.x) / k.columns.0.x, -(py - k.columns.2.y) / k.columns.1.y, -1, 0)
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
        var ringMateriaal = UnlitMaterial(color: limoen)
        ringMateriaal.blending = .transparent(opacity: 0.9)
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
            materials: [UnlitMaterial(color: UIColor(red: 0.09, green: 0.33, blue: 0.27, alpha: 0.95))]
        )
        bord.addChild(achtergrond)
        let tekstEntiteit = ModelEntity(mesh: tekstMesh, materials: [UnlitMaterial(color: .white)])
        // Tekst gecentreerd op het vlak, iets ervoor zodat hij niet flikkert.
        tekstEntiteit.position = [-tekstMesh.bounds.center.x, -tekstMesh.bounds.center.y, 0.01]
        bord.addChild(tekstEntiteit)
        return bord
    }
}
