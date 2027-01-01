"""Would a stricter limit make "sure" more reliable? Limits are compared on "tune"; "test" only reports the limit in use (95%).
Usage: python 10_sure_level.py (needs F2.npz from 2b_run_v2.py)"""
exec(open("8_warning_levels.py").read().split("def level")[0])
right = lambda x: names[x[1][0]] == x[0]["truth"]
def warned(t, p): return any(sev[a] and (k == 0 or q >= (.002 if sev[a] == 2 else .01)) for k, (a, q) in enumerate(zip(t, p)))
for T in (.90, .95, .96, .97, .98, .99):
    s = []
    for st in ("toxic", "random"):
        a = [x for x in res if x[0]["half"] == "tune" and x[0]["set"] == st]; b = [x for x in a if x[2][0] >= T]
        s.append(f"{st}: right {np.mean([right(x) for x in b]):.1%}, answered {len(b)/len(a):.0%} of {len(a)}")
    print(f"tune, sure from {T:.0%} | " + " | ".join(s))
for half in ("tune", "test"):
    a = [x for x in res if x[0]["half"] == half and truth(x[0]) > 0 and x[2][0] >= .95]; w = [x for x in a if not right(x)]
    print(half, f"poisonous and sure {len(a)}, wrong {len(w)}, same genus {sum(names[x[1][0]].split()[0] == x[0]['truth'].split()[0] for x in w)}, wrong without a warning {sum(not warned(x[1], x[2]) for x in w)}")
