"""Trains the small model ("Lite") as a student of BioCLIP 2, on a Kaggle machine with two T4 GPUs and internet.

1. Downloads the photos in train.csv from iNaturalist's open data, as centre squares of 256 px.
2. BioCLIP 2 looks at each of them. The mean per species (prototypes) is kept: it also helps the big model.
3. TinyViT-21M learns to give the same vectors, reduced to 384 numbers, and to keep the species apart.
Output: prototypes.npz, student.pt, student.onnx, log. Set SMOKE=1 for a short trial."""
import csv, io, json, math, os, subprocess, sys, time
import numpy as np
SMOKE = os.environ.get("SMOKE", "0") == "1"; T0 = float(os.environ.setdefault("T0", str(time.time()))); HOURS = float(os.environ.get("HOURS", "7.5"))
import glob
DATA = os.path.dirname((glob.glob("/kaggle/input/**/train.csv*", recursive=True) + ["./train.csv"])[0]); TMP = "/kaggle/tmp" if os.path.isdir("/kaggle") else "/tmp/lite/work"; OUT = "/kaggle/working" if os.path.isdir("/kaggle") else "/tmp/lite/out"
os.makedirs(TMP, exist_ok=True); os.makedirs(OUT, exist_ok=True); PACK = TMP + "/photos.bin"; SIZE = 256
def log(*a): print(f"[{(time.time() - T0) / 60:6.1f} min]", *a, flush=True)

def fetch_part(args):
    """One process: downloads its share with many threads, writes its own part file"""
    import requests; from concurrent.futures import ThreadPoolExecutor; from PIL import Image
    k, items = args; ss = requests.Session(); ad = requests.adapters.HTTPAdapter(pool_connections=48, pool_maxsize=48, max_retries=2); ss.mount("https://", ad)
    def one(x):
        s, p, t = x
        try:
            r = ss.get(f"https://inaturalist-open-data.s3.amazonaws.com/photos/{p}/medium.{t}", timeout=20)
            if r.status_code != 200: return None
            im = Image.open(io.BytesIO(r.content)); im = im.convert("RGB"); q = min(im.size)
            if q < 200: return None
            a, b = (im.width - q) // 2, (im.height - q) // 2; o = io.BytesIO(); im.crop((a, b, a + q, b + q)).resize((SIZE, SIZE), Image.BOX if q >= 2 * SIZE else Image.BICUBIC).save(o, "JPEG", quality=88); return s, o.getvalue(), p
        except Exception: return None
    off = []; sp = []; pid = []; pos = 0
    with open(f"{PACK}.{k}", "wb") as f, ThreadPoolExecutor(40) as ex:
        for i in range(0, len(items), 4000):
            for r in ex.map(one, items[i:i + 4000]):
                if r: f.write(r[1]); off.append((pos, len(r[1]))); pos += len(r[1]); sp.append(r[0]); pid.append(r[2])
            if k == 0: log("downloaded, process 0:", i + 4000, "of", len(items))
    np.savez(f"{PACK}.{k}.npz", off=np.array(off, "i8"), sp=np.array(sp, "i4"), pid=np.array(pid, "i8"))

def fetch():
    import multiprocessing as mp, random
    items = [(int(a), int(b), c) for a, b, c in csv.reader(open(glob.glob(DATA + "/train.csv")[0])) if a != "species"]; random.Random(1).shuffle(items)
    if SMOKE: items = items[:12000]
    n = 8; log("photos on the list", len(items))
    with mp.get_context("spawn").Pool(n) as p: p.map(fetch_part, [(k, items[k::n]) for k in range(n)])

class Photos:
    def __init__(s):
        s.parts = [np.load(f"{PACK}.{k}.npz") for k in range(8)]; s.map = [np.memmap(f"{PACK}.{k}", "u1", "r") for k in range(8)]
        s.where = np.concatenate([np.stack([np.full(len(p["sp"]), k), p["off"][:, 0], p["off"][:, 1]], 1) for k, p in enumerate(s.parts)]); s.species = np.concatenate([p["sp"] for p in s.parts]); s.pid = np.concatenate([p["pid"] for p in s.parts]); s.parts = None
    def __len__(s): return len(s.where)
    def __getitem__(s, i):
        from PIL import Image; import torch
        k, o, n = s.where[i]; return torch.from_numpy(np.array(Image.open(io.BytesIO(s.map[k][o:o + n].tobytes())))), int(i)
