# Changelog

## 0.5.0

This version ties the sections together: what you identify can be kept, and the AI stays with its sources.

**My finds**
- One tap on a result saves it with its photos, the place and the app's suggestion. You can add a note.
- Finds appear on the map as leaf badges, red if the species or a look-alike is dangerous.
- Export as GPX for map apps, GeoJSON for GIS, or a ZIP with the photos.
- A photo taken just now gets the phone's position. A photo from the gallery keeps its own, or none: where you are now says nothing about where it was taken.
- Finds stay on your phone. They are deleted with the app, so export a ZIP before you uninstall it.

**AI assistant**
- It gets only sources to answer from: the emergency handbook, the species data and your library. Without a source it says that it does not know. Small models still get things wrong, so check the sources under the answer.
- In an emergency it shows the handbook chapter itself, without the AI. Questions about fire, water, shelter and other handbook subjects do the same. The handbook is also one tap away in the chat.
- It must not say that something from nature can be eaten, used as a remedy or is harmless. Such questions get a fixed answer, and such sentences are removed from sources and answers.
- Tested with 340 questions in 11 languages and three models. With the final rules, none of the 1,750 collected answers recommends eating a species. Single ones did while the rules were being made, so this is no guarantee. Claude checked the answers, no person has yet. [How, and what went wrong on the way](benchmark/ai/README.md)
- The smallest model, Qwen 3.5 0.8B, is often wrong about everything else. The app now says so.

**Under the hood**
- All texts and comments in the code are in English now. German is a translation like the others.
- The library is searched in your language first, not in German first.

**Good to know**
- Emergencies are recognised by words. On 40 new, indirect descriptions ("she fell down the rocks and her arm looks bent") only 13 were recognised at first. The words were extended after that, but there will be more the app misses. Do not wait for an app in an emergency: call for help.
- Without Wikipedia in your library the AI knows little beyond species and the handbook. That is intended.

## 0.4.0

This version is for more phones.

**Two packages**
- Lite is new: 40 MB, plants and fungi only, made for older phones. Full has 410 MB and also knows animals. On the same test photos Full names the right species in 77%, Lite in 70%. On poisonous species a warning goes missing in 1% of the photos with either.
- On first start the app looks at memory and free space and recommends one. "Not now" is just as easy to tap.
- You can switch later. The old package stays until the new one is complete and checked.

**Smaller and sharper**
- The app itself shrank from 167 MB to 47 MB. Species list and example photos are downloads now.
- Full is right more often on plants and fungi (77% instead of 75%), and says "quite sure" in 41% of the photos instead of 33%. It is right just as often when it does.
- Example photos for 15,981 more species, as a separate download. About 90% of all fungi on the list now have one.

**Warnings**
- 1,582 more plants and fungi carry a warning, among them star-of-Bethlehem, daffodils, snowdrops, bluebells, buttercups, lupins, ivy and squill. They had been missing since 0.1. The list follows the Royal Horticultural Society, the University of California and poison reports.

**Library**
- The main page of the Wikipedia packages stayed empty and could cover the search field. Fixed.

**Updating from 0.3**
- Identification needs one more download, 102 MB. The large model is not loaded again. Do this before you go somewhere without internet.
- Example photos are no longer built in. You can load them in the Nature section (48 MB, and 95 MB for the rarer species).

**Good to know**
- Some things got worse with Full: a needless warning appears on 15% of harmless plants (14% before), and harmless plants are named correctly in 70% (71% before). Lite warns without need more often, on 23% of harmless plants.
- Lite does not know animals. It says "I do not know" when a photo does not look like a plant or fungus, but it can still be fooled.
- Measured on a computer, not on a phone. Never eat a plant or mushroom because of an app.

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
