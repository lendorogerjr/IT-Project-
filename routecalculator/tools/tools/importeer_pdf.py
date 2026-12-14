import json
import os
import re
import sys

try:
    import pymupdf
except ImportError:
    try:
        import fitz as pymupdf
    except ImportError:
        print(json.dumps({"fout": "PyMuPDF ontbreekt. Installeer met: pip3 install --user pymupdf"}))
        sys.exit(2)

LOKAAL = re.compile(r"^-?\d{1,4}[A-Za-z]{0,2}$")
TRAPPENHAL = re.compile(r"^([IVXL]+)-(-?\d+)$")
KORT_GETAL = re.compile(r"^\d{1,2}$")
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
    uit = []
    for s in pagina.get_texttrace():
        tekst = "".join(chr(c[0]) for c in s["chars"]).strip()
        if tekst:
            uit.append((tekst, pymupdf.Rect(s["bbox"]), s.get("layer") or ""))
    return uit


def waarde(alle, sleutel):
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

    kandidaten = [(t, k) for t, k, _ in alle if t.strip(" .:").lower() in ruimtewoorden and buiten_titel(k)]
    cijfers = [(t, k) for t, k, _ in alle if KORT_GETAL.match(t) and buiten_titel(k)]

    def _paar_afstand(kader_w, kader_g):
        h = max(kader_w.height, kader_g.height, 1)
        midden_w = pymupdf.Point((kader_w.x0 + kader_w.x1) / 2, (kader_w.y0 + kader_w.y1) / 2)
        midden_g = pymupdf.Point((kader_g.x0 + kader_g.x1) / 2, (kader_g.y0 + kader_g.y1) / 2)
        dx, dy = abs(midden_g.x - midden_w.x), abs(midden_g.y - midden_w.y)
        if dy <= h * 1.2 and dx <= 14 * h:
            return dx
        breedte = max(kader_w.width, kader_g.width, h)
        if dx <= breedte * 0.8 and dy <= h * 2.5:
            return 1000 + dy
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


def _gangdetectie_beschikbaar():
    try:
        import numpy
        import scipy.ndimage
        import skimage.morphology
        return True
    except ImportError:
        return False


def _vloermasker(pix, drempel=200, max_afmeting=2200):
    import numpy as np
    from scipy.ndimage import distance_transform_edt, label as nd_label
    from skimage.morphology import closing, disk, remove_small_objects
    from skimage.transform import resize

    arr = np.frombuffer(pix.samples, dtype=np.uint8).reshape(pix.height, pix.width, pix.n)
    grijs = arr[:, :, :3].mean(axis=2)
    factor = max(1.0, max(pix.width, pix.height) / max_afmeting)
    if factor > 1:
        grijs = resize(
            grijs,
            (max(1, round(pix.height / factor)), max(1, round(pix.width / factor))),
            order=1, preserve_range=True, anti_aliasing=True
        ).astype(np.uint8)
    inkt = grijs < drempel
    inkt_dicht = closing(inkt, disk(1))
    vloer = ~inkt_dicht
    vloer = remove_small_objects(vloer, max_size=80)

    structuur = np.array([[0, 1, 0], [1, 1, 1], [0, 1, 0]])
    labels, n = nd_label(vloer, structure=structuur)
    sizes = np.bincount(labels.ravel())
    sizes[0] = 0
    drempel_opp = max(80, int(0.0003 * vloer.size))
    groot = {i for i in range(1, n + 1) if sizes[i] >= drempel_opp}
    vloer = np.isin(labels, list(groot))
    vloer &= distance_transform_edt(vloer) > 1
    return vloer, (pix.width / vloer.shape[1], pix.height / vloer.shape[0]), inkt


def _dichtste_vloerpixel(vloer_mask, y, x, radius=16):
    import numpy as np

    hoogte, breedte = vloer_mask.shape
    yc, xc = int(round(y)), int(round(x))
    y0, y1 = max(0, yc - radius), min(hoogte, yc + radius + 1)
    x0, x1 = max(0, xc - radius), min(breedte, xc + radius + 1)
    kandidaten = vloer_mask[y0:y1, x0:x1]
    ys, xs = np.nonzero(kandidaten)
    if not len(ys):
        return None
    ys, xs = ys + y0, xs + x0
    i = np.argmin((ys - y) ** 2 + (xs - x) ** 2)
    return int(ys[i]), int(xs[i])


def _vrije_lijn(vloer_mask, start, eind):
    import numpy as np
    from skimage.draw import line

    y0, x0 = (int(round(v)) for v in start)
    y1, x1 = (int(round(v)) for v in eind)
    ys, xs = line(y0, x0, y1, x1)
    if not np.all(vloer_mask[ys, xs]):
        return False
    diagonaal = (ys[1:] != ys[:-1]) & (xs[1:] != xs[:-1])
    return bool(np.all(vloer_mask[ys[:-1][diagonaal], xs[1:][diagonaal]]) and
                np.all(vloer_mask[ys[1:][diagonaal], xs[:-1][diagonaal]]))


