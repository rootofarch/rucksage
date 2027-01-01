"""Builds photos.pack + photos.tsv: one small example photo per species, only CC0, public domain, CC BY and CC BY-SA.
Input: taxa.jsonl (taxon photos with licence and credit from the iNaturalist API). Usage: python3 photos.py <input dir> [max MB]"""
import re, json, sys, os, io, struct, collections, time, urllib.request, concurrent.futures as cf
import numpy as np
from PIL import Image, ImageOps
D = sys.argv[1]; MAXB = float(sys.argv[2] if len(sys.argv) > 2 else 45) * 1e6
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../../app/src/main/assets/nature/")
FREE = {"cc0", "pd", "cc-by", "cc-by-sa"}; C = f"{D}/photo-cache"; os.makedirs(C, exist_ok=True)
rows = [l.rstrip("\n").split("\t") for l in open(A + "species.tsv", encoding="utf-8")]; pos = {r[4]: i for i, r in enumerate(rows)}
b = open(A + "species.emb", "rb"); n = struct.unpack("<i", b.read(16)[8:12])[0]; b.read(4 * n); prior = np.frombuffer(b.read(4 * n), "<f4")
look = {int(x) for l in open(A + "similar.tsv") for x in l.replace("\t", ",").strip().split(",")}
taxa = {}
for l in open(f"{D}/taxa.jsonl"):
    x = json.loads(l); p = next((p for p in x["ph"] if p["lic"] in FREE and p["url"]), None)
    if p and str(x["id"]) in pos: taxa[pos[str(x["id"])]] = p
def rank(i):
    r = rows[i]; s = float(prior[i])
    if i in look or r[8:9] == ["e"]: s += 20
    if len(r) > 5 and r[5]: s += 3
    if r[3] == "Pilz": s += 3
    return -s
def get(i):
    p = taxa[i]; f = f"{C}/{p['id']}.webp"
    if not os.path.exists(f):
        for t in range(4):
            try:
                raw = urllib.request.urlopen(urllib.request.Request(p["url"], headers={"User-Agent": "rucksage-build/0.1"}), timeout=40).read()
                im = ImageOps.exif_transpose(Image.open(io.BytesIO(raw))).convert("RGB"); im.thumbnail((288, 288), Image.LANCZOS)
                im.save(f, "WEBP", quality=48, method=6); break
            except Exception as e: err = e; time.sleep(3)
        else: return i, None
    return i, open(f, "rb").read()
order = sorted(taxa, key=rank); off = 0; idx = []; grp = collections.Counter()
with open(A + "photos.pack", "wb") as out, cf.ThreadPoolExecutor(12) as ex:
    for k in range(0, len(order), 240):
        for i, d in ex.map(get, order[k:k + 240]):
            if not d or off + len(d) > MAXB: continue
            out.write(d); p = taxa[i]; 
            who = re.sub(r"^\(c\)\s*", "", " ".join((p["att"] or "").split())).split(", ")[0] or "iNaturalist"
            credit = {"cc0": f"{who} (CC0)", "pd": f"{who} (public domain)"}.get(p["lic"], f"© {who} (CC {p['lic'][3:].upper()} 4.0)")
            idx.append((i, off, len(d), credit)); off += len(d); grp[rows[i][3]] += 1
        if off > MAXB * .999: break
with open(A + "photos.tsv", "w", encoding="utf-8") as f:
    for r in sorted(idx): f.write("\t".join(map(str, r)) + "\n")
print(len(idx), "photos", off / 1e6, "MB", dict(grp), "of", len(taxa), "with a free licence")
