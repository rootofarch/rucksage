"""Other offline models on the same photos (optional; needs torch, torchvision, birder, open_clip_torch, ai-edge-litert).

    python compare.py features     # run every model over the photos, keeps its species scores in compare_*.npz
    python compare.py report       # -> compare.json

What is compared
- BioCLIP 2 (int8, 307 MB): the model in the app, with the app's species list, with and without the bonus for the country.
- iNat21 ResNet-50 (Apache-2.0, 44 million weights): a classic classifier with 10,000 fixed species.
- BioCLIP 1 ViT-B/16 (MIT, 86 million weights): a smaller relative, species names as text, plants and fungi of the app's list.
- BioCLIP 2.5 Mobile FastViT (MIT, 24 MB): a phone-sized student, plants only, 4,271 species.
- OpenWild 1.0.x (Apache-2.0, 23 MB model plus region packs): only where its packs can identify photos, Southeast Asia.

A model can only name species on its list. So there are two readings: all photos (a species that is missing counts as wrong), and
only species that are on both lists, with the answers limited to those."""
import csv, glob, json, os, re, sqlite3, sys
import numpy as np
from PIL import Image, ImageOps
import identify as app, score
PHOTOS = os.environ.get("PHOTOS", "photos"); W = os.environ.get("MODELS", "models")
FINDS = list(csv.DictReader(open("finds.csv", encoding="utf8"))); SEA = list(csv.DictReader(open("finds_sea.csv", encoding="utf8")))

def image(r):
    im = ImageOps.exif_transpose(Image.open(f"{PHOTOS}/{r['id']}.jpg")).convert("RGB"); im.thumbnail((896, 896)); return im
def have(rows): return [r for r in rows if os.path.exists(f"{PHOTOS}/{r['id']}.jpg")]
def run(name, rows, f):
    """f(list of photos) -> vectors; saved with the ids"""
    out = []; rows = have(rows)
    for i in range(0, len(rows), 16):
        out.append(f([image(r) for r in rows[i:i + 16]]))
        if i % 800 == 0: print(name, i, len(rows), flush=True)
    np.savez(f"compare_{name}.npz", id=np.array([int(r["id"]) for r in rows]), v=np.concatenate(out).astype("f2"))

def features(which):
    import torch; torch.set_num_threads(os.cpu_count())
    if "fastvit" in which:
        import onnxruntime as ort
        s = ort.InferenceSession(f"{W}/flora_student_fp16.onnx"); dt = "f2" if "16" in s.get_inputs()[0].type else "f4"
        # resized without cropping, as in its model card
        run("fastvit", [r for r in FINDS if r["group"] == "Plantae"], lambda ims: np.concatenate([s.run(None, {s.get_inputs()[0].name: (np.asarray(im.resize((224, 224), Image.BILINEAR), dt) / 255).astype(dt).transpose(2, 0, 1)[None]})[0] for im in ims]))
    if "inat21" in which:
        import birder
        net, info = birder.load_pretrained_model("resnet_v2_50_inat21-256px", inference=True); tf = birder.classification_transform((256, 256), info.rgb_stats)
        names = [None] * len(info.class_to_idx)
        for k, i in info.class_to_idx.items(): names[i] = " ".join(k.split("_")[-2:]) if len(k.split("_")) == 8 else " ".join(k.split("_")[7:])
        json.dump([[k.split("_")[1] for k, _ in sorted(info.class_to_idx.items(), key=lambda x: x[1])], names], open("compare_inat21_names.json", "w"))
        with torch.inference_mode(): run("inat21", FINDS, lambda ims: net(torch.stack([tf(im) for im in ims])).log_softmax(1).numpy())
    if "bioclip1" in which:
        import open_clip
        m, _, pre = open_clip.create_model_and_transforms("hf-hub:imageomics/bioclip"); tok = open_clip.get_tokenizer("hf-hub:imageomics/bioclip"); m.eval()
        ids = [i for i, r in enumerate(app.ROWS) if r[3] in ("Pflanze", "Pilz")]; T = []
        with torch.inference_mode():
            if not os.path.exists("compare_bioclip1_text.npz"):
                for i in range(0, len(ids), 128):
                    f = m.encode_text(tok([f"a photo of {app.NAMES[k]}." for k in ids[i:i + 128]])); T.append((f / f.norm(dim=1, keepdim=True)).numpy())
                    if i % 6400 == 0: print("text", i, len(ids), flush=True)
                np.savez("compare_bioclip1_text.npz", id=np.array(ids), v=np.concatenate(T).astype("f2"))
            def enc(ims): f = m.encode_image(torch.stack([pre(im) for im in ims])); return (f / f.norm(dim=1, keepdim=True)).numpy()
            run("bioclip1", FINDS, enc)
    if "openwild" in which:
        from ai_edge_litert.interpreter import Interpreter
        it = Interpreter(f"{W}/embedder.tflite", num_threads=2); it.allocate_tensors(); i0, o0 = it.get_input_details()[0]["index"], it.get_output_details()[0]["index"]
        def one(im): it.set_tensor(i0, (np.asarray(app.crop(im), "f4") / 255)[None]); it.invoke(); v = it.get_tensor(o0)[0]; return v / np.linalg.norm(v)
        def enc(ims):
            out = []
            for im in ims:   # Embedder.queryCrops: whole photo, mirrored, upper 72 %, tighter centre
                w, h = im.size; s = int(min(w, h) * .72); x, y = (w - s) // 2, (h - s) // 2
                v = sum(map(one, (im, ImageOps.mirror(im), im.crop((0, 0, w, int(h * .72))), im.crop((x, y, x + s, y + s))))); out.append(v / np.linalg.norm(v))
            return np.array(out)
        run("openwild", SEA, enc)

