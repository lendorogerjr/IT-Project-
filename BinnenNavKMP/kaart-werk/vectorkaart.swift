// Bouwt vereenvoudigde vectorplannen (ruimtes als polygonen) uit de vectoren en teksten van de officiële PDF.
// Coördinaten in meter, zelfde stelsel als gebouw.json (oorsprong linksboven op de pagina, z naar beneden).
//
// Voorbereiden (zie KAART_OVERDRACHT.md):
//   swiftc -O extract.swift -o extract && ./extract plannen.pdf vect.json
//   for p in 1 2 3 4 5 6 7; do pdftotext -f $p -l $p -bbox-layout plannen.pdf l$p.html; done
// Gebruik:
//   swiftc -O vectorkaart.swift -o vectorkaart && ./vectorkaart vect.json <map met l*.html> gebouw.json kaart.json [controle_]
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let arg = CommandLine.arguments
let M_PER_PT = 0.0587963 * 3   // zelfde schaal als gebouw.json (de oude planbeelden: 3 px per pt)
let RES = 0.1                   // rastercel in meter
let R_DEUR = 5                  // muren 0,5 m verdikken: deuropeningen tot ±1 m gaan dicht

func rond(_ x: Double) -> Double { (x * 100).rounded() / 100 }
func log(_ s: String) { FileHandle.standardError.write((s + "\n").data(using: .utf8)!) }

// MARK: graaf
struct Knoop { let id, naam, soort: String; let x, z: Double; let niveau: Int }
let gebouw = try! JSONSerialization.jsonObject(with: Data(contentsOf: URL(fileURLWithPath: arg[3]))) as! [String: Any]
let verbindingen = (gebouw["verbindingen"] as! [[String: Any]]).map { ($0["van"] as! String, $0["naar"] as! String) }
let knopen = (gebouw["knopen"] as! [[String: Any]]).map {
    Knoop(id: $0["id"] as! String, naam: $0["naam"] as! String, soort: $0["soort"] as! String,
          x: $0["x"] as! Double, z: $0["z"] as! Double, niveau: $0["verdieping"] as! Int)
}

// MARK: labels uit de PDF-tekst
struct Label { let tekst: String; let x, z: Double }
func leesLabels(_ pad: String) -> [Label] {
    let html = try! String(contentsOfFile: pad, encoding: .utf8)
    let lijnRe = try! NSRegularExpression(pattern: "<line xMin=\"([\\d.]+)\" yMin=\"([\\d.]+)\" xMax=\"([\\d.]+)\" yMax=\"([\\d.]+)\">(.*?)</line>", options: [.dotMatchesLineSeparators])
    let woordRe = try! NSRegularExpression(pattern: "<word[^>]*>([^<]*)</word>")
    let geldig = try! NSRegularExpression(pattern: "^(\\d{3}[A-Za-z]?|[IVX]+(-[0-9])?|(zaal|auditorium) \\d+|[a-z]{4,})$")
    var uit = [Label]()
    let ns = html as NSString
    for m in lijnRe.matches(in: html, range: NSRange(location: 0, length: ns.length)) {
        let v = (1...4).map { Double(ns.substring(with: m.range(at: $0)))! }
        if v[0] < 330 && v[1] < 110 { continue }  // titelblok
        let binnen = ns.substring(with: m.range(at: 5)) as NSString
        let tekst = woordRe.matches(in: binnen as String, range: NSRange(location: 0, length: binnen.length))
            .map { binnen.substring(with: $0.range(at: 1)) }.joined(separator: " ")
        guard geldig.firstMatch(in: tekst, range: NSRange(location: 0, length: (tekst as NSString).length)) != nil else { continue }
        uit.append(Label(tekst: tekst, x: (v[0] + v[2]) / 2 * M_PER_PT, z: (v[1] + v[3]) / 2 * M_PER_PT))
    }
    return uit
}
let romeins = try! NSRegularExpression(pattern: "^[IVX]+(-[0-9])?$")
func isTrap(_ s: String) -> Bool { romeins.firstMatch(in: s, range: NSRange(location: 0, length: (s as NSString).length)) != nil }

