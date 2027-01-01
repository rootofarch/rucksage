"""Does fusing up to 4 photos of the SAME observation help? Mean of L2-normalised embeddings."""
import json,time,os,requests,concurrent.futures as cf
src=open("2_run.py").read().split('meta=json.load(open("meta.json"))')[0]; exec(src)
meta=json.load(open("meta.json")); F=np.load("F.npy")
S=requests.Session(); S.headers["User-Agent"]="offline-id-benchmark/0.1 (research, low volume)"
ids=[r["id"] for r in meta if r["n_photos"]>1]; ph={}
for i in range(0,len(ids),100):
    r=S.get("https://api.inaturalist.org/v1/observations",params=dict(id=",".join(map(str,ids[i:i+100])),per_page=100),timeout=60).json()["results"]
    for o in r: ph[o["id"]]=[p["url"].replace("/square.","/large.") for p in o["photos"][1:4]]
    time.sleep(1.2)
jobs=[(k,j,u) for k,v in ph.items() for j,u in enumerate(v)]
def dl(a):
    f=f"img/{a[0]}_{a[1]}.jpg"
    if not os.path.exists(f):
        try:
            q=S.get(a[2],timeout=60)
            if q.ok: open(f,"wb").write(q.content)
        except Exception: pass
with cf.ThreadPoolExecutor(4) as ex: list(ex.map(dl,jobs))
def emb(f):
    im=ImageOps.exif_transpose(Image.open(f)).convert("RGB"); im.thumbnail((896,896))
    q=min(im.size);x0=(im.width-q)//2;y0=(im.height-q)//2
    im=im.crop((x0,y0,x0+q,y0+q)).resize((224,224),Image.BOX if q>=224 else Image.BILINEAR)
    x=((np.asarray(im,"f4")/255-M)/SD).transpose(2,0,1)[None]; v=s.run(None,{inp:x})[0].reshape(-1); return v/np.linalg.norm(v)
st={}
for r,f in zip(meta,F):
    if r["id"] not in ph: continue
    fs=[f]+[emb(p) for j in range(3) if os.path.exists(p:=f"img/{r['id']}_{j}.jpg")]
    if len(fs)<2: continue
    bo=bonus(reg(r["lat"],r["lon"]))
    for nm,v in(("1 photo",f),("fused",np.mean(fs,0))):
        v=v/np.linalg.norm(v) if nm=="1 photo" else v
        l=100*(E@v)+.5*prior+bo; pr=np.exp(l-l.max());pr/=pr.sum();t=np.argsort(-l)[:20]
        q=st.setdefault((r["set"],r["group"],nm),[0]*7); ok=names[t[0]]==r["truth"]
        q[0]+=1;q[1]+=ok;q[2]+=r["truth"] in [names[i] for i in t[:5]]
        q[3]+=any(danger[i] and (k==0 or pr[i]>=.01) for k,i in enumerate(t[:5])); q[4]+=any(danger[i] and pr[i]>=.001 for i in t)
        q[5]+=pr[t[0]]>=.85;q[6]+=(pr[t[0]]>=.85) and ok
for k,q in sorted(st.items()):
    n=q[0];print(k,"n",n,f"top1 {100*q[1]/n:.1f} top5 {100*q[2]/n:.1f} warn-now {100*q[3]/n:.1f} warn-top20 {100*q[4]/n:.1f} | sure {q[5]} correct {q[6]}")
