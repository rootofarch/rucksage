"""Downloads and embeds the v2 set (meta2.json): up to 4 photos per find -> F2.npz (vectors, find index, sharpness, brightness)."""
src = open("2_run.py").read().split('meta=json.load(open("meta.json"))')[0]; exec(src)
import io, urllib.request, concurrent.futures as cf
meta = json.load(open("meta2.json")); jobs = [(i, j, u) for i, r in enumerate(meta) for j, u in enumerate(r["urls"])]
def get(a):
    for t in range(4):
        try:
            d = urllib.request.urlopen(urllib.request.Request(a[2], headers={"User-Agent": "rucksage-benchmark/0.2"}), timeout=60).read()
            im = ImageOps.exif_transpose(Image.open(io.BytesIO(d))).convert("RGB"); im.thumbnail((896, 896)); return a, im
        except Exception: time.sleep(3 * (t + 1))
    return a, None
def quality(im):
    g = np.asarray(im.convert("L"), "f8"); l = g[1:-1, :-2] + g[1:-1, 2:] + g[:-2, 1:-1] + g[2:, 1:-1] - 4 * g[1:-1, 1:-1]; return l.var(), g.mean()
V, I, J, Q = [], [], [], []; t0 = time.time()
with cf.ThreadPoolExecutor(6) as ex:
    for k in range(0, len(jobs), 60):
        for (i, j, u), im in ex.map(get, jobs[k:k + 60]):
            if im is None: continue
            q = min(im.size); x0 = (im.width - q) // 2; y0 = (im.height - q) // 2
            im = im.crop((x0, y0, x0 + q, y0 + q)).resize((224, 224), Image.BOX if q >= 224 else Image.BILINEAR)
            f = s.run(None, {inp: ((np.asarray(im, "f4") / 255 - M) / SD).transpose(2, 0, 1)[None]})[0].reshape(-1)
            V.append(f / np.linalg.norm(f)); I.append(i); J.append(j); Q.append(quality(im))
        if k % 600 == 0: print(k, len(jobs), round(time.time() - t0), flush=True)
np.savez("F2.npz", V=np.array(V, "f4"), I=np.array(I), J=np.array(J), Q=np.array(Q)); print("done", len(V), "photos", flush=True)
