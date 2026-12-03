// Leest de vectoren (lijnen, vlakken) uit de PDF-plannen, per pagina, naar JSON.
// Gebruik: swift extract.swift plannen.pdf uit.json
import CoreGraphics
import Foundation

struct M { var a, b, c, d, e, f: Double
    static let id = M(a: 1, b: 0, c: 0, d: 1, e: 0, f: 0)
    func then(_ o: M) -> M { // self gevolgd door o
        M(a: a*o.a + b*o.c, b: a*o.b + b*o.d, c: c*o.a + d*o.c, d: c*o.b + d*o.d, e: e*o.a + f*o.c + o.e, f: e*o.b + f*o.d + o.f)
    }
    func p(_ x: Double, _ y: Double) -> [Double] { [a*x + c*y + e, b*x + d*y + f] }
    var schaal: Double { sqrt(abs(a*d - b*c)) }
}

final class Staat {
    var ctm = M.id; var lw = 1.0; var stroke: [Double] = [0]; var fill: [Double] = [0]
}

final class Lezer {
    var stapel: [Staat] = [Staat()]
    var st: Staat { stapel[stapel.count - 1] }
    var pad: [[[Double]]] = []   // subpaden
    var gesloten: [Bool] = []
    var cur: [Double] = [0, 0]
    var uit: [[String: Any]] = []
    var cs: [CGPDFContentStreamRef] = []

    func punt(_ x: Double, _ y: Double) -> [Double] { st.ctm.p(x, y) }
    func move(_ x: Double, _ y: Double) { pad.append([punt(x, y)]); gesloten.append(false); cur = [x, y] }
    func line(_ x: Double, _ y: Double) { if pad.isEmpty { move(x, y); return }; pad[pad.count-1].append(punt(x, y)); cur = [x, y] }
    func curve(_ x1: Double, _ y1: Double, _ x2: Double, _ y2: Double, _ x3: Double, _ y3: Double) {
        let (x0, y0) = (cur[0], cur[1])
        for i in 1...6 { let t = Double(i)/6, u = 1-t
            line(u*u*u*x0 + 3*u*u*t*x1 + 3*u*t*t*x2 + t*t*t*x3, u*u*u*y0 + 3*u*u*t*y1 + 3*u*t*t*y2 + t*t*t*y3) }
    }
    func verf(stroke: Bool, fill: Bool) {
        for (i, sp) in pad.enumerated() where sp.count >= 2 {
            var o: [String: Any] = ["p": sp.map { [($0[0]*100).rounded()/100, ($0[1]*100).rounded()/100] }, "z": gesloten[i]]
            if stroke { o["w"] = (st.lw * st.ctm.schaal * 1000).rounded()/1000; o["s"] = st.stroke }
            if fill { o["f"] = st.fill }
            uit.append(o)
        }
        pad = []; gesloten = []
    }
}

func num(_ s: CGPDFScannerRef) -> Double { var v: CGPDFReal = 0; CGPDFScannerPopNumber(s, &v); return Double(v) }
func nums(_ s: CGPDFScannerRef, _ n: Int) -> [Double] { (0..<n).map { _ in num(s) }.reversed() }
func lezer(_ info: UnsafeMutableRawPointer?) -> Lezer { Unmanaged<Lezer>.fromOpaque(info!).takeUnretainedValue() }

let tabel = CGPDFOperatorTableCreate()!
func op(_ naam: String, _ f: @escaping CGPDFOperatorCallback) { CGPDFOperatorTableSetCallback(tabel, naam, f) }
op("q") { _, i in let l = lezer(i); let n = Staat(); n.ctm = l.st.ctm; n.lw = l.st.lw; n.stroke = l.st.stroke; n.fill = l.st.fill; l.stapel.append(n) }
op("Q") { _, i in let l = lezer(i); if l.stapel.count > 1 { l.stapel.removeLast() } }
op("cm") { s, i in let v = nums(s, 6); let l = lezer(i); l.st.ctm = M(a: v[0], b: v[1], c: v[2], d: v[3], e: v[4], f: v[5]).then(l.st.ctm) }
op("w") { s, i in lezer(i).st.lw = num(s) }
op("m") { s, i in let v = nums(s, 2); lezer(i).move(v[0], v[1]) }
op("l") { s, i in let v = nums(s, 2); lezer(i).line(v[0], v[1]) }
op("c") { s, i in let v = nums(s, 6); lezer(i).curve(v[0], v[1], v[2], v[3], v[4], v[5]) }
op("v") { s, i in let v = nums(s, 4); let l = lezer(i); l.curve(l.cur[0], l.cur[1], v[0], v[1], v[2], v[3]) }
op("y") { s, i in let v = nums(s, 4); lezer(i).curve(v[0], v[1], v[2], v[3], v[2], v[3]) }
op("h") { _, i in let l = lezer(i); if !l.gesloten.isEmpty { l.gesloten[l.gesloten.count-1] = true } }
op("re") { s, i in let v = nums(s, 4); let l = lezer(i)
    l.move(v[0], v[1]); l.line(v[0]+v[2], v[1]); l.line(v[0]+v[2], v[1]+v[3]); l.line(v[0], v[1]+v[3]); l.gesloten[l.gesloten.count-1] = true }
