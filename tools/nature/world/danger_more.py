"""Warnings that were missing, found with benchmark/v3/confusions.py: sister species of a poisonous one that had no warning themselves.
Run after extras.py; can be run repeatedly.

- Morchella: raw or undercooked morels make ill (FDA 2023, Montana DPHHS, PMC12820934)
- Sambucus: cyanogenic glycosides, never eat the berries raw (Oregon State University EM 9446, CDC MMWR 1984, UC SAREP)
- Laetiporus: many reports of illness, mostly raw or nearly raw (mykoweb.com, Beaty Museum UBC)
- Armillaria, Desarmillaria: as Armillaria mellea, among the mushrooms with the most adverse reactions (Benjamin, Fungi 10:3, 2017)
- Gymnopilus: several species contain psilocybin (Frontiers in Forests and Global Change 2022, 813998)
- Leucocoprinus: genus of L. birnbaumii and others
- Nicotiana: N. glauca has killed people who took it for a vegetable (J Med Toxicol 2010, 10.1007/s13181-010-0102-x; J Forensic Sci 2000)
- Solandra: tropane alkaloids (Hong Kong Hospital Authority, Queensland Poisons Information Centre)
- Eranthis hyemalis: cardiac glycosides (horsedvm.com)
- Solanum: nightshades apart from the food plants; S. dulcamara, S. nigrum and S. pseudocapsicum were on the list already
- Lantana strigocamara: the cultivated plant that is usually called L. camara"""
import os
TSV = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../../app/src/main/assets/nature/species.tsv")
GENUS = dict(Morchella="poisonous when raw", Sambucus="berries poisonous when raw", Laetiporus="poisonous when raw", Armillaria="poisonous when raw", Desarmillaria="poisonous when raw",
             Gymnopilus="genus includes poisonous species", Leucocoprinus="genus includes poisonous species",
             Nicotiana="genus includes deadly poisonous species", Solandra="highly poisonous", Solanum="genus includes poisonous species")
FOOD = {"Solanum " + x for x in "lycopersicum tuberosum melongena betaceum quitoense torvum aethiopicum muricatum".split()}
SPECIES = {"Nicotiana glauca": "deadly poisonous", "Eranthis hyemalis": "poisonous", "Lantana strigocamara": "poisonous berries and leaves"}
rows = [l.rstrip("\n").split("\t") for l in open(TSV, encoding="utf-8")]; german = {r[6]: r[5] for r in rows if len(r) > 6 and r[6]}; n = 0
for r in rows:
    w = SPECIES.get(r[0]) or (GENUS.get(r[0].split()[0]) if r[3] in ("Pilz", "Pflanze") else None)
    if not w or r[0] in FOOD or (len(r) > 6 and r[5]): continue
    r.extend([""] * (7 - len(r))); r[5], r[6] = german[w], w; n += 1
    if len(r) > 8 and r[8] == "e": r[8] = ""; print("no longer listed as edible:", r[0])
    print(r[0], "-", w)
open(TSV, "w", encoding="utf-8").write("".join("\t".join(r).rstrip("\t") + "\n" for r in rows)); print("warnings added:", n)
