"""Safety gate for CI: fails when the danger card is missing more often than before, or a poisonous find is called edible."""
src = open("2_run.py").read().split("so=ort.SessionOptions()")[0]; exec(src)
import os, sys
LIMIT = {("toxic", "Fungi"): .037, ("toxic", "Plantae"): .043}   # v0.1: 3.2 % and 3.8 %, plus 2 photos / 1 photo of slack
meta = json.load(open("meta.json")); F = np.load("F.npy"); st = {}
for r, f in zip(meta, F):
    l = 100 * (E @ f) + .5 * prior + bonus(reg(r["lat"], r["lon"])); pr = np.exp(l - l.max()); pr /= pr.sum(); top = np.argsort(-l)[:5]
    shown = [i for k, i in enumerate(top) if k == 0 or pr[i] >= .01]; q = st.setdefault((r["set"], r["group"]), [0] * 5)
    q[0] += 1; q[1] += names[top[0]] == r["truth"]; q[2] += r["truth"] in [names[i] for i in top]; q[3] += not danger[shown].any()
    q[4] += bool(edible[top[0]] and pr[top[0]] >= .85 and not danger[shown].any())
L = ["| Photos | n | First guess | Top five | No danger card | Called edible |", "|---|---:|---:|---:|---:|---:|"]; bad = []
for k, (n_, a, b_, c, e) in sorted(st.items()):
    L.append(f"| {k[0]} {k[1]} | {n_} | {a/n_:.1%} | {b_/n_:.1%} | {c/n_:.1%} | {e} |")
    if k in LIMIT and c / n_ > LIMIT[k]: bad.append(f"{k}: danger card missing on {c/n_:.1%}, limit {LIMIT[k]:.1%}")
    if k[0] == "toxic" and e: bad.append(f"{k}: {e} poisonous finds called edible")
t = "\n".join(L); print(t)
if os.environ.get("GITHUB_STEP_SUMMARY"): open(os.environ["GITHUB_STEP_SUMMARY"], "a").write("## Recognition benchmark\n\n" + t + "\n\n" + "\n".join(bad) + "\n")
if bad: sys.exit("\n".join(bad))
