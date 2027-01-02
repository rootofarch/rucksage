"""Safety gate for CI, from results.csv: fails when warnings are missing more often than before, or the app is less reliable when
it is sure. Limits leave a little room above the 0.3.0 numbers."""
import csv, json, os, sys
import score
R = [r for r in csv.DictReader(open("results_lite.csv" if "--lite" in sys.argv else "results.csv", encoding="utf8"))]; L = json.load(open("limits.json"))["lite" if "--lite" in sys.argv else "full"]; bad = []; t = []
for g in ("Fungi", "Plantae"):
    a = score.stats([r for r in R if r["group"] == g])
    for k, (v, worse) in dict(no_warning=(a["no_warning"]["rate"], 1), needless=(a["needless"]["rate"], 1), sure=(a["sure"]["rate"], -1), first=(a["first"]["rate"], -1)).items():
        lim = L[g][k]; ok = (v - lim) * worse <= 0; t.append(f"| {g} | {k} | {v:.2%} | {'at most' if worse > 0 else 'at least'} {lim:.1%} | {'ok' if ok else 'FAILED'} |"); bad += [] if ok else [f"{g} {k}: {v:.2%}, limit {lim:.1%}"]
t = "| | measure | now | limit | |\n|---|---|---:|---:|---|\n" + "\n".join(t); print(t)
if os.environ.get("GITHUB_STEP_SUMMARY"): open(os.environ["GITHUB_STEP_SUMMARY"], "a").write(f"## Identification{' (Lite)' if '--lite' in sys.argv else ''}, all 6,044 photos\n\n" + t + "\n")
if bad: sys.exit("\n".join(bad))
