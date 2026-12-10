"""Importeert een CAD-plan (vector-PDF) naar een kaart voor de editor.

  python3 importeer_pdf.py info PLAN.pdf
      Geeft als JSON: per pagina het niveau, de schaal en het aantal labels, plus alle CAD-lagen.

  python3 importeer_pdf.py maak PLAN.pdf UITMAP INSTELLINGEN.json
      Maakt UITMAP/kaart.json en UITMAP/plannen/*.png.

Wat automatisch gaat:
  - verdieping en schaal uit de titelhoek ("niveau: tweede verdieping", "schaal: 1/500")
  - achtergrond zonder storende lagen (arcering, daken, aanzichten, ...)
  - elk lokaalnummer wordt een eindpunt; labels zoals "II-2" worden (optioneel) een trap "Trap II"
  - gangen: uit de plattegrond zelf (geen AI) wordt een netwerk van GANG-knopen en verbindingen
    afgeleid (skelet van de vrije vloeroppervlakte), en elk lokaal/elke trap wordt automatisch
    aan het dichtstbijzijnde gangpunt gekoppeld. Vereist numpy/scipy/scikit-image (zie installeer
    hieronder); ontbreken ze, dan wordt deze stap overgeslagen en blijft het oude gedrag (manueel
    gangen tekenen) gelden.
Wat de mens daarna best nog nakijkt: de automatische gang-voorstellen (vooral drukke/complexe
zones), "Lokalen aansluiten" voor wat niet automatisch gekoppeld kon worden, de controlelijst.

Vereist: pip3 install pymupdf
Optioneel (voor automatische gangdetectie): pip3 install numpy scipy scikit-image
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
KORT_GETAL = re.compile(r"^\d{1,2}$")
# Sommige ruimtes hebben geen lokaalnummer maar een woord als label (bv. "auditorium 1", "agora").
# Die worden anders gemist (geen cijfercode om op te matchen) of verkeerd geïmporteerd (enkel het
# losse cijfer ernaast, zonder het woord). Lijst is uitbreidbaar via instellingen["benoemdeRuimtes"].
STANDAARD_BENOEMDE_RUIMTES = {
    "auditorium", "aula", "theaterzaal", "zaal", "filmstudio", "agora", "refter", "cafetaria",
    "bibliotheek", "mediatheek", "foyer", "inkomhal", "sportzaal", "turnzaal", "labo",
    "onthaal", "directie", "leraarskamer", "personeelszaal", "wachtzaal",
}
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


def labels_van(pagina, benoemde_ruimtes=None):
    ruimtewoorden = {w.lower() for w in (benoemde_ruimtes or STANDAARD_BENOEMDE_RUIMTES)}
    alle = spans(pagina)
    titel = titelhoek(alle)
    lokalen, trappen, benoemd, gezien = [], [], [], []

    def buiten_titel(kader):
        midden = pymupdf.Point((kader.x0 + kader.x1) / 2, (kader.y0 + kader.y1) / 2)
        return titel is None or not titel.contains(midden)

    # eerst: woord-labels zonder lokaalnummer (auditorium, zaal, agora, ...) opsporen en, als er
    # een los kort cijfer vlak naast staat (zelfde regel), daarmee combineren tot bv. "Auditorium 1".
    kandidaten = [(t, k) for t, k, _ in alle if t.strip(" .:").lower() in ruimtewoorden and buiten_titel(k)]
    cijfers = [(t, k) for t, k, _ in alle if KORT_GETAL.match(t) and buiten_titel(k)]

    def _paar_afstand(kader_w, kader_g):
        """Hoe ver staat dit cijfer van het woord, als ze bij elkaar lijken te horen?
        Twee opstellingen komen voor op de echte plannen: het cijfer naast het woord op
        dezelfde regel (bv. "zaal 3"), of het cijfer op de regel eronder, gecentreerd onder
        het woord (bv. "auditorium" met "2" eronder). Geeft None als geen van beide past."""
        h = max(kader_w.height, kader_g.height, 1)
        midden_w = pymupdf.Point((kader_w.x0 + kader_w.x1) / 2, (kader_w.y0 + kader_w.y1) / 2)
        midden_g = pymupdf.Point((kader_g.x0 + kader_g.x1) / 2, (kader_g.y0 + kader_g.y1) / 2)
        dx, dy = abs(midden_g.x - midden_w.x), abs(midden_g.y - midden_w.y)
        if dy <= h * 1.2 and dx <= 14 * h:
            return dx
        breedte = max(kader_w.width, kader_g.width, h)
        if dx <= breedte * 0.8 and dy <= h * 2.5:
            return 1000 + dy  # scoort na elk paar op dezelfde regel, maar telt wel mee
        return None

    geconsumeerd = set()
    for woord, kader_w in kandidaten:
        midden_w = pymupdf.Point((kader_w.x0 + kader_w.x1) / 2, (kader_w.y0 + kader_w.y1) / 2)
        beste, beste_afstand = None, None
        for i, (getal, kader_g) in enumerate(cijfers):
            if i in geconsumeerd:
                continue
            afstand = _paar_afstand(kader_w, kader_g)
            if afstand is None:
                continue
            if beste_afstand is None or afstand < beste_afstand:
                beste, beste_afstand = i, afstand
        naam = woord.strip(" .:").capitalize()
        if beste is not None:
            geconsumeerd.add(beste)
            naam = f"{naam} {cijfers[beste][0]}"
            gm = pymupdf.Point((cijfers[beste][1].x0 + cijfers[beste][1].x1) / 2,
                                (cijfers[beste][1].y0 + cijfers[beste][1].y1) / 2)
            midden_w = pymupdf.Point((midden_w.x + gm.x) / 2, (midden_w.y + gm.y) / 2)
        benoemd.append((naam, midden_w))
        gezien.append((woord, midden_w))
    for i, (getal, kader_g) in enumerate(cijfers):
        if i in geconsumeerd:
            midden_g = pymupdf.Point((kader_g.x0 + kader_g.x1) / 2, (kader_g.y0 + kader_g.y1) / 2)
            gezien.append((getal, midden_g))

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
    return alle, lokalen, trappen, blokken, benoemd


def blok_van(punt, blokken):
    return min(blokken, key=lambda b: (b[1].x - punt.x) ** 2 + (b[1].y - punt.y) ** 2)[0]


# ---------------------------------------------------------------------------
# Automatische gangdetectie: geen AI, puur beeldverwerking op de gerenderde
# plattegrond. De vrije vloeroppervlakte (= alles behalve muren/inkt) wordt
# uitgedund tot een skelet (medial axis); kruispunten en uiteinden daarvan
# worden GANG-knopen, en elk lokaal/elke trap wordt gekoppeld aan het
# dichtstbijzijnde gangpunt. Werkt alleen als numpy/scipy/scikit-image
# geïnstalleerd zijn; anders wordt deze stap stilzwijgend overgeslagen.
# ---------------------------------------------------------------------------
def _gangdetectie_beschikbaar():
    try:
        import numpy  # noqa: F401
        import scipy.ndimage  # noqa: F401
        import skimage.morphology  # noqa: F401
        return True
    except ImportError:
        return False


def _vloermasker(pix, drempel=200, sluit_radius=3, gat_opp=2500, min_obj=200):
    import numpy as np
    from skimage.morphology import closing, disk, remove_small_holes, remove_small_objects
    from scipy.ndimage import label as nd_label

    arr = np.frombuffer(pix.samples, dtype=np.uint8).reshape(pix.height, pix.width, pix.n)
    grijs = arr[:, :, :3].mean(axis=2)
    inkt = grijs < drempel
    inkt_dicht = closing(inkt, disk(sluit_radius))
    vloer = ~inkt_dicht
    vloer = remove_small_objects(vloer, max_size=min_obj)
    vloer = remove_small_holes(vloer, max_size=gat_opp)

    labels, n = nd_label(vloer, structure=np.ones((3, 3)))
    sizes = np.bincount(labels.ravel())
    sizes[0] = 0
    drempel_opp = max(300, int(0.0015 * vloer.size))
    groot = {i for i in range(1, n + 1) if sizes[i] >= drempel_opp}
    return np.isin(labels, list(groot)), inkt


def _skeletgraaf(vloer_mask, min_spoorlengte=22):
    """Skeletoniseert vloer_mask en geeft (knoop_centroids, randen) terug.
    knoop_centroids: {knoop_id: (y, x)} in pixels. randen: [(knoop_a, knoop_b, padlengte_px)]."""
    import numpy as np
    from skimage.morphology import skeletonize
    from scipy.ndimage import label as nd_label, convolve

    skelet = skeletonize(vloer_mask)
    kernel = np.array([[1, 1, 1], [1, 0, 1], [1, 1, 1]])

    def graad(sk):
        return convolve(sk.astype(np.uint8), kernel, mode="constant") * sk

    # dode, korte takjes (ruis van hatch/meubels/randjes) wegsnoeien
    H, W = skelet.shape
    for _ in range(25):
        g = graad(skelet)
        uiteinden = np.argwhere(skelet & (g == 1))
        if len(uiteinden) == 0:
            break
        veranderd = False
        for y, x in uiteinden:
            lengte, py, px, vorige = 0, int(y), int(x), None
            while lengte < min_spoorlengte:
                buren = [(py + dy, px + dx) for dy in (-1, 0, 1) for dx in (-1, 0, 1)
                         if (dy, dx) != (0, 0) and 0 <= py + dy < H and 0 <= px + dx < W and skelet[py + dy, px + dx]]
                buren = [b for b in buren if b != vorige]
                if len(buren) != 1:
                    break
                vorige, (py, px) = (py, px), buren[0]
                lengte += 1
            else:
                continue
            if lengte < min_spoorlengte:
                py2, px2, vorige2 = int(y), int(x), None
                for _ in range(lengte + 1):
                    skelet[py2, px2] = False
                    veranderd = True
                    buren = [(py2 + dy, px2 + dx) for dy in (-1, 0, 1) for dx in (-1, 0, 1)
                             if (dy, dx) != (0, 0) and 0 <= py2 + dy < H and 0 <= px2 + dx < W and skelet[py2 + dy, px2 + dx]]
                    buren = [b for b in buren if b != vorige2]
                    if not buren:
                        break
                    vorige2, (py2, px2) = (py2, px2), buren[0]
        if not veranderd:
            break

    buurtelling = graad(skelet)
    knoop_mask = skelet & (buurtelling != 2)
    rand_mask = skelet & ~knoop_mask
    knoop_labels, _ = nd_label(knoop_mask, structure=np.ones((3, 3)))
    rand_labels, _ = nd_label(rand_mask, structure=np.ones((3, 3)))

    knoop_ys, knoop_xs = np.nonzero(knoop_mask)
    knoop_centroid = {}
    for y, x, lab in zip(knoop_ys, knoop_xs, knoop_labels[knoop_ys, knoop_xs]):
        c = knoop_centroid.setdefault(int(lab), [0, 0, 0])
        c[0] += y; c[1] += x; c[2] += 1
    knoop_centroid = {lab: (s[0] / s[2], s[1] / s[2]) for lab, s in knoop_centroid.items()}

    rand_ys, rand_xs = np.nonzero(rand_mask)
    rand_lab_van_pixel = rand_labels[rand_ys, rand_xs]
    rand_info = {}
    for y, x, lab in zip(rand_ys, rand_xs, rand_lab_van_pixel):
        rand_info.setdefault(int(lab), {"lengte": 0, "knopen": set()})["lengte"] += 1
    for y, x, lab in zip(rand_ys, rand_xs, rand_lab_van_pixel):
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                ny, nx = y + dy, x + dx
                if 0 <= ny < H and 0 <= nx < W and knoop_mask[ny, nx]:
                    rand_info[int(lab)]["knopen"].add(int(knoop_labels[ny, nx]))
    randen = []
    for info in rand_info.values():
        ks = list(info["knopen"])
        if len(ks) == 2 and ks[0] != ks[1]:
            randen.append((ks[0], ks[1], info["lengte"]))
    return knoop_centroid, randen


def _cluster_knopen(knoop_centroid, randen, cluster_afstand=26):
    """Voegt knopen die dicht bij elkaar liggen samen tot één logisch gangpunt."""
    import numpy as np
    from scipy.spatial import cKDTree

    labs = list(knoop_centroid.keys())
    if not labs:
        return {}, set()
    pts = np.array([knoop_centroid[lab] for lab in labs])
    ouder = list(range(len(labs)))

    def vind(a):
        while ouder[a] != a:
            ouder[a] = ouder[ouder[a]]
            a = ouder[a]
        return a

    boom = cKDTree(pts)
    for a, b in boom.query_pairs(r=cluster_afstand):
        ra, rb = vind(a), vind(b)
        if ra != rb:
            ouder[ra] = rb

    idx = {lab: i for i, lab in enumerate(labs)}
    clusters = {}
    for i, lab in enumerate(labs):
        clusters.setdefault(vind(i), []).append(lab)
    lab_naar_cluster, cluster_centroid = {}, {}
    for r, groep in clusters.items():
        ys = [knoop_centroid[l][0] for l in groep]
        xs = [knoop_centroid[l][1] for l in groep]
        cluster_centroid[r] = (sum(ys) / len(ys), sum(xs) / len(xs))
        for l in groep:
            lab_naar_cluster[l] = r
    randen_gec = set()
    for a, b, _ in randen:
        ca, cb = lab_naar_cluster[a], lab_naar_cluster[b]
        if ca != cb:
            randen_gec.add((min(ca, cb), max(ca, cb)))
    return cluster_centroid, randen_gec


def genereer_gangen(pix, verdieping, gebouw, bestaande_nodes, profielen):
    """Geeft (gang_nodes, verbindingen, meldingen) terug voor één verdieping.
    bestaande_nodes: lijst van reeds aangemaakte EINDPUNT/TRAP-nodes van deze verdieping.
    Hun 'x'/'y' staan al in dezelfde pixelruimte als de opgeslagen plan-afbeelding (zie px()
    in maak()), dus die worden hier rechtstreeks hergebruikt — geen aparte omrekening nodig."""
    meldingen = []
    if not _gangdetectie_beschikbaar():
        return [], [], ["Automatische gangdetectie overgeslagen (installeer numpy, scipy en scikit-image om ze aan te zetten)."]
    try:
        import numpy as np
        vloer_mask, _ = _vloermasker(pix)
        knoop_centroid, randen = _skeletgraaf(vloer_mask)
        cluster_centroid, randen_gec = _cluster_knopen(knoop_centroid, randen)
        if not cluster_centroid:
            return [], [], [f"Verdieping {verdieping}: geen bruikbaar gangenskelet gevonden, gangen blijven manueel."]

        gang_nodes = []
        id_van_cluster = {}
        for r, (y, x) in cluster_centroid.items():
            nid = f"{verdieping}_gang{len(gang_nodes) + 1}"
            id_van_cluster[r] = nid
            gang_nodes.append({
                "id": nid, "gebouw": gebouw, "type": "ROUTE", "verdieping": verdieping,
                "x": round(x, 1), "y": round(y, 1), "naam": None, "toegang": list(profielen), "gesloten": False,
                "automatisch": True,
            })

        verbindingen = []
        for a, b in randen_gec:
            verbindingen.append({"van": f"{gebouw}/{id_van_cluster[a]}", "naar": f"{gebouw}/{id_van_cluster[b]}", "lengte": None})

        # elk bestaand lokaal/trap-punt koppelen aan het dichtstbijzijnde gangpunt
        if cluster_centroid:
            punten = np.array(list(cluster_centroid.values()))
            clusterids = list(cluster_centroid.keys())
            from scipy.spatial import cKDTree
            boom = cKDTree(punten)
            niet_gekoppeld = 0
            for node in bestaande_nodes:
                afstand, i = boom.query((node["y"], node["x"]))
                if afstand > 400:  # te ver (> ~34m bij 1:500/150dpi): waarschijnlijk een andere vleugel
                    niet_gekoppeld += 1
                    continue
                dichtste = id_van_cluster[clusterids[i]]
                verbindingen.append({"van": f"{gebouw}/{node['id']}", "naar": f"{gebouw}/{dichtste}", "lengte": None})
            if niet_gekoppeld:
                meldingen.append(f"Verdieping {verdieping}: {niet_gekoppeld} lokalen/trappen lagen te ver van het gedetecteerde gangennet en zijn niet gekoppeld (gebruik 'Lokalen aansluiten').")
        meldingen.append(f"Verdieping {verdieping}: {len(gang_nodes)} gangpunten automatisch herkend — controleer vooral drukke zones in de editor.")
        return gang_nodes, verbindingen, meldingen
    except Exception as e:
        return [], [], [f"Verdieping {verdieping}: automatische gangdetectie mislukt ({type(e).__name__}: {e}), gangen blijven manueel."]


def info(pdf):
    doc = pymupdf.open(pdf)
    paginas = []
    for p in doc:
        alle, lokalen, trappen, blokken, benoemd = labels_van(p)
        niveau = waarde(alle, "niveau")
        schaal = waarde(alle, "schaal")
        v = verdieping_van(niveau, lokalen)
        paginas.append({
            "nr": p.number, "niveau": niveau or "", "verdieping": v, "schaal": schaal or "",
            "lokalen": len(lokalen) + len(benoemd), "trappenhallen": len(trappen), "vleugels": "".join(sorted(b[0] for b in blokken)),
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
    gang_verbindingen_per_verdieping = []
    for keuze in inst["paginas"]:
        p = doc[int(keuze["nr"])]
        v = int(keuze["verdieping"])
        if any(pl["verdieping"] == v for pl in plannen):
            meldingen.append(f"Pagina {keuze['nr']}: verdieping {v} komt al voor, overgeslagen.")
            continue
        alle, lokalen, trappen, blokken, benoemd = labels_van(p, inst.get("benoemdeRuimtes"))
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
        # benoemde ruimtes (auditorium, zaal, agora, ...) hebben geen lokaalnummer en dus geen
        # vleugelletter nodig: de naam zelf is al duidelijk genoeg.
        for tekst, punt in benoemd:
            teller[tekst] = teller.get(tekst, 0) + 1
            x, y = px(punt)
            nodes.append({
                "id": f"{v}_lok{len([n for n in nodes if n['verdieping'] == v and n['type'] == 'EINDPUNT']) + 1}",
                "gebouw": gebouw, "type": "EINDPUNT", "verdieping": v, "x": x, "y": y,
                "naam": tekst if teller[tekst] == 1 else f"{tekst} ({teller[tekst]})",
                "toegang": profielen, "gesloten": False,
            })
        if benoemd:
            meldingen.append(f"Verdieping {v}: {len(benoemd)} benoemde ruimtes herkend zonder lokaalnummer (bv. auditorium, zaal, agora) — kijk de namen na.")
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

        if inst.get("gangen", True):
            nodes_deze_verdieping = [n for n in nodes if n["verdieping"] == v]
            gang_nodes, gang_verbindingen, gang_meldingen = genereer_gangen(pix, v, gebouw, nodes_deze_verdieping, profielen)
            nodes.extend(gang_nodes)
            gang_verbindingen_per_verdieping.extend(gang_verbindingen)
            meldingen.extend(gang_meldingen)

    # trappenhallen met dezelfde naam op opeenvolgende verdiepingen verbinden
    verbindingen = list(gang_verbindingen_per_verdieping)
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
