Can an app on a phone without internet tell a deadly mushroom from a harmless one? This is the test set we use for [Rucksage](https://github.com/rootofarch/rucksage), an open-source offline app.

**6,044 finds of 2,907 plant and fungus species**, posted on iNaturalist in 2026 and confirmed there ("research grade"). Balanced over 6 continents, 4 quarters of the year, plants and fungi, and poisonous and other species.

### Files
- `finds.csv`: one line per find with species, place, month, license, author and the link to the photo. `half` is `tune` or `test`; every species is in one half only. Choose your rules on `tune`, report `test`.
- `image_vectors.npz`: what BioCLIP 2 (int8) makes of each photo, 768 numbers, unit length. So you can start without downloading anything.
- `species.csv` and `species_vectors.npz`: the plants and fungi of the app's species list, with the warning for each species, how common it is (`prior`), and the vector of its name.
- `rucksage_0.3.0_results.csv`: every answer of the app, to compare with.

### Please note
- The photos are not included. They belong to their authors; most are CC BY-NC. Keep the attribution from `finds.csv` if you use them.
- "Poisonous" means that the app's list carries a warning. A missing warning does not mean that a species is safe.
- Names were agreed on by iNaturalist users, mostly from photos. Some will be wrong.
- Never eat a plant or mushroom because of a model.

Scripts, results and the full report: https://rootofarch.github.io/rucksage/results/