def lookup(name): z = np.load(f"compare_{name}.npz"); return dict(zip(z["id"].tolist(), z["v"].astype("f4")))
def res(rows, scores, names, allowed=None, prior=None):
    """scores(r) -> one number per name; returns first guess and whether the species is on the list"""
    names = np.array(names); mask = None if allowed is None else np.array([n in allowed for n in names]); S = set(names.tolist()); out = []
    for r in rows:
        s = scores(r)
        if s is None: continue
        if mask is not None: s = np.where(mask, s, -1e9)
        out.append((r, str(names[int(np.argmax(s))]), r["species"] in S))
    return out
def table(rs):
    f = lambda a: dict(first=score.rate(sum(g == r["species"] for r, g, _ in a), len(a)), genus=score.rate(sum(g.split()[0] == r["species"].split()[0] for r, g, _ in a), len(a)), listed=score.rate(sum(k for *_, k in a), len(a)))
    return {n: f([x for x in rs if c(x[0])]) for n, c in (("all", lambda r: 1), ("Fungi", lambda r: r["group"] == "Fungi"), ("Plantae", lambda r: r["group"] == "Plantae"), ("poisonous Fungi", lambda r: r["group"] == "Fungi" and r["poisonous"] == "1")) if any(c(x[0]) for x in rs)}