def _vrije_lijn_met_marges(vloer_mask, start, eind, startmarge=0, eindmarge=0):
    import numpy as np
    from skimage.draw import line

    y0, x0 = (int(round(v)) for v in start)
    y1, x1 = (int(round(v)) for v in eind)
    ys, xs = line(y0, x0, y1, x1)
    afstand_start = (ys - y0) ** 2 + (xs - x0) ** 2
    afstand_eind = (ys - y1) ** 2 + (xs - x1) ** 2
    geldig = (afstand_start > startmarge ** 2) & (afstand_eind > eindmarge ** 2)
    if not np.all(vloer_mask[ys[geldig], xs[geldig]]):
        return False
    diagonaal = (ys[1:] != ys[:-1]) & (xs[1:] != xs[:-1])
    stappen = np.flatnonzero(diagonaal) + 1
    stappen = stappen[
        (afstand_start[stappen - 1] > startmarge ** 2)
        & (afstand_start[stappen] > startmarge ** 2)
        & (afstand_eind[stappen - 1] > eindmarge ** 2)
        & (afstand_eind[stappen] > eindmarge ** 2)
    ]
    return bool(np.all(vloer_mask[ys[stappen - 1], xs[stappen]]) and
                np.all(vloer_mask[ys[stappen], xs[stappen - 1]]))


def _vrije_aansluiting(vloer_mask, start, eind, max_afstand=16, startmarge=5):
    import numpy as np
    from skimage.draw import line

    y0, x0 = (int(round(v)) for v in start)
    y1, x1 = (int(round(v)) for v in eind)
    if (y1 - y0) ** 2 + (x1 - x0) ** 2 > max_afstand ** 2:
        return False
    ys, xs = line(y0, x0, y1, x1)
    afstand2 = (ys - y0) ** 2 + (xs - x0) ** 2
    marge2 = startmarge ** 2
    geldig = afstand2 > marge2
    if not np.all(vloer_mask[ys[geldig], xs[geldig]]):
        return False
    stappen = np.flatnonzero((ys[1:] != ys[:-1]) & (xs[1:] != xs[:-1])) + 1
    stappen = stappen[(afstand2[stappen - 1] > marge2) & (afstand2[stappen] > marge2)]
    return bool(np.all(vloer_mask[ys[stappen - 1], xs[stappen]]) and
                np.all(vloer_mask[ys[stappen], xs[stappen - 1]]))


def _vereenvoudig_pad(pad, vloer_mask):
    if len(pad) < 3:
        return list(pad)
    punten = [pad[0]]
    i = 0
    while i < len(pad) - 1:
        laag, hoog = i + 1, len(pad) - 1
        j = laag
        while laag <= hoog:
            midden = (laag + hoog) // 2
            if _vrije_lijn(vloer_mask, pad[i], pad[midden]):
                j = midden
                laag = midden + 1
            else:
                hoog = midden - 1
        punten.append(pad[j])
        i = j
    return punten


def _skeletgraaf(vloer_mask, min_spoorlengte=22):
    import numpy as np
    from skimage.morphology import skeletonize
    from scipy.ndimage import label as nd_label, convolve

    skelet = skeletonize(vloer_mask)
    kernel = np.array([[1, 1, 1], [1, 0, 1], [1, 1, 1]])

    def graad(sk):
        return convolve(sk.astype(np.uint8), kernel, mode="constant") * sk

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


def _cluster_knopen(knoop_centroid, randen, vloer_mask, cluster_afstand=26):
    import numpy as np
    from scipy.spatial import cKDTree
    from scipy.ndimage import label as nd_label

    labs = list(knoop_centroid.keys())
    if not labs:
        return {}, set(), {}
    structuur = np.array([[0, 1, 0], [1, 1, 1], [0, 1, 0]])
    component_labels, _ = nd_label(vloer_mask, structure=structuur)
    component_per_lab = {}
    for lab in labs:
        y, x = knoop_centroid[lab]
        pixel = _dichtste_vloerpixel(vloer_mask, y, x, radius=2)
        component_per_lab[lab] = int(component_labels[pixel]) if pixel else 0
    pts = np.array([knoop_centroid[lab] for lab in labs])
    ouder = list(range(len(labs)))

    def vind(a):
        while ouder[a] != a:
            ouder[a] = ouder[ouder[a]]
            a = ouder[a]
        return a

    boom = cKDTree(pts)
    for a, b in boom.query_pairs(r=cluster_afstand):
        ca, cb = component_per_lab[labs[a]], component_per_lab[labs[b]]
        if ca == 0 or ca != cb:
            continue
        ra, rb = vind(a), vind(b)
        if ra != rb:
            ouder[ra] = rb

    idx = {lab: i for i, lab in enumerate(labs)}
    clusters = {}
    for i, lab in enumerate(labs):
        clusters.setdefault(vind(i), []).append(lab)
    lab_naar_cluster, cluster_centroid, cluster_component = {}, {}, {}
    for r, groep in clusters.items():
        ys = [knoop_centroid[l][0] for l in groep]
        xs = [knoop_centroid[l][1] for l in groep]
        cluster_centroid[r] = (sum(ys) / len(ys), sum(xs) / len(xs))
        cluster_component[r] = component_per_lab[groep[0]]
        for l in groep:
            lab_naar_cluster[l] = r
    randen_gec = set()
    for a, b, _ in randen:
        ca, cb = lab_naar_cluster[a], lab_naar_cluster[b]
        if ca != cb and cluster_component[ca] != 0 and cluster_component[ca] == cluster_component[cb]:
            randen_gec.add((min(ca, cb), max(ca, cb)))
    return cluster_centroid, randen_gec, cluster_component


