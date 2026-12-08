"""Importeert een CAD-plan (vector-PDF) naar een kaart voor de editor.

  python3 importeer_pdf.py info PLAN.pdf
      Geeft als JSON: per pagina het niveau, de schaal en het aantal labels, plus alle CAD-lagen.

  python3 importeer_pdf.py maak PLAN.pdf UITMAP INSTELLINGEN.json
      Maakt UITMAP/kaart.json en UITMAP/plannen/*.png.

Wat automatisch gaat:
  - verdieping en schaal uit de titelhoek ("niveau: tweede verdieping", "schaal: 1/500")
  - achtergrond zonder storende lagen (arcering, daken, aanzichten, ...)
  - elk lokaalnummer wordt een eindpunt; labels zoals "II-2" worden (optioneel) een trap "Trap II"
Wat de mens daarna doet: gangen tekenen, "Lokalen aansluiten", de controlelijst nakijken.

Vereist: pip3 install pymupdf
"""
import json
import os
import re
import sys

try:
    import pymupdf
except ImportError:
    try:
        import fitz as pymupdf  # oudere versies
    except ImportError:
        print(json.dumps({"fout": "PyMuPDF ontbreekt. Installeer met: pip3 install --user pymupdf"}))
        sys.exit(2)

LOKAAL = re.compile(r"^-?\d{1,4}[A-Za-z]{0,2}$")
TRAPPENHAL = re.compile(r"^([IVXL]+)-(-?\d+)$")
TITEL_SLEUTELS = ("adres", "niveau", "schaal", "datum", "formaat", "meeteenheid", "basisplan", "campus")
STANDAARD_UIT = ("hatch", "arcering", "dak", "aanzicht", "hoger gelegen", "inplanting", "isolatie", "meubilair")
NIVEAUS = {
    "kelder": -1, "ondergrond": -1, "gelijkvloers": 0, "begane grond": 0, "eerste": 1, "tweede": 2,
    "derde": 3, "vierde": 4, "vijfde": 5, "zesde": 6, "zevende": 7, "achtste": 8, "negende": 9, "tiende": 10,
}


def spans(pagina):
    """Alle tekststukken met hun kader (in pt) en CAD-laag."""
    uit = []
    for s in pagina.get_texttrace():
        tekst = "".join(chr(c[0]) for c in s["chars"]).strip()
        if tekst:
            uit.append((tekst, pymupdf.Rect(s["bbox"]), s.get("layer") or ""))
    return uit


def waarde(alle, sleutel):
    """Leest de waarde naast een sleutel in de titelhoek, bv. 'niveau:' -> 'tweede verdieping'."""
    k = next((s for s in alle if s[0].lower().startswith(sleutel)), None)
    if k is None:
        return None
    if len(k[0]) > len(sleutel) + 1:
        return k[0][len(sleutel):].strip(" :")
    midden = (k[1].y0 + k[1].y1) / 2
    rechts = [s for s in alle if s is not k and abs((s[1].y0 + s[1].y1) / 2 - midden) < 2 and s[1].x0 > k[1].x0]
    rechts.sort(key=lambda s: s[1].x0)
    return rechts[0][0] if rechts else None


def titelhoek(alle):
    """Kader rond de titelhoek, zodat het adres of de datum geen lokaal wordt."""
    sleutels = [s[1] for s in alle if s[0].lower().rstrip(":").startswith(TITEL_SLEUTELS)]
    if not sleutels:
        return None
    r = pymupdf.Rect(sleutels[0])
    for b in sleutels[1:]:
        r |= b
    return pymupdf.Rect(r.x0 - 10, r.y0 - 30, r.x1 + 220, r.y1 + 10)


def verdieping_van(niveau, labels):
    if niveau:
        n = niveau.lower()
        if "dak" in n:
            return None
        for woord, getal in NIVEAUS.items():
            if woord in n:
                return getal
        m = re.search(r"-?\d+", n)
        if m:
            return int(m.group())
    # anders: meest voorkomende eerste cijfer van de lokaalnummers (9xx = kelder)
    cijfers = [l[0][0] for l in labels if l[0][:1].isdigit() and len(l[0]) >= 3]
    if cijfers:
        c = max(set(cijfers), key=cijfers.count)
        return -1 if c == "9" else int(c)
    return None