def report():
    import measure
    B = np.load("vectors.npz"); vec = dict(zip(B["id"].tolist(), B["v"].astype("f4"))); out = {}
    # our scores for every photo once: all species for the plain answer, plants and fungi for the shared lists
    PF = np.array([i for i, r in enumerate(app.ROWS) if r[3] in ("Pflanze", "Pilz")]); PFN = [app.NAMES[i] for i in PF]; best = {True: {}, False: {}}; part = {}
    allr = [r for r in FINDS + SEA if int(r["id"]) in vec]
    for i in range(0, len(allr), 128):
        q = allr[i:i + 128]; base = app.WEIGHTS[0] * (np.stack([vec[int(r["id"])] for r in q]) @ app.TEXT.T) + app.WEIGHTS[1] * app.PRIOR
        for r, l in zip(q, base):
            k = int(r["id"]); best[False][k] = app.NAMES[int(np.argmax(l))]; part[k] = l[PF].astype("f4"); best[True][k] = app.NAMES[int(np.argmax(l + app.bonus(app.region(float(r["lat"]), float(r["lon"])))))]
    known = set(app.NAMES); mine_ = lambda rows, loc: [(r, best[loc][int(r["id"])], r["species"] in known) for r in rows if int(r["id"]) in best[loc]]
    def mine_shared(rows, keep):
        idx = np.array([i for i, n in enumerate(PFN) if n in keep]); nm = [PFN[i] for i in idx]; return [(r, nm[int(np.argmax(part[int(r["id"])][idx]))], True) for r in rows if int(r["id"]) in part]
    out["BioCLIP 2 (app)"] = dict(size="307 MB", species=app.N, all=table(mine_(FINDS, True))); out["BioCLIP 2 without location"] = dict(size="307 MB", species=app.N, all=table(mine_(FINDS, False)))
    def other(title, size, names, scores, rows, known):
        keep = set(names) & set(app.NAMES); shared = [r for r in rows if r["species"] in keep]
        out[title] = dict(size=size, species=len(set(names)), photos=len(rows), all=table(res(rows, scores, names)), ours_all=table(mine_(rows, True)), ours_all_noloc=table(mine_(rows, False)),
            shared_species=len(keep), shared=table(res(shared, scores, names, keep)), ours_shared=table(mine_shared(shared, keep))); print(title, json.dumps(out[title]["all"]), flush=True)
    g = lambda d, T: lambda r: None if int(r["id"]) not in d else T @ d[int(r["id"])]
    king, names = json.load(open("compare_inat21_names.json")); d = lookup("inat21"); lp = np.array([0 if k in ("Plantae", "Fungi") else -1e9 for k in king])
    other("iNat21 ResNet-50", "44 million weights (88 MB at half precision)", [n for n, k in zip(names, king) if k in ("Plantae", "Fungi")], lambda r: None if int(r["id"]) not in d else d[int(r["id"])][lp == 0], FINDS, None)
    z = np.load("compare_bioclip1_text.npz"); T = z["v"].astype("f4"); P = app.WEIGHTS[1] * app.PRIOR[z["id"]]; d1 = lookup("bioclip1")
    other("BioCLIP 1 ViT-B/16", "86 million weights (172 MB at half precision)", [app.NAMES[i] for i in z["id"]], lambda r: None if int(r["id"]) not in d1 else 100 * (T @ d1[int(r["id"])]) + P, FINDS, None)
    L = [x["scientific"] for x in json.load(open(f"{W}/taxa_labels.json"))]; other("BioCLIP 2.5 Mobile FastViT", "24 MB", L, g(lookup("fastvit"), np.load(f"{W}/taxa_table.npy")), [r for r in FINDS if r["group"] == "Plantae"], None)
    # OpenWild: region pack of the country, prior from observations and month, temperature as in Confidence.kt
    d = lookup("openwild"); rs, mine, used, dup = [], [], 0, 0; tiers = []
    for cc in sorted({r["continent"] for r in SEA}):
        c = sqlite3.connect(f"{W}/{cc}.owpack"); sp = c.execute("select id, scientific_name, obs_count, months from species").fetchall(); pos = {s[0]: i for i, s in enumerate(sp)}
        refs = {int(m[1]) for (u,) in c.execute("select url from attribution") if (m := re.search(r"observations/(\d+)", u))}
        pr = c.execute("select species_id, vec, scale, kind from prototype").fetchall(); own = np.array([pos[p[0]] for p in pr]); V = np.array([np.frombuffer(p[1], "i1") * p[2] for p in pr], "f4"); txt = np.array([p[3] == "text" for p in pr]) * .05
        listed = {" ".join(s[1].split()[:2]) for s in sp}; withphoto = {" ".join(sp[i][1].split()[:2]) for i in set(own.tolist())}
        for r in SEA:
            if r["continent"] != cc or int(r["id"]) not in d: continue
            if int(r["id"]) in refs: dup += 1; continue
            sim = np.full(len(sp), -np.inf); np.maximum.at(sim, own, V @ d[int(r["id"])] - txt)
            q = np.array([(s[2] + 1) ** .5 * ((s[3][int(r["month"]) - 1] / 255 + .05) if s[3] else 1) for s in sp]); ok = np.isfinite(sim)
            l = np.where(ok, .6 * np.where(ok, sim, 0) / .022, -1e9) - 0; a = np.where(ok, np.where(ok, sim, 0) / .022, -1e9); a = a - (a.max() + np.log(np.exp(a - a.max()).sum())); l = np.where(ok, .6 * a + .5 * np.log(q / q.sum()), -1e9)
            p = np.exp(l - l.max()); p /= p.sum(); t = int(np.argmax(p)); g1 = " ".join(sp[t][1].split()[:2]); rs.append((r, g1, r["species"] in withphoto)); s2 = np.sort(p)[-2]
            tiers.append((sim[t] >= .3 and p[t] >= .85 and p[t] - s2 >= .3, g1 == r["species"]))
            mine.append(r)
    o = mine_(mine, True); hi = [x for h, x in tiers if h]
    both = [i for i, x in enumerate(rs) if x[2] and x[0]["species"] in app.INDEX]
    ms = [app.rank(vec[int(r["id"])], float(r["lat"]), float(r["lon"])) for r in mine]; su = [(app.NAMES[t[0]] == r["species"]) for r, (t, p, _) in zip(mine, ms) if p[0] >= .95]
    out["OpenWild (Southeast Asia)"] = dict(size="23 MB, plus 130 to 700 MB per region", photos=len(rs), skipped_reference_photos=dup, all=table(rs), ours_all=table(o), shared=table([rs[i] for i in both]), ours_shared=table([o[i] for i in both]),
        high=score.rate(sum(hi), len(hi)), high_share=score.rate(len(hi), len(rs)), ours_sure=score.rate(sum(su), len(su)), ours_sure_share=score.rate(len(su), len(mine)))
    json.dump(out, open("compare.json", "w"), indent=1); print(json.dumps(out["OpenWild (Southeast Asia)"], indent=1))

if __name__ == "__main__":
    if sys.argv[1] == "features": features(sys.argv[2:] or ["fastvit", "inat21", "bioclip1", "openwild"])
    else: report()
