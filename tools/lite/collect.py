"""Photos to train the small model with: research-grade iNaturalist finds of the plants and fungi on the app's list, posted before
2026, so that no photo of the test sets (all posted in 2026) can be among them. Writes species index, photo id and file type only.
Usage: python collect.py OUT.csv    (about an hour, one request per second)"""
import csv, json, os, random, sys, time, requests
HERE = os.path.dirname(os.path.abspath(__file__)); random.seed(4)
rows = [l.rstrip("\n").split("\t") for l in open(HERE + "/../../app/src/main/assets/nature/species.tsv", encoding="utf8") if l.strip()]
import struct, numpy as np
b = open(HERE + "/../../packs/species-full-2.emb", "rb").read(20); n = struct.unpack("<iii", b[4:16])[1]
prior = np.fromfile(HERE + "/../../packs/species-full-2.emb", "<f4", n, offset=16 + 4 * n)
ids = [(i, r[4], r[3] == "Pilz", bool(len(r) > 6 and r[6])) for i, r in enumerate(rows) if r[3] in ("Pflanze", "Pilz") and r[4]]; ids.sort(key=lambda x: -prior[x[0]])
byid = {t: i for i, t, *_ in ids}; jobs = []
def chunk(l, k): jobs.extend([x[1] for x in l[i:i + k]] for i in range(0, len(l), k))   # species of similar frequency share a request
chunk(ids[:12000], 10); chunk(ids[12000:24000], 22); chunk(ids[24000:], 45); chunk([x for x in ids if x[3]], 5); chunk([x for x in ids if x[2]][:4000], 8)
random.shuffle(jobs); print("requests", len(jobs), flush=True)
S = requests.Session(); S.headers["User-Agent"] = "rucksage-training/0.4 (research, low volume; github.com/rootofarch/rucksage)"; seen = set(); obs = 0
SKIP = int(sys.argv[2]) if len(sys.argv) > 2 else 0   # continue an interrupted run: number of requests already done
if SKIP: seen = {int(l.split(",")[1]) for l in open(sys.argv[1]).read().split("\n")[1:] if l.count(",") == 2}
f = open(sys.argv[1], "a" if SKIP else "w"); w = csv.writer(f)
if not SKIP: w.writerow(["species", "photo", "type"])
import threading; from concurrent.futures import ThreadPoolExecutor
lock = threading.Lock(); turn = [0.0]
def ask(j):
    for a in range(5):
        with lock: wait = max(0, turn[0] + 1.0 - time.time()); turn[0] = time.time() + wait    # never more than one request per second
        time.sleep(wait)
        try:
            r = S.get("https://api.inaturalist.org/v2/observations", timeout=60, params=dict(taxon_id=",".join(j), quality_grade="research", created_d2="2025-12-31", photo_license="cc0,cc-by,cc-by-nc,cc-by-sa,cc-by-nc-sa", order_by="random", per_page=200,
                fields="(taxon:(id:!t,ancestor_ids:!t),photos:(id:!t,url:!t,license_code:!t))"))
            if r.status_code == 200: return r.json()["results"]
        except (requests.RequestException, ValueError): pass
        time.sleep(5 * (a + 1))
    return []
with ThreadPoolExecutor(6) as ex:
    for k, res in enumerate(ex.map(ask, jobs[SKIP:]), SKIP):
        for o in res:
            t = o.get("taxon") or {}; s = next((byid[str(x)] for x in [t.get("id")] + list(t.get("ancestor_ids") or [])[::-1] if str(x) in byid), None)
            if s is None: continue
            obs += 1
            for p in (o.get("photos") or [])[:3]:
                if p.get("license_code") and p["id"] not in seen and "inaturalist-open-data" in p["url"]: seen.add(p["id"]); w.writerow([s, p["id"], p["url"].split("?")[0].rsplit(".", 1)[1]])
        if k % 50 == 0: f.flush(); print(k, "finds", obs, "photos", len(seen), flush=True)
f.close(); print("DONE", obs, len(seen))
