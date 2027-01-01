"""Are the percentages honest? Fits the four numbers behind them (sharpness, weight of common species, bonus for country and
continent) on the "tune" half only, by log loss, and reports old and new numbers on "test". Usage: RUCKSAGE_VERSION=0.2 python calibrate.py"""
import csv, itertools, json, os
import numpy as np
import identify as app, score
rows = list(csv.DictReader(open("finds.csv", encoding="utf8"))); z = np.load("vectors.npz"); vec = dict(zip(z["id"].tolist(), z["v"].astype("f4")))
rows = [r for r in rows if int(r["id"]) in vec]; K = 1500
NOW = (100.0, .5, 3.0, 1.5)   # up to version 0.2; the fitted numbers are in the app since 0.3
assert app.WEIGHTS == (100, .5, 3, 1.5), "run with RUCKSAGE_VERSION=0.2"
pack = []
for r in rows:
    sim = app.TEXT @ vec[int(r["id"])]; b = app.bonus(app.region(float(r["lat"]), float(r["lon"]))); b = b if isinstance(b, np.ndarray) else np.zeros(app.N, "f4")
    t = np.argpartition(-(100 * sim + .5 * app.PRIOR + b), K)[:K]   # the rest has no weight worth counting
    pack.append((sim[t], app.PRIOR[t], b[t] == 3, b[t] == 1.5, t, app.INDEX.get(r["species"], -1)))
def run(i, w):
    s, pr, c3, c1, t, y = pack[i]; l = w[0] * s + w[1] * pr + w[2] * c3 + w[3] * c1; p = np.exp(l - l.max()); p /= p.sum(); k = int(np.argmax(p))
    return p[k], t[k] == y, p[t == y].sum() if y >= 0 else None, t, p
half = {h: [i for i, r in enumerate(rows) if r["half"] == h] for h in ("tune", "test")}
def loss(w, I): return float(np.mean([-np.log(max(x, 1e-6)) for i in I if (x := run(i, w)[2]) is not None]))
def report(w, I):
    a = [run(i, w) for i in I]; p = np.array([x[0] for x in a]); ok = np.array([x[1] for x in a]); bins = []; ece = 0
    for lo in np.arange(0, 1, .1):
        m = (p >= lo) & (p < lo + .1 + 1e-9 * (lo > .85))
        if m.sum(): bins.append([round(float(lo), 1), int(m.sum()), round(float(p[m].mean()), 3), round(float(ok[m].mean()), 3)]); ece += m.sum() / len(p) * abs(p[m].mean() - ok[m].mean())
    tox = [(x, rows[i]) for i, x in zip(I, a)]; warn = lambda x: app.warning(*top(x)); top = lambda x: (lambda o: (x[3][o], x[4][o]))(np.argsort(-x[4])[:20])
    sure = lambda T: score.rate(int(ok[p >= T].sum()), int((p >= T).sum()))
    return dict(loss=round(loss(w, I), 4), first=score.rate(int(ok.sum()), len(ok)), calibration_error=round(float(ece), 4), bins=bins, sure={str(T): dict(right=sure(T), said=round(float((p >= T).mean()), 3)) for T in (.85, .9, .95, .97, .99)},
        sure_poisonous={str(T): score.rate(sum(bool(x[1]) for x, r in tox if r["poisonous"] == "1" and x[0] >= T), sum(x[0] >= T for x, r in tox if r["poisonous"] == "1")) for T in (.85, .9, .95, .97, .99)},
        no_warning=score.rate(sum(not warn(x) for x, r in tox if r["poisonous"] == "1"), sum(r["poisonous"] == "1" for _, r in tox)), needless=score.rate(sum(warn(x) > 0 for x, r in tox if r["poisonous"] == "0"), sum(r["poisonous"] == "0" for _, r in tox)))
if __name__ == "__main__":
    best = (loss(NOW, half["tune"]), NOW); print("now", best, flush=True); step = [(60, 70, 80, 90, 100, 110, 125), (0, .15, .3, .4, .5, .65, .8), (1.5, 2, 2.5, 3, 3.5, 4, 5), (0, .5, 1, 1.5, 2, 2.5)]
    for round_ in range(3):
        old = best
        for d in range(4):
            for v in step[d]:
                w = best[1][:d] + (v,) + best[1][d + 1:]
                if w != best[1] and (l := loss(w, half["tune"])) < best[0]: best = (l, w)
        print("round", round_, best, flush=True)
        if old == best: break
    out = dict(now=NOW, fitted=best[1], tune={"now": report(NOW, half["tune"]), "fitted": report(best[1], half["tune"])}, test={"now": report(NOW, half["test"]), "fitted": report(best[1], half["test"])})
    json.dump(out, open("calibration.json", "w"), indent=1, default=float)
    for h in ("tune", "test"):
        for k in ("now", "fitted"): a = out[h][k]; print(h, k, "loss", a["loss"], "first", a["first"]["rate"], "calibration error", a["calibration_error"], "no warning", a["no_warning"]["rate"], "needless", a["needless"]["rate"], "sure95", a["sure"]["0.95"], a["sure_poisonous"]["0.95"])