def _pixelgraaf(vloer_mask, min_spoorlengte=10):
    import numpy as np
    from scipy.ndimage import label
    from skimage.morphology import skeletonize

    skelet = skeletonize(vloer_mask)
    punten = {(int(y), int(x)) for y, x in np.argwhere(skelet)}
    if not punten:
        return {}, []
    buren = {}
    for y, x in punten:
        buren_punt = []
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                if not (dx or dy):
                    continue
                q = (y + dy, x + dx)
                if q not in punten:
                    continue
                if dx and dy and not (vloer_mask[y + dy, x] or vloer_mask[y, x + dx]):
                    continue
                buren_punt.append(q)
        buren[(y, x)] = buren_punt

    knoop_mask = np.zeros_like(skelet)
    for (y, x), buren_punt in buren.items():
        if len(buren_punt) != 2:
            knoop_mask[y, x] = True
    knoop_labels, aantal = label(knoop_mask, structure=np.ones((3, 3)))
    if aantal == 0:
        y, x = min(punten)
        knoop_mask[y, x] = True
        knoop_labels[y, x] = 1
        aantal = 1

    knopen = {}
    knoop_pixels = {}
    ys, xs = np.nonzero(knoop_mask)
    for y, x in zip(ys, xs):
        knoop_pixels.setdefault(int(knoop_labels[y, x]), []).append((int(y), int(x)))
    for lab, pixels in knoop_pixels.items():
        ys = np.fromiter((p[0] for p in pixels), dtype=int)
        xs = np.fromiter((p[1] for p in pixels), dtype=int)
        midden_y, midden_x = ys.mean(), xs.mean()
        i = int(np.argmin((ys - midden_y) ** 2 + (xs - midden_x) ** 2))
        knopen[lab] = (int(ys[i]), int(xs[i]))

    bezocht = set()
    randen = []

    def stap(p, q):
        y, x = p
        ny, nx = q
        if y != ny and x != nx:
            tussen = [(y, nx), (ny, x)]
            geldig = [punt for punt in tussen if vloer_mask[punt]]
            if not geldig:
                return []
            return [geldig[0]]
        return []

    for (y, x), buren_punt in buren.items():
        bron = int(knoop_labels[y, x])
        if not bron:
            continue
        for eerste in buren_punt:
            if knoop_labels[eerste] == bron:
                continue
            segment = tuple(sorted(((y, x), eerste)))
            if segment in bezocht:
                continue
            pad = [knopen[bron]] + stap(knopen[bron], (y, x)) + [(y, x)]
            pad += stap((y, x), eerste) + [eerste]
            bezocht.add(segment)
            vorig, huidig = (y, x), eerste
            while True:
                doel = int(knoop_labels[huidig])
                if doel:
                    if doel != bron:
                        pad.extend(stap(huidig, knopen[doel]))
                        pad.append(knopen[doel])
                        randen.append((bron, doel, pad))
                    break
                volgende = [q for q in buren[huidig] if q != vorig]
                if len(volgende) != 1:
                    break
                nieuw = volgende[0]
                segment = tuple(sorted((huidig, nieuw)))
                if segment in bezocht:
                    break
                bezocht.add(segment)
                pad.extend(stap(huidig, nieuw))
                pad.append(nieuw)
                vorig, huidig = huidig, nieuw

    while True:
        graad = {}
        for a, b, _ in randen:
            graad[a] = graad.get(a, 0) + 1
            graad[b] = graad.get(b, 0) + 1
        randen_nieuw = [
            rand for rand in randen
            if not ((graad.get(rand[0], 0) == 1 or graad.get(rand[1], 0) == 1)
                    and len(rand[2]) < min_spoorlengte)
        ]
        if len(randen_nieuw) == len(randen):
            break
        randen = randen_nieuw

    if not randen:
        return {}, []
    gebruikt = {k for a, b, _ in randen for k in (a, b)}
    return {k: v for k, v in knopen.items() if k in gebruikt}, [
        rand for rand in randen if rand[0] in gebruikt and rand[1] in gebruikt
    ]


