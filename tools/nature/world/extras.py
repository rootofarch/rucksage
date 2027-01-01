"""Adds Turkish name, edibility and allergy columns to species.tsv and writes similar.tsv.

Inputs (not in the repo, see README): VernacularNames-turkish.csv (iNaturalist taxonomy archive),
wd.json (Wikidata: trwiki title w, P1843 c, edibility P789 e), old.tsv (earlier list, column 8 = "e" for food species),
similar.jsonl (iNaturalist similar_species), allergens.csv (WHO/IUIS Allergen Nomenclature, allergen.org).
Usage: python3 extras.py <input dir>"""
import csv, json, sys, collections, os, re
D = sys.argv[1]; A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../../app/src/main/assets/nature/")
rows = [l.rstrip("\n").split("\t") for l in open(A + "species.tsv", encoding="utf-8")]
byid = {r[4]: r[0] for r in rows}; pos = {r[0]: i for i, r in enumerate(rows)}

low = lambda s: s.replace("I", "ı").replace("İ", "i").lower()
up = lambda s: s and ({"i": "İ", "ı": "I"}.get(s[0], s[0].upper()) + s[1:])
def clean(s): return " ".join(re.sub(r"\(.*?\)", "", s).split())
cand = collections.defaultdict(list)          # name -> [(source, turkish)]
for r in csv.DictReader(open(f"{D}/VernacularNames-turkish.csv", encoding="utf-8")):
    if r["id"] in byid: cand[byid[r["id"]]].append(("i", clean(r["vernacularName"])))
wd = json.load(open(f"{D}/wd.json"))
for x in wd:
    for k in "wc":
        if x.get(k): cand[x["n"]].append((k, clean(x[k])))
trname = {}
for n, l in cand.items():
    if n not in pos: continue
    genus = n.split()[0].lower(); latin = {w.lower() for w in n.split()}
    l = [(s, t) for s, t in l if t and len(t) < 50 and low(t) != n.lower() and t.lower() != genus
         and not ({w.lower() for w in t.split()} >= latin) and re.match(r"^[A-Za-zÇĞİÖŞÜçğıöşüâîûÂÎÛ0-9 '’\-.]+$", t)]
    if not l: continue
    score = collections.Counter()
    key = lambda t: low(t).replace(" mantarı", "").replace(" ", "").replace("-", "")
    for s, t in set(l): score[key(t)] += 2 if s == "w" else 1
    trname[n] = up(max(l, key=lambda x: (score[key(x[1])], x[0] == "w"))[1])   # ties: wiki, then first in iNaturalist

ed_wd = collections.defaultdict(set)
for x in wd:
    if x.get("e"): ed_wd[x["n"]].add(x["e"])
BAD = {"inedible mushroom", "poisonous mushroom", "psychoactive mushroom", "edible when cooked", "caution mushroom", "deadly mushroom"}
old = {l.split("\t")[0] for l in open(f"{D}/old.tsv", encoding="utf-8") if l.rstrip("\n").split("\t")[7:8] == ["e"]}
# Wikidata lists poisonous species as food (e.g. Lactarius pubescens), so only these widely known species count as edible.
OK = """Boletus edulis|Boletus aereus|Boletus pinophilus|Boletus reticulatus|Cantharellus cibarius|Craterellus cornucopioides
Craterellus tubaeformis|Craterellus lutescens|Lactarius deliciosus|Lactarius deterrimus|Lactarius salmonicolor|Lactarius sanguifluus
Lactarius semisanguifluus|Lactifluus volemus|Agaricus campestris|Agaricus arvensis|Agaricus bisporus|Coprinus comatus|Hydnum repandum
Pleurotus ostreatus|Pleurotus eryngii|Marasmius oreades|Calocybe gambosa|Calvatia gigantea|Fistulina hepatica|Grifola frondosa
Sparassis crispa|Hericium erinaceus|Hericium coralloides|Lentinula edodes|Flammulina velutipes|Russula cyanoxantha|Russula virescens
Russula vesca|Tuber aestivum|Tuber melanosporum
Rubus idaeus|Rubus fruticosus|Rubus chamaemorus|Fragaria vesca|Vaccinium myrtillus|Vaccinium vitis-idaea|Vaccinium corymbosum|Corylus avellana
Juglans regia|Castanea sativa|Ficus carica|Olea europaea|Vitis vinifera|Malus domestica|Pyrus communis|Prunus avium|Allium ursinum|Allium sativum
Allium cepa|Allium schoenoprasum|Urtica dioica|Taraxacum officinale|Portulaca oleracea|Origanum vulgare|Thymus vulgaris|Thymus serpyllum
Mentha spicata|Melissa officinalis|Salvia officinalis|Salvia rosmarinus|Laurus nobilis|Foeniculum vulgare|Rosa canina|Cornus mas|Morus alba
Morus nigra|Punica granatum|Hippophae rhamnoides|Zea mays|Triticum aestivum|Helianthus tuberosus""".replace("\n", "|").split("|")
missing = [n for n in OK if n not in pos]; assert not missing, missing
# known to cause poisoning but without a warning in the list so far
WARN = {"Lactarius torminosus", "Lactarius pubescens", "Russula nobilis", "Russula luteotacta", "Agaricus moelleri", "Agaricus placomyces", "Caloboletus radicans", "Tapinella atrotomentosa"}
for r in rows:
    if r[0] in WARN and not any(r[5:6]): r[5:] = ["giftig", "poisonous"]
