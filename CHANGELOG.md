# Changelog

## 0.3.0

This version is about measuring in the open.

**Identification**
- Measured on 6,044 new photos from six continents and all seasons: [results](https://rootofarch.github.io/rucksage/results/). The species is right in 75%, the genus in 86%. When the app says "quite sure", it is right in 97%.
- New weights for common and local species. They name the right species a little more often, and the app says "quite sure" less often than before.
- 208 more species carry a warning, among them tree tobacco, morels (poisonous when raw), elders and nightshades. The measurement had shown these gaps.
- Poisonous look-alikes for 57 more species, from what the app really confused.

**For everyone who wants to check or do better**
- One command repeats the measurement. The list of photos, every single answer and a comparison with other offline models are public.
- CI now stops a change that makes warnings go missing more often.

**Good to know**
- On poisonous species no warning appeared in 1.2% of the photos. On other species a needless one appeared in 13.7%.
- It was measured on a computer, not on a phone. The texts on telling species apart have not been checked by an expert yet.
- Never eat a plant or mushroom because of an app.

## 0.2.0

The first release of Rucksage. It is based on Rucksack 0.14.0; this list shows what is different.

**Identification**
- One photo is enough. You can add up to three more views of the same find, suggested for mushrooms, plants and animals.
- Three honest answers: quite sure, likely, or "I do not know". In the last case the app names the genus at most.
- Warnings look at the 20 most likely species and come in two levels, deadly and harmful. They also appear when the result is unclear.
- Example photos of about 5,700 species, and poisonous look-alikes for about 380 species. For 16 groups of look-alikes the app says how to tell them apart.
- The app points out blurry and dark photos, and photos without a living thing.
- Allergy and skin notes. The "edible" filter is gone. For 77 species the app says that reference works list them as edible, with a warning.

**Everything else**
- New home screen and look, in light and dark.
- Turkish interface, handbook and about 10,000 species names. Eleven languages in total.
- Downloads wait for Wi-Fi unless you allow mobile data.
- Optional, off by default: online AI with your own Gemini key, and an online map.

**Good to know**
- Needs Android 10 or newer and a 64-bit ARM phone.
- On photos of poisonous mushrooms the first guess is right about 65% of the time, and the warning is missing in 0.9%. See [benchmark](benchmark/README.md).
- The texts on telling species apart come from published sources, but no expert has checked them yet. Most translations were made with AI.
- Never eat a plant or mushroom because of an app.
