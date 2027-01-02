"""Warnings for well-known poisonous plants that had none. Found when a test photo of wild garlic was taken for star-of-Bethlehem
(Ornithogalum umbellatum) and no warning appeared. Run after danger_more.py; can be run repeatedly.

Main sources (read in January 2027):
- RHS, Potentially harmful garden plants (mirrors the list of the Horticultural Trades Association): "toxic/harmful if eaten"
- University of California ANR Publication 8560, Poisonous Plants (2016), by a former director of the California Poison Control System
Additional:
- Drimia: cardiac glycosides, a death after two bulbs (J Toxicol Clin Toxicol 1995;33:83; calpoison.org)
- Xanthium: carboxyatractyloside in seeds and seedlings, deaths (Ann Trop Paediatr 2005, 10.1179/146532805X45728)
- Calotropis: heart poison (J Family Med Prim Care 2020;9:4444)
- Crotalaria, Heliotropium, Cynoglossum, Echium, Symphytum, Trichodesma: liver poisons (WHO IPCS HSG 26; PMC5198550)
- Lycoris, Clivia, Haemanthus, Leucojum, Pancratium, Hymenocallis, Crinum, Nerine: lycorine, bulbs mistaken for onions (Tokyo Food Safety
  Information Center; Japanese Ministry of Health; NC State Extension; PMC7648252)
- Sanguinaria ("high severity"), Symplocarpus ("medium"): NC State Extension. Menispermum: mistaken for grapes (MSU Extension E1662)
- Caltha, Baptisia, Caulophyllum: University of Vermont Extension OH63. Erythrina seeds: UC ANR
- Hapalopilus: polyporic acid, attacks nerves and kidneys (PMC4057534). Sarcosphaera: arsenic. Verpa, Disciotis, Helvella: like Morchella
Contact irritants and hay fever are not in here (see extras.py), and neither are plants that only harm animals."""
import csv, os
R = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../../"); TSV = R + "app/src/main/assets/nature/species.tsv"
GENUS = {"genus includes poisonous species": """Acokanthera Adonis Aesculus Agapanthus Aglaonema Agrostemma Allamanda Alocasia Amaryllis Anemone Anemonastrum
  Anemonoides Anthurium Arisaema Arisarum Asarum Asclepias Baptisia Boophone Brunfelsia Bryonia Buxus Caladium Calla Caltha Calycanthus Catharanthus Caulophyllum Cestrum
  Chelidonium Clematis Clivia Colocasia Consolida Crinum Crotalaria Cyclamen Cynoglossum Cytisus Dicentra Dracunculus Duranta Echium Epipremnum Euonymus Frangula
  Galanthus Genista Haemanthus Hedera Heliotropium Hippeastrum Hyacinthoides Hyacinthus Hymenocallis Ilex Iris Juniperus Lamprocapnos Lantana Lathyrus Leucojum Ligustrum
  Lobelia Lupinus Lycoris Lysichiton Melia Menispermum Mirabilis Monstera Nandina Narcissus Nerine Ornithogalum Pancratium Paris Philodendron Phytolacca Pieris Pistia
  Podophyllum Polygonatum Pulsatilla Ranunculus Rhamnus Robinia Sauromatum Scilla Sophora Dermatophyllum Spartium Spathiphyllum Symphoricarpos Symphytum Symplocarpus
  Syngonium Thermopsis Thuja Trichodesma Tulipa Vinca Viscum Phoradendron Wisteria Zamioculcas Zantedeschia Zephyranthes Mercurialis Hura""",
 "genus includes deadly poisonous species": "Drimia Xanthium Calotropis", "seeds poisonous": "Erythrina", "poisonous": "Pteridium Sanguinaria Hapalopilus",
 "poisonous when raw": "Verpa Disciotis Helvella"}
GENUS = {g: t for t, names in GENUS.items() for g in names.split()}
SPECIES = {"Drimia maritima": "deadly poisonous", "Xanthium strumarium": "seeds deadly poisonous", "Xanthium orientale": "seeds deadly poisonous", "Calotropis procera": "highly poisonous", "Calotropis gigantea": "highly poisonous",
  "Sarcosphaera coronaria": "poisonous", "Dioscorea communis": "poisonous", "Alkekengi officinarum": "poisonous", "Tanacetum vulgare": "poisonous", "Teucrium chamaedrys": "poisonous", "Papaver somniferum": "poisonous",
  "Prunus lusitanica": "poisonous", "Menispermum canadense": "berries poisonous", "Styphnolobium japonicum": "poisonous", "Ipomoea tricolor": "seeds poisonous", "Ipomoea purpurea": "seeds poisonous", "Ipomoea alba": "seeds poisonous"}
