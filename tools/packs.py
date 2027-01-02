"""Files that are downloaded by the app instead of being part of it. They live in the branch "packs" of this repository.

  python3 tools/packs.py fetch            downloads what tests and benchmark need into packs/ (checks the sha256)
  python3 tools/packs.py write <commit>   writes app/src/main/assets/nature/packs.json for the files in packs/"""
import hashlib, json, os, struct, sys, urllib.request
ROOT = os.path.dirname(os.path.abspath(__file__)) + "/.."; DIR = ROOT + "/packs"; LIST = ROOT + "/app/src/main/assets/nature/packs.json"
NAMES = {"full-table": "species-full-2.emb", "full-plants": "species-plants-1.emb", "lite-model": "rucksage-lite-1.onnx", "lite-table": "species-lite-1.emb", "photos": "photos-1.pack", "photos-more": "photos-more-1.pack"}

def sha(p):
    h = hashlib.sha256()
    with open(p, "rb") as f:
        while b := f.read(1 << 20): h.update(b)
    return h.hexdigest()

def fetch(roles=("full-table", "full-plants", "photos", "lite-table", "lite-model")):
    o = json.load(open(LIST)); os.makedirs(DIR, exist_ok=True)
    for r in roles:
        f = o["files"].get(r)
        if not f or (os.path.exists(f"{DIR}/{f['name']}") and sha(f"{DIR}/{f['name']}") == f["sha256"]): continue
        print("downloading", f["name"], f["bytes"] // 10**6, "MB", flush=True); urllib.request.urlretrieve(o["base"] + "/" + f["name"], f"{DIR}/{f['name']}")
        assert sha(f"{DIR}/{f['name']}") == f["sha256"], f["name"]

if __name__ == "__main__":
    if sys.argv[1] == "fetch": fetch()
    else:
        files = {r: dict(name=n, bytes=os.path.getsize(f"{DIR}/{n}"), sha256=sha(f"{DIR}/{n}")) for r, n in NAMES.items() if os.path.exists(f"{DIR}/{n}")}
        json.dump(dict(base="https://raw.githubusercontent.com/rootofarch/rucksage/" + sys.argv[2], files=files), open(LIST, "w"), indent=1); print(json.dumps(files, indent=1))