def edible(r):
    if len(r) > 5 and r[5]: return ""               # never together with a warning
    if ed_wd[r[0]] & BAD: return "x"                # inedible or risky
    return "e" if r[0] in OK else ""

# allergy: genera from WHO/IUIS by route of exposure; skin reactions from DermNet and the Connecticut (CAES) plant list
iuis = collections.defaultdict(set)
for r in csv.DictReader(open(f"{D}/allergens.csv", encoding="latin-1")):
    if r["Species"]: iuis[(r["TaxSource"].split()[0], r["TaxOrder"], r["Exposure"])].add(r["Species"].split()[0])
get = lambda k, e, o=None: set().union(*[v for (a, b, c), v in iuis.items() if a == k and c == e and (o is None or b == o)] or [set()])
POLLEN = get("Plantae", "Airway") - {"Catharanthus", "Coffea", "Crocus", "Cocos", "Glycine", "Triplochiton", "Beta"}
STING = get("Animalia", "Injection", "Hymenoptera")
FOOD = get("Plantae", "Food")
HAIR = {"Thaumetopoea"}
SUN = {"Ammi", "Heracleum", "Pastinaca", "Dictamnus", "Ruta"}; SUNSP = {"Ficus carica", "Apium graveolens", "Citrus bergamia"}
SKIN = {"Toxicodendron", "Euphorbia", "Primula", "Ranunculus", "Urtica", "Hedera", "Metopium"}
SKINSP = {"Ailanthus altissima", "Anthemis cotula", "Chelidonium majus", "Daphne mezereum", "Ginkgo biloba", "Hippomane mancinella", "Nerium oleander", "Arctium lappa"}
def allergy(r):
    g = r[0].split()[0]; c = ""
    if r[3] == "Pflanze":
        c += "p" * (g in POLLEN) + "u" * (g in SUN or r[0] in SUNSP) + "c" * (g in SKIN or r[0] in SKINSP)
        c += "f" * (g in FOOD and r[0] in old)
    if r[3] == "Insekt": c += "s" * (g in STING) + "h" * (g in HAIR)
    return c
cnt = collections.Counter()
with open(A + "species.tsv", "w", encoding="utf-8") as f:
    for r in rows:
        r = (r[:7] + [""] * 7)[:7] + [trname.get(r[0], ""), edible(r), allergy(r)]
        cnt["tr"] += bool(r[7]); cnt[f"edibility {r[8]} {r[3]}"] += bool(r[8])
        for a in r[9]: cnt["allergy " + a] += 1
        f.write("\t".join(r).rstrip("\t") + "\n")
print(dict(cnt))

# dangerous species that people really confuse with this one, most frequent first
danger = {r[0] for r in rows if len(r) > 5 and r[5] and "ollen" not in r[6]}
sim = {}
for l in open(f"{D}/similar.jsonl"):
    x = json.loads(l); n = byid.get(x["id"]); tot = sum(c for *_, c in x["s"]) or 1
    d = [(m, c) for _, m, c in x["s"] if m in danger and m in pos and m != n and c >= 2]
    if n and d: sim[n] = [m for m, c in d[:4]]
with open(A + "similar.tsv", "w", encoding="utf-8") as f:
    for n in sorted(sim, key=pos.get): f.write(f"{pos[n]}\t{','.join(str(pos[m]) for m in sim[n])}\n")
print("similar", len(sim), "of", sum(1 for _ in open(f"{D}/similar.jsonl")))
for n in ["Lactarius deliciosus", "Cantharellus cibarius", "Agaricus campestris", "Morchella esculenta", "Allium ursinum", "Boletus edulis", "Macrolepiota procera"]: print(n, trname.get(n), sim.get(n))
