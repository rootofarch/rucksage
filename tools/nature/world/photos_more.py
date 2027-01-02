"""Second pack of example photos, for species that photos-1.pack does not have: packs/photos-more-1.pack.
Only CC0, public domain, CC BY and CC BY-SA. Usage: python3 photos_more.py <work dir> [max MB]
Format: "RKPH", length of the index (int32), index (gzip: species, offset, length, credit), WebP images."""
import concurrent.futures as cf, gzip, io, json, os, re, struct, sys, time
import numpy as np, requests
from PIL import Image, ImageOps
R = os.path.dirname(os.path.abspath(__file__)) + "/../../../"; A = R + "app/src/main/assets/nature/"; D = sys.argv[1]; MAXB = float(sys.argv[2] if len(sys.argv) > 2 else 95) * 1e6; C = D + "/more-cache"; os.makedirs(C, exist_ok=True)
FREE = {"cc0", "pd", "cc-by", "cc-by-sa"}; S = requests.Session(); S.headers["User-Agent"] = "rucksage-build/0.4 (github.com/rootofarch/rucksage)"
rows = [l.rstrip("\n").split("\t") for l in open(A + "species.tsv", encoding="utf-8")]; b = open(R + "packs/species-full-2.emb", "rb"); v, n, d = struct.unpack("<iii", b.read(16)[4:]); b.seek(16 + (16 + 4 * n if v == 2 else 0) + 4 * n); prior = np.frombuffer(b.read(4 * n), "<f4")
f = open(R + "packs/photos-1.pack", "rb"); k = struct.unpack("<4si", f.read(8))[1]; have = {int(l.split("\t")[0]) for l in gzip.decompress(f.read(k)).decode().splitlines()}
order = sorted((i for i in range(n) if i not in have and rows[i][4] not in ("", "0")), key=lambda i: -(prior[i] + 4 * (rows[i][3] in ("Pilz", "Pflanze")) + 4 * bool("".join(rows[i][5:6])))); store = D + "/more.jsonl"
done = {json.loads(l)["i"]: json.loads(l) for l in open(store)} if os.path.exists(store) else {}; pos = {rows[i][4]: i for i in order}; todo = [i for i in order[:34000] if i not in done]
with open(store, "a") as out:
    for k in range(0, len(todo), 30):
        ids = todo[k:k + 30]; t = time.time(); res = []
        for a in range(5):
            try:
                r = S.get("https://api.inaturalist.org/v1/taxa/" + ",".join(rows[i][4] for i in ids), timeout=60)
                if r.ok: res = r.json()["results"]; break
            except (requests.RequestException, ValueError): pass
            time.sleep(10 * (a + 1))
        for x in res:
            i = pos.get(str(x["id"])); p = next((p["photo"] for p in x.get("taxon_photos") or [] if p["photo"].get("license_code") in FREE), None)
            if i is not None: done[i] = dict(i=i, p=p and dict(id=p["id"], lic=p["license_code"], url=p["medium_url"], att=p["attribution"])); out.write(json.dumps(done[i], ensure_ascii=False) + "\n")
        if k % 3000 == 0: print(k, "of", len(todo), sum(bool(x["p"]) for x in done.values()), flush=True); out.flush()
        time.sleep(max(0, 1.0 - (time.time() - t)))
# fungi whose species page has no free photo: the best-voted free photo of a confirmed find
fung = [i for i in order if rows[i][3] == "Pilz" and not done.get(i, {}).get("p") and not done.get(i, {}).get("o")]
import threading; lock = threading.Lock(); turn = [0.0]
def find(i):
    with lock: wait = max(0, turn[0] + 1.0 - time.time()); turn[0] = time.time() + wait    # one request per second
    time.sleep(wait)
    try:
        r = S.get("https://api.inaturalist.org/v1/observations", timeout=60, params=dict(taxon_id=rows[i][4], photo_license="cc0,cc-by,cc-by-sa", quality_grade="research", order_by="votes", per_page=3)); r.raise_for_status()
        p = next((p for o in r.json()["results"] for p in o["photos"] if p.get("license_code") in FREE), None); return dict(i=i, o=1, p=p and dict(id=p["id"], lic=p["license_code"], url=p["url"].replace("/square.", "/medium."), att=p["attribution"]))
    except (requests.RequestException, ValueError): time.sleep(10)
with open(store, "a") as out, cf.ThreadPoolExecutor(4) as ex:
    for k, x in enumerate(ex.map(find, fung)):
        if x: done[x["i"]] = x; out.write(json.dumps(x, ensure_ascii=False) + "\n")
        if k % 200 == 0: print("fungi", k, "of", len(fung), sum(bool(x["p"]) for x in done.values() if x.get("o")), flush=True); out.flush()
def get(i):
    p = done[i]["p"]; c = f"{C}/{p['id']}.webp"
    if not os.path.exists(c):
        for a in range(4):
            try: im = ImageOps.exif_transpose(Image.open(io.BytesIO(S.get(p["url"], timeout=40).content))).convert("RGB"); im.thumbnail((240, 240), Image.LANCZOS); im.save(c, "WEBP", quality=42, method=6); break
            except Exception: time.sleep(2)
        else: return i, None
    return i, open(c, "rb").read()
def credit(p):
    who = re.sub(r"^\(c\)\s*", "", " ".join((p["att"] or "").split())).split(", ")[0] or "iNaturalist"
    return {"cc0": f"{who} (CC0)", "pd": f"{who} (public domain)"}.get(p["lic"], f"© {who} (CC {p['lic'][3:].upper()} 4.0)").replace("\t", " ")
good = sorted((i for i in order if done.get(i, {}).get("p")), key=lambda i: rows[i][3] != "Pilz"); data = []; idx = []; off = 0
with cf.ThreadPoolExecutor(12) as ex:
    for k in range(0, len(good), 480):
        for i, x in ex.map(get, good[k:k + 480]):
            if x and off + len(x) < MAXB: idx.append((i, off, len(x), credit(done[i]["p"]))); data.append(x); off += len(x)
        if off > MAXB * .998: break
z = gzip.compress("".join("\t".join(map(str, r)) + "\n" for r in sorted(idx)).encode(), 9, mtime=0)
with open(R + "packs/photos-more-1.pack", "wb") as o: o.write(b"RKPH" + struct.pack("<i", len(z)) + z + b"".join(data))
import collections; print(len(idx), "photos", round(off / 1e6, 1), "MB", collections.Counter(rows[r[0]][3] for r in idx), "of", len(good), "with a free licence")
