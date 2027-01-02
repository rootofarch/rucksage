# Files the app downloads

Rucksage loads these files when you choose a recognition package or the example photos. The app is pinned to one commit of this
branch and checks every file with SHA-256. A changed file gets a new number in its name.

| File | What it is |
|---|---|
| `species-full-2.emb` | One vector per species for the full model (BioCLIP 2): the whole list |
| `species-plants-1.emb` | Sharper vectors for plants and fungi: text and the mean of up to several dozen photos per species |
| `rucksage-lite-1.onnx` | The small model (TinyViT-21M, int8), trained to see like BioCLIP 2 |
| `species-lite-1.emb` | Plants and fungi for the small model |
| `photos-1.pack`, `photos-more-1.pack` | Example photos. Author and licence of each one are in the index at the start of the file and shown in the app |

The small model and the mean vectors were made from about one million photos on iNaturalist under Creative Commons licences,
some of them for non-commercial use only. The photos themselves are not in these files. Scripts: `tools/lite` in the main branch.
BioCLIP 2 (Imageomics Institute) and TinyViT (Microsoft) are published under the MIT licence.
