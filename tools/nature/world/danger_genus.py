"""Fill gaps in the warnings of species.tsv and remove edibility data. Run AFTER edible_world.py.

Why: a species without a warning looks safe. In the 0.14.0 list only 4 of 28 Aconitum and 65 of 257 species from
venomous snake genera carried one. Species that have no own warning get a cautious one from their genus.
Edibility (columns 8 and 9) is removed: Rucksage never tells anyone that something can be eaten.

Usage: python3 danger_genus.py [species.tsv]   (can be run repeatedly)
"""
import collections, os, sys

TSV = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../../app/src/main/assets/nature/species.tsv")

SNAKE = ("Giftschlange – gefährlicher Biss", "venomous snake – dangerous bite")
WIDOW = ("Giftiger Biss (Schwarze Witwe)", "venomous bite (black widow)")
BITE = ("Gefährlicher Biss", "dangerous bite")
STING = ("Gefährlicher Stich", "dangerous sting")
SKIN = ("Giftige Haut – nicht anfassen", "poisonous skin – do not touch")
SPINES = ("Giftige Stacheln", "venomous spines")
RASH = ("Starker Hautausschlag bei Berührung", "severe skin rash on contact")
DEADLY_GENUS = ("Gattung mit tödlich giftigen Arten", "genus includes deadly poisonous species")
POISON_GENUS = ("Gattung mit giftigen Arten", "genus includes poisonous species")

GENERA = [
    ({"Reptil"}, SNAKE, """Acanthophis Agkistrodon Aipysurus Aspidelaps Atheris Atractaspis Atropoides Austrelaps Azemiops Bitis
      Bothriechis Bothrocophias Bothrops Bungarus Calliophis Calloselasma Causus Cerastes Cerrophidion Craspedocephalus Crotalus
      Daboia Deinagkistrodon Demansia Dendroaspis Dispholidus Echis Elapsoidea Eristicophis Gloydius Hemachatus Hoplocephalus
      Hydrophis Hypnale Lachesis Laticauda Macrovipera Metlapilcoatlus Micruroides Micrurus Mixcoatlus Montivipera Naja Notechis
      Ophiophagus Ophryacus Ovophis Oxyuranus Porthidium Proatheris Protobothrops Pseudechis Pseudocerastes Pseudonaja Rhabdophis
      Sinomicrurus Sistrurus Thelotornis Trimeresurus Tropidechis Tropidolaemus Vipera Walterinnesia"""),
    ({"Reptil"}, BITE, "Heloderma"),
    ({"Spinnentier"}, WIDOW, "Latrodectus"),
    ({"Spinnentier"}, BITE, "Atrax Hadronyche Loxosceles Phoneutria Sicarius Hexophthalma"),
    ({"Spinnentier"}, STING, "Androctonus Buthacus Buthus Centruroides Hemiscorpius Hottentotta Leiurus Mesobuthus Olivierus Parabuthus Tityus"),
    ({"Weichtier"}, STING, "Conus"),
    ({"Weichtier"}, BITE, "Hapalochlaena"),
    ({"Amphibie"}, SKIN, "Phyllobates"),
    ({"Fisch"}, SPINES, "Pterois Synanceia Trachinus Inimicus"),
    ({"Pflanze"}, DEADLY_GENUS, """Abrus Aconitum Actaea Atropa Brugmansia Cascabela Cerbera Cicuta Colchicum Conium Convallaria
      Coriaria Datura Delphinium Digitalis Gelsemium Gloriosa Hyoscyamus Illicium Mandragora Nerium Oenanthe Ricinus Strychnos
      Taxus Thevetia Toxicoscordion Veratrum"""),
    ({"Pflanze"}, POISON_GENUS, """Adenium Ageratina Anticlea Aristolochia Arum Daphne Dieffenbachia Euphorbia Helleborus Jacobaea
      Jatropha Kalmia Laburnum Rhododendron Scopolia Senecio Zigadenus"""),
    ({"Pflanze"}, RASH, "Toxicodendron"),
    ({"Pilz"}, DEADLY_GENUS, """Amanita Conocybe Cortinarius Galerina Gyromitra Inocybe Inosperma Lepiota Mallocybe Pholiotina
      Pseudosperma"""),
    ({"Pilz"}, POISON_GENUS, """Chlorophyllum Clitocybe Entoloma Hebeloma Hypholoma Omphalotus Panaeolus Paxillus Psilocybe
      Rubroboletus Scleroderma Tricholoma"""),
]
# Species known to be poisonous that had no warning at all
SPECIES = {
    "Ageratina altissima": ("stark giftig", "highly poisonous"),
    "Actaea pachypoda": ("stark giftig", "highly poisonous"),
    "Tricholoma equestre": ("stark giftig", "highly poisonous"),
    "Pleurocybella porrigens": ("tödlich giftig", "deadly poisonous"),
}


def main():
    rows = [l.rstrip("\n").split("\t") for l in open(TSV, encoding="utf-8")]
    rule = {(g, kind): text for kinds, text, names in GENERA for g in names.split() for kind in kinds}
    added = collections.Counter()
    for r in rows:
        r.extend([""] * (7 - len(r)))
        del r[7:]
        text = SPECIES.get(r[0]) or rule.get((r[0].split()[0], r[3]))
        if text and not r[5]:
            r[5], r[6] = text
            added[r[3]] += 1
    with open(TSV, "w", encoding="utf-8") as f:
        for r in rows:
            f.write("\t".join(r).rstrip("\t") + "\n")
    print("warnings added:", dict(added), "| total:", sum(bool(r[5]) for r in rows))


if __name__ == "__main__":
    main()
