"""The app's identification, replayed in Python: centre crop, 224 px, BioCLIP 2 (int8), species list, bonus for the country of the photo."""
import json, os, struct, urllib.request
import numpy as np
from PIL import Image, ImageOps

HERE = os.path.dirname(os.path.abspath(__file__)); ASSETS = os.path.join(os.environ.get("RUCKSAGE_SRC", os.path.join(HERE, "../..")), "app/src/main/assets/")
MODEL_URL = "https://huggingface.co/chichama/bioclip-2-onnx-int8/resolve/aedd6fb54160bdca757abb027993744604f55323/bioclip2-image-int8.onnx"
MEAN = np.array([.48145466, .4578275, .40821073], "f4"); SD = np.array([.26862954, .26130258, .27577711], "f4")

# ---- species list (species.emb, species.tsv), species per country (range.bin), country borders (regions.json)
_b = open(ASSETS + "nature/species.emb", "rb").read(); _, N, D = struct.unpack("<iii", _b[4:16])
_scale = np.frombuffer(_b, "<f4", N, 16); PRIOR = np.frombuffer(_b, "<f4", N, 16 + 4 * N)
TEXT = np.frombuffer(_b, "i1", N * D, 16 + 8 * N).reshape(N, D).astype("f4") * _scale[:, None]
ROWS = [l.rstrip("\n").split("\t") for l in open(ASSETS + "nature/species.tsv", encoding="utf8") if l.strip()]
NAMES = [r[0] for r in ROWS]; INDEX = {n: i for i, n in enumerate(NAMES)}
WARNING = [r[6] if len(r) > 6 else "" for r in ROWS]
# as in Species.severity (SpeciesTable.kt): 0 none, 1 harmful, 2 deadly
DEADLY = ("deadly", "extremely poisonous", "highly poisonous", "life-threaten", "kidney")
SEVERITY = np.array([0 if not w else 2 if any(d in w.lower() for d in DEADLY) else 1 for w in WARNING])
# sharpness, weight of common species, bonus for the country and for the rest of the continent (SpeciesTable.kt, Atlas.kt).
# 0.3 was fitted on the "tune" half, see calibrate.py
WEIGHTS = {"0.2": (100, .5, 3, 1.5), "0.3": (90, .4, 3.5, .5)}[os.environ.get("RUCKSAGE_VERSION", "0.3")]
REGIONS = json.load(open(ASSETS + "maps/regions.json"))

def _ranges():
    b = open(ASSETS + "nature/range.bin", "rb").read(); p = 8; out = {}
    for _ in range(struct.unpack("<hH", b[4:8])[1]):
        n = b[p]; k = b[p + 1:p + 1 + n].decode(); p += 1 + n; c = struct.unpack("<i", b[p:p + 4])[0]; p += 4
        a = np.frombuffer(b, "u1", 3 * c, p).reshape(c, 3).astype(int); p += 3 * c; out[k] = a[:, 0] | a[:, 1] << 8 | a[:, 2] << 16
    return out
RANGES = _ranges(); _bonus = {}

def _inside(q, x, y):
    s = False; k = len(q) // 2; j = k - 1
    for i in range(k):
        xi, yi, xj, yj = q[2 * i], q[2 * i + 1], q[2 * j], q[2 * j + 1]
        if (yi > y) != (yj > y) and x < (xj - xi) * (y - yi) / (yj - yi) + xi: s = not s
        j = i
    return s

def region(lat, lon): return next((r for r in REGIONS if sum(_inside(p, lon, lat) for p in r["polygons"]) % 2), None)

def bonus(r):
    """For species known from the country, and less for the rest of the continent"""
    if r is None: return 0
    if r["id"] not in _bonus:
        z = np.zeros(N, "f4")
        for q in REGIONS:
            if q["continent"] == r["continent"] and q["id"] != r["id"] and q["id"] in RANGES: z[RANGES[q["id"]]] = WEIGHTS[3]
        if r["id"] in RANGES: z[RANGES[r["id"]]] = WEIGHTS[2]
        _bonus[r["id"]] = z
    return _bonus[r["id"]]

def model(path="model.onnx"):
    import onnxruntime as ort   # only needed for photos, not for the scoring
    if not os.path.exists(path): print("downloading the model (307 MB)"); urllib.request.urlretrieve(MODEL_URL, path + ".part"); os.rename(path + ".part", path)
    return ort.InferenceSession(path)

def crop(im, size=224):
    q = min(im.size); x = (im.width - q) // 2; y = (im.height - q) // 2
    return im.crop((x, y, x + q, y + q)).resize((size, size), Image.BOX if q >= size else Image.BILINEAR)

def embed(session, im):
    """Unit vector of a photo; the app scales photos to at most 896 px first"""
    im = ImageOps.exif_transpose(im).convert("RGB"); im.thumbnail((896, 896))
    f = session.run(None, {session.get_inputs()[0].name: ((np.asarray(crop(im), "f4") / 255 - MEAN) / SD).transpose(2, 0, 1)[None]})[0].reshape(-1)
    return f / np.linalg.norm(f)

def rank(v, lat, lon, k=20):
    """The k most likely species (indices) with their probabilities, and the similarity of the best one"""
    sim = TEXT @ v; l = WEIGHTS[0] * sim + WEIGHTS[1] * PRIOR + bonus(region(lat, lon)); p = np.exp(l - l.max()); p /= p.sum()
    t = np.argpartition(-l, k)[:k]; t = t[np.argsort(-l[t])]; return t, p[t], float(sim.max())

def warning(t, p):
    """Level of the danger card: 0 none, 1 harmful, 2 deadly"""
    return max([int(SEVERITY[a]) for i, (a, q) in enumerate(zip(t, p)) if SEVERITY[a] and (i == 0 or q >= (.002 if SEVERITY[a] == 2 else .01))] or [0])
