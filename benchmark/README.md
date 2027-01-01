# Identification benchmark

**The current measurement is [v3](v3/README.md): 6,044 balanced photos, [results as a page](https://rootofarch.github.io/rucksage/results/),
one command to repeat it.** Below are the two earlier sets, kept as they were. Their scripts use the weights of version 0.2.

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
to 67.1% (252 finds). The app does this since v0.2: up to 4 photos, mean of the image vectors.

**Edible species.** The list marks 77 well-known species as edible, and the result screen repeats that only for a sure result
without any dangerous suggestion. On 580 photos of poisonous plants and mushrooms this happened 0 times; 7 times the first
guess was one of these species.

**Saying "I do not know".** Below 50% probability the species was right for 27% of the photos, the genus for 54%. So the app
then names the genus at most, not a species. From 85% on, the species was right for 95%.

## Second set (v2): 2,301 finds, 4,595 photos

Collected on 1 January 2027 from photos posted in 2026, without overlap with the first set. Every species belongs to one half:
rules were chosen on "tune" and are reported on "test", so the app never saw the test species while its rules were set.

**Warnings** (test half). The app now looks at the 20 most likely species and warns in two levels.

| | Old rule | New rule |
|---|---:|---:|
| No warning on poisonous mushrooms (343) | 2.6% | 0.9% |
| No warning on poisonous plants (215) | 2.3% | 1.4% |
| Needless warning on harmless mushrooms (278) | 9.0% | 13.3% |
| Needless warning on harmless plants (210) | 1.4% | 3.3% |
| Deadly mushroom shown as less than deadly (58) | | 5.2% |

**"Sure" starts at 95% now** (was 85%). Right when sure: 98.6% on random finds, 96.6% on poisonous ones (genus 99%). The goal
of 97% on poisonous finds was met on the tune half (97.7%) and narrowly missed here.

We kept the limit at 95%. On the tune half a stricter one did not help: from 98% on, "sure" was right in 97.1% of the poisonous
finds instead of 97.7%, and it was said for 15% of them instead of 25%. What remains is mostly a sister species of the same genus.
For safety it matters more whether a warning appears: of 370 poisonous finds the app was sure about, 9 had the wrong name, and 3
of those showed no warning (both halves together).

**Several photos** (539 finds): first guess 68.8% with one photo, 73.5% with all of them, and no poisonous find without a
warning (281). On poisonous mushrooms the first guess stays below the goal of 70%.

**Photo quality.** Blurring a photo by 1% of its width lowers the first guess from 72.5% to 43.3% (120 photos). The app points out
blurry and very dark photos. On 300 photos of objects it was never sure. It says that it sees no living thing below a similarity
of 0.69, which more than 99% of the real finds exceed. Animals are not in this test.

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
python 7_gate.py          # fails if the safety numbers get worse (limits.json)

python 2b_run_v2.py          # second set from meta2.json (made by 1b_fetch_v2.py)
python 8_warning_levels.py   # choose thresholds on "tune", report on "test"
python 10_sure_level.py      # would a stricter limit for "sure" help?
python 9_photo_quality.py DIR # blur, darkness, objects (DIR: imagenette2-320/val)
```

Run the scripts from this folder. They read the app's data one folder up; set `RUCKSAGE_SRC=/path` to measure another version.

`meta.json` lists link, license and author of every photo, and `res.json` every single result (made with the species list of
Rucksack 0.14.0). To measure the same photos again, skip `1_fetch.py` and download each `url` in `meta.json` to
`img/<id>.jpg`. The photos are not included because most are licensed CC BY-NC.
