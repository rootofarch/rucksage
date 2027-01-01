# Identification benchmark

First measurement, 1 January 2027. It replays the app's recognition on a computer: centre crop, 224 px, BioCLIP 2 (int8),
the app's species list, and its bonus for species known from the country (+3) or continent (+1.5) of the photo.

## Results

762 iNaturalist photos (research grade) posted in 2026, after the model was trained.

| Photos of | Photos | First guess right | In the top five |
|---|---:|---:|---:|
| Random plants | 97 | 85.6% | 88.7% |
| Random mushrooms | 85 | 72.9% | 88.2% |
| Poisonous plants | 208 | 83.2% | 94.2% |
| Poisonous mushrooms | 372 | 60.5% | 85.8% |

**Danger card**

| | Rucksack 0.14.0 | Rucksage |
|---|---:|---:|
| Missing on poisonous mushrooms | 13.7% | 3.2% |
| Missing on poisonous plants | 6.3% | 3.8% |
| Shown without need on harmless mushrooms (72 photos) | 11.1% | 16.7% |

The last row uses the same 72 photos for both versions: species that had no warning in 0.14.0. Three of them belong to
genera that carry a warning now. Without those it is 13.0% of 69 photos, which is what `6_danger_card.py` prints.

**Several photos help.** Combining 2 to 4 photos of the same find raised the first guess on poisonous mushrooms from 57.5%
to 67.1% (252 finds). The app does not do this yet.

## Limits

- The random sets are small. Read those rows as estimates.
- The genus warnings were written after seeing the gaps in the list, and measured on the same photos. A fresh set is needed
  to confirm the danger card numbers.
- iNaturalist labels can be wrong.
- Speed and memory on real phones are not measured here.

## Run it

```
pip install onnxruntime numpy pillow requests
curl -L -o m.onnx https://huggingface.co/chichama/bioclip-2-onnx-int8/resolve/aedd6fb54160bdca757abb027993744604f55323/bioclip2-image-int8.onnx
python 1_fetch.py         # pick photos from iNaturalist (random: a different set each time)
python 2_run.py           # recognise them -> res.json, F.npy
python 3_report.py        # accuracy and missed warnings
python 4_warning_rules.py # compare warning rules
python 5_multi_photo.py   # several photos of one find
python 6_danger_card.py   # danger card: missing or shown without need
```

Run the scripts from this folder. They read the app's data one folder up; set `RUCKSAGE_SRC=/path` to measure another version.

`meta.json` lists link, license and author of every photo, and `res.json` every single result (made with the species list of
Rucksack 0.14.0). To measure the same photos again, skip `1_fetch.py` and download each `url` in `meta.json` to
`img/<id>.jpg`. The photos are not included because most are licensed CC BY-NC.
