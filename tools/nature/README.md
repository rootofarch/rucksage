# Artenliste für die Arterkennung

Reihenfolge (Python 3, `pip install torch open_clip_torch onnx onnxruntime numpy pillow`):

1. `fetch_inat.py 5` – Arten mit mindestens 5 geprüften Beobachtungen in Europa (iNaturalist, deutsche Namen)
2. `gbif_match.py` – Namen, die TreeOfLife nicht kennt, über GBIF auflösen
3. `build_subset.py` – Text-Vektoren aus `txt_emb_species.npy` (TreeOfLife-200M) zuordnen, fehlende mit `txtemb.py` berechnen
4. `build_assets.py` – schreibt `app/src/main/assets/nature/species.emb` und `species.tsv` (inkl. Warnhinweise)

Benötigt `txt_emb_species.json/.npy` aus `huggingface.co/datasets/imageomics/TreeOfLife-200M/embeddings`
und BioCLIP 2 (`huggingface.co/imageomics/bioclip-2`) im Ordner `bioclip2/`.

`prep_ref.py` ist die Referenz für die Bildvorverarbeitung der App, `export_onnx.py` zeigt den
Export des Bild-Teils nach ONNX (int8), `test_onnx.py` prüft Modell und Artenliste mit Testfotos.

## Zusätze: Namen, Essbarkeit, Allergie, Doppelgänger, Fotos (`world/extras.py`, `world/photos.py`)

`extras.py <ordner>` ergänzt `species.tsv` um Spalte 8 (türkischer Name), 9 (`e` in Nachschlagewerken essbar, `x` ungeniessbar
oder heikel) und 10 (Allergie/Haut: `p` Pollen, `s` Stich, `c` Kontakt, `u` Saft und Sonne, `h` Haare, `f` Nahrungsmittel) und
schreibt `similar.tsv`. `photos.py <ordner> 48` schreibt `photos.pack` und `photos.tsv`.

| Daten | Quelle |
|---|---|
| Türkische Namen | iNaturalist (Taxonomie-Archiv), Wikidata und türkische Wikipedia |
| Ungeniessbar | Wikidata P789 (CC0) |
| Essbar | kurze, von Hand geprüfte Liste in `extras.py`. Wikidata allein ist zu unsicher: Es führt z.B. *Lactarius pubescens* als essbar |
| Allergie | WHO/IUIS Allergen Nomenclature (allergen.org), DermNet, Connecticut Agricultural Experiment Station |
| Doppelgänger | iNaturalist «similar species» (Arten, die Menschen dort wirklich verwechseln), nur solche mit Warnhinweis |
| Fotos | iNaturalist, nur CC0, gemeinfrei, CC BY und CC BY-SA |

Unterscheidungsmerkmale (`Distinguish` in `SpeciesExtras.kt`): Milchlinge (wildfooduk.com), Pfifferling/Ölbaumpilz (Missouri
Department of Conservation, University of Florida IFAS), Champignon/Knollenblätterpilz (MDC, Beaty Museum UBC),
Morchel/Lorchel (Bay Area Mycological Society), Bärlauch (BfR, AGES). Hallimasch/Gifthäubling (MDC, Beaty Museum
UBC), Wilde Möhre/Schierling (Penn State, Michigan State und Ohio State University Extension), Perlpilz/Pantherpilz (First Nature,
wildfooduk.com), Parasol und Safranschirmling/Grünsporschirmling (MDC, University of Florida IFAS, University of Colorado),
Beinwell/Fingerhut (Woodland Trust, Cornell, BMJ Case Reports, MSKCC), Heidelbeere/Tollkirsche (BfR, Techniker Krankenkasse),
Holunder/Zwergholunder (Öko-Test, utopia.de), Enzian/Germer (Ann Med Interne 1985, University of Virginia, guterboden.de),
Austernseitling/Ohrförmiger Seitling (First Nature, Messiah University, Beaty Museum UBC). Noch nicht von einer Fachperson geprüft.