def labels_van(pagina):
    alle = spans(pagina)
    titel = titelhoek(alle)
    lokalen, trappen, gezien = [], [], []
    # vleugels: losse hoofdletters die veel groter zijn dan de lokaalnummers (A, B, C, D op het plan)
    hoogtes = sorted(k.height for t, k, _ in alle if LOKAAL.match(t))
    gewoon = hoogtes[len(hoogtes) // 2] if hoogtes else 0
    blokken = [(t, pymupdf.Point((k.x0 + k.x1) / 2, (k.y0 + k.y1) / 2)) for t, k, _ in alle
               if len(t) == 1 and t.isalpha() and t.isupper() and gewoon and k.height > 2.5 * gewoon]
    for tekst, kader, laag in alle:
        midden = pymupdf.Point((kader.x0 + kader.x1) / 2, (kader.y0 + kader.y1) / 2)
        if titel is not None and titel.contains(midden):
            continue
        if any(t == tekst and abs(p.x - midden.x) < 3 and abs(p.y - midden.y) < 3 for t, p in gezien):
            continue
        gezien.append((tekst, midden))
        m = TRAPPENHAL.match(tekst)
        if m:
            trappen.append((m.group(1), midden))
        elif LOKAAL.match(tekst) and len(tekst) >= 2:
            lokalen.append((tekst, midden))
    return alle, lokalen, trappen, blokken


def blok_van(punt, blokken):
    return min(blokken, key=lambda b: (b[1].x - punt.x) ** 2 + (b[1].y - punt.y) ** 2)[0]


def info(pdf):
    doc = pymupdf.open(pdf)
    paginas = []
    for p in doc:
        alle, lokalen, trappen, blokken = labels_van(p)
        niveau = waarde(alle, "niveau")
        schaal = waarde(alle, "schaal")
        v = verdieping_van(niveau, lokalen)
        paginas.append({
            "nr": p.number, "niveau": niveau or "", "verdieping": v, "schaal": schaal or "",
            "lokalen": len(lokalen), "trappenhallen": len(trappen), "vleugels": "".join(sorted(b[0] for b in blokken)),
            "importeren": v is not None and len(lokalen) > 0,
        })
    namen = sorted({v["name"] for v in doc.get_ocgs().values()})
    lagen = [{"naam": n, "standaardUit": any(k in n.lower() for k in STANDAARD_UIT)} for n in namen]
    return {"paginas": paginas, "lagen": lagen}


def schaalgetal(tekst):
    m = re.search(r"1\s*/\s*(\d+)", tekst or "")
    return int(m.group(1)) if m else None


def maak(pdf, uitmap, inst):
    doc = pymupdf.open(pdf)
    dpi = int(inst.get("dpi", 150))
    gebouw = inst.get("gebouw", "A")
    profielen = inst.get("profielen", ["leerling", "leerkracht", "rolstoel"])
    zonder_rolstoel = [p for p in profielen if p != "rolstoel"]
    os.makedirs(os.path.join(uitmap, "plannen"), exist_ok=True)

    ocgs = doc.get_ocgs()
    uit_namen = set(inst.get("lagenUit", []))
    if ocgs:
        uit = [x for x, v in ocgs.items() if v["name"] in uit_namen]
        aan = [x for x in ocgs if x not in uit]
        doc.set_layer(-1, on=aan, off=uit)

    plannen, nodes, meldingen = [], [], []
    for keuze in inst["paginas"]:
        p = doc[int(keuze["nr"])]
        v = int(keuze["verdieping"])
        if any(pl["verdieping"] == v for pl in plannen):
            meldingen.append(f"Pagina {keuze['nr']}: verdieping {v} komt al voor, overgeslagen.")
            continue
        alle, lokalen, trappen, blokken = labels_van(p)
        met_vleugel = inst.get("vleugels", True) and len(blokken) >= 2
        zoom = dpi / 72.0
        pix = p.get_pixmap(dpi=dpi)
        naam = f"plannen/{gebouw}_v{v}.png"
        pix.save(os.path.join(uitmap, naam))
        schaal = schaalgetal(waarde(alle, "schaal"))
        mpp = schaal * 0.0254 / dpi if schaal else 0.05
        plannen.append({
            "gebouw": gebouw, "verdieping": v, "afbeelding": naam, "breedte": pix.width, "hoogte": pix.height,
            "metersPerPixel": mpp, "schaalIngesteld": schaal is not None,
        })
        if schaal is None:
            meldingen.append(f"Verdieping {v}: geen schaal gevonden, stel ze in de editor in.")
        rot = p.rotation_matrix

        def px(punt):
            q = punt * rot
            return round(q.x * zoom, 1), round(q.y * zoom, 1)

        teller = {}
        for tekst, punt in lokalen:
            if met_vleugel:
                tekst = f"{blok_van(punt, blokken)}.{tekst}"
            teller[tekst] = teller.get(tekst, 0) + 1
            x, y = px(punt)
            nodes.append({
                "id": f"{v}_lok{len([n for n in nodes if n['verdieping'] == v and n['type'] == 'EINDPUNT']) + 1}",
                "gebouw": gebouw, "type": "EINDPUNT", "verdieping": v, "x": x, "y": y,
                "naam": tekst if teller[tekst] == 1 else f"{tekst} ({teller[tekst]})",
                "toegang": profielen, "gesloten": False,
            })
        if inst.get("trappenhallen", True):
            for i, (romeins, punt) in enumerate(trappen, 1):
                x, y = px(punt)
                nodes.append({
                    "id": f"{v}_trap{i}", "gebouw": gebouw, "type": "TRAP", "verdieping": v, "x": x, "y": y,
                    "naam": f"Trap {romeins}", "toegang": zonder_rolstoel, "gesloten": False,
                })
        dubbel = sorted(t for t, n in teller.items() if n > 1)
        if dubbel:
            meldingen.append(f"Verdieping {v}: nummers die meer dan eens voorkomen (vaak een gang of hal): {', '.join(dubbel)}")
        if met_vleugel:
            meldingen.append(f"Verdieping {v}: lokalen kregen de letter van de dichtstbijzijnde vleugel ({''.join(sorted(b[0] for b in blokken))}). Kijk dat na aan de grenzen tussen vleugels.")

    # trappenhallen met dezelfde naam op opeenvolgende verdiepingen verbinden
    verbindingen = []
    trappen = [n for n in nodes if n["type"] == "TRAP"]
    for a in trappen:
        hoger = [b for b in trappen if b["naam"] == a["naam"] and b["verdieping"] > a["verdieping"]]
        if hoger:
            b = min(hoger, key=lambda n: n["verdieping"])
            verbindingen.append({"van": f"{gebouw}/{a['id']}", "naar": f"{gebouw}/{b['id']}", "lengte": None})

    kaart = {
        "formaat": "routecalculator-kaart", "versie": 1, "profielen": profielen,
        "gebouwen": [{"id": gebouw, "naam": inst.get("gebouwNaam", gebouw)}],
        "plannen": plannen, "nodes": nodes, "verbindingen": verbindingen,
    }
    with open(os.path.join(uitmap, "kaart.json"), "w", encoding="utf-8") as f:
        json.dump(kaart, f, ensure_ascii=False, indent=1)
    return {
        "kaart": os.path.join(uitmap, "kaart.json"), "plannen": len(plannen),
        "lokalen": sum(n["type"] == "EINDPUNT" for n in nodes), "trappen": len(trappen),
        "meldingen": meldingen,
    }


if __name__ == "__main__":
    try:
        if len(sys.argv) >= 3 and sys.argv[1] == "info":
            uit = info(sys.argv[2])
        elif len(sys.argv) >= 5 and sys.argv[1] == "maak":
            with open(sys.argv[4], encoding="utf-8") as f:
                uit = maak(sys.argv[2], sys.argv[3], json.load(f))
        else:
            print(__doc__)
            sys.exit(1)
    except Exception as e:  # de editor toont de fout aan de gebruiker
        print(json.dumps({"fout": f"{type(e).__name__}: {e}"}, ensure_ascii=False))
        sys.exit(1)
    print(json.dumps(uit, ensure_ascii=False))
