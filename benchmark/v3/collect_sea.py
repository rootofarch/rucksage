"""Extra set for the comparison with OpenWild: its photo identification only covers Southeast Asia (December 2026).
Same rules as collect.py, 5 countries x plants/fungi x poisonous/other. Writes finds_sea.csv."""
import csv, json, random
src = open("collect.py").read().split("for group, de in")[0]; exec(src)
seen |= {int(r["id"]) for r in csv.DictReader(open("finds.csv"))}; random.seed(20270104)
for cc, pl in (("TH", 6967), ("VN", 6847), ("PH", 6873), ("MY", 7155), ("ID", 6966)):
    for group, de in (("Fungi", "Pilz"), ("Plantae", "Pflanze")):
        ids = [r[4] for r in rows if r[3] == de and len(r) > 6 and r[6] and r[4]]
        for toxic in (True, False):
            key = (cc, "all", group, toxic); cells[key] = {}; PER = 30
            for tries in range(14 if toxic else 4):
                if sum(cells[key].values()) >= PER: break
                kw = dict(place_id=pl); kw.update(taxon_id=",".join(random.sample(ids, min(180, len(ids))))) if toxic else kw.update(iconic_taxa=group)
                r = get(**kw); random.shuffle(r)
                for o in r: add(o, *key)
            print(key, sum(cells[key].values()), flush=True)
with open("finds_sea.csv", "w", newline="", encoding="utf8") as f: w = csv.DictWriter(f, out[0].keys()); w.writeheader(); w.writerows(out)
print(len(out))
