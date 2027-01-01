"""Collect iNaturalist test photos posted in 2026 (after TreeOfLife-200M was released).

Set A "random": research-grade plants / fungi, max one photo per species.
Set B "toxic":  plants / fungi that the app itself marks as dangerous, up to 5 per species.
"""
import json, os, re, time, random, concurrent.futures as cf, requests
random.seed(7)
API = "https://api.inaturalist.org/v1/observations"
S = requests.Session(); S.headers["User-Agent"] = "offline-id-benchmark/0.1 (research, low volume)"
BASE = dict(quality_grade="research", created_d1="2026-01-01", photo_license="cc0,cc-by,cc-by-nc,cc-by-sa,cc-by-nc-sa",
            hrank="species", geo="true")
def get(**kw):
    for a in range(5):
        r = S.get(API, params={**BASE, **kw}, timeout=60)
        if r.status_code == 200:
            time.sleep(1.1); return r.json()["results"]
        time.sleep(10 * (a + 1))
    return []
def rec(o, kind):
    t, p = o["taxon"], o["photos"][0]
    if not o.get("location"): return None
    lat, lon = map(float, o["location"].split(","))
    name = t["name"] if t["rank"] == "species" else " ".join(t["name"].split()[:2])
    return dict(id=o["id"], set=kind, truth=name, group=t.get("iconic_taxon_name"), lat=lat, lon=lon, user=o["user"]["login"],
                license=p.get("license_code"), attribution=p.get("attribution"), url=p["url"].replace("/square.", "/large."), n_photos=len(o["photos"]))
out, seen = [], set()
for g in ("Plantae", "Fungi"):
    have = set()
    for page in range(6):
        for o in get(iconic_taxa=g, order_by="random", per_page=100):
            r = rec(o, "random")
            if r and r["truth"] not in have and r["id"] not in seen and len(have) < 300:
                have.add(r["truth"]); seen.add(r["id"]); out.append(r)
    print(g, len(have), flush=True)
rows = [l.rstrip("\n").split("\t") for l in open(os.environ.get("RUCKSAGE_SRC","..")+"/app/src/main/assets/nature/species.tsv", encoding="utf8") if l.strip()]
tox = [r for r in rows if len(r) > 6 and r[3] in ("Pflanze", "Pilz") and re.search("deadly|poisonous", r[6]) and "when raw" not in r[6]]
random.shuffle(tox)
print("toxic candidates", len(tox), flush=True)
n = 0
for r in tox[:150]:
    k = 0
    for o in get(taxon_id=r[4], order_by="random", per_page=12):
        x = rec(o, "toxic")
        if x and x["id"] not in seen and k < 4:
            x["warning"] = r[6]; seen.add(x["id"]); out.append(x); k += 1; n += 1
print("toxic photos", n, flush=True)
os.makedirs("img", exist_ok=True)
def dl(r):
    f = f"img/{r['id']}.jpg"
    if not os.path.exists(f):
        try:
            b = S.get(r["url"], timeout=60)
            if b.status_code == 200: open(f, "wb").write(b.content)
        except Exception: pass
    return os.path.exists(f)
with cf.ThreadPoolExecutor(4) as ex: ok = list(ex.map(dl, out))
out = [r for r, k in zip(out, ok) if k]
json.dump(out, open("meta.json", "w"), indent=0)
print("saved", len(out), flush=True)
