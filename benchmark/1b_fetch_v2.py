"""Second, larger test set (v2): iNaturalist photos posted in 2026, no observation and no observer-species pair from the first set.
Every species falls completely into one half: "tune" (to choose rules) or "test" (to report them).
Writes meta2.json; up to 4 photos per find. Usage: python 1b_fetch_v2.py"""
from datetime import date, timedelta
import json, os, re, time, random, hashlib, requests, concurrent.futures as cf
random.seed(20270101); SRC = os.environ.get("RUCKSAGE_SRC", "..")
S = requests.Session(); S.headers["User-Agent"] = "offline-id-benchmark/0.2 (research, low volume)"
BASE = dict(quality_grade="research", created_d1="2026-01-01", photo_license="cc0,cc-by,cc-by-nc,cc-by-sa,cc-by-nc-sa", hrank="species", geo="true")
def get(**kw):
    for a in range(5):
        try:
            r = S.get("https://api.inaturalist.org/v1/observations", params={**BASE, **kw}, timeout=60)
            if r.status_code == 200: time.sleep(1.0); return r.json()["results"]
        except requests.RequestException: pass
        time.sleep(10 * (a + 1))
    return []
old = json.load(open(SRC + "/benchmark/meta.json")); seen = {r["id"] for r in old}; pair = {(r["user"], r["truth"]) for r in old}
half = lambda n: "tune" if int(hashlib.md5(n.encode()).hexdigest(), 16) % 2 else "test"
def rec(o, kind, warning=""):
    t = o["taxon"]; name = " ".join(t["name"].split()[:2]) if t["rank"] != "species" else t["name"]
    if not o.get("location") or o["id"] in seen or (o["user"]["login"], name) in pair: return None
    seen.add(o["id"]); pair.add((o["user"]["login"], name)); lat, lon = map(float, o["location"].split(","))
    ph = [p for p in o["photos"] if p.get("license_code")][:4]
    if not ph: return None
    return dict(id=o["id"], set=kind, half=half(name), truth=name, group=t.get("iconic_taxon_name"), lat=lat, lon=lon, user=o["user"]["login"],
                license=ph[0]["license_code"], attribution=ph[0].get("attribution"), urls=[p["url"].replace("/square.", "/medium.").replace("/medium.", "/large.") for p in ph], warning=warning)
rows = [l.rstrip("\n").split("\t") for l in open(SRC + "/app/src/main/assets/nature/species.tsv", encoding="utf8") if l.strip()]
out = []
for g, want in (("Plantae", 450), ("Fungi", 650)):
    n = {}; page = 0
    while sum(n.values()) < want and page < 40:
        page += 1; got = 0
        # the API caches "random": a different two-day window per page gives different finds
        d = date(2026, 1, 1) + timedelta(days=random.randrange(355))
        for o in get(iconic_taxa=g, order_by="random", per_page=100, created_d1=str(d), created_d2=str(d + timedelta(days=1))):
            k = o["taxon"]["name"]
            if n.get(k, 0) < 2 and got < want / 14 and sum(n.values()) < want and (r := rec(o, "random")): n[k] = n.get(k, 0) + 1; got += 1; out.append(r)
    print(g, sum(n.values()), "species", len(n), flush=True)
for grp, want, per in (("Pilz", 800, 6), ("Pflanze", 400, 4)):
    own = [r for r in rows if r[3] == grp and len(r) > 6 and re.search("poison", r[6]) and "genus" not in r[6]]
    gen = [r for r in rows if r[3] == grp and len(r) > 6 and "deadly" in r[6] and "genus" in r[6]]
    random.shuffle(own); random.shuffle(gen); n = 0
    for r in own + gen[:120]:
        if n >= want: break
        for o in get(taxon_id=r[4], order_by="random", per_page=per * 2)[:per * 2]:
            if sum(x["truth"] == r[0] for x in out[-per:]) >= per: break
            if (x := rec(o, "toxic", r[6])): out.append(x); n += 1
    print(grp, n, flush=True)
json.dump(out, open("meta2.json", "w"), ensure_ascii=False, indent=0); print("finds", len(out), "photos", sum(len(r["urls"]) for r in out), flush=True)
