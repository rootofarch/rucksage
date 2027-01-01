"""Chooses the warning thresholds on the "tune" half of the v2 set and reports them on the "test" half (no species in both).
The app looks at the 20 most likely species. Severity as in Species.severity (SpeciesTable.kt). Usage: python 8_warning_levels.py"""
src = open("2_run.py").read().split("so=ort.SessionOptions()")[0]; exec(src)
DW = ("deadly", "extremely poisonous", "highly poisonous", "life-threaten", "kidney")
sev = np.array([0 if not (len(r) > 5 and r[5]) else 2 if any(w in r[6].lower() for w in DW) else 1 for r in rows])
meta = json.load(open("meta2.json")); z = np.load("F2.npz"); V, I, J = z["V"], z["I"], z["J"]
by = {}
for k, (i, j) in enumerate(zip(I, J)): by.setdefault(int(i), {})[int(j)] = k
def top(v, r, k=20):
    l = 100 * (E @ v) + .5 * prior + bonus(reg(r["lat"], r["lon"])); p = np.exp(l - l.max()); p /= p.sum(); t = np.argpartition(-l, k)[:k]; t = t[np.argsort(-l[t])]
    return t, p[t]
res = []
for i, r in enumerate(meta):
    if 0 not in by.get(i, {}): continue
    t, p = top(V[by[i][0]], r); m = None
    if len(by[i]) > 1: m = top(np.sum([V[k] for k in by[i].values()], 0), r)
    res.append((r, t, p, m))
truth = lambda r: sev[idx[r["truth"]]] if r["truth"] in idx else -1
def level(t, p, d, h): return max([sev[a] for k, (a, q) in enumerate(zip(t, p)) if sev[a] and (k == 0 or q >= (d if sev[a] == 2 else h))] or [0])
def score(half, d, h, multi=False):
    s = {}
    for r, t, p, m in res:
        if r["half"] != half or (multi and not m): continue
        if multi: t, p = m
        tv = truth(r); L = level(t, p, d, h); g = r["group"]
        if tv > 0: q = s.setdefault(("missed", g), [0, 0]); q[0] += L == 0; q[1] += 1
        if tv == 2: q = s.setdefault(("deadly shown milder or missed", g), [0, 0]); q[0] += L < 2; q[1] += 1
        if tv == 0 and r["set"] == "random": q = s.setdefault(("needless", g), [0, 0]); q[0] += L > 0; q[1] += 1; q = s.setdefault(("needless deadly", g), [0, 0]); q[0] += L == 2; q[1] += 1
    return s
f = lambda s: " | ".join(f"{k[0]} {k[1]} {100*a/b:.1f}% ({b})" for k, (a, b) in sorted(s.items()))
print("finds", len(res), "| old rule (top 5, 1%) on test:")
def old(half):
    s = {}
    for r, t, p, m in res:
        if r["half"] != half: continue
        L = any(sev[a] and (k == 0 or q >= .01) for k, (a, q) in enumerate(zip(t[:5], p[:5]))); tv = truth(r); g = r["group"]
        if tv > 0: q = s.setdefault(("missed", g), [0, 0]); q[0] += not L; q[1] += 1
        if tv == 0 and r["set"] == "random": q = s.setdefault(("needless", g), [0, 0]); q[0] += L; q[1] += 1
    return s
print("  ", f(old("test")))
for d in (.01, .005, .003, .002, .001):
    for h in (.05, .03, .02, .01, .005): print(f"tune deadly>={d} other>={h}:", f({k: v for k, v in score("tune", d, h).items() if k[1] == "Fungi" or k[0] == "missed"}))
D, H = float(os.environ.get("D", .003)), float(os.environ.get("H", .01))
print(f"\nTEST deadly>={D} other>={H}\n  ", f(score("test", D, H))); print("   several photos:", f(score("test", D, H, True)))
for half in ("tune", "test"):
    for st in ("random", "toxic"):
        for g in ("Fungi", "Plantae"):
            a = [x for x in res if x[0]["half"] == half and x[0]["set"] == st and x[0]["group"] == g]; mm = [x for x in a if x[3]]
            ok = lambda x, m=False: names[(x[3][0] if m else x[1])[0]] == x[0]["truth"]; sure = [x for x in a if x[2][0] >= .85]; un = [x for x in a if x[2][0] < .5]
            print(half, st, g, f"n {len(a)} first {np.mean([ok(x) for x in a]):.1%} | sure {len(sure)} right {np.mean([ok(x) for x in sure]):.1%} | unknown {len(un)} | several photos n {len(mm)}: {np.mean([ok(x) for x in mm]):.1%} -> {np.mean([ok(x, True) for x in mm]):.1%}")