MEAN = [.48145466, .4578275, .40821073]; SD = [.26862954, .26130258, .27577711]

def prep(x, train):
    """uint8 NHWC on the GPU -> normalised 224 px, in training with a random crop, mirror and light"""
    import torch, torch.nn.functional as F
    x = x.cuda(non_blocking=True).permute(0, 3, 1, 2).float() / 255
    if train:
        n = len(x); sc = torch.sqrt(torch.empty(n).uniform_(.6, 1)).cuda(); ar = torch.exp(torch.empty(n).uniform_(-.15, .15)).cuda(); sx = (sc * ar).clamp(max=1); sy = (sc / ar).clamp(max=1); fl = (torch.rand(n).cuda() < .5).float() * 2 - 1
        th = torch.zeros(n, 2, 3, device="cuda"); th[:, 0, 0] = sx * fl; th[:, 1, 1] = sy; th[:, 0, 2] = (torch.rand(n).cuda() * 2 - 1) * (1 - sx); th[:, 1, 2] = (torch.rand(n).cuda() * 2 - 1) * (1 - sy)
        x = F.grid_sample(x, F.affine_grid(th, (n, 3, 224, 224), align_corners=False), align_corners=False, mode="bilinear")
        m = x.mean((1, 2, 3), keepdim=True); x = ((x - m) * torch.empty(n, 1, 1, 1).uniform_(.75, 1.25).cuda() + m * torch.empty(n, 1, 1, 1).uniform_(.75, 1.25).cuda()).clamp(0, 1)
    else: x = F.interpolate(x, 224, mode="bilinear", antialias=True, align_corners=False)
    return (x - torch.tensor(MEAN, device="cuda").view(1, 3, 1, 1)) / torch.tensor(SD, device="cuda").view(1, 3, 1, 1)

def teacher():
    import torch, open_clip; from torch.utils.data import DataLoader, DistributedSampler
    r = int(os.environ["LOCAL_RANK"]); torch.cuda.set_device(r); ds = Photos(); idx = np.arange(len(ds))[r::2]
    m, _, _ = open_clip.create_model_and_transforms("hf-hub:imageomics/bioclip-2"); m = m.visual.half().cuda().eval(); out = np.zeros((len(idx), 768), "f2"); k = 0
    with torch.inference_mode():
        for x, _ in DataLoader(ds, 256, sampler=idx.tolist(), num_workers=2, pin_memory=True):
            f = m(prep(x, False).half()); f = f / f.norm(dim=1, keepdim=True); out[k:k + len(x)] = f.float().cpu().numpy(); k += len(x)
            if r == 0 and k % 25600 < 256: log("teacher", k, "of", len(idx))
    np.save(f"{TMP}/teacher{r}.npy", out)

