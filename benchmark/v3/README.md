# The v3 test set

6,044 iNaturalist finds of 2,907 plants and fungi, posted in 2026, one photo each. Balanced over 6 continents, 4 quarters of the
year, plants and fungi, poisonous and other species (64 finds per combination where iNaturalist had them, two per species at
most). The results are on [this page](https://rootofarch.github.io/rucksage/results/).

## Repeat it

```
pip install numpy onnxruntime pillow
python ../../tools/packs.py fetch    # species tables and Lite, 190 MB
python measure.py --fresh    # model (307 MB) and photos (about 1 GB), one to two hours
python measure.py            # only the scoring, from the stored image vectors: a few minutes
python measure.py --lite     # the small model
```

We tried it on a fresh machine: all rates stayed within about half a percentage point, but the first guess differed on 273 of the 6,044 photos, because the compressed model rounds differently from one processor to another.

It prints the tables and writes `results.csv` (every answer) and `summary.json`. `RUCKSAGE_SRC=/path` measures the species list of
another version, `RUCKSAGE_VERSION=0.2` uses the weights of 0.2.

## Files

| | |
|---|---|
| `finds.csv` | the fixed set: species, place, month, half, license, author, link to the photo |
| `vectors.npz`, `vectors_lite.npz` | what each model makes of each photo, half precision |
| `identify.py`, `score.py`, `measure.py` | the app's identification in Python, the counting, the one command |
| `gate.py`, `limits.json` | CI fails when warnings are missing more often or "quite sure" becomes less reliable |
| `calibrate.py` | fits the weights behind the percentages on the "tune" half -> `calibration.json` |
| `confusions.py` | poisonous species taken for others -> `confusions.json`; `--app` adds them to the app's look-alikes |
| `compare.py`, `finds_sea.csv` | other offline models on the same photos -> `compare.json` |
| `page.py` | builds `docs/results/` |
| `collect.py`, `collect_sea.py` | how the photos were chosen; not needed to repeat the measurement |
| `kaggle/` | packs the set for Kaggle: links and vectors instead of photos, and a starter notebook |

## Rules we follow

- Every species is in one half. Rules are chosen on `tune` and reported on `test`. The halves are the same as in v2, so species
  that were used to choose rules before are in `tune` here too.
- No find, and no observer-species pair, from the earlier sets.
- `poisonous` follows the app's species list. We corrected the list after this measurement showed gaps (208 species, see
  `tools/nature/world/danger_more.py`); all versions are scored with the corrected labels. In 0.4 another 1,582 species got a warning (`danger_garden.py`), and 117 photos changed sides.
- The photos are not in this repository. They belong to their authors, and most are CC BY-NC.
