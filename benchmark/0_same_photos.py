"""Downloads the photos listed in meta.json to img/, so the same set can be measured again."""
import json, os, time, urllib.request, concurrent.futures as cf
os.makedirs("img", exist_ok=True); meta = json.load(open("meta.json"))
def get(r):
    f = f"img/{r['id']}.jpg"
    if os.path.exists(f): return True
    for t in range(4):
        try:
            d = urllib.request.urlopen(urllib.request.Request(r["url"], headers={"User-Agent": "rucksage-benchmark/0.1"}), timeout=60).read()
            open(f, "wb").write(d); return True
        except Exception: time.sleep(3 * (t + 1))
    return False
with cf.ThreadPoolExecutor(8) as ex: ok = list(ex.map(get, meta))
keep = [r for r, o in zip(meta, ok) if o]
print(f"{len(keep)} of {len(meta)} photos")
if len(keep) < 0.97 * len(meta): raise SystemExit("too many photos are gone, the numbers would not be comparable")
json.dump(keep, open("meta.json", "w"), ensure_ascii=False, indent=0)
