# Species list for the recognition

Order (Python 3, `pip install torch open_clip_torch onnx onnxruntime numpy pillow`):

1. `fetch_inat.py 5` – species with at least 5 verified observations in Europe (iNaturalist, German names)
2. `gbif_match.py` – resolve names that TreeOfLife does not know through GBIF
3. `build_subset.py` – assign text vectors from `txt_emb_species.npy` (TreeOfLife-200M), compute missing ones with `txtemb.py`
4. `build_assets.py` – writes `app/src/main/assets/nature/species.emb` and `species.tsv` (with warnings)

Needs `txt_emb_species.json/.npy` from `huggingface.co/datasets/imageomics/TreeOfLife-200M/embeddings`
and BioCLIP 2 (`huggingface.co/imageomics/bioclip-2`) in the folder `bioclip2/`.

`prep_ref.py` is the reference for the app's image preprocessing, `export_onnx.py` shows how the image part is
exported to ONNX (int8), `test_onnx.py` checks model and species list with test photos.

## Additions: names, edibility, allergy, look-alikes, photos (`world/extras.py`, `world/photos.py`)

`extras.py <folder>` adds column 8 (Turkish name), 9 (`e` edible in reference works, `x` inedible or doubtful) and
10 (allergy/skin: `p` pollen, `s` sting, `c` contact, `u` sap and sun, `h` hairs, `f` food) to `species.tsv` and
writes `similar.tsv`. `photos.py <folder> 48` writes `photos.pack` and `photos.tsv`.

| Data | Source |
|---|---|
| Turkish names | iNaturalist (taxonomy archive), Wikidata and Turkish Wikipedia |
| Inedible | Wikidata P789 (CC0) |
| Edible | short list checked by hand in `extras.py`. Wikidata alone is too unreliable: it lists e.g. *Lactarius pubescens* as edible |
| Allergy | WHO/IUIS Allergen Nomenclature (allergen.org), DermNet, Connecticut Agricultural Experiment Station |
| Look-alikes | iNaturalist «similar species» (species people really confuse there), only those with a warning |
| Photos | iNaturalist, only CC0, public domain, CC BY and CC BY-SA |

Distinguishing features (`Distinguish` in `SpeciesExtras.kt`): milk caps (wildfooduk.com), chanterelle/jack-o'-lantern (Missouri
Department of Conservation, University of Florida IFAS), field mushroom/death cap (MDC, Beaty Museum UBC),
morel/false morel (Bay Area Mycological Society), wild garlic (BfR, AGES), honey fungus/funeral bell (MDC, Beaty Museum
UBC), wild carrot/hemlock (Penn State, Michigan State and Ohio State University Extension), blusher/panther cap (First Nature,
wildfooduk.com), parasol and shaggy parasol/green-spored parasol (MDC, University of Florida IFAS, University of Colorado),
comfrey/foxglove (Woodland Trust, Cornell, BMJ Case Reports, MSKCC), bilberry/deadly nightshade (BfR, Techniker Krankenkasse),
elder/dwarf elder (Öko-Test, utopia.de), gentian/false hellebore (Ann Med Interne 1985, University of Virginia, guterboden.de),
oyster mushroom/angel wings (First Nature, Messiah University, Beaty Museum UBC). Not yet checked by an expert.
