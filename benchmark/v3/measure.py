#!/usr/bin/env python3
"""Measures the app's identification on the fixed v3 set. One command:

    pip install numpy onnxruntime pillow
    python measure.py --fresh

It downloads the model (307 MB) and the photos (about 1 GB) once, and writes results.csv (one line per photo) and
summary.json. Takes one to two hours on a laptop; start it again without --fresh to continue where it stopped. Photos that
were deleted from iNaturalist since then are skipped and counted.

Without --fresh it starts from vectors.npz, what the model saw in every photo. That takes a minute and is enough to check
the scoring, or to try other rules and species lists. --lite measures the small model instead.
The tables and the small model come from: python ../../tools/packs.py fetch"""
import concurrent.futures as cf, csv, io, json, os, sys, time, urllib.request
import numpy as np
from PIL import Image, ImageOps
import identify as app
import score

FINDS = list(csv.DictReader(open(os.path.join(app.HERE, "finds.csv"), encoding="utf8"))); PHOTOS = os.environ.get("PHOTOS", "photos")

def photo(r):
    path = f"{PHOTOS}/{r['id']}.jpg"
    if not os.path.exists(path):
        for a in range(4):
            try:
                d = urllib.request.urlopen(urllib.request.Request(r["photo"], headers={"User-Agent": "rucksage-benchmark/0.3"}), timeout=60).read()
                Image.open(io.BytesIO(d)).verify(); open(path + ".part", "wb").write(d); os.rename(path + ".part", path); break
            except urllib.error.HTTPError as e:
                if e.code in (403, 404, 410): return r, None
                time.sleep(3 * (a + 1))
            except Exception: time.sleep(3 * (a + 1))
        else: return r, None
    return r, path

def vectors(finds=FINDS, file="vectors.npz"):
    done = {}
    if os.path.exists(file): z = np.load(file); done = dict(zip(z["id"].tolist(), z["v"].astype("f4")))
    todo = [r for r in finds if int(r["id"]) not in done]; missing = []
    if todo:
        os.makedirs(PHOTOS, exist_ok=True); s = app.model(); t = time.time(); save = lambda: np.savez(file, id=np.array(list(done)), v=np.array(list(done.values()), "f2"))
        with cf.ThreadPoolExecutor(8) as ex:
            for i in range(0, len(todo), 80):
                for r, path in ex.map(photo, todo[i:i + 80]):
                    if path: done[int(r["id"])] = app.embed(s, Image.open(path))
                    else: missing.append(r["id"])
                save(); print(f"{i + 80}/{len(todo)} photos, {time.time() - t:.0f} s", flush=True)
    return done, missing

if __name__ == "__main__":
    S = "_lite" if app.LITE else ""; file = f"vectors{S}.npz"
    if "--fresh" in sys.argv and os.path.exists(file): os.remove(file)
    vec, missing = vectors(file=file); out = []
    for r in FINDS:
        v = vec.get(int(r["id"]))
        if v is None: continue
        t, p, sim = app.rank(v, float(r["lat"]), float(r["lon"]))
        out.append({k: r[k] for k in ("id", "half", "species", "group", "poisonous", "continent", "quarter", "known")} | dict(
            country=(app.region(float(r["lat"]), float(r["lon"])) or {}).get("iso", ""), first=app.NAMES[t[0]], probability=round(float(p[0]), 4),
            level=score.level(p[0]), warning=app.warning(t, p), true_severity=int(app.SEVERITY[app.INDEX[r["species"]]]) if r["species"] in app.INDEX else 0,
            top5="|".join(f"{app.NAMES[a]}:{q:.4f}" for a, q in zip(t[:5], p[:5])), similarity=round(sim, 4)))
    with open(f"results{S}.csv", "w", newline="", encoding="utf8") as f: w = csv.DictWriter(f, out[0].keys()); w.writeheader(); w.writerows(out)
    s = score.summary(out); s["missing_photos"] = len(missing); json.dump(s, open(f"summary{S}.json", "w"), indent=1); print(score.text(s))
