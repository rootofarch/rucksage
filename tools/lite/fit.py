"""Builds a species table from text vectors and mean photos, and measures it on benchmark/v3.
Everything is chosen on the "tune" half only; the "test" half is reported. Used for both models.
  python3 tools/lite/fit.py full prototypes.npz vectors.npz out.emb
  python3 tools/lite/fit.py lite student_prototypes.npz lite_vectors.npz out.emb"""
import csv, json, os, struct, sys
import numpy as np
V3 = os.path.dirname(os.path.abspath(__file__)) + "/../../benchmark/v3"; sys.path.insert(0, V3)
import identify as app, score
kind, protos, vectors, out = sys.argv[1:5]; K = 1500
rows = list(csv.DictReader(open(V3 + "/finds.csv", encoding="utf8"))); z = np.load(vectors); vec = dict(zip(z["id"].tolist(), z["v"].astype("f4"))); rows = [r for r in rows if int(r["id"]) in vec]
V = np.stack([vec[int(r["id"])] for r in rows]); V /= np.linalg.norm(V, axis=1, keepdims=True); tune = np.array([r["half"] == "tune" for r in rows]); tox = np.array([r["poisonous"] == "1" for r in rows]); fungi = np.array([r["group"] == "Fungi" for r in rows])
regs = [app.region(float(r["lat"]), float(r["lon"])) for r in rows]; land = {}; cont = {}
for r in {x["id"]: x for x in regs if x}.values():
    b = app.bonus(r); land[r["id"]] = b == app.WEIGHTS[2]; cont[r["id"]] = b == app.WEIGHTS[3]
def unit(a):
    a = a.astype("f4"); a /= np.maximum(np.linalg.norm(a, axis=1, keepdims=True), 1e-9); return a
p = np.load(protos); S, n = p["sum"].astype("f4"), p["n"].astype("f4")
if kind == "full": place = p["id"]; T = unit(app.TEXT[place].astype("f4"))   # the whole table stays as it is and decides between plants or fungi and animals
else: place = p["id"]; T = p["P"].astype("f4")
Y = np.array([int(np.flatnonzero(place == app.INDEX.get(r["species"], -1))[0]) if app.INDEX.get(r["species"], -1) in set_ else -1 for r in rows]) if (set_ := set(place.tolist())) else None
c_i = S.sum(0) / n.sum(); c_t = T[n > 0].mean(0); M = np.where(n[:, None] > 0, S / np.maximum(n, 1)[:, None] - c_i, 0); D0, D1 = unit(T), unit(T - c_t); M = unit(M); del S, T; PRIOR = app.PRIOR[place]

def table(w, k, centred=True):
    D = D1 if centred else D0; return unit(D + (w * n / (n + k)).astype("f4")[:, None] * M) if w < 99 else M
def gather(P):
    """Per photo the likeliest species with all parts of their score"""
    G = []
    for i in range(0, len(V), 256):
        sim = (V[i:i + 256] @ P.T.astype("f4"))
        for j, s in enumerate(sim):
            r = regs[i + j]; c = land[r["id"]][place] if r else np.zeros(len(P), bool); d = cont[r["id"]][place] if r else c
            t = np.argpartition(-(90 * s + .4 * PRIOR + 3.5 * c + .5 * d), K)[:K]; G.append((s[t], PRIOR[t], c[t], d[t], t.astype("i4"), float(s.max())))
    return G
def run(G, w, I):
    o = []
    for i in I:
        s, pr, c, d, t, _ = G[i]; l = w[0] * s + w[1] * pr + w[2] * (3.5 * c + .5 * d); q = np.exp(l - l.max()); q /= q.sum(); o.append((t, q))
    return o
def loss(G, w, I): return float(np.mean([-np.log(max(q[t == Y[i]].sum(), 1e-6)) for i, (t, q) in zip(I, run(G, w, I)) if Y[i] >= 0]))
def report(G, w, I):
    ok = []; top = []; warn = []
    for i, (t, q) in zip(I, run(G, w, I)): o = np.argsort(-q)[:20]; ok.append(t[o[0]] == Y[i]); top.append(q[o[0]]); warn.append(app.warning(place[t[o]], q[o]) > 0)
    ok, top, warn = map(np.array, (ok, top, warn)); r = lambda m: score.rate(int(m.sum()), len(m)); x = tox[I]; f = fungi[I]; sure = top >= .95
    a = dict(first=r(ok), sure=r(ok[sure]), says_sure=r(sure), no_warning=r(~warn[x]), needless=r(warn[~x]))
    for g, m in (("Fungi", f), ("Plantae", ~f)): a[g] = dict(first=r(ok[m]), sure=r(ok[sure & m]), no_warning=r(~warn[x & m]), needless=r(warn[~x & m]))
    return a
def show(name, a): print(name, *[f"{k} {v['rate']:.1%}" for k, v in a.items() if "rate" in v], "| Fungi/Plantae miss", a["Fungi"]["no_warning"]["rate"], a["Plantae"]["no_warning"]["rate"], flush=True)
It, Ie = np.flatnonzero(tune), np.flatnonzero(~tune); steps = [(15, 20, 30, 40, 50, 60, 70, 80, 90, 105, 120), (0, .15, .3, .4, .5, .65), (.3, .5, .7, .85, 1, 1.2, 1.5)]; best = None
grid = eval(os.environ["GRID"]) if "GRID" in os.environ else [(w, k, c) for c in (True, False) for w in (0, .5, 1, 1.5) for k in (8, 20, 50) if w or k == 8]
for w_im, k, cen in grid:
    G = gather(table(w_im, k, cen)); cur = min((loss(G, (s, .4, 1), It), (s, .4, 1)) for s in steps[0])
    for _ in range(2):
        for d in range(3):
            for v in steps[d]: cand = cur[1][:d] + (v,) + cur[1][d + 1:]; cur = min(cur, (loss(G, cand, It), cand))
    a = report(G, cur[1], It); show(f"tune: photo weight {w_im}/{k} centred {cen} loss {cur[0]:.3f} {cur[1]}", a)
    if best is None or cur[0] < best[0]: best = (cur[0], (w_im, k, cen), cur[1], G)
# lite knows no animals: below .40 the app names no species. On the tune half that is 8% of plants and fungi, but 84% of 583 animal photos
_, mixed, w, G = best; print("chosen", mixed, w); life = float(np.quantile([G[i][5] for i in It], .005)) if kind == "full" else .40; res = dict(photo_weight=mixed[0], k=mixed[1], centred=mixed[2], weights=w, life_from=round(life, 3), tune=report(G, w, It), test=report(G, w, Ie)); show("TEST", res["test"]); json.dump(res, open(out + ".json", "w"), indent=1, default=float)
P = table(*mixed); sc = np.abs(P).max(1) / 127; q = np.round(P / sc[:, None]).astype("i1")
with open(out, "wb") as f: f.write(b"RKEM" + struct.pack("<iii", 2, *P.shape) + struct.pack("<ffff", w[0], w[1], w[2], life) + place.astype("<i4").tobytes() + sc.astype("<f4").tobytes() + PRIOR.astype("<f4").tobytes() + q.tobytes())
print("written", out, os.path.getsize(out) // 10**6, "MB")
