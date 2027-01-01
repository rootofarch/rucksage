"""Which poisonous species does the app mistake for species without a warning? Uses every photo with a stored vector (v3, and v2 if
../F2.npz exists). Writes confusions.json; with --app also adds the pairs to the app's look-alikes (similar.tsv)."""
import collections, csv, json, os, sys
import numpy as np
import identify as app
z = np.load("vectors.npz"); vec = dict(zip(z["id"].tolist(), z["v"].astype("f4"))); items = []
for f in ("finds.csv", "finds_sea.csv"):
    items += [(r["species"], vec[int(r["id"])], float(r["lat"]), float(r["lon"]), r["id"]) for r in csv.DictReader(open(f, encoding="utf8")) if int(r["id"]) in vec]
v2 = os.environ.get("V2", "../F2.npz")
if os.path.exists(v2):
    m = json.load(open("../meta2.json")); q = np.load(v2)
    items += [(m[i]["truth"], v, m[i]["lat"], m[i]["lon"], m[i]["id"]) for v, i, j in zip(q["V"], q["I"], q["J"]) if j == 0]
photos = collections.Counter(); first = collections.Counter(); close = collections.Counter(); warned = collections.Counter(); ex = collections.defaultdict(list)
for name, v, lat, lon, oid in items:
    i = app.INDEX.get(name)
    if i is None or not app.SEVERITY[i]: continue
    photos[name] += 1; t, p, _ = app.rank(v, lat, lon)
    for k, (a, q) in enumerate(zip(t[:5], p[:5])):
        if app.SEVERITY[a] or app.ROWS[a][3] != app.ROWS[i][3]: continue
        if k == 0: first[name, app.NAMES[a]] += 1; warned[name, app.NAMES[a]] += app.warning(t, p) > 0; ex[name, app.NAMES[a]].append(oid)
        if q >= .1: close[name, app.NAMES[a]] += 1
pairs = [dict(poisonous=a, other=b, photos=photos[a], first=first[a, b], close=n, warned=warned[a, b], severity=int(app.SEVERITY[app.INDEX[a]]), group=app.ROWS[app.INDEX[a]][3],
              names=[app.ROWS[app.INDEX[x]][2] for x in (a, b)], warning=app.WARNING[app.INDEX[a]], examples=ex[a, b][:3]) for (a, b), n in close.items()]
pairs.sort(key=lambda x: (-x["first"], -x["close"], -x["severity"]))
json.dump(dict(poisonous_photos=sum(photos.values()), first_without_warning_species=sum(first.values()), still_warned=sum(warned.values()), pairs=[x for x in pairs if x["first"] or x["close"] >= 2]), open("confusions.json", "w"), indent=0, ensure_ascii=False)
print("poisonous photos", sum(photos.values()), "first guess had no warning", sum(first.values()), "of these the card still appeared", sum(warned.values()))
for x in pairs[:30]: print(x["first"], x["close"], "/", x["photos"], x["poisonous"], "->", x["other"], "| card", x["warned"])
if "--app" in sys.argv:
    path = app.ASSETS + "nature/similar.tsv"; sim = {int(a): [int(c) for c in b.split(",")] for a, b in (l.split("\t") for l in open(path).read().split("\n") if l)}; add = 0
    for x in pairs:
        if x["first"] + x["close"] < 3: continue
        a, b = app.INDEX[x["other"]], app.INDEX[x["poisonous"]]; l = sim.setdefault(a, [])
        if b not in l and len(l) < 5: l.append(b); add += 1
    open(path, "w").write("".join(f"{a}\t{','.join(map(str, sim[a]))}\n" for a in sorted(sim))); print("added to similar.tsv:", add, "species with look-alikes:", len(sim))
