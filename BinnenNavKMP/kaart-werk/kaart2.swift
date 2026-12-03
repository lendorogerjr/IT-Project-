// Bouwt een eenvoudige vectorkaart (muren, lokalen, gangen) per verdieping uit de PDF-vectoren + de graaf.
// Gebruik: kaart vect_dir gebouw.json uit.json controle_prefix
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let arg = CommandLine.arguments
let M_PER_PT = 0.0587963 * 3        // zelfde schaal als de planbeelden in gebouw.json (3 px per pt)
let RES = 0.1                        // rastercel in meter
let gebouw = try! JSONSerialization.jsonObject(with: Data(contentsOf: URL(fileURLWithPath: arg[2]))) as! [String: Any]
let knopen = gebouw["knopen"] as! [[String: Any]]
let verb = gebouw["verbindingen"] as! [[String: Any]]
var pos = [String: (Double, Double, Int, String)]()
for k in knopen { pos[k["id"] as! String] = (k["x"] as! Double, k["z"] as! Double, k["verdieping"] as! Int, k["soort"] as! String) }
var buren = [String: [String]]()
for v in verb { let a = v["van"] as! String, b = v["naar"] as! String; buren[a, default: []].append(b); buren[b, default: []].append(a) }

func rond(_ x: Double) -> Double { (x * 100).rounded() / 100 }

var uitVerdiepingen = [String: Any]()

