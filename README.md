<p align="center"><a href="https://rootofarch.github.io/rucksage/"><img src="docs/img/logo.svg" width="128" height="128" alt="Rucksage logo: a backpack with a mushroom, a leaf, a magnifier and a compass cut out of it"></a></p>

<h1 align="center">Rucksage</h1>

<p align="center"><b>Know what you're looking at. Offline.</b><br>
<a href="https://rootofarch.github.io/rucksage/">Website</a> · <a href="benchmark/README.md">Benchmark</a> · <a href="LICENSE">GPL-3.0</a></p>

Rucksage is an Android app that identifies plants, fungi and animals from a photo, without internet. Maps, an emergency
handbook and reference works work offline too. The recognition model and the AI assistant are optional downloads: the app
is useful without them.

- **It warns, it never approves.** Rucksage shows what a species might be, what is dangerous about it and which poisonous
  species look like it, with example photos to compare. For 77 well-known species it mentions that reference works list
  them as edible, always with the note that a photo is no reason to eat anything.
- **It stays on your phone.** No account, no tracking. The internet is only used for downloads you start yourself, and
  downloads wait for Wi-Fi unless you allow mobile data. Online AI (Gemini, with your own key) and an online map exist as
  options. Both are off until you turn them on, and the app first says what leaves the phone.
- **It fits older phones.** Two recognition packages: Full (410 MB, about 90,000 species) and Lite (40 MB, plants and fungi only).
  The app looks at your phone and recommends one. On our test photos Full names the right species in 77%, Lite in 70%.
