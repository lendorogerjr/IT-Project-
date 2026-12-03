// Controlebeeld: tekent de vormen van één pagina die bij een categorie horen.
// Gebruik: teken vect.json pagina "SF|0|0.33" uit.png   (categorie = soort|lijndikte|eerste kleurwaarde, * = alles)
import CoreGraphics
import Foundation
import ImageIO
import UniformTypeIdentifiers

let a = CommandLine.arguments
let alles = try! JSONSerialization.jsonObject(with: Data(contentsOf: URL(fileURLWithPath: a[1]))) as! [[String: Any]]
let pg = alles[Int(a[2])!]
let filters = a[3].split(separator: ",").map { $0.split(separator: "|").map(String.init) }
let schaal = 2.0
let W = Int((pg["b"] as! Double) * schaal), H = Int((pg["h"] as! Double) * schaal)
let ctx = CGContext(data: nil, width: W, height: H, bitsPerComponent: 8, bytesPerRow: 0, space: CGColorSpaceCreateDeviceRGB(), bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue)!
ctx.setFillColor(CGColor(gray: 1, alpha: 1)); ctx.fill(CGRect(x: 0, y: 0, width: W, height: H))
ctx.translateBy(x: 0, y: CGFloat(H)); ctx.scaleBy(x: schaal, y: -schaal)
let kleuren: [CGColor] = [CGColor(red: 0.9, green: 0.1, blue: 0.1, alpha: 1), CGColor(red: 0.1, green: 0.5, blue: 0.9, alpha: 1), CGColor(red: 0.1, green: 0.7, blue: 0.2, alpha: 1), CGColor(red: 0.8, green: 0.5, blue: 0, alpha: 1)]
func r(_ x: Double) -> String { String(format: "%g", (x*100).rounded()/100) }
for o in pg["items"] as! [[String: Any]] {
    let soort = (o["w"] != nil ? "S" : "") + (o["f"] != nil ? "F" : "")
    let w = o["w"] as? Double
    let col = ((o["s"] ?? o["f"]) as? [Double])?.first ?? 0
    guard let fi = filters.firstIndex(where: { f in
        (f[0] == "*" || f[0] == soort) && (f[1] == "*" || f[1] == r(w ?? -1)) && (f[2] == "*" || f[2] == r(col))
    }) else { continue }
    let p = o["p"] as! [[Double]]
    ctx.beginPath(); ctx.move(to: CGPoint(x: p[0][0], y: p[0][1]))
    for q in p.dropFirst() { ctx.addLine(to: CGPoint(x: q[0], y: q[1])) }
    if o["z"] as! Bool { ctx.closePath() }
    let k = kleuren[fi % kleuren.count]
    if soort.contains("F") && a.count > 5 { ctx.setFillColor(k.copy(alpha: 0.5)!); ctx.fillPath() }
    else { ctx.setStrokeColor(k); ctx.setLineWidth(max(0.3, w ?? 0.3)); ctx.strokePath() }
}
let dest = CGImageDestinationCreateWithURL(URL(fileURLWithPath: a[4]) as CFURL, UTType.png.identifier as CFString, 1, nil)!
CGImageDestinationAddImage(dest, ctx.makeImage()!, nil); CGImageDestinationFinalize(dest)
