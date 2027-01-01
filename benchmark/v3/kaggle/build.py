"""Packs the v3 set for Kaggle: links and image vectors instead of photos. Usage: python build.py USERNAME [folder]
Then: kaggle datasets create -p folder/dataset && kaggle kernels push -p folder/notebook   (both start private)"""
import csv, json, os, shutil, sys
HERE = os.path.dirname(os.path.abspath(__file__)); V3 = os.path.dirname(HERE); sys.path.insert(0, V3)
import numpy as np, identify as app
user = sys.argv[1]; out = sys.argv[2] if len(sys.argv) > 2 else "rucksage-kaggle"; D = f"{out}/dataset"; K = f"{out}/notebook"; os.makedirs(D, exist_ok=True); os.makedirs(K, exist_ok=True)
SLUG = "offline-plant-and-mushroom-id-benchmark"; TITLE = "Offline plant and mushroom ID benchmark"
shutil.copy(f"{V3}/finds.csv", D); shutil.copy(f"{V3}/results.csv", f"{D}/rucksage_0.3.0_results.csv")
z = np.load(f"{V3}/vectors.npz"); ids = {int(r["id"]) for r in csv.DictReader(open(f"{V3}/finds.csv", encoding="utf8"))}; k = [i for i, x in enumerate(z["id"]) if int(x) in ids]
np.savez_compressed(f"{D}/image_vectors.npz", id=z["id"][k], v=z["v"][k])
# only plants and fungi of the species list
s = [i for i, r in enumerate(app.ROWS) if r[3] in ("Pflanze", "Pilz")]
with open(f"{D}/species.csv", "w", newline="", encoding="utf8") as f:
    w = csv.writer(f); w.writerow(["species", "common_name", "group", "warning", "severity", "prior"])
    for i in s: w.writerow([app.NAMES[i], app.ROWS[i][2], "Plantae" if app.ROWS[i][3] == "Pflanze" else "Fungi", app.WARNING[i], int(app.SEVERITY[i]), round(float(app.PRIOR[i]), 3)])
np.savez_compressed(f"{D}/species_vectors.npz", v=app.TEXT[s].astype("f2"))
json.dump(dict(title=TITLE, id=f"{user}/{SLUG}", subtitle="6,044 balanced iNaturalist finds, with BioCLIP 2 vectors and poison warnings", licenses=[dict(name="other")], keywords=["biology", "plants", "image", "image classification"],
               description=open(f"{HERE}/dataset.md", encoding="utf8").read()), open(f"{D}/dataset-metadata.json", "w"), indent=1)
code = lambda t: dict(cell_type="code", metadata={}, execution_count=None, outputs=[], source=t.strip("\n").splitlines(True)); text = lambda t: dict(cell_type="markdown", metadata={}, source=t.strip("\n").splitlines(True))
parts = open(f"{HERE}/starter.py", encoding="utf8").read().split("# %%"); cells = [text("\n".join(l[2:] for l in p.split("\n")[1:])) if p.startswith(" [markdown]") else code(p) for p in parts if p.strip()]
json.dump(dict(cells=cells, metadata=dict(kernelspec=dict(name="python3", display_name="Python 3", language="python"), language_info=dict(name="python")), nbformat=4, nbformat_minor=4), open(f"{K}/starter.ipynb", "w"), indent=1)
json.dump(dict(id=f"{user}/offline-id-benchmark-starter", title="Offline ID benchmark starter", code_file="starter.ipynb", language="python", kernel_type="notebook", is_private="true", enable_gpu="false", enable_internet="false", dataset_sources=[f"{user}/{SLUG}"]), open(f"{K}/kernel-metadata.json", "w"), indent=1)
print({f: round(os.path.getsize(f"{D}/{f}") / 1e6, 1) for f in os.listdir(D)})