// MARK: raster-hulpjes
var W = 0, H = 0
@inline(__always) func buren4(_ c: Int) -> [Int] {
    let x = c % W, y = c / W
    var b = [Int](); b.reserveCapacity(4)
    if x > 0 { b.append(c - 1) }; if x < W - 1 { b.append(c + 1) }
    if y > 0 { b.append(c - W) }; if y < H - 1 { b.append(c + W) }
    return b
}
/// Vierkante verdikking met straal r (twee doorgangen).
func verdik(_ a: [Bool], _ r: Int) -> [Bool] {
    var b = [Bool](repeating: false, count: W * H)
    for y in 0..<H {
        var l = -10_000
        for x in 0..<W { if a[y*W + x] { l = x }; if x - l <= r { b[y*W + x] = true } }
        l = 10_000
        for x in stride(from: W - 1, through: 0, by: -1) { if a[y*W + x] { l = x }; if l - x <= r { b[y*W + x] = true } }
    }
    var c = [Bool](repeating: false, count: W * H)
    for x in 0..<W {
        var l = -10_000
        for y in 0..<H { if b[y*W + x] { l = y }; if y - l <= r { c[y*W + x] = true } }
        l = 10_000
        for y in stride(from: H - 1, through: 0, by: -1) { if b[y*W + x] { l = y }; if l - y <= r { c[y*W + x] = true } }
    }
    return c
}
func cel(_ x: Double, _ z: Double) -> Int? {
    let cx = Int(x / RES), cy = Int(z / RES)
    return cx >= 0 && cy >= 0 && cx < W && cy < H ? cy * W + cx : nil
}
/// Dichtstbijzijnde cel (binnen `max` stappen) waarvoor `ok` geldt.
func zoekCel(_ start: Int, _ max: Int, _ ok: (Int) -> Bool) -> Int? {
    if ok(start) { return start }
    var gezien: Set<Int> = [start], rij = [start]
    for _ in 0..<max {
        var volgende = [Int]()
        for c in rij { for n in buren4(c) where !gezien.contains(n) { if ok(n) { return n }; gezien.insert(n); volgende.append(n) } }
        rij = volgende
    }
    return nil
}

// MARK: contour (Moore-buren) + Douglas-Peucker
func contour(_ inSet: (Int) -> Bool, start: Int) -> [[Double]] {
    // 8 buren met de klok mee (y naar beneden): W, NW, N, NO, O, ZO, Z, ZW
    let dx = [-1, -1, 0, 1, 1, 1, 0, -1], dy = [0, -1, -1, -1, 0, 1, 1, 1]
    func binnen(_ x: Int, _ y: Int) -> Bool { x >= 0 && y >= 0 && x < W && y < H && inSet(y * W + x) }
    let sx = start % W, sy = start / W
    var px = sx, py = sy, richting = 0   // we komen "van" het westen
    var pad = [[Double]]()
    var stappen = 0
    repeat {
        pad.append([(Double(px) + 0.5) * RES, (Double(py) + 0.5) * RES])
        var gevonden = false
        for i in 0..<8 {
            let d = (richting + i) % 8
            let nx = px + dx[d], ny = py + dy[d]
            if binnen(nx, ny) {
                px = nx; py = ny
                richting = (d + 5) % 8   // terug naar de vorige (lege) buur, dan verder met de klok mee
                gevonden = true
                break
            }
        }
        if !gevonden { break }   // losse cel
        stappen += 1
    } while !(px == sx && py == sy) && stappen < 200_000
    return pad
}
func dp(_ p: [[Double]], _ eps: Double) -> [[Double]] {
    if p.count < 3 { return p }
    func d(_ q: [Double], _ a: [Double], _ b: [Double]) -> Double {
        let vx = b[0] - a[0], vz = b[1] - a[1], l = (vx*vx + vz*vz).squareRoot()
        if l < 1e-9 { return ((q[0]-a[0])*(q[0]-a[0]) + (q[1]-a[1])*(q[1]-a[1])).squareRoot() }
        return abs(vx * (a[1] - q[1]) - vz * (a[0] - q[0])) / l
    }
    var keep = [Bool](repeating: false, count: p.count); keep[0] = true; keep[p.count - 1] = true
    var stapel = [(0, p.count - 1)]
    while let (a, b) = stapel.popLast() {
        var maxD = 0.0, idx = -1
        if b > a + 1 { for i in (a + 1)..<b { let x = d(p[i], p[a], p[b]); if x > maxD { maxD = x; idx = i } } }
        if maxD > eps { keep[idx] = true; stapel.append((a, idx)); stapel.append((idx, b)) }
    }
    return p.indices.filter { keep[$0] }.map { p[$0] }
}
/// Gesloten ring vereenvoudigen: splitsen op het verste punt van het begin.
func vereenvoudigRing(_ p: [[Double]], _ eps: Double) -> [Double] {
    guard p.count > 4 else { return p.flatMap { [rond($0[0]), rond($0[1])] } }
    var ver = 0, maxD = 0.0
    for (i, q) in p.enumerated() { let d = (q[0]-p[0][0])*(q[0]-p[0][0]) + (q[1]-p[0][1])*(q[1]-p[0][1]); if d > maxD { maxD = d; ver = i } }
    let a = dp(Array(p[0...ver]), eps), b = dp(Array(p[ver...]) + [p[0]], eps)
    return (a + b.dropFirst().dropLast()).flatMap { [rond($0[0]), rond($0[1])] }
}