for pagina in 0...6 {
    let niveau = pagina - 1
    let pg = (try! JSONSerialization.jsonObject(with: Data(contentsOf: URL(fileURLWithPath: "\(arg[1])/p\(pagina).json"))) as! [[String: Any]])[0]
    let W = Int((pg["b"] as! Double) * M_PER_PT / RES) + 1, H = Int((pg["h"] as! Double) * M_PER_PT / RES) + 1

    // 1. Muren kiezen: grijze muurvlakken en dikke zwarte lijnen. Logo/titel linksboven overslaan.
    var vlakken = [[[Double]]](), lijnen = [([[Double]], Double)]()
    for o in pg["items"] as! [[String: Any]] {
        let p = o["p"] as! [[Double]]
        if p.allSatisfy({ $0[0] < 330 && $0[1] < 110 }) { continue }
        let col = ((o["s"] ?? o["f"]) as? [Double]) ?? [0]
        let grijs = col.count == 1 ? col[0] : (col.count == 3 && abs(col[0]-col[1]) < 0.02 && abs(col[1]-col[2]) < 0.02 ? col[0] : -1)
        let m = p.map { [$0[0] * M_PER_PT, $0[1] * M_PER_PT] }
        if o["f"] != nil, abs(grijs - 0.33) < 0.02 { vlakken.append(m) }
        else if o["f"] == nil, let w = o["w"] as? Double, w >= 0.3, grijs >= 0, grijs < 0.05 { lijnen.append((m, max(0.12, w * M_PER_PT))) }
    }

    // 2. Rasteren (1 = muur).
    let ctx = CGContext(data: nil, width: W, height: H, bitsPerComponent: 8, bytesPerRow: W, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue)!
    ctx.setFillColor(gray: 0, alpha: 1); ctx.fill(CGRect(x: 0, y: 0, width: W, height: H))
    // CGContext: oorsprong linksonder; wij willen rij 0 = boven -> spiegelen.
    ctx.translateBy(x: 0, y: CGFloat(H)); ctx.scaleBy(x: 1 / RES, y: -1 / RES)
    ctx.setFillColor(gray: 1, alpha: 1); ctx.setStrokeColor(gray: 1, alpha: 1); ctx.setLineCap(.round)
    for v in vlakken { ctx.beginPath(); ctx.addLines(between: v.map { CGPoint(x: $0[0], y: $0[1]) }); ctx.closePath(); ctx.fillPath() }
    for (l, w) in lijnen { ctx.beginPath(); ctx.addLines(between: l.map { CGPoint(x: $0[0], y: $0[1]) }); ctx.setLineWidth(max(w, 0.15)); ctx.strokePath() }
    let ruw = ctx.data!.bindMemory(to: UInt8.self, capacity: W * H)
    // CGContext-data: eerste rij = bovenste rij van het beeld (na de spiegeling dus y = 0 m).
    var muur = [Bool](repeating: false, count: W * H)
    for i in 0..<(W * H) { muur[i] = ruw[i] > 100 }

    // 3. Deuropeningen dichten: muren 0,5 m "verdikken" (vierkant venster, in twee stappen).
    func verdik(_ a: [Bool], _ r: Int) -> [Bool] {
        var b = [Bool](repeating: false, count: W * H)
        for y in 0..<H { var laatste = -10_000
            for x in 0..<W { if a[y*W + x] { laatste = x }; if x - laatste <= r { b[y*W + x] = true } }
            laatste = 10_000
            for x in stride(from: W - 1, through: 0, by: -1) { if a[y*W + x] { laatste = x }; if laatste - x <= r { b[y*W + x] = true } } }
        var c = [Bool](repeating: false, count: W * H)
        for x in 0..<W { var laatste = -10_000
            for y in 0..<H { if b[y*W + x] { laatste = y }; if y - laatste <= r { c[y*W + x] = true } }
            laatste = 10_000
            for y in stride(from: H - 1, through: 0, by: -1) { if b[y*W + x] { laatste = y }; if laatste - y <= r { c[y*W + x] = true } } }
        return c
    }
    // Gebouw: alles wat je vanaf de paginarand niet bereikt als gaten tot 3 m dicht zijn.
    let buiten = verdik(muur, 15)
    var binnen = [Bool](repeating: true, count: W * H)
    do {
        var rij = [Int](); rij.reserveCapacity(W * H / 2)
        for x in 0..<W { for y in [0, H - 1] { let c = y*W + x; if !buiten[c] && binnen[c] { binnen[c] = false; rij.append(c) } } }
        for y in 0..<H { for x in [0, W - 1] { let c = y*W + x; if !buiten[c] && binnen[c] { binnen[c] = false; rij.append(c) } } }
        var i = 0
        while i < rij.count { let c = rij[i]; i += 1; let x = c % W, y = c / W
            for (n, ok) in [(c - 1, x > 0), (c + 1, x < W - 1), (c - W, y > 0), (c + W, y < H - 1)] where ok && binnen[n] && !buiten[n] { binnen[n] = false; rij.append(n) } }
        // De verdikking rond het gebouw terugnemen: de buitenkant 16 stappen terug laten groeien over niet-muur-cellen.
        for _ in 0..<16 {
            var volgende = [Int]()
            for c in rij { let x = c % W, y = c / W
                for (n, ok) in [(c - 1, x > 0), (c + 1, x < W - 1), (c - W, y > 0), (c + W, y < H - 1)] where ok && binnen[n] && !muur[n] { binnen[n] = false; volgende.append(n) } }
            rij = volgende
        }
    }
    func cel(_ x: Double, _ z: Double) -> (Int, Int) { (Int(x / RES), Int(z / RES)) }
    let GANG: Int32 = 1
    var label = [Int32](repeating: -1, count: W * H)
    for c in 0..<(W*H) where binnen[c] && !muur[c] { label[c] = GANG }

    // 6. Cellen -> rechthoeken (rij-segmenten, verticaal samengevoegd).
    func rechthoeken(_ id: Int32) -> [Double] {
        var open = [String: (Int, Int, Int)]()  // "x0,x1" -> (x0, x1, y0)
        var uit = [Double]()
        func sluit(_ r: (Int, Int, Int), _ y1: Int) {
            uit += [rond(Double(r.0) * RES), rond(Double(r.2) * RES), rond(Double(r.1 - r.0 + 1) * RES), rond(Double(y1 - r.2) * RES)]
        }
        for y in 0...H {
            var segs = [String: (Int, Int)]()
            if y < H { var x = 0
                while x < W { if label[y*W + x] == id { let x0 = x; while x < W && label[y*W + x] == id { x += 1 }; segs["\(x0),\(x-1)"] = (x0, x-1) } else { x += 1 } } }
            for (k, r) in open where segs[k] == nil { sluit(r, y); open[k] = nil }
            for (k, s) in segs where open[k] == nil { open[k] = (s.0, s.1, y) }
        }
        return uit
    }
    let vloer = rechthoeken(GANG)

    // 7. Muren als vectoren (licht vereenvoudigd).
    func vereenvoudig(_ p: [[Double]]) -> [Double] {
        var uit = [[Double]]()
        for q in p { if let l = uit.last, abs(l[0]-q[0]) < 0.03 && abs(l[1]-q[1]) < 0.03 { continue }; uit.append(q) }
        return uit.flatMap { [rond($0[0]), rond($0[1])] }
    }
    let muurVlakken = vlakken.map(vereenvoudig).filter { $0.count >= 6 }
    let muurLijnen = lijnen.map { ["p": vereenvoudig($0.0), "w": rond($0.1)] as [String: Any] }.filter { ($0["p"] as! [Double]).count >= 4 }

    uitVerdiepingen["\(niveau)"] = ["vloer": vloer, "muurvlakken": muurVlakken, "muurlijnen": muurLijnen]
    FileHandle.standardError.write("niveau \(niveau): \(vloer.count / 4) vloerrechthoeken, \(muurVlakken.count) vlakken, \(muurLijnen.count) lijnen\n".data(using: .utf8)!)

    // Controlebeeld.
    if arg.count > 4 {
        var px = [UInt8](repeating: 0, count: W * H * 4)
        for i in 0..<(W*H) {
            var c: (UInt8, UInt8, UInt8) = (245, 247, 246)
            if muur[i] { c = (40, 60, 50) } else if label[i] == GANG { c = (220, 240, 228) } 
            px[i*4] = c.0; px[i*4+1] = c.1; px[i*4+2] = c.2; px[i*4+3] = 255
        }
        for (id, k) in pos where k.2 == niveau && k.3 == "lokaal" {
            let (sx, sy) = cel(k.0, k.1)
            for dy in -6...6 { for dx in -6...6 where dx*dx+dy*dy <= 36 { let x = sx+dx, y = sy+dy; if x>=0 && y>=0 && x<W && y<H { let i = y*W+x; px[i*4]=230; px[i*4+1]=30; px[i*4+2]=30 } } }
            if let b = buren[id]?.compactMap({ pos[$0] }).first(where: { $0.2 == niveau }) {
                for t in 0...30 { let f = Double(t)/30; let (x, y) = cel(k.0 + (b.0-k.0)*f, k.1 + (b.1-k.1)*f); if x>=0 && y>=0 && x<W && y<H { let i = y*W+x; px[i*4]=0; px[i*4+1]=0; px[i*4+2]=230 } }
            }
        }
        let prov = CGDataProvider(data: Data(px) as CFData)!
        let img = CGImage(width: W, height: H, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: W*4, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue), provider: prov, decode: nil, shouldInterpolate: false, intent: .defaultIntent)!
        let d = CGImageDestinationCreateWithURL(URL(fileURLWithPath: "\(arg[4])\(niveau).png") as CFURL, UTType.png.identifier as CFString, 1, nil)!
        CGImageDestinationAddImage(d, img, nil); CGImageDestinationFinalize(d)
    }
}

let uit: [String: Any] = ["formaat": "binnennav-kaart", "versie": 1, "verdiepingen": uitVerdiepingen]
try! JSONSerialization.data(withJSONObject: uit).write(to: URL(fileURLWithPath: arg[3]))
