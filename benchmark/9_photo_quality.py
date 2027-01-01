"""Limits for "blurry", "very dark" and "no living thing": real finds (F2.npz) against blurred copies, darkened copies and photos of objects
(Imagenette val, 8 classes without living things). Usage: python 9_photo_quality.py <folder with imagenette2-320/val>"""
import sys, glob, random, io, urllib.request, concurrent.futures as cf
src = open("2_run.py").read().split('meta=json.load(open("meta.json"))')[0]; exec(src)
from PIL import ImageFilter, ImageEnhance
random.seed(3); meta = json.load(open("meta2.json")); z = np.load("F2.npz"); first = [(int(i), k) for k, (i, j) in enumerate(zip(z["I"], z["J"])) if j == 0]
def crop(im):
    im = im.convert("RGB"); im.thumbnail((896, 896)); q = min(im.size); x0 = (im.width - q) // 2; y0 = (im.height - q) // 2
    return im.crop((x0, y0, x0 + q, y0 + q)).resize((224, 224), Image.BOX if q >= 224 else Image.BILINEAR)
def quality(im):
    g = np.asarray(im.convert("L"), "f8"); l = g[1:-1, :-2] + g[1:-1, 2:] + g[:-2, 1:-1] + g[2:, 1:-1] - 4 * g[1:-1, 1:-1]; return l.var(), g.mean()
def emb(im): f = s.run(None, {inp: ((np.asarray(im, "f4") / 255 - M) / SD).transpose(2, 0, 1)[None]})[0].reshape(-1); return f / np.linalg.norm(f)
def rank(v, r): l = 100 * (E @ v) + .5 * prior + (bonus(reg(r["lat"], r["lon"])) if r else 0); p = np.exp(l - l.max()); p /= p.sum(); k = int(l.argmax()); return names[k], float(p[k]), float((E @ v).max())
q = z["Q"][[k for _, k in first]]; print("real finds: sharpness percentiles 0.5/1/2/5/50", np.percentile(q[:, 0], [.5, 1, 2, 5, 50]).round(1), "brightness", np.percentile(q[:, 1], [.5, 1, 2, 5, 50]).round(1))
def load(i):
    try: return i, ImageOps.exif_transpose(Image.open(io.BytesIO(urllib.request.urlopen(urllib.request.Request(meta[i]["urls"][0], headers={"User-Agent": "rucksage-benchmark/0.2"}), timeout=60).read())))
    except Exception: return i, None
pick = random.sample([i for i, _ in first], 120); RES = {k: [] for k in ("sharp", "blur 1%", "blur 2%", "blur 4%", "dark 15%")}
with cf.ThreadPoolExecutor(6) as ex:
    for i, im in ex.map(load, pick):
        if im is None: continue
        im = im.convert("RGB"); im.thumbnail((896, 896)); w = min(im.size)
        for n_, v in (("sharp", im), ("blur 1%", im.filter(ImageFilter.GaussianBlur(w * .01))), ("blur 2%", im.filter(ImageFilter.GaussianBlur(w * .02))), ("blur 4%", im.filter(ImageFilter.GaussianBlur(w * .04))), ("dark 15%", ImageEnhance.Brightness(im).enhance(.15))):
            c = crop(v.copy()); a, p, m = rank(emb(c), meta[i]); RES[n_].append((*quality(c), a == meta[i]["truth"], p, m))
for n_, v in RES.items():
    v = np.array(v, float); print(f"{n_}: n {len(v)} sharpness p5/50/95 {np.percentile(v[:,0],[5,50,95]).round(1)} brightness p50 {np.median(v[:,1]):.0f} | right {v[:,2].mean():.1%} | sure {np.mean(v[:,3]>=.85):.1%}")
live = {"n01440764", "n02102040"}; F_ = [f for f in glob.glob(sys.argv[1] + "/*/*.JPEG") if f.split("/")[-2] not in live]; random.shuffle(F_)
N = np.array([rank(emb(crop(Image.open(f))), None)[1:] for f in F_[:300]]); P = np.array([rank(z["V"][k], meta[i])[1:] for i, k in first])
print(f"objects: n {len(N)} sure {np.mean(N[:,0]>=.85):.1%} likely {np.mean((N[:,0]>=.5)&(N[:,0]<.85)):.1%} | similarity p50/90/95/99 {np.percentile(N[:,1],[50,90,95,99]).round(3)}"); print("finds: similarity p0.5/1/2/5/50", np.percentile(P[:, 1], [.5, 1, 2, 5, 50]).round(3))
for t in (.45, .5, .52, .55, .58, .6, .62, .65): print(f"limit {t}: objects caught {np.mean(N[:,1]<t):.1%}, real finds wrongly caught {np.mean(P[:,1]<t):.1%}")