op("S") { _, i in lezer(i).verf(stroke: true, fill: false) }
op("s") { _, i in let l = lezer(i); if !l.gesloten.isEmpty { l.gesloten[l.gesloten.count-1] = true }; l.verf(stroke: true, fill: false) }
for f in ["f", "F", "f*"] { op(f) { _, i in lezer(i).verf(stroke: false, fill: true) } }
for f in ["B", "B*", "b", "b*"] { op(f) { _, i in lezer(i).verf(stroke: true, fill: true) } }
op("n") { _, i in let l = lezer(i); l.pad = []; l.gesloten = [] }
op("G") { s, i in lezer(i).st.stroke = [num(s)] }
op("g") { s, i in lezer(i).st.fill = [num(s)] }
op("RG") { s, i in lezer(i).st.stroke = nums(s, 3) }
op("rg") { s, i in lezer(i).st.fill = nums(s, 3) }
op("K") { s, i in let v = nums(s, 4); lezer(i).st.stroke = [1 - min(1, v[3] + (v[0]+v[1]+v[2])/3)] }
op("k") { s, i in let v = nums(s, 4); lezer(i).st.fill = [1 - min(1, v[3] + (v[0]+v[1]+v[2])/3)] }
op("SC") { s, i in lezer(i).st.stroke = [num(s)] }
op("SCN") { s, i in lezer(i).st.stroke = [num(s)] }
op("sc") { s, i in lezer(i).st.fill = [num(s)] }
op("scn") { s, i in lezer(i).st.fill = [num(s)] }
op("Do") { s, i in
    let l = lezer(i)
    var naam: UnsafePointer<CChar>?
    guard CGPDFScannerPopName(s, &naam), let naam, let huidig = l.cs.last,
          let obj = CGPDFContentStreamGetResource(huidig, "XObject", naam) else { return }
    var stream: CGPDFStreamRef?
    guard CGPDFObjectGetValue(obj, .stream, &stream), let stream, let dict = CGPDFStreamGetDictionary(stream) else { return }
    var sub: UnsafePointer<CChar>?
    guard CGPDFDictionaryGetName(dict, "Subtype", &sub), let sub, String(cString: sub) == "Form" else { return }
    var mat = M.id
    var arr: CGPDFArrayRef?
    if CGPDFDictionaryGetArray(dict, "Matrix", &arr), let arr {
        var v = [Double](); for k in 0..<6 { var r: CGPDFReal = 0; CGPDFArrayGetNumber(arr, k, &r); v.append(Double(r)) }
        mat = M(a: v[0], b: v[1], c: v[2], d: v[3], e: v[4], f: v[5])
    }
    var res: CGPDFDictionaryRef?
    CGPDFDictionaryGetDictionary(dict, "Resources", &res)
    let n = Staat(); n.ctm = mat.then(l.st.ctm); n.lw = l.st.lw; n.stroke = l.st.stroke; n.fill = l.st.fill
    l.stapel.append(n)
    let cs = CGPDFContentStreamCreateWithStream(stream, res ?? CGPDFStreamGetDictionary(stream)!, huidig)
    l.cs.append(cs)
    let sc = CGPDFScannerCreate(cs, tabel, i)
    CGPDFScannerScan(sc)
    l.cs.removeLast()
    l.stapel.removeLast()
}

let doc = CGPDFDocument(URL(fileURLWithPath: CommandLine.arguments[1]) as CFURL)!
var pagina = [[String: Any]]()
for nr in 1...doc.numberOfPages {
    let page = doc.page(at: nr)!
    let box = page.getBoxRect(.mediaBox)
    let l = Lezer()
    // Naar "papier"-coördinaten: oorsprong linksboven, y naar beneden.
    l.st.ctm = M(a: 1, b: 0, c: 0, d: -1, e: -box.minX, f: box.maxY)
    let cs = CGPDFContentStreamCreateWithPage(page)
    l.cs.append(cs)
    let sc = CGPDFScannerCreate(cs, tabel, Unmanaged.passUnretained(l).toOpaque())
    CGPDFScannerScan(sc)
    pagina.append(["b": box.width, "h": box.height, "r": page.rotationAngle, "items": l.uit])
    FileHandle.standardError.write("pagina \(nr): \(l.uit.count) vormen, \(box)\n".data(using: .utf8)!)
}
let data = try! JSONSerialization.data(withJSONObject: pagina)
try! data.write(to: URL(fileURLWithPath: CommandLine.arguments[2]))