SPECIES |= {" ".join(s.split()): "poisonous" for s in """Ornithogalum umbellatum|Ornithogalum nutans|Ornithogalum thyrsoides|Narcissus pseudonarcissus|Narcissus poeticus|Narcissus tazetta|Galanthus nivalis|Leucojum vernum|Leucojum aestivum|Lycoris radiata|Pancratium maritimum
  |Hyacinthoides non-scripta|Hyacinthoides hispanica|Hedera helix|Ligustrum vulgare|Buxus sempervirens|Anemonoides nemorosa|Anemonoides ranunculoides|Pulsatilla vulgaris|Ranunculus acris|Ranunculus sceleratus|Ranunculus bulbosus|Caltha palustris|Adonis vernalis|Adonis aestivalis
  |Chelidonium majus|Lupinus polyphyllus|Agrostemma githago|Asarum europaeum|Calla palustris|Arisaema triphyllum|Symplocarpus foetidus|Iris pseudacorus|Mirabilis jalapa|Polygonatum multiflorum|Polygonatum odoratum|Wisteria sinensis|Viscum album|Vinca major|Vinca minor|Catharanthus roseus
  |Cytisus scoparius|Spartium junceum|Dermatophyllum secundiflorum|Bryonia dioica|Bryonia alba|Euonymus europaeus|Frangula alnus|Rhamnus cathartica|Symphoricarpos albus|Zantedeschia aethiopica|Alocasia macrorrhizos|Symphytum officinale|Echium vulgare|Echium plantagineum|Heliotropium europaeum|Heliotropium indicum
  |Cynoglossum officinale|Crotalaria spectabilis|Crotalaria retusa|Paris quadrifolia|Paris polyphylla|Mercurialis perennis|Mercurialis annua|Thuja occidentalis|Thuja plicata|Asclepias curassavica|Asclepias syriaca|Dracunculus vulgaris|Lysichiton americanus""".replace("\n", "").split("|") if s.strip()}
NOT = {"Juniperus communis", "Lathyrus sativus", "Lathyrus tuberosus"}   # eaten by people; Colocasia esculenta keeps its warning: poisonous raw

def main():
    rows = [l.rstrip("\n").split("\t") for l in open(TSV, encoding="utf-8")]; german = {r[6]: r[5] for r in rows if len(r) > 6 and r[6]}; n = 0; names = {r[0] for r in rows}
    missing = [t for t in set(GENUS.values()) | set(SPECIES.values()) if t not in german]; assert not missing, missing
    print("not on the list:", sorted(s for s in SPECIES if s not in names))
    for r in rows:
        w = SPECIES.get(r[0]) or GENUS.get(r[0].split()[0])
        if not w or r[3] not in ("Pflanze", "Pilz") or r[0] in NOT or (len(r) > 6 and r[5]): continue
        r.extend([""] * (7 - len(r))); r[5], r[6] = german[w], w; n += 1
        if len(r) > 8 and r[8] == "e": r[8] = ""; print("no longer listed as edible:", r[0])
    open(TSV, "w", encoding="utf-8").write("".join("\t".join(r).rstrip("\t") + "\n" for r in rows)); print("warnings added:", n)
    # the fixed test set uses the same list for its labels
    p = R + "benchmark/v3/finds.csv"; warn = {r[0]: r[6] for r in rows if len(r) > 6 and r[6]}; f = list(csv.DictReader(open(p, encoding="utf8"))); k = 0
    for r in f:
        if r["species"] in warn and r["poisonous"] == "0": r["poisonous"], r["warning"] = "1", warn[r["species"]]; k += 1
    with open(p, "w", newline="", encoding="utf8") as o: w = csv.DictWriter(o, f[0].keys()); w.writeheader(); w.writerows(f)
    print("test photos that now count as poisonous:", k)

if __name__ == "__main__": main()
