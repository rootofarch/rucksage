"""How often is the danger card missing (toxic set) or shown without need (random set)?
Uses the species list of this checkout. Needs F.npy from 2_run.py."""
src = open("2_run.py").read().split("so=ort.SessionOptions()")[0]; exec(src)
meta = json.load(open("meta.json")); F = np.load("F.npy"); st = {}
for r, f in zip(meta, F):
    l = 100 * (E @ f) + .5 * prior + bonus(reg(r["lat"], r["lon"])); pr = np.exp(l - l.max()); pr /= pr.sum()
    shown = [i for k, i in enumerate(np.argsort(-l)[:5]) if k == 0 or pr[i] >= .01]
    if r["set"] == "random":
        i = idx.get(r["truth"])
        # only species without an own or genus warning count as "no need"
        if i is None or danger[i]: continue
    q = st.setdefault((r["set"], r["group"]), [0, 0]); q[0] += 1; q[1] += bool(danger[shown].any())
for k, (n, c) in st.items(): print(k, "photos", n, "| card shown", f"{100*c/n:.1f}%", "| not shown", f"{100*(n-c)/n:.1f}%")