- **It is measured in the open.** On photos of poisonous mushrooms the first guess is the right species 78% of the time, and no
  warning appears in 0.9% (648 photos of species that were not used to set the rules).
  [All results](https://rootofarch.github.io/rucksage/results/), and [how to repeat them](benchmark/v3/README.md)

**[Download Rucksage 0.4.0 (APK, 47 MB)](https://github.com/rootofarch/rucksage/releases/download/v0.4.0/Rucksage-0.4.0.apk)** · [What is new](https://github.com/rootofarch/rucksage/releases/tag/v0.4.0)

Android 10 or newer, 64-bit ARM. Android asks once whether your browser may install apps. Rucksage is in early development;
you can also build it yourself, see [Building](#building).

## What it looks like

<p align="center">
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-home-dark.webp"><img src="docs/img/screen-home-light.webp" width="19%" alt="Drawing: home screen with the take photo button, map, species and handbook"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-result-dark.webp"><img src="docs/img/screen-result-light.webp" width="19%" alt="Drawing: fly agaric result with a poison warning"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-unknown-dark.webp"><img src="docs/img/screen-unknown-light.webp" width="19%" alt="Drawing: result I do not know with the warning to treat it as deadly"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-lookalikes-dark.webp"><img src="docs/img/screen-lookalikes-light.webp" width="19%" alt="Drawing: saffron milkcap with its poisonous look-alikes and how to tell them apart"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-finds-dark.webp"><img src="docs/img/screen-finds-light.webp" width="19%" alt="Drawing: saved finds on the map, with the card of a fly agaric"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-maps-dark.webp"><img src="docs/img/screen-maps-light.webp" width="19%" alt="Drawing: offline map downloads and emergency places"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-library-dark.webp"><img src="docs/img/screen-library-light.webp" width="19%" alt="Drawing: library with the emergency handbook"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-emergency-dark.webp"><img src="docs/img/screen-emergency-light.webp" width="19%" alt="Drawing: a question about poisoning is answered with the handbook chapter"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-ai-dark.webp"><img src="docs/img/screen-ai-light.webp" width="19%" alt="Drawing: optional AI assistant with models to download"></picture>
<picture><source media="(prefers-color-scheme: dark)" srcset="docs/img/screen-setup-dark.webp"><img src="docs/img/screen-setup-light.webp" width="19%" alt="Drawing: first start with the two recognition packages"></picture>
</p>

These are drawings of the app, made with the colours and texts of the app; they follow
your light or dark theme. The mushrooms in them are drawn, the app shows your photo and real example photos. The script is in
[`tools/drawings`](tools/drawings/draw.py).

The interface is available in 11 languages: English, German, Chinese, Hindi, Spanish, Arabic (right to left), French,
Bengali, Portuguese, Russian and Turkish. The handbook exists in English, German and Turkish. Species names:
English, German, and Turkish for about 10,000 species.

## Requirements

Android 10 or newer, 64-bit ARM. Lite is recommended for phones with less than 4 GB of memory.

## Features

| Area | What it does | Technology |
|---|---|---|
| **Knowledge** | Download Wikipedia, Wikivoyage, dictionaries, Gutenberg books and much more from the official Kiwix catalog and read them offline, including full-text search. Optionally share them over Wi-Fi or hotspot with other devices. | [libzim/libkiwix](https://github.com/kiwix/libkiwix) (ZIM files read directly into the WebView; the Kiwix server is only used for Wi-Fi sharing) |
| **Map** | Choose countries (every country in the world, whole continents, a world overview or a custom area) in three detail levels; your own location via GPS. | [MapLibre Native](https://github.com/maplibre/maplibre-native), map data from [Protomaps](https://protomaps.com) (OpenStreetMap) |
| **Nature** | Identify plants, fungi and animals by photo (about 93,000 species worldwide; species from the country of the photo or your location are preferred), with warnings for poisonous and dangerous species and a link to the Wikipedia article. The result can also be passed to the AI. | [BioCLIP 2](https://imageomics.github.io/bioclip-2/) (image encoder as ONNX, int8), or our smaller model Lite, via [ONNX Runtime](https://onnxruntime.ai) |
| **Search** | Search places, streets, house numbers (detail level "Maximum" only), shops and facilities as well as emergency places – completely offline. The search index is built once in the background after a map download, starting with the map around the current view. House numbers are stored in the maps without street names and are assigned to the nearest street. | Vector tiles of the maps (own MVT reader `search/Mvt.kt`), SQLite FTS4 (`search/SearchIndex.kt`) |
| **Emergency places** | Hospitals, doctors, pharmacies, drugstores, defibrillators, ambulance/fire/police stations, shelters, bunkers and emergency meeting points as symbols on the map – worldwide, per country or whole continent, loaded automatically with the country maps. From zoom 12 all places are shown, even when close together. | OpenStreetMap: first a ready-made file per country (built monthly with GitHub Actions from the OSM planet file, see [`tools/places/README.md`](tools/places/README.md)), otherwise the Overpass API (small boxes, alternating servers, split further when overloaded; nearest countries first); stored offline |
| **My finds** | Save an identification with its photos, place and a note, see it on the map, export it as GPX, GeoJSON or a ZIP with photos. Everything stays on the phone until you export it. | One JSON file in the app's private storage |
| **What lives where?** | Plants, fungi and animals per country (most common first, dangerous ones marked), with quick filters for poisonous plants/fungi and dangerous animals; per species the distribution on the map, articles from the library and a question to the AI. For questions like "Which poisonous plants are there in Italy?" the AI gets the species list as a source. | GBIF observations since 2000 for 239 countries, bundled as `assets/nature/range.bin` (`tools/nature/build_range.py`). Extra poisonous-mushroom warnings from Wikidata (CC0); genus-level warnings fill the gaps (`tools/nature/world/danger_genus.py`) |
| **Emergency handbook** | 12 short, reviewed chapters (fire without a lighter, water, emergency signals, hypothermia, orientation, bivouac, first aid, ticks, thunderstorms, snakebite, poisoning). Always readable under "Knowledge", and the AI relies on it for these topics. | `assets/notfall/handbook_en.txt`, German `handbuch.txt` |
| **AI** | Local language model (Qwen 3.5, Gemma 4) running entirely on the phone. It answers only from sources (handbook, species data, installed library) and cites them; without a source it says that it does not know. Emergencies show the handbook chapter itself, and questions about eating something get a fixed answer. Tested with [200 questions](benchmark/ai/README.md). | [llama.cpp](https://github.com/ggml-org/llama.cpp) (version `b12871`) via JNI |

> Rucksage is a tool for self-help. Its content – handbook, reference works, AI answers, species recognition and
> maps – may be incomplete, outdated or wrong. It does not replace medical advice, first-aid training or an expert
> identification of plants and mushrooms. Never eat anything based on the app alone.

## How the offline maps work

Protomaps builds a world map every day as a single PMTiles file (~140 GB). Using HTTP range requests, the app
reads only the directory and the tiles of the selected area and writes them into its own small PMTiles file
(`maps/pm/Extractor.kt`):

- The area (country outline from Natural Earth, ~3 km buffer) is drawn onto a tile grid; thanks to the Hilbert
  curve, each grid cell becomes one contiguous range of tile IDs.
- Only the affected leaf directories are loaded, identical tiles (sea, empty land) are stored only once, and
  neighbouring tiles are fetched in large requests (up to 8 MB) in parallel.
- Interrupted downloads resume; they are based on the same daily version of the world map.

A small server inside the app (`maps/MapTileServer.kt`, 127.0.0.1 only) serves the style, fonts, symbols and
tiles from all files to the map. Every detail level is its own source, so less detailed areas stay visible
when zooming in.

Detail levels: Overview (up to zoom 10), Detailed (up to zoom 14, recommended), Maximum (up to zoom 15, with every
building and all shops, about twice the size). Estimated sizes per country are in `assets/maps/sizes.json`
(computed with `SIZES=1 ./gradlew testReleaseUnitTest --tests '*SizeTableTest'`).

## How species recognition works

BioCLIP 2 is a CLIP model (ViT-L/14) trained on 214 million nature photos with species names. Photos and species
names end up in the same 768-dimensional space: the app only runs the photo through the model
(`nature/Encoder.kt`, ~0.3 s) and compares it with precomputed vectors of all species
(int8, downloaded with the model). Common species and species of the country get a head start; the weights come from
[`benchmark/v3`](benchmark/v3/README.md).

- **Full** uses two lists. The first has a text vector for every species and decides whether it is a plant or fungus at all. The
  second then says which one; it mixes the text vector with the average of real photos of the species.
- **Lite** is a TinyViT with 21 million weights. It learned to see like BioCLIP 2 from about one million iNaturalist photos,
  none of them from the test set. Scripts in [`tools/lite`](tools/lite).
- The files are in the branch [`packs`](https://github.com/rootofarch/rucksage/tree/packs), pinned to one commit and checked with SHA-256.

- Species list: all species with at least 5 research-grade observations in Europe on iNaturalist, plus worldwide
  all plants, fungi and invertebrates with at least 200 and all vertebrates with at least 100 research-grade
  observations, and a list of dangerous species (scripts in `tools/nature/world/`). English and German names come
  from there, warnings exist in both languages, synonyms are resolved via GBIF. The text vectors come from
  `txt_emb_species.npy` of TreeOfLife-200M; missing ones are computed in the same format with the text encoder of
  BioCLIP 2. Scripts in `tools/nature/`.
- The app downloads the model (307 MB) from one of three Hugging Face mirrors, pinned to a fixed revision and
  checked with SHA-256. All three were tested against the original model.

## How downloads work

The app downloads Wikipedia and models itself (`core/SegmentedDownload.kt`) instead of using Android's
DownloadManager: in 16 MB requests over 6–8 connections at once. For Kiwix files it reads the Metalink file
(`.meta4`) with all mirror servers and a SHA-1 checksum per 4 MB piece, briefly measures the speed of every server
and distributes the work accordingly (at most 4 connections per server). Every piece is verified before it is
saved; progress is saved continuously, so an interruption costs almost nothing. Test: 732 MB in 13 s (55 MB/s,
5 servers at once).

## Building

Requirements: JDK 17+, Android SDK (platform 36, build tools 36), NDK `28.2.13676358`, CMake `3.31.6`.

```bash
./scripts/fetch-llama.sh          # fetch llama.cpp into third_party/
python3 tools/packs.py fetch      # only for the tests: species tables, example photos, Lite
./gradlew :app:assembleRelease    # or assembleDebug
```

Signing is optional and configured through environment variables (`RUCKSAGE_KEYSTORE`,
`RUCKSAGE_KEYSTORE_PASSWORD`, `RUCKSAGE_KEY_ALIAS`, `RUCKSAGE_KEY_PASSWORD`). The signing key itself is not part of
this repository. Without a key you get an unsigned release APK; `assembleDebug` is always installable.

On GitHub, `.github/workflows/build.yml` builds the APKs automatically, and `.github/workflows/places.yml`
prepares the emergency places once a month.

## Structure

```
app/src/main/cpp/            engine.cpp (llama.cpp chat with prefix cache), jni.cpp
app/src/main/java/app/rucksage/
  ai/       AiEngine (chat), AnswerPlan (handbook, fixed answer, sources or «I do not know»), Urgent, EatingGuard,
            LlamaNative, Models (recommendations)
  finds/    saved finds: FindStore, FindRecorder (location), FindExport (GPX, GeoJSON, ZIP)
  nature/   NatureEngine (download, identification), Encoder (ONNX), SpeciesTable, Preprocess
  wiki/     WikiLibrary (ZIM files, search, sharing), ZimWeb (articles for the WebView), KiwixCatalog, TextTools
  maps/     MapLibrary, MapTileServer, pm/ (PMTiles reading and extraction)
  places/   emergency places (download, parsing, map layer data)
  search/   offline search (MVT reader, SQLite index)
  core/     Downloads, SegmentedDownload (several connections/servers), Metalink, Storage,
            Lang (language; texts are written as tr("English") in the code, all other languages
            live in assets/i18n/<code>.json keyed by the English text, placeholders {0} {1} …), AppSettings
  ui/       Compose UI (home, knowledge, map, nature, AI), settings, GuideView (handbook), consent
tools/nature/                scripts for the species list and recognition tests (Python)
tools/places/                monthly emergency places per country (Python, osmium)
tools/i18n/                  translation tables
```

Storage on the phone: `Android/data/app.rucksage/files/zim` and `…/models`. You can also copy your own ZIM or
GGUF files there (e.g. via USB from a PC).

Important: when the app is uninstalled, Android deletes these folders too. Always install updates over the
existing app (same signing key) instead of uninstalling first.

## License

GPL-3.0 (because of libkiwix). Components: libkiwix/libzim (GPL-3.0), llama.cpp (MIT), MapLibre Native (BSD-2),
map data and emergency places © OpenStreetMap contributors (ODbL) via Protomaps and planet.openstreetmap.org /
Overpass API, map style @protomaps/basemaps (BSD-3), Noto Sans fonts (OFL), icons (MIT, tangrams/icons), country
borders Natural Earth (public domain), AndroidX / Jetpack Compose and Kotlin Coroutines (Apache-2.0), ONNX Runtime
(MIT), models Qwen 3.5 and Gemma 4 (Apache-2.0) and BioCLIP 2 (MIT, Imageomics Institute), TinyViT (MIT, Microsoft) as the basis of Lite,
species distribution GBIF.org (CC BY / CC0 of the respective datasets), poisonous-mushroom data Wikidata (CC0), species
names from iNaturalist and GBIF.

Based on [Rucksack](https://github.com/9pat8/rucksack) 0.14.0 by 9pat8 (GPL-3.0), modified since January 2027.
