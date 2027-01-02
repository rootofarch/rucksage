"""Replicates Rucksack 0.14.0 identification: centre crop, 224 px, int8 BioCLIP 2, species table, prior 0.5, country +3 / continent +1.5."""
import os, json, struct, numpy as np, onnxruntime as ort, time
from PIL import Image, ImageOps
A=os.environ.get("RUCKSAGE_SRC","..")+"/app/src/main/assets/"
b=open(os.environ.get("RUCKSAGE_SRC","..")+"/packs/species-full-2.emb","rb").read(); ver,n,d=struct.unpack("<iii",b[4:16]); o=16
scale=np.frombuffer(b,"<f4",n,o); o+=4*n; prior=np.frombuffer(b,"<f4",n,o); o+=4*n
E=np.frombuffer(b,"i1",n*d,o).reshape(n,d).astype(np.float32)*scale[:,None]
rows=[l.rstrip("\n").split("\t") for l in open(A+"nature/species.tsv",encoding="utf8") if l.strip()]
names=[r[0] for r in rows]; idx={x:i for i,x in enumerate(names)}
danger=np.array([len(r)>5 and bool(r[5]) for r in rows]); edible=np.array([len(r)>8 and r[8]=="e" for r in rows])
rb=open(A+"nature/range.bin","rb").read(); v,m=struct.unpack("<hH",rb[4:8]); p=8; rng={}
for _ in range(m):
    L=rb[p];p+=1; i=rb[p:p+L].decode();p+=L; c=struct.unpack("<i",rb[p:p+4])[0];p+=4
    a=np.frombuffer(rb,"u1",3*c,p).reshape(c,3).astype(int);p+=3*c; rng[i]=a[:,0]|a[:,1]<<8|a[:,2]<<16
R=json.load(open(A+"maps/regions.json"))
def inside(P,x,y):
    s=False
    for q in P:
        k=len(q)//2;j=k-1
        for i in range(k):
            xi,yi,xj,yj=q[2*i],q[2*i+1],q[2*j],q[2*j+1]
            if (yi>y)!=(yj>y) and x<(xj-xi)*(y-yi)/(yj-yi)+xi:s=not s
            j=i
    return s
def reg(lat,lon):
    for r in R:
        if inside(r["polygons"],lon,lat): return r
C={}
def bonus(r):
    if r is None: return 0
    if r["id"] not in C:
        z=np.zeros(n,np.float32)
        for q in R:
            if q["continent"]==r["continent"] and q["id"]!=r["id"] and q["id"] in rng: z[rng[q["id"]]]=1.5
        if r["id"] in rng: z[rng[r["id"]]]=3
        C[r["id"]]=z
    return C[r["id"]]
so=ort.SessionOptions(); so.intra_op_num_threads=2
s=ort.InferenceSession("m.onnx",so); inp=s.get_inputs()[0].name
M=np.array([.48145466,.4578275,.40821073],"f4");SD=np.array([.26862954,.26130258,.27577711],"f4")
meta=json.load(open("meta.json")); F=[]
t0=time.time()
for r in meta:
    im=ImageOps.exif_transpose(Image.open(f"img/{r['id']}.jpg")).convert("RGB"); im.thumbnail((896,896))
    q=min(im.size);x0=(im.width-q)//2;y0=(im.height-q)//2
    im=im.crop((x0,y0,x0+q,y0+q)).resize((224,224),Image.BOX if q>=224 else Image.BILINEAR)
    x=((np.asarray(im,"f4")/255-M)/SD).transpose(2,0,1)[None]
    f=s.run(None,{inp:x})[0].reshape(-1); F.append(f/np.linalg.norm(f))
print("embed s",round(time.time()-t0)); np.save("F.npy",np.array(F))
out=[]
for r,f in zip(meta,F):
    sim=E@f; g=reg(r["lat"],r["lon"])
    for mode,bo in(("loc",bonus(g)),("noloc",0)):
        l=100*sim+.5*prior+bo; pr=np.exp(l-l.max());pr/=pr.sum()
        top=np.argsort(-l)[:5]; shown=[i for k,i in enumerate(top) if k==0 or pr[i]>=.01]
        p1=float(pr[top[0]]); un=p1<.25
        out.append(dict(id=r["id"],set=r["set"],group=r["group"],mode=mode,truth=r["truth"],known=r["truth"] in idx,pred=names[top[0]],
          ok1=names[top[0]]==r["truth"],ok5=r["truth"] in [names[i] for i in top],genus1=names[top[0]].split()[0]==r["truth"].split()[0],p1=p1,unclear=un,sim=float(sim.max()),
          top_danger=bool(danger[top[0]]),top_edible=bool(edible[top[0]]),shown_danger=bool(danger[shown].any()),banner=bool(danger[shown].any()) and not un,warning=r.get("warning","")))
json.dump(out,open("res.json","w"))
