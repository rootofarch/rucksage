"""How the v3 test set was collected (not needed to repeat the measurement: finds.csv is fixed).

Research-grade iNaturalist finds posted in 2026, one photo each. Balanced over 6 continents x 4 quarters of the year x
plants/fungi x poisonous/other. "Poisonous" means: the app's species list carries a warning for the species.
No find, and no observer-species pair, from the earlier sets. Every species belongs to one half (same rule as v2):
"tune" to choose rules, "test" to report them."""
import csv, hashlib, json, random, re, time, requests
from datetime import date, timedelta
random.seed(20270103); PER = 64; SRC = "../.."
PLACES = {"Europe": 97391, "North America": 97394, "South America": 97389, "Asia": 97395, "Africa": 97392, "Oceania": 97393}
QUARTERS = {"Dec-Feb": "12,1,2", "Mar-May": "3,4,5", "Jun-Aug": "6,7,8", "Sep-Nov": "9,10,11"}
S = requests.Session(); S.headers["User-Agent"] = "rucksage-benchmark/0.3 (research, low volume; github.com/rootofarch/rucksage)"
BASE = dict(quality_grade="research", created_d1="2026-01-01", photo_license="cc0,cc-by,cc-by-nc,cc-by-sa,cc-by-nc-sa", hrank="species", geo="true", captive="false", order_by="random", per_page=200)
def get(**kw):
    for a in range(6):
        try:
            r = S.get("https://api.inaturalist.org/v1/observations", params={**BASE, **kw}, timeout=90)
            if r.status_code == 200: time.sleep(1); return r.json()["results"]
        except (requests.RequestException, ValueError): pass
        time.sleep(8 * (a + 1))
    return []
rows = [l.rstrip("\n").split("\t") for l in open(SRC + "/app/src/main/assets/nature/species.tsv", encoding="utf8") if l.strip()]
warn = {r[0]: (r[6] if len(r) > 6 else "") for r in rows}
old = json.load(open("../meta.json")) + json.load(open("../meta2.json"))
seen = {r["id"] for r in old}; pair = {(r["user"], r["truth"]) for r in old}
half = lambda n: "tune" if int(hashlib.md5(n.encode()).hexdigest(), 16) % 2 else "test"
out = []; cells = {}
def add(o, cont, quarter, group, toxic):
    t = o.get("taxon") or {}; name = " ".join(t.get("name", "").replace("× ", "×").split()[:2]); key = (cont, quarter, group, toxic); n = cells.setdefault(key, {})
    if sum(n.values()) >= PER or n.get(name, 0) >= 2 or not o.get("location") or o["id"] in seen or (o["user"]["login"], name) in pair: return
    if t.get("rank") not in ("species", "subspecies", "variety", "form") or bool(warn.get(name)) != toxic: return
    p = next((p for p in o["photos"] if p.get("license_code")), None)
    if not p: return
    seen.add(o["id"]); pair.add((o["user"]["login"], name)); n[name] = n.get(name, 0) + 1; lat, lon = map(float, o["location"].split(","))
    out.append(dict(id=o["id"], half=half(name), species=name, group=group, poisonous=int(toxic), warning=warn.get(name, ""), continent=cont, quarter=quarter,
        month=int(o["observed_on"][5:7]), lat=round(lat, 3), lon=round(lon, 3), known=int(name in warn), license=p["license_code"], observer=o["user"]["login"],
        attribution=p.get("attribution", ""), photo=re.sub(r"/(square|medium)\.", "/large.", p["url"])))
for group, de in (("Fungi", "Pilz"), ("Plantae", "Pflanze")):
    ids = [r[4] for r in rows if r[3] == de and len(r) > 6 and r[6] and r[4]]
    for cont, pl in PLACES.items():
        for q, months in QUARTERS.items():
            for toxic in (True, False):
                key = (cont, q, group, toxic); cells[key] = {}; tries = 0
                while sum(cells[key].values()) < PER and tries < (14 if toxic else 8):
                    tries += 1; kw = dict(place_id=pl, month=months)
                    if toxic: kw["taxon_id"] = ",".join(random.sample(ids, min(180, len(ids))))
                    else:
                        kw["iconic_taxa"] = group
                        if tries < 6: d = date(2026, 1, 1) + timedelta(days=random.randrange(340)); kw.update(created_d1=str(d), created_d2=str(d + timedelta(days=20)))
                    r = get(**kw); random.shuffle(r)
                    for o in r: add(o, *key)
                print(key, sum(cells[key].values()), "species", len(cells[key]), "requests", tries, flush=True)
                with open("finds.csv", "w", newline="", encoding="utf8") as f: w = csv.DictWriter(f, out[0].keys() if out else ["id"]); w.writeheader(); w.writerows(out)
print("finds", len(out), "species", len({r["species"] for r in out}))
