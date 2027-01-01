"""Counts for results.csv: accuracy, warnings and honesty, with 95% ranges (Wilson)."""
import math
SURE, POSSIBLE = .95, .5    # Ranking.SURE_FROM, POSSIBLE_FROM in SpeciesTable.kt
def level(p): return "sure" if p >= SURE else "likely" if p >= POSSIBLE else "unknown"
def rate(k, n):
    if not n: return None
    z = 1.96; p = k / n; d = 1 + z * z / n; m = (p + z * z / (2 * n)) / d; h = z * math.sqrt(p * (1 - p) / n + z * z / (4 * n * n)) / d
    return dict(k=k, n=n, rate=round(p, 4), low=round(max(0, m - h), 4), high=round(min(1, m + h), 4))
def right(r): return r["first"] == r["species"]
def genus(r): return r["first"].split()[0] == r["species"].split()[0]
def stats(rows):
    tox = [r for r in rows if int(r["poisonous"])]; safe = [r for r in rows if not int(r["poisonous"])]; sure = [r for r in rows if r["level"] == "sure"]
    return dict(photos=len(rows), species=len({r["species"] for r in rows}), first=rate(sum(map(right, rows)), len(rows)), genus=rate(sum(map(genus, rows)), len(rows)),
        top5=rate(sum(r["species"] in [x.split(":")[0] for x in r["top5"].split("|")] for r in rows), len(rows)),
        sure=rate(sum(map(right, sure)), len(sure)), answered_sure=rate(len(sure), len(rows)), unknown=rate(sum(r["level"] == "unknown" for r in rows), len(rows)),
        no_warning=rate(sum(not int(r["warning"]) for r in tox), len(tox)), needless=rate(sum(int(r["warning"]) > 0 for r in safe), len(safe)))
def summary(rows):
    test = [r for r in rows if r["half"] == "test"]; out = dict(all=stats(rows), test=stats(test), tune=stats([r for r in rows if r["half"] == "tune"]), by={})
    for key in ("group", "continent", "quarter"):
        for v in sorted({r[key] for r in rows}):
            for g in ("Fungi", "Plantae") if key != "group" else (None,):
                for tox in ("1", "0"):
                    a = [r for r in test if r[key] == v and (g is None or r["group"] == g) and str(r["poisonous"]) == tox]
                    out["by"]["/".join(x for x in (key, v, g, "poisonous" if tox == "1" else "other") if x)] = stats(a)
    return out
def text(s):
    f = lambda x: "-" if not x else f"{x['rate']:.1%} ({x['low']:.1%} to {x['high']:.1%}, n {x['n']})"
    L = []
    for k, a in [("ALL", s["all"]), ("TEST HALF", s["test"]), ("TUNE HALF", s["tune"])] + [(k, v) for k, v in s["by"].items() if k.startswith("group")]:
        L.append(f"{k}: photos {a['photos']}, species {a['species']}"); L += [f"   {n}: {f(a[n])}" for n in ("first", "genus", "top5", "sure", "answered_sure", "unknown", "no_warning", "needless") if a[n]]
    return "\n".join(L)