// MARK: per verdieping
let paginas = try! JSONSerialization.jsonObject(with: Data(contentsOf: URL(fileURLWithPath: arg[1]))) as! [[String: Any]]
var uitVerdiepingen = [[String: Any]]()

for pagina in 0...6 {
    let niveau = pagina - 1
    let pg = paginas[pagina]
    W = Int((pg["b"] as! Double) * M_PER_PT / RES) + 1
    H = Int((pg["h"] as! Double) * M_PER_PT / RES) + 1
    let N = W * H

    // 1. Muren: grijze muurvlakken, zwarte lijnen vanaf 0,3 pt, zwarte vlakken (kolommen).
    //    Dunne lijnen enkel als ze van muur tot muur lopen (ramen, glaswanden, deurlijnen in de muur).
    var vlakken = [[CGPoint]](), dik = [([CGPoint], Double)](), dun = [[CGPoint]]()
    for o in pg["items"] as! [[String: Any]] {
        let p = o["p"] as! [[Double]]
        if p.allSatisfy({ $0[0] < 330 && $0[1] < 110 }) { continue }
        let col = ((o["s"] ?? o["f"]) as? [Double]) ?? [0]
        let grijs = col.count == 1 ? col[0] : (col.count == 3 && abs(col[0]-col[1]) < 0.02 && abs(col[1]-col[2]) < 0.02 ? col[0] : -1)
        let m = p.map { CGPoint(x: $0[0] * M_PER_PT, y: $0[1] * M_PER_PT) }
        if o["f"] != nil, abs(grijs - 0.33) < 0.02 || grijs < 0.05 && grijs >= 0 { vlakken.append(m) }
        else if o["f"] == nil, let w = o["w"] as? Double, grijs >= 0, grijs < 0.05 {
            if w >= 0.3 { dik.append((m, max(0.15, w * M_PER_PT))) } else { dun.append(m) }
        } else if o["f"] == nil, abs(grijs - 0.33) < 0.02 { dik.append((m, 0.12)) }   // grijze scheidingswanden
    }
    func rasteriseer(_ teken: (CGContext) -> Void) -> [Bool] {
        let ctx = CGContext(data: nil, width: W, height: H, bitsPerComponent: 8, bytesPerRow: W, space: CGColorSpaceCreateDeviceGray(), bitmapInfo: CGImageAlphaInfo.none.rawValue)!
        ctx.setFillColor(gray: 0, alpha: 1); ctx.fill(CGRect(x: 0, y: 0, width: W, height: H))
        ctx.translateBy(x: 0, y: CGFloat(H)); ctx.scaleBy(x: 1 / RES, y: -1 / RES)   // rij 0 = z 0
        ctx.setFillColor(gray: 1, alpha: 1); ctx.setStrokeColor(gray: 1, alpha: 1); ctx.setLineCap(.round)
        teken(ctx)
        let ruw = ctx.data!.bindMemory(to: UInt8.self, capacity: N)
        return (0..<N).map { ruw[$0] > 100 }
    }
    let structuur = rasteriseer { ctx in
        for v in vlakken { ctx.beginPath(); ctx.addLines(between: v); ctx.closePath(); ctx.fillPath() }
        for (l, w) in dik { ctx.beginPath(); ctx.addLines(between: l); ctx.setLineWidth(w); ctx.strokePath() }
    }
    let bijMuur = verdik(structuur, 3)
    // Dunne stukken van muur tot muur, behalve traptreden (evenwijdige buren op 0,2–0,45 m).
    var kandidaten = [(CGPoint, CGPoint)]()
    for l in dun { for (a, b) in zip(l, l.dropFirst()) {
        let lengte = hypot(a.x - b.x, a.y - b.y)
        guard lengte > 0.3, lengte < 8, let ca = cel(a.x, a.y), let cb = cel(b.x, b.y), bijMuur[ca], bijMuur[cb] else { continue }
        kandidaten.append((a, b))
    } }
    var emmer = [Int: [Int]]()
    func sleutel(_ p: CGPoint) -> Int { Int(p.x / 2) * 10_000 + Int(p.y / 2) }
    for (i, (a, b)) in kandidaten.enumerated() { emmer[sleutel(CGPoint(x: (a.x + b.x) / 2, y: (a.y + b.y) / 2)), default: []].append(i) }
    let muurLijnen = kandidaten.filter { (a, b) in
        let m = CGPoint(x: (a.x + b.x) / 2, y: (a.y + b.y) / 2), l = hypot(a.x - b.x, a.y - b.y)
        let ux = (b.x - a.x) / l, uy = (b.y - a.y) / l
        var buren = 0
        for dx in -1...1 { for dy in -1...1 { for j in emmer[sleutel(CGPoint(x: m.x + CGFloat(dx) * 2, y: m.y + CGFloat(dy) * 2))] ?? [] {
            let (c, e) = kandidaten[j]; let l2 = hypot(c.x - e.x, c.y - e.y)
            guard abs(abs((e.x - c.x) / l2 * ux + (e.y - c.y) / l2 * uy) - 1) < 0.004, abs(l2 - l) < 0.5 else { continue }
            let m2 = CGPoint(x: (c.x + e.x) / 2, y: (c.y + e.y) / 2)
            let loodrecht = abs((m2.x - m.x) * uy - (m2.y - m.y) * ux)
            if loodrecht > 0.2 && loodrecht < 0.45 { buren += 1 }
        } } }
        return buren < 2
    }
    let muur = rasteriseer { ctx in
        for v in vlakken { ctx.beginPath(); ctx.addLines(between: v); ctx.closePath(); ctx.fillPath() }
        for (l, w) in dik { ctx.beginPath(); ctx.addLines(between: l); ctx.setLineWidth(w); ctx.strokePath() }
        ctx.setLineWidth(0.15)
        for (a, b) in muurLijnen { ctx.beginPath(); ctx.move(to: a); ctx.addLine(to: b); ctx.strokePath() }
    }
    // Muren + gesloten deuren, plus alle dunne lijnen (gevels, dakranden, meubels) licht verdikt.
    let dunRaster = verdik(rasteriseer { ctx in ctx.setLineWidth(0.12); for l in dun { ctx.beginPath(); ctx.addLines(between: l); ctx.strokePath() } }, 1)
    let verdikMuur = verdik(muur, R_DEUR)
    let dicht = zip(verdikMuur, dunRaster).map { $0 || $1 }

    // 2. Buiten = vanaf de paginarand bereikbaar met gesloten deuren (enkel voor liften en ingangen:
    //    daken en open gevels lekken, dus de ruimtes zelf worden met een maximale afstand begrensd).
    // Hier tellen alle lijnen mee (ook ramen, dakranden en meubels), zodat de gevel dicht is.
    let alleLijnen = verdik(rasteriseer { ctx in
        for v in vlakken { ctx.beginPath(); ctx.addLines(between: v); ctx.closePath(); ctx.fillPath() }
        for (l, w) in dik { ctx.beginPath(); ctx.addLines(between: l); ctx.setLineWidth(w); ctx.strokePath() }
        ctx.setLineWidth(0.12)
        for l in dun { ctx.beginPath(); ctx.addLines(between: l); ctx.strokePath() }
    }, R_DEUR)
    var buiten = [Bool](repeating: false, count: N)
    do {
        var rij = [Int]()
        for x in 0..<W { for c in [x, (H-1)*W + x] where !alleLijnen[c] && !buiten[c] { buiten[c] = true; rij.append(c) } }
        for y in 0..<H { for c in [y*W, y*W + W - 1] where !alleLijnen[c] && !buiten[c] { buiten[c] = true; rij.append(c) } }
        var i = 0
        while i < rij.count { let c = rij[i]; i += 1; for n in buren4(c) where !alleLijnen[n] && !buiten[n] { buiten[n] = true; rij.append(n) } }
    }

    // 3. Zaden: tekstlabels van de PDF en punten van de graaf. Elke cel gaat naar het dichtste zaad
    //    (afstand langs de vloer), maar nooit verder dan het bereik van dat zaad: zo lekt een ruimte
    //    met een open gevel niet over het hele dak.
    struct Zaad { let naam: String; let x, z: Double; var soort: String?; let bereik: Int }
    let hier = knopen.filter { $0.niveau == niveau }
    let gangNummers = Set(hier.filter { $0.soort == "gang" }.compactMap { $0.naam.split(separator: " ").last.map(String.init) })
    var zaden = [Zaad]()
    for l in leesLabels("\(arg[2])/l\(pagina + 1).html") {
        // Gang enkel als er een gangpunt met dat nummer in de buurt ligt (201 is in gebouw C een gang, in A een lokaal).
        let gang = gangNummers.contains(l.tekst) && hier.contains { $0.soort == "gang" && $0.naam.hasSuffix(" " + l.tekst) && hypot($0.x - l.x, $0.z - l.z) < 15 }
        zaden.append(Zaad(naam: l.tekst, x: l.x, z: l.z, soort: isTrap(l.tekst) ? "trap" : gang ? "gang" : nil, bereik: gang ? 150 : 400))
    }
    var regio = [Int32](repeating: -1, count: N)
    var afst = [Int32](repeating: 0, count: N)
    func groei(_ starts: [(Int, Int32)], _ mag: (Int) -> Bool) {
        var rij = [Int]()
        for (c, id) in starts where regio[c] == -1 { regio[c] = id; afst[c] = 0; rij.append(c) }
        while !rij.isEmpty {
            var volgende = [Int]()
            for c in rij where afst[c] < zaden[Int(regio[c])].bereik {
                for n in buren4(c) where regio[n] == -1 && mag(n) { regio[n] = regio[c]; afst[n] = afst[c] + 1; volgende.append(n) }
            }
            rij = volgende
        }
    }
    let vrij: (Int) -> Bool = { !dicht[$0] && !buiten[$0] }
    func zaaien(_ vanaf: Int) -> [(Int, Int32)] {
        zaden.indices.dropFirst(vanaf).compactMap { i in
            guard let c0 = cel(zaden[i].x, zaden[i].z), let c = zoekCel(c0, 12, vrij) else { return nil }
            return (c, Int32(i))
        }
    }
    // Trappen eerst, zonder de dunne lijnen (anders blijft er één trede over).
    let trapVrij: (Int) -> Bool = { !verdikMuur[$0] && !buiten[$0] }
    let trapZaden = zaaien(0).filter { zaden[Int($0.1)].soort == "trap" }
    let opgeslagen = zaden
    zaden = zaden.map { Zaad(naam: $0.naam, x: $0.x, z: $0.z, soort: $0.soort, bereik: $0.soort == "trap" ? 60 : $0.bereik) }
    groei(trapZaden, trapVrij)
    zaden = opgeslagen
    groei(zaaien(0), vrij)
    // Graafknopen in nog lege stukken (gangen zonder label, lokalen zonder tekst, trappen).
    let eersteKnoop = zaden.count
    for k in hier {
        guard let c0 = cel(k.x, k.z), let c = zoekCel(c0, 6, vrij), regio[c] == -1 else { continue }
        zaden.append(Zaad(naam: k.soort == "lokaal" ? k.naam : "", x: k.x, z: k.z,
                          soort: k.soort == "lokaal" ? nil : k.soort, bereik: k.soort == "gang" ? 100 : 400))
    }
    groei(zaaien(eersteKnoop), vrij)
    // Terug in de verdikte zone groeien (tot tegen de echte muur).
    do {
        var rij = (0..<N).filter { regio[$0] >= 0 }
        for _ in 0...R_DEUR {
            var volgende = [Int]()
            for c in rij { for n in buren4(c) where regio[n] == -1 && !muur[n] && !buiten[n] { regio[n] = regio[c]; volgende.append(n) } }
            rij = volgende
        }
    }

    // 5. Soort en naam per regio.
    var celPerRegio = [Int32: [Int]]()
    for c in 0..<N where regio[c] >= 0 { celPerRegio[regio[c], default: []].append(c) }
    let lokalen = hier.filter { $0.soort == "lokaal" }
    var knopenIn = [Int32: [Knoop]]()
    for k in hier { if let c = cel(k.x, k.z), regio[c] >= 0 { knopenIn[regio[c], default: []].append(k) } }
    var soortVan = [Int32: String](), naamVan = [Int32: String]()
    // Aantal andere lokalen en trappen met een deur op deze ruimte: een gang of hal heeft er veel, een lokaal weinig.
    let lokaalIds = Set(hier.filter { $0.soort == "lokaal" || $0.soort == "trap" }.map(\.id))
    func deurenNaar(_ binnen: [Knoop], behalve nummer: String) -> Int {
        let ids = Set(binnen.map(\.id))
        var andere = Set<String>()
        for (a, b) in verbindingen {
            if ids.contains(a), lokaalIds.contains(b), !ids.contains(b), !b.hasSuffix(nummer) { andere.insert(b) }
            if ids.contains(b), lokaalIds.contains(a), !ids.contains(a), !a.hasSuffix(nummer) { andere.insert(a) }
        }
        return andere.count
    }
    for id in celPerRegio.keys {
        let z = zaden[Int(id)], binnen = knopenIn[id] ?? []
        var soort = z.soort ?? "ruimte", naam = z.naam
        // Een lokaal met hetzelfde nummer wint altijd (A201 in de ruimte met label 201).
        if z.soort != "trap", deurenNaar(binnen, behalve: z.naam) < 3, let zelfde = binnen.first(where: { $0.soort == "lokaal" && $0.naam.lowercased().hasSuffix(z.naam.lowercased()) && !z.naam.isEmpty }) {
            soort = "lokaal"; naam = zelfde.naam
        } else if z.soort == nil {
            let lok = binnen.filter { $0.soort == "lokaal" }
            if let best = lok.min(by: { hypot($0.x - z.x, $0.z - z.z) < hypot($1.x - z.x, $1.z - z.z) }) { soort = "lokaal"; naam = best.naam }
            else if binnen.contains(where: { $0.soort == "gang" }) { soort = "gang" }
            else if binnen.contains(where: { $0.soort == "trap" }) { soort = "trap" }
        }
        if soort == "trap", isTrap(naam) { naam = "Trap " + naam.split(separator: "-")[0] }
        if soort == "ruimte", naam.first?.isNumber == true,
           let k = lokalen.min(by: { hypot($0.x - z.x, $0.z - z.z) < hypot($1.x - z.x, $1.z - z.z) }),
           hypot(k.x - z.x, k.z - z.z) < 25, let letter = k.naam.first, letter.isLetter {
            naam = String(letter) + naam
        }
        // Een "lokaal" waar 3 of meer andere lokalen op uitkomen is een hal of gang (bv. inkomhal A004).
        if soort == "lokaal", binnen.contains(where: { $0.soort == "gang" }),
           deurenNaar(binnen, behalve: String(naam.drop(while: { $0.isLetter }))) >= 3 { soort = "gang" }
        // Lokaalpunten staan vaak in de deur (net buiten de ruimte): naam van het lokaal = lokaal.
        if soort == "ruimte", lokalen.contains(where: { $0.naam == naam }) { soort = "lokaal" }
        soortVan[id] = soort; naamVan[id] = naam
    }
    // Aangrenzende gangstukken samenvoegen tot één vlak (union-find).
    var ouder = [Int32: Int32]()
    func wortel(_ i: Int32) -> Int32 { var r = i; while let o = ouder[r], o != r { r = o }; return r }
    for c in 0..<N where regio[c] >= 0 && ["gang", "ruimte"].contains(soortVan[regio[c]]) {
        for n in [c + 1, c + W] where n < N && regio[n] >= 0 && regio[n] != regio[c] && soortVan[regio[n]] == "gang" {
            let a = wortel(regio[c]), b = wortel(regio[n]); if a != b { ouder[max(a, b)] = min(a, b) }
        }
    }
    if !ouder.isEmpty {
        for c in 0..<N where regio[c] >= 0 && ouder[regio[c]] != nil { regio[c] = wortel(regio[c]) }
        celPerRegio = [:]
        for c in 0..<N where regio[c] >= 0 { celPerRegio[regio[c], default: []].append(c) }
    }
    var ruimtes = [[String: Any]]()
    for (id, cellen) in celPerRegio {
        if cellen.count < 40 || cellen.count > 250_000 { continue }   // < 0,4 m² of > 2500 m² (lek)
        let soort = soortVan[id]!, naam = naamVan[id]!
        // Grootste 4-samenhangende stuk.
        var lid = Set(cellen), beste = [Int]()
        while let s = lid.first {
            var stuk = [s]; lid.remove(s); var i = 0
            while i < stuk.count { for n in buren4(stuk[i]) where lid.contains(n) { lid.remove(n); stuk.append(n) }; i += 1 }
            if stuk.count > beste.count { beste = stuk }
        }
        if beste.count < 40 { continue }
        let set = Set(beste)
        let ring = vereenvoudigRing(contour({ set.contains($0) }, start: beste.min()!), 0.12)
        if ring.count < 6 { continue }
        // Labelpunt: cel die het verst van de rand ligt.
        var afstand = [Int: Int](), rij = [Int]()
        for c in beste where buren4(c).contains(where: { !set.contains($0) }) || buren4(c).count < 4 { afstand[c] = 0; rij.append(c) }
        var i = 0
        while i < rij.count { let c = rij[i]; i += 1; for n in buren4(c) where set.contains(n) && afstand[n] == nil { afstand[n] = afstand[c]! + 1; rij.append(n) } }
        let midden = afstand.max { $0.value < $1.value }!.key
        ruimtes.append(["soort": soort, "naam": naam, "punten": ring,
                        "label": [rond((Double(midden % W) + 0.5) * RES), rond((Double(midden / W) + 0.5) * RES)]])
    }

    // 6. Liften: kader met een X (twee diagonalen met hetzelfde midden en dezelfde lengte, 1,4–4 m).
    var liften = [[String: Any]]()
    var diagonalen = [(CGPoint, CGPoint)]()
    for l in dun { for (a, b) in zip(l, l.dropFirst()) { let d = hypot(a.x - b.x, a.y - b.y); if d > 1.4 && d < 4.5 { diagonalen.append((a, b)) } } }
    var gebruikt = Set<Int>()
    for i in diagonalen.indices where !gebruikt.contains(i) {
        let (a, b) = diagonalen[i]
        let m = CGPoint(x: (a.x + b.x) / 2, y: (a.y + b.y) / 2), d = hypot(a.x - b.x, a.y - b.y)
        for j in (i + 1)..<diagonalen.count where !gebruikt.contains(j) {
            let (c, e) = diagonalen[j]
            let m2 = CGPoint(x: (c.x + e.x) / 2, y: (c.y + e.y) / 2)
            guard hypot(m.x - m2.x, m.y - m2.y) < 0.08, abs(hypot(c.x - e.x, c.y - e.y) - d) < 0.1 else { continue }
            let hoek = abs((a.x - b.x) * (c.y - e.y) - (a.y - b.y) * (c.x - e.x)) / (d * d)
            guard hoek > 0.3 else { continue }
            // Enkel binnen het gebouw: het midden mag niet buiten liggen en moet tegen een ruimte aan liggen.
            guard let mc = cel(m.x, m.y), !buiten[mc], zoekCel(mc, Int(d / RES), { regio[$0] >= 0 }) != nil else { continue }
            // Een liftkoker heeft dikke muren: minstens 3 hoeken tegen de structuur (dakkoepels en kasten niet).
            guard [a, b, c, e].filter({ p in cel(p.x, p.y).map { bijMuur[$0] } ?? false }).count >= 3 else { continue }
            gebruikt.insert(i); gebruikt.insert(j)
            liften.append(["soort": "lift", "naam": "Lift", "label": [rond(m.x), rond(m.y)],
                           "punten": [a, c, b, e].flatMap { [rond($0.x), rond($0.y)] }])
            break
        }
    }
    // Ruimtes die (bijna) helemaal binnen een lift vallen weg.
    ruimtes.removeAll { r in
        let l = r["label"] as! [Double]
        return liften.contains { lf in let m = lf["label"] as! [Double]; return hypot(m[0] - l[0], m[1] - l[1]) < 0.6 }
    }

    // 8. Omtrek van het gebouw: alle ruimtes plus de muren ertussen.
    var bezet = [Bool](repeating: false, count: N)
    for c in 0..<N where regio[c] >= 0 { bezet[c] = true }
    var dichtBezet = verdik(bezet, 4)
    // terug krimpen = verdikken van het complement
    let krimp = verdik(dichtBezet.map { !$0 }, 4)
    dichtBezet = krimp.map { !$0 }
    var omtrek = [[Double]]()
    var gezien = [Bool](repeating: false, count: N)
    for s in 0..<N where dichtBezet[s] && !gezien[s] {
        var stuk = [s]; gezien[s] = true; var i = 0
        while i < stuk.count { for n in buren4(stuk[i]) where dichtBezet[n] && !gezien[n] { gezien[n] = true; stuk.append(n) }; i += 1 }
        if stuk.count < 2000 { continue }   // < 20 m²
        let ring = vereenvoudigRing(contour({ dichtBezet[$0] }, start: stuk.min()!), 0.15)
        if ring.count >= 6 { omtrek.append(ring) }
    }

    // 9. Ingangen (gelijkvloers): een opening in de dikke buitenmuur waardoor een ruimte binnen 1,5 m
    //    rechtdoor buiten komt. Ramen zijn dicht (dunne lijnen van muur tot muur tellen als muur).
    var ingangen = [[Double]]()
    if niveau == 0 {
        var contact = [Int]()
        for c in 0..<N where regio[c] >= 0 && ["gang", "ruimte"].contains(soortVan[regio[c]]) {
            let x = c % W, y = c / W
            for (dx, dy) in [(1, 0), (-1, 0), (0, 1), (0, -1)] {
                var k = 1, raak = false
                while k <= 15 {
                    let nx = x + dx * k, ny = y + dy * k
                    guard nx >= 0, ny >= 0, nx < W, ny < H else { break }
                    let n = ny * W + nx
                    if muur[n] || (regio[n] >= 0 && regio[n] != regio[c]) { break }
                    if buiten[n] { raak = true; break }
                    k += 1
                }
                if raak { contact.append(c); break }
            }
        }
        // Groeperen per 3 m.
        var groepen = [Int: [Int]]()
        for c in contact { groepen[(c % W) / 30 * 10_000 + (c / W) / 30, default: []].append(c) }
        for (_, g) in groepen where g.count >= 8 {
            let x = g.map { Double($0 % W) }.reduce(0, +) / Double(g.count), y = g.map { Double($0 / W) }.reduce(0, +) / Double(g.count)
            let p = [rond((x + 0.5) * RES), rond((y + 0.5) * RES)]
            if !ingangen.contains(where: { hypot($0[0] - p[0], $0[1] - p[1]) < 3 }) { ingangen.append(p) }
        }
    }

    ruimtes.sort { ($0["soort"] as! String, $0["naam"] as! String) < ($1["soort"] as! String, $1["naam"] as! String) }
    // Muren zoals op het officiële plan: grijze/zwarte vlakken en dikke lijnen (+ ramen), om als lijntekening te tonen.
    let muren = vlakken.map { $0.flatMap { [rond($0.x), rond($0.y)] } }.filter { $0.count >= 6 }
    var lijnen = [[String: Any]]()
    for (l, w) in dik { lijnen.append(["w": rond(w), "p": l.flatMap { [rond($0.x), rond($0.y)] }]) }
    for (a, b) in muurLijnen { lijnen.append(["w": 0.1, "p": [rond(a.x), rond(a.y), rond(b.x), rond(b.y)]]) }
    uitVerdiepingen.append(["niveau": niveau, "omtrek": omtrek, "ruimtes": ruimtes + liften, "ingangen": ingangen,
                            "muren": muren, "lijnen": lijnen])
    let telling = Dictionary(grouping: ruimtes + liften, by: { $0["soort"] as! String }).mapValues(\.count)
    log("niveau \(niveau): \(telling), \(omtrek.count) omtrek, \(ingangen.count) ingangen")

    // Controlebeeld: ruimtes per soort ingekleurd, knopen als stip.
    if arg.count > 5 {
        var px = [UInt8](repeating: 0, count: N * 4)
        let kleur: [String: (UInt8, UInt8, UInt8)] = ["lokaal": (190, 225, 205), "gang": (250, 250, 250), "trap": (240, 200, 150), "ruimte": (215, 215, 230)]
        for c in 0..<N {
            var k: (UInt8, UInt8, UInt8) = muur[c] ? (40, 60, 50) : buiten[c] ? (235, 238, 236) : (255, 120, 120)
            if regio[c] >= 0 {
                k = kleur[zaden[Int(regio[c])].soort ?? "x"] ?? (190, 225, 205)
                let h = UInt8(truncatingIfNeeded: Int(regio[c]) &* 37 % 40)
                k = (k.0 &- h, k.1 &- h / 2, k.2)
                if muur[c] { k = (40, 60, 50) }
            }
            px[c*4] = k.0; px[c*4+1] = k.1; px[c*4+2] = k.2; px[c*4+3] = 255
        }
        for k in hier where k.soort != "gang" {
            guard let c0 = cel(k.x, k.z) else { continue }
            for dy in -3...3 { for dx in -3...3 { let c = c0 + dy * W + dx; if c >= 0 && c < N { px[c*4] = 220; px[c*4+1] = 20; px[c*4+2] = 20 } } }
        }
        for l in liften { let m = l["label"] as! [Double]; if let c0 = cel(m[0], m[1]) {
            for dy in -8...8 { for dx in -8...8 { let c = c0 + dy * W + dx; if c >= 0 && c < N { px[c*4] = 30; px[c*4+1] = 30; px[c*4+2] = 220 } } } } }
        for p in ingangen { if let c0 = cel(p[0], p[1]) {
            for dy in -8...8 { for dx in -8...8 where dx*dx + dy*dy < 64 { let c = c0 + dy * W + dx; if c >= 0 && c < N { px[c*4] = 240; px[c*4+1] = 140; px[c*4+2] = 0 } } } } }
        let prov = CGDataProvider(data: Data(px) as CFData)!
        let img = CGImage(width: W, height: H, bitsPerComponent: 8, bitsPerPixel: 32, bytesPerRow: W*4, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGBitmapInfo(rawValue: CGImageAlphaInfo.premultipliedLast.rawValue), provider: prov, decode: nil, shouldInterpolate: false, intent: .defaultIntent)!
        let d = CGImageDestinationCreateWithURL(URL(fileURLWithPath: "\(arg[5])\(niveau).png") as CFURL, UTType.png.identifier as CFString, 1, nil)!
        CGImageDestinationAddImage(d, img, nil); CGImageDestinationFinalize(d)
    }
}

let uit: [String: Any] = ["formaat": "binnennav-kaart", "versie": 1, "verdiepingen": uitVerdiepingen]
try! JSONSerialization.data(withJSONObject: uit, options: [.sortedKeys]).write(to: URL(fileURLWithPath: arg[4]))