def genereer_gangen(pix, verdieping, gebouw, bestaande_nodes, profielen, uitvoer_schaal=1.0, bron_dpi=96):
    meldingen = []
    if not _gangdetectie_beschikbaar():
        return [], [], ["Automatische gangdetectie overgeslagen (installeer numpy, scipy en scikit-image om ze aan te zetten)."]
    try:
        import numpy as np
        from scipy.ndimage import binary_dilation, distance_transform_edt, find_objects, label as nd_label
        from skimage.morphology import closing
        from skimage.graph import MCP_Geometric

        bron_dpi = float(bron_dpi)
        if abs(bron_dpi - 96) > 0.5:
            from skimage.transform import resize

            samples = np.frombuffer(pix.samples, dtype=np.uint8).reshape(pix.height, pix.width, pix.n)
            if pix.n < 3:
                rgb = np.repeat(samples[:, :, :1], 3, axis=2)
            else:
                rgb = samples[:, :, :3]
            if pix.n in (2, 4):
                alpha = samples[:, :, -1:] / 255.0
                rgb = rgb * alpha + 255 * (1 - alpha)
            factor = 96 / bron_dpi
            width = max(1, round(pix.width * factor))
            height = max(1, round(pix.height * factor))
            normalized = resize(
                rgb, (height, width, 3), order=1, preserve_range=True, anti_aliasing=True
            ).clip(0, 255).astype(np.uint8)
            pix = pymupdf.Pixmap(pymupdf.csRGB, width, height, normalized.tobytes(), False)
            uitvoer_schaal *= bron_dpi / 96

        vloer_mask, (schaal_x, schaal_y), inkt = _vloermasker(pix)
        if not np.any(vloer_mask):
            return [], [], [f"Verdieping {verdieping}: geen bruikbaar vloeroppervlak gevonden, gangen blijven manueel."]

        kierbreedte = 41
        gesloten_inkt = (
            closing(inkt, np.ones((1, kierbreedte), dtype=bool))
            | closing(inkt, np.ones((kierbreedte, 1), dtype=bool))
        )
        buiten_labels, _ = nd_label(~gesloten_inkt)
        buiten_rand_labels = set(np.unique(np.concatenate((
            buiten_labels[0], buiten_labels[-1],
            buiten_labels[:, 0], buiten_labels[:, -1],
        )))) - {0}
        ruimte_vrij = vloer_mask & ~gesloten_inkt
        voorlopige_labels, _ = nd_label(ruimte_vrij)
        rand_labels = set(np.unique(np.concatenate((
            voorlopige_labels[0], voorlopige_labels[-1],
            voorlopige_labels[:, 0], voorlopige_labels[:, -1],
        )))) - {0}
        if rand_labels:
            ruimte_vrij &= ~np.isin(voorlopige_labels, list(rand_labels))
        ruimte_labels, _ = nd_label(ruimte_vrij)
        regio_grootte = np.bincount(ruimte_labels.ravel())

        def punt_van_node(node):
            return (
                node["y"] / (schaal_y * uitvoer_schaal),
                node["x"] / (schaal_x * uitvoer_schaal),
            )

        node_regio = {}
        relevante_types = {"EINDPUNT", "TRAP", "LIFT", "INGANG"}
        for node in bestaande_nodes:
            if node.get("type") not in relevante_types:
                continue
            punt = punt_van_node(node)
            dichtstbij = _dichtste_vloerpixel(ruimte_vrij, *punt, radius=30)
            if dichtstbij is None:
                continue
            regio = int(ruimte_labels[dichtstbij])
            if regio == 0:
                continue
            node_regio[node["id"]] = regio

        toegevoegd_inkt = gesloten_inkt & ~inkt
        deur_labels, _ = nd_label(toegevoegd_inkt, structure=np.ones((3, 3), dtype=bool))
        deur_groottes = np.bincount(deur_labels.ravel())
        deur_kaders = find_objects(deur_labels)
        deurkandidaten = []
        ingangskandidaten = []
        max_deuroppervlak = 8 * kierbreedte
        for deur_label, kader in enumerate(deur_kaders, start=1):
            if kader is None or deur_groottes[deur_label] < 3 or deur_groottes[deur_label] > max_deuroppervlak:
                continue
            if max(kader[0].stop - kader[0].start, kader[1].stop - kader[1].start) > 2 * kierbreedte:
                continue
            y0, y1 = max(0, kader[0].start - 1), min(deur_labels.shape[0], kader[0].stop + 1)
            x0, x1 = max(0, kader[1].start - 1), min(deur_labels.shape[1], kader[1].stop + 1)
            deurmasker = deur_labels[y0:y1, x0:x1] == deur_label
            ys, xs = np.nonzero(deurmasker)
            ys, xs = ys + y0, xs + x0
            omgeving = binary_dilation(deurmasker, structure=np.ones((3, 3), dtype=bool))
            regio_omgeving = ruimte_labels[y0:y1, x0:x1]
            buren = set(np.unique(regio_omgeving[omgeving])) - {0}
            midden = (float(np.mean(ys)), float(np.mean(xs)))
            if len(buren) == 2:
                if _dichtste_vloerpixel(vloer_mask, *midden, radius=16) is not None:
                    deurkandidaten.append((tuple(sorted(buren)), midden, None))
                continue
            if len(buren) != 1 or not buiten_rand_labels:
                continue
            buiten_omgeving = buiten_labels[y0:y1, x0:x1]
            buiten_deur = omgeving & np.isin(buiten_omgeving, list(buiten_rand_labels))
            buiten_ys, buiten_xs = np.nonzero(buiten_deur)
            if not len(buiten_ys):
                continue
            afstanden = (buiten_ys + y0 - midden[0]) ** 2 + (buiten_xs + x0 - midden[1]) ** 2
            buitenpunt = (float(buiten_ys[np.argmin(afstanden)] + y0), float(buiten_xs[np.argmin(afstanden)] + x0))
            if _vrije_lijn(~inkt, buitenpunt, midden):
                ingangskandidaten.append((next(iter(buren)), midden, buitenpunt))

        handmatige_deuren = [
            node for node in bestaande_nodes
            if node.get("type") == "DEUR" and not node.get("automatisch", False)
        ]
        niet_geplaatst = 0
        zoekradius = max(20, kierbreedte // 2)
        for deur in handmatige_deuren:
            midden = punt_van_node(deur)
            vloeranker = _dichtste_vloerpixel(vloer_mask, *midden, radius=2)
            if vloeranker is None or (vloeranker[0] - midden[0]) ** 2 + (vloeranker[1] - midden[1]) ** 2 > 4:
                niet_geplaatst += 1
                continue
            yc, xc = (int(round(v)) for v in midden)
            y0, y1 = max(0, yc - zoekradius), min(ruimte_labels.shape[0], yc + zoekradius + 1)
            x0, x1 = max(0, xc - zoekradius), min(ruimte_labels.shape[1], xc + zoekradius + 1)
            patch = ruimte_labels[y0:y1, x0:x1]
            nabijgelegen = []
            for regio in set(np.unique(patch)) - {0}:
                ys, xs = np.nonzero(patch == regio)
                afstand2 = (ys + y0 - midden[0]) ** 2 + (xs + x0 - midden[1]) ** 2
                nabijgelegen.append((float(np.min(afstand2)), int(regio)))
            nabijgelegen.sort()
            if len(nabijgelegen) < 2 or nabijgelegen[1][0] > zoekradius ** 2:
                niet_geplaatst += 1
                continue
            buren = tuple(sorted((nabijgelegen[0][1], nabijgelegen[1][1])))
            deurkandidaten = [
                kandidaat for kandidaat in deurkandidaten
                if kandidaat[2] is not None
                or kandidaat[0] != buren
                or (kandidaat[1][0] - midden[0]) ** 2 + (kandidaat[1][1] - midden[1]) ** 2 > 10 ** 2
            ]
            deurkandidaten.append((buren, midden, deur["id"]))

        if not deurkandidaten and not ingangskandidaten:
            return [], [], [
                f"Verdieping {verdieping}: geen betrouwbare deuropeningen gevonden. "
                "Controleer of de plan-afbeelding scherpe, doorlopende muren en herkenbare deuropeningen bevat."
            ]

        deur_ids_per_regio = {}
        for index, (buren, _, _) in enumerate(deurkandidaten):
            for regio in buren:
                deur_ids_per_regio.setdefault(regio, set()).add(index)
        for index, (regio, _, _) in enumerate(ingangskandidaten, start=len(deurkandidaten)):
            deur_ids_per_regio.setdefault(regio, set()).add(index)
        minimale_regio = max(80, int(0.00015 * ruimte_labels.size))
        ingangs_regios = {regio for regio, _, _ in ingangskandidaten}
        gang_regios = {
            regio for regio, deuren in deur_ids_per_regio.items()
            if len(deuren) >= 2 and (regio_grootte[regio] >= minimale_regio or regio in ingangs_regios)
        }
        gang_regios.update(
            node_regio[node["id"]]
            for node in bestaande_nodes
            if node.get("type") in {"TRAP", "LIFT", "INGANG"} and node["id"] in node_regio
        )
        eindpunt_regios = {
            node_regio[node["id"]]
            for node in bestaande_nodes
            if node.get("type") == "EINDPUNT" and node["id"] in node_regio
        }
        bruikbare_deuren = [
            (buren, midden, deur_id) for buren, midden, deur_id in deurkandidaten
            if any(regio in gang_regios for regio in buren)
            and all(regio in gang_regios or regio in eindpunt_regios for regio in buren)
        ]
        bruikbare_ingangen = [
            (regio, midden, buitenpunt) for regio, midden, buitenpunt in ingangskandidaten
            if regio in gang_regios or regio in eindpunt_regios
        ]
        if not bruikbare_deuren and not bruikbare_ingangen:
            return [], [], [
                f"Verdieping {verdieping}: deuropeningen gevonden, maar geen betrouwbare aansluiting op een gangruimte. "
                "Controleer of minstens één lokaal of gangruimte aan een herkende deur grenst."
            ]

        ruimte_maskers = {
            regio: (ruimte_labels == regio)
            for regio in set(gang_regios) | (eindpunt_regios - gang_regios)
        }
        gang_nodes = []
        verbindingen = []
        tellers = {}

        def maak_auto_node(y, x, type_node="ROUTE", prefix="gangpad", naam=None):
            tellers[prefix] = tellers.get(prefix, 0) + 1
            nid = f"{verdieping}_{prefix}{tellers[prefix]}"
            gang_nodes.append({
                "id": nid, "gebouw": gebouw, "type": type_node, "verdieping": verdieping,
                "x": round(x * schaal_x * uitvoer_schaal, 1),
                "y": round(y * schaal_y * uitvoer_schaal, 1),
                "naam": naam,
                "toegang": list(profielen), "gesloten": False, "automatisch": True,
            })
            return nid

        def voeg_pad_toe(van, naar, pad, masker):
            punten = _vereenvoudig_pad(pad, masker)
            vorig = van
            for y, x in punten[1:-1]:
                volgend = f"{gebouw}/{maak_auto_node(y, x)}"
                verbindingen.append({"van": vorig, "naar": volgend, "lengte": None})
                vorig = volgend
            verbindingen.append({"van": vorig, "naar": naar, "lengte": None})

        router_per_regio = {}
        for regio in gang_regios | (eindpunt_regios - gang_regios):
            masker = ruimte_maskers[regio]
            if regio in gang_regios:
                knopen, randen = _pixelgraaf(masker)
                if knopen:
                    id_van_knoop = {}
                    for sleutel, (y, x) in knopen.items():
                        id_van_knoop[sleutel] = maak_auto_node(y, x, prefix="gang")
                    for a, b, pad in randen:
                        voeg_pad_toe(
                            f"{gebouw}/{id_van_knoop[a]}",
                            f"{gebouw}/{id_van_knoop[b]}",
                            pad,
                            masker,
                        )
                    punten = list(knopen.values())
                    punt_ids = {punt: id_van_knoop[sleutel] for sleutel, punt in knopen.items()}
                else:
                    midden = tuple(int(v) for v in np.unravel_index(
                        np.argmax(distance_transform_edt(masker)), masker.shape
                    ))
                    punt_ids = {midden: maak_auto_node(*midden, prefix="gang")}
                    punten = [midden]
                router = MCP_Geometric(
                    np.where(masker, 1.0, np.inf).astype(np.float32),
                    fully_connected=False,
                )
                router.find_costs(punten)
                router_per_regio[regio] = (router, masker, punt_ids)
            elif (
                any(regio in buren for buren, _, _ in bruikbare_deuren)
                or any(regio == ingang_regio for ingang_regio, _, _ in bruikbare_ingangen)
            ):
                midden = tuple(int(v) for v in np.unravel_index(
                    np.argmax(distance_transform_edt(masker)), masker.shape
                ))
                router = MCP_Geometric(
                    np.where(masker, 1.0, np.inf).astype(np.float32),
                    fully_connected=False,
                )
                router.find_costs([midden])
                router_per_regio[regio] = (router, masker, {midden: None})

        def verbind_met_regio(van, bronpunt, regio, radius, anker=None, max_aansluiting=16, startmarge=5):
            router, masker, punt_ids = router_per_regio[regio]
            if anker is None:
                anker = _dichtste_vloerpixel(masker, *bronpunt, radius=radius)
            if anker is None or not _vrije_aansluiting(vloer_mask, bronpunt, anker, max_aansluiting, startmarge):
                return False
            toegang = f"{gebouw}/{maak_auto_node(*anker)}"
            verbindingen.append({"van": van, "naar": toegang, "lengte": None})
            try:
                pad = router.traceback(anker)
            except (ValueError, IndexError):
                verbindingen.pop()
                gang_nodes.pop()
                tellers["gangpad"] -= 1
                return False
            bron_id = punt_ids.get(tuple(pad[0]))
            if bron_id is None:
                bron_id = maak_auto_node(*pad[0], prefix="ruimte")
                punt_ids[tuple(pad[0])] = bron_id
            voeg_pad_toe(toegang, f"{gebouw}/{bron_id}", list(reversed(pad)), masker)
            return True

        verbonden_nodes = set()
        for node in bestaande_nodes:
            regio = node_regio.get(node["id"])
            if regio is None or regio not in router_per_regio:
                continue
            if regio not in gang_regios:
                continue
            bronpunt = punt_van_node(node)
            if verbind_met_regio(f"{gebouw}/{node['id']}", bronpunt, regio, 30, startmarge=8):
                verbonden_nodes.add(node["id"])

        bruikbare_deur_count = 0
        handmatige_deuren_verbonden = set()
        for buren, midden, bestaande_deur_id in bruikbare_deuren:
            ankers = {}
            for regio in buren:
                masker = ruimte_maskers[regio]
                anker = _dichtste_vloerpixel(masker, *midden, radius=20)
                if anker is None or not _vrije_aansluiting(vloer_mask, midden, anker):
                    break
                ankers[regio] = anker
            if len(ankers) != 2:
                continue
            node_count = len(gang_nodes)
            edge_count = len(verbindingen)
            teller_snapshot = tellers.copy()
            verbonden_snapshot = verbonden_nodes.copy()
            deur_id = bestaande_deur_id or maak_auto_node(*midden, type_node="DEUR", prefix="deur")
            for regio, anker in ankers.items():
                if regio not in router_per_regio:
                    break
                if regio not in gang_regios:
                    ruimte_nodes = [
                        node for node in bestaande_nodes
                        if node["id"] in node_regio
                        and node_regio[node["id"]] == regio
                        and node.get("type") in relevante_types
                    ]
                    niet_zichtbaar = []
                    for node in ruimte_nodes:
                        if _vrije_lijn_met_marges(vloer_mask, punt_van_node(node), midden, 8, 5):
                            verbindingen.append({
                                "van": f"{gebouw}/{node['id']}",
                                "naar": f"{gebouw}/{deur_id}",
                                "lengte": None,
                            })
                            verbonden_nodes.add(node["id"])
                        else:
                            niet_zichtbaar.append(node)
                    if not niet_zichtbaar:
                        continue
                    for node in niet_zichtbaar:
                        if not verbind_met_regio(
                            f"{gebouw}/{node['id']}", punt_van_node(node), regio, 30, startmarge=8
                        ):
                            break
                        verbonden_nodes.add(node["id"])
                    else:
                        if not verbind_met_regio(
                            f"{gebouw}/{deur_id}", midden, regio, 20, anker, 20
                        ):
                            break
                        continue
                    break
                if not verbind_met_regio(f"{gebouw}/{deur_id}", midden, regio, 20, ankers[regio], 20):
                    break
            else:
                bruikbare_deur_count += 1
                if bestaande_deur_id is not None:
                    handmatige_deuren_verbonden.add(bestaande_deur_id)
                continue
            del gang_nodes[node_count:]
            del verbindingen[edge_count:]
            tellers.clear()
            tellers.update(teller_snapshot)
            verbonden_nodes.clear()
            verbonden_nodes.update(verbonden_snapshot)

        bruikbare_ingang_count = 0
        for regio, midden, buitenpunt in bruikbare_ingangen:
            if regio not in router_per_regio or not _vrije_lijn(~inkt, buitenpunt, midden):
                continue
            node_count = len(gang_nodes)
            edge_count = len(verbindingen)
            teller_snapshot = tellers.copy()
            deur_id = maak_auto_node(*midden, type_node="DEUR", prefix="deur")
            ingang_id = maak_auto_node(*buitenpunt, type_node="INGANG", prefix="ingang", naam="Ingang")
            verbindingen.append({
                "van": f"{gebouw}/{ingang_id}",
                "naar": f"{gebouw}/{deur_id}",
                "lengte": None,
            })
            if verbind_met_regio(f"{gebouw}/{deur_id}", midden, regio, 20, max_aansluiting=20):
                bruikbare_ingang_count += 1
                continue
            del gang_nodes[node_count:]
            del verbindingen[edge_count:]
            tellers.clear()
            tellers.update(teller_snapshot)

        niet_gekoppeld = [
            node["id"] for node in bestaande_nodes
            if node.get("type") in relevante_types and node["id"] not in verbonden_nodes
        ]
        if niet_gekoppeld:
            meldingen.append(
                f"Verdieping {verdieping}: {len(niet_gekoppeld)} lokaal/lokalen of trap/trappen hebben geen veilige gangverbinding."
            )
        eindpunten = [
            node for node in bestaande_nodes
            if node.get("type") == "EINDPUNT"
        ]
        verbonden_eindpunten = sum(node["id"] in verbonden_nodes for node in eindpunten)
        if eindpunten and not verbonden_eindpunten:
            meldingen.append(
                f"Verdieping {verdieping}: 0 van de {len(eindpunten)} lokalen heeft een veilige aansluiting; "
                "het automatisch gegenereerde gangennet wordt daarom niet overgenomen."
            )
            return [], [], meldingen
        if niet_geplaatst:
            meldingen.append(
                f"Verdieping {verdieping}: {niet_geplaatst} handmatige DEUR-node(s) liggen niet tussen twee herkende ruimtes."
            )
        niet_verbonden_deuren = [
            deur["id"] for deur in handmatige_deuren
            if deur["id"] not in handmatige_deuren_verbonden
        ]
        if niet_verbonden_deuren:
            meldingen.append(
                f"Verdieping {verdieping}: {len(niet_verbonden_deuren)} handmatige DEUR-node(s) konden niet veilig op beide ruimtes worden aangesloten."
            )
        if bruikbare_deur_count == 0 and bruikbare_ingang_count == 0:
            return [], [], meldingen + [
                f"Verdieping {verdieping}: de gevonden deuren konden niet veilig met de binnenruimte worden verbonden."
            ]
        meldingen.append(
            f"Verdieping {verdieping}: {bruikbare_deur_count} interne deur(en), {bruikbare_ingang_count} ingang(en) en "
            f"{len(gang_regios)} gangruimte(s) automatisch verbonden; "
            f"{verbonden_eindpunten}/{len(eindpunten)} lokalen veilig aangesloten."
        )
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
        gang_pix = p.get_pixmap(dpi=96) if inst.get("gangen", True) else None
        naam = f"plannen/{gebouw}_v{v}.png"
        pix.save(os.path.join(uitmap, naam))
        schaal = schaalgetal(waarde(alle, "schaal"))
        mpp = schaal * 0.0254 / dpi if schaal else 0.05
        plannen.append({
            "gebouw": gebouw, "verdieping": v, "afbeelding": naam, "breedte": pix.width, "hoogte": pix.height,
            "metersPerPixel": mpp, "schaalIngesteld": schaal is not None, "dpi": dpi,
        })
        if schaal is None:
            meldingen.append(f"Verdieping {v}: geen schaal gevonden, stel ze in de editor in.")
        rot = p.rotation_matrix

        def px(punt):
            q = punt * rot
            return round(q.x * zoom, 1), round(q.y * zoom, 1)

        teller = {}
        lokale_teller = 0
        for tekst, punt in lokalen:
            if met_vleugel:
                tekst = f"{blok_van(punt, blokken)}.{tekst}"
            teller[tekst] = teller.get(tekst, 0) + 1
            x, y = px(punt)
            lokale_teller += 1
            nodes.append({
                "id": f"{v}_lok{lokale_teller}",
                "gebouw": gebouw, "type": "EINDPUNT", "verdieping": v, "x": x, "y": y,
                "naam": tekst if teller[tekst] == 1 else f"{tekst} ({teller[tekst]})",
                "toegang": profielen, "gesloten": False,
            })
        for tekst, punt in benoemd:
            teller[tekst] = teller.get(tekst, 0) + 1
            x, y = px(punt)
            lokale_teller += 1
            nodes.append({
                "id": f"{v}_lok{lokale_teller}",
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
            gang_nodes, gang_verbindingen, gang_meldingen = genereer_gangen(
                gang_pix, v, gebouw, nodes_deze_verdieping, profielen, dpi / 96.0
            )
            nodes.extend(gang_nodes)
            gang_verbindingen_per_verdieping.extend(gang_verbindingen)
            meldingen.extend(gang_meldingen)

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


def herbouw_kaart(kaart_bestand):
    with open(kaart_bestand, encoding="utf-8") as f:
        kaart = json.load(f)
    if kaart.get("formaat") != "routecalculator-kaart":
        raise ValueError("Dit is geen Routecalculator-kaart.")

    nodes = kaart.get("nodes", [])
    handmatige_deuren = [
        node for node in nodes
        if node.get("type") == "DEUR" and not node.get("automatisch", False)
    ]

    automatische_nodes = [
        node for node in nodes
        if node.get("automatisch", False) and node.get("type") in {"ROUTE", "DEUR", "INGANG"}
    ]
    automatische_node_sleutels = {
        (node.get("gebouw", ""), node["id"]) for node in automatische_nodes
    }
    deur_sleutels = {
        f"{node.get('gebouw', '')}/{node['id']}" for node in handmatige_deuren
    }
    meldingen = []
    gegenereerde_nodes = []
    gegenereerde_verbindingen = []
    profielen = kaart.get("profielen", ["leerling", "leerkracht", "rolstoel"])
    mapmap = os.path.dirname(os.path.abspath(kaart_bestand))
    verbonden_deuren = set()
    herbouwde_vloeren = set()

    for plan in kaart.get("plannen", []):
        afbeelding = plan.get("afbeelding")
        if not afbeelding:
            meldingen.append(f"Verdieping {plan.get('verdieping')}: geen plan-afbeelding opgegeven, overgeslagen.")
            continue
        afbeelding_pad = afbeelding if os.path.isabs(afbeelding) else os.path.join(mapmap, afbeelding)
        if not os.path.isfile(afbeelding_pad):
            raise FileNotFoundError(f"Plan-afbeelding niet gevonden: {afbeelding_pad}")
        pix = pymupdf.Pixmap(afbeelding_pad)
        gebouw = plan.get("gebouw", "")
        verdieping = int(plan["verdieping"])
        vloer_sleutel = (gebouw, verdieping)
        nodes_op_verdieping = [
            node for node in nodes
            if node.get("gebouw", "") == gebouw
            and int(node.get("verdieping", 0)) == verdieping
            and (node.get("gebouw", ""), node["id"]) not in automatische_node_sleutels
            and node.get("type") in {"EINDPUNT", "TRAP", "LIFT", "INGANG", "DEUR"}
        ]
        gang_nodes, gang_verbindingen, gang_meldingen = genereer_gangen(
            pix, verdieping, gebouw, nodes_op_verdieping, profielen, bron_dpi=plan.get("dpi", 150)
        )
        meldingen.extend(gang_meldingen)
        if not gang_verbindingen:
            meldingen.append(
                f"Verdieping {verdieping}: geen veilig vervangend gangennet gevonden; het bestaande netwerk is behouden."
            )
            continue
        herbouwde_vloeren.add(vloer_sleutel)
        gegenereerde_nodes.extend(gang_nodes)
        gegenereerde_verbindingen.extend(gang_verbindingen)
        for edge in gang_verbindingen:
            for endpoint in (edge.get("van"), edge.get("naar")):
                if endpoint in deur_sleutels:
                    verbonden_deuren.add(endpoint)

    if not herbouwde_vloeren:
        uitleg = "\n".join(meldingen)
        raise ValueError(
            "Geen enkele verdieping kon veilig met automatisch gedetecteerde deuren of ingangen worden herbouwd. "
            "De kaart is niet gewijzigd; controleer de plan-afbeeldingen."
            + (f"\n\n{uitleg}" if uitleg else "")
        )

    niet_verbonden = [
        node["id"] for node in handmatige_deuren
        if node["id"] not in verbonden_deuren
        and f"{node.get('gebouw', '')}/{node['id']}" not in verbonden_deuren
    ]
    if niet_verbonden:
        meldingen.append(
            f"{len(niet_verbonden)} van de {len(handmatige_deuren)} handmatige DEUR-nodes konden niet veilig worden aangesloten."
        )

    te_verwijderen_sleutels = {
        f"{node.get('gebouw', '')}/{node['id']}"
        for node in nodes
        if (
            (node.get("gebouw", ""), int(node.get("verdieping", 0))) in herbouwde_vloeren
            and (
                node.get("automatisch", False) and node.get("type") in {"ROUTE", "DEUR", "INGANG"}
                or node.get("type") == "DEUR" and not node.get("automatisch", False)
            )
        )
    }
    kaart["nodes"] = [
        node for node in nodes
        if not (
            (node.get("gebouw", ""), int(node.get("verdieping", 0))) in herbouwde_vloeren
            and node.get("automatisch", False) and node.get("type") in {"ROUTE", "DEUR", "INGANG"}
        )
    ] + gegenereerde_nodes
    kaart["verbindingen"] = [
        edge for edge in kaart.get("verbindingen", [])
        if edge.get("van") not in te_verwijderen_sleutels
        and edge.get("naar") not in te_verwijderen_sleutels
    ] + gegenereerde_verbindingen
    basis, extensie = os.path.splitext(os.path.abspath(kaart_bestand))
    doel = f"{basis}-herbouwd{extensie or '.json'}"
    teller = 2
    while os.path.exists(doel):
        doel = f"{basis}-herbouwd-{teller}{extensie or '.json'}"
        teller += 1
    with open(doel, "w", encoding="utf-8") as f:
        json.dump(kaart, f, ensure_ascii=False, indent=1)
    return {
        "kaart": doel,
        "verbondenDeuren": sum(node.get("type") == "DEUR" for node in gegenereerde_nodes) + sum(
            1 for node in handmatige_deuren
            if node["id"] in verbonden_deuren or f"{node.get('gebouw', '')}/{node['id']}" in verbonden_deuren
        ),
        "verbondenIngangen": sum(node.get("type") == "INGANG" for node in gegenereerde_nodes),
        "meldingen": meldingen,
    }


if __name__ == "__main__":
    try:
        if len(sys.argv) >= 3 and sys.argv[1] == "info":
            uit = info(sys.argv[2])
        elif len(sys.argv) >= 5 and sys.argv[1] == "maak":
            with open(sys.argv[4], encoding="utf-8") as f:
                uit = maak(sys.argv[2], sys.argv[3], json.load(f))
        elif len(sys.argv) >= 3 and sys.argv[1] == "herbouw":
            uit = herbouw_kaart(sys.argv[2])
        else:
            print("Gebruik: python3 importeer_pdf.py info PLAN.pdf | python3 importeer_pdf.py maak PLAN.pdf UITMAP INSTELLINGEN.json | python3 importeer_pdf.py herbouw KAART.json")
            sys.exit(1)
    except Exception as e:
        print(json.dumps({"fout": f"{type(e).__name__}: {e}"}, ensure_ascii=False))
        sys.exit(1)
    print(json.dumps(uit, ensure_ascii=False))