def tables():
    """text vectors + mean image per species -> what the student aims at"""
    ds = Photos(); sp = ds.species; X = np.zeros((len(ds), 768), "f2")
    for r in (0, 1): X[r::2] = np.load(f"{TMP}/teacher{r}.npy")
    z = np.load(glob.glob(DATA + "/text.npz")[0]); ids, T, B = z["id"], z["v"].astype("f4"), z["basis"].astype("f4"); pos = np.full(ids.max() + 1, -1); pos[ids] = np.arange(len(ids)); y = pos[sp]
    rng = np.random.default_rng(0); val = np.zeros(len(ds), bool); val[rng.permutation(len(ds))[:min(20000, len(ds) // 20)]] = True
    S = np.zeros((len(ids), 768), "f8"); S2 = np.zeros_like(S); n = np.zeros(len(ids)); n2 = np.zeros(len(ids)); 
    # photos of one find have neighbouring numbers: those of a held-out photo are not used for training either
    o = np.lexsort((ds.pid, sp)); near = np.zeros(len(ds), bool)
    for d in range(1, 6):
        same = (sp[o[d:]] == sp[o[:-d]]) & (ds.pid[o[d:]] - ds.pid[o[:-d]] < 300); near[o[d:]] |= same & val[o[:-d]]; near[o[:-d]] |= same & val[o[d:]]
    skip = near & ~val; tr = np.flatnonzero(~val & ~skip); log("held out", val.sum(), "left out as neighbours", skip.sum())
    for i in range(0, len(tr), 50000): j = tr[i:i + 50000]; np.add.at(S, y[j], X[j].astype("f8")); np.add.at(n, y[j], 1)
    np.savez_compressed(OUT + "/prototypes.npz", id=ids, sum=S.astype("f4"), n=n.astype("i4")); tn = T / np.linalg.norm(T, axis=1, keepdims=True); best = None; vi = np.flatnonzero(val)[:5000]; V = X[vi].astype("f4")
    mean_im = S.sum(0) / n.sum(); mean_im /= np.linalg.norm(mean_im)
    for w in (0, .5, 1, 2, 4, 8):
        P = mix(tn, S, n, w); a = (np.argmax(V @ P.T, 1) == y[vi]).mean(); log(f"held-out photos, big model, image weight {w}: {a:.3f}"); best = max(best or (0, 0), (a, w))
    P = mix(tn, S, n, best[1]); np.savez(TMP + "/target.npz", X=(X.astype("f4") @ B).astype("f2"), P=(P @ B).astype("f4"), y=y, val=val, skip=skip)
def mix(tn, S, n, w):
    """text + w * (mean image), the mean counting less when it rests on few photos; centred so that both speak the same language"""
    c_i = S.sum(0) / n.sum(); c_t = tn.mean(0); M = np.where(n[:, None] > 0, S / np.maximum(n, 1)[:, None] - c_i, 0); M = M / np.maximum(np.linalg.norm(M, axis=1, keepdims=True), 1e-6) * (n / (n + 2))[:, None]
    D = tn - c_t; D = D / np.linalg.norm(D, axis=1, keepdims=True); P = D + w * M; return (P / np.linalg.norm(P, axis=1, keepdims=True)).astype("f4")

def student():
    import torch, timm, torch.nn as nn, torch.nn.functional as F, torch.distributed as dist; from torch.utils.data import DataLoader, Sampler
    dist.init_process_group("nccl"); r = int(os.environ["LOCAL_RANK"]); torch.cuda.set_device(r); torch.backends.cudnn.benchmark = True; ds = Photos(); z = np.load(TMP + "/target.npz"); X = torch.from_numpy(z["X"]); y = torch.from_numpy(z["y"]).long(); P = torch.from_numpy(z["P"]).cuda(); val = z["val"]; tr = np.flatnonzero(~val & ~z["skip"]); va = np.flatnonzero(val)[:10000]
    class Net(nn.Module):
        def __init__(s): super().__init__(); s.body = timm.create_model("tiny_vit_21m_224.dist_in22k", pretrained=True, num_classes=0, drop_path_rate=.05); s.head = nn.Linear(s.body.num_features, 384)
        def forward(s, x): return F.normalize(s.head(s.body(x)), dim=1)
    net = Net().cuda(); ema = timm.utils.ModelEmaV2(net, decay=.9995); tau = nn.Parameter(torch.tensor(math.log(25.), device="cuda"))
    dec = [p for p in net.parameters() if p.ndim > 1]; nod = [p for p in net.parameters() if p.ndim < 2]; opt = torch.optim.AdamW([dict(params=dec, weight_decay=.05), dict(params=nod + [tau], weight_decay=0.)], lr=1e-3); ddp = nn.parallel.DistributedDataParallel(nn.SyncBatchNorm.convert_sync_batchnorm(net) if False else net, device_ids=[r]); sc = torch.amp.GradScaler()
    BS = 160; end = T0 + HOURS * 3600; start = time.time(); best = 0; ep = 0; step = 0
    def evaluate(m):
        m.eval(); ok = g = 0; c = 0.
        with torch.inference_mode(), torch.autocast("cuda", torch.float16):
            for x, i in DataLoader(ds, 512, sampler=va[r::2].tolist(), num_workers=1, pin_memory=True):
                f = m(prep(x, False)).float(); ok += (((f @ P.T).argmax(1)).cpu() == y[i]).sum().item(); c += (f * F.normalize(X[i].cuda().float(), dim=1)).sum().item()
        t = torch.tensor([ok, c], device="cuda", dtype=torch.float64); dist.all_reduce(t); return (t / len(va)).tolist()
    tv = X[va].cuda().float(); tv_ok = (((F.normalize(tv, dim=1) @ P.T).argmax(1)).cpu() == y[va]).float().mean().item()
    if r == 0: log(f"training on {len(tr)} photos, the teacher gets {tv_ok:.3f} of the held-out ones")
    stop = False
    while not stop:
        g = np.random.default_rng(ep).permutation(tr)[r::2]; g = g[:len(g) // BS * BS]; net.train(); tl = time.time(); k = 0; ls = 0.
        for x, i in DataLoader(ds, BS, sampler=g.tolist(), num_workers=2, pin_memory=True, persistent_workers=False, prefetch_factor=6):
            f_done = min(1, (time.time() - start) / max(1, end - start)); t = torch.tensor(f_done, device="cuda"); dist.broadcast(t, 0); f_done = t.item(); lr = 1e-3 * min(1, (step + 1) / 1500) * (.5 + .5 * math.cos(math.pi * f_done)) + 1e-6
            for q in opt.param_groups: q["lr"] = lr
            xb = prep(x, True); tg = F.normalize(X[i].cuda().float(), dim=1); yb = y[i].cuda()
            with torch.autocast("cuda", torch.float16): f = ddp(xb)
            f = f.float(); s = tau.exp().clamp(max=60); lo = s * f @ P.T
            with torch.no_grad(): tp = F.softmax(s * tg @ P.T, 1)
            loss = 4 * (1 - (f * tg).sum(1)).mean() + .6 * F.cross_entropy(lo, yb, label_smoothing=.05) + .6 * -(tp * F.log_softmax(lo, 1)).sum(1).mean()
            opt.zero_grad(set_to_none=True); sc.scale(loss).backward(); sc.unscale_(opt)
            if tau.grad is not None: dist.all_reduce(tau.grad); tau.grad /= 2
            torch.nn.utils.clip_grad_norm_(net.parameters(), 3.); sc.step(opt); sc.update(); ema.decay = min(.9995, (1 + step) / (10 + step)); ema.update(net); step += 1; k += 1; ls += loss.item() if k % 50 == 0 else 0
            if r == 0 and k % 500 == 0: log(f"epoch {ep} step {k} of {len(g) // BS}, {k * BS * 2 / (time.time() - tl):.0f} photos/s, loss {ls / (k // 50):.3f}, tau {s.item():.1f}, lr {lr:.1e}")
            if f_done >= 1 or (SMOKE and k >= 20): stop = True; break
        a = evaluate(ema.module); ep += 1
        if r == 0: log(f"== epoch {ep}: held-out species right {a[0]:.3f} (teacher {tv_ok:.3f}), similarity {a[1]:.3f}"); torch.save(dict(net=ema.module.state_dict(), tau=s.item(), P=P.cpu()), OUT + "/student.pt")
    # the student's own mean image per species, over all training photos
    m = ema.module.eval(); S = torch.zeros(len(P), 384, device="cuda", dtype=torch.float64); n = torch.zeros(len(P), device="cuda", dtype=torch.float64); mine = tr[r::2]
    with torch.inference_mode(), torch.autocast("cuda", torch.float16):
        for x, i in DataLoader(ds, 512, sampler=mine.tolist(), num_workers=2, pin_memory=True): f = m(prep(x, False)).double(); S.index_add_(0, y[i].cuda(), f); n.index_add_(0, y[i].cuda(), torch.ones(len(i), device="cuda", dtype=torch.float64))
    dist.all_reduce(S); dist.all_reduce(n)
    if r == 0:
        np.savez_compressed(OUT + "/student_prototypes.npz", sum=S.float().cpu().numpy(), n=n.int().cpu().numpy(), P=P.cpu().numpy()); m = m.float().cpu()
        torch.onnx.export(m, torch.randn(1, 3, 224, 224), OUT + "/student.onnx", input_names=["image"], output_names=["vector"], opset_version=17, dynamo=False); log("exported", os.path.getsize(OUT + "/student.onnx") // 10**6, "MB")
    dist.destroy_process_group()

if __name__ == "__main__":
    st = sys.argv[1] if len(sys.argv) > 1 else "all"
    if st == "all":
        me = os.path.abspath(__file__) if "__file__" in globals() else "train.py"; subprocess.run([sys.executable, "-m", "pip", "install", "-q", "open_clip_torch", "onnx"], check=True)
        two = [sys.executable, "-m", "torch.distributed.run", "--nproc_per_node=2"]
        for c in ([sys.executable, me, "fetch"], two + [me, "teacher"], [sys.executable, me, "tables"], two + [me, "student"])[:3 if os.environ.get("ONLY_TABLES") else 4]: subprocess.run(c, check=True); log("finished", c[-1])
    else: dict(fetch=fetch, teacher=teacher, tables=tables, student=student)[st]()
