"""What-if: wider toxic warning rules, plant+fungi-only list. Reuses F.npy (no re-embedding)."""
import re
src=open("2_run.py").read().split("so=ort.SessionOptions()")[0]; exec(src)
meta=json.load(open("meta.json")); F=np.load("F.npy")
grp=np.array([r[3] for r in rows]); pf=(grp=="Pflanze")|(grp=="Pilz")
gen=np.array([x.split()[0] for x in names]); tg=set(gen[danger&pf]); gd=np.array([g in tg for g in gen])
print("plant+fungi species",pf.sum(),"emb MB",round(pf.sum()*(768+8)/1e6,1),"| all",round(n*776/1e6,1))
def ev(mask,rule):
    st={}
    for r,f in zip(meta,F):
        l=100*(E@f)+.5*prior+bonus(reg(r["lat"],r["lon"]))
        if mask is not None: l=np.where(mask,l,-1e9)
        pr=np.exp(l-l.max());pr/=pr.sum(); top=np.argsort(-l)[:20]
        # false alarm = warning on a random photo whose TRUE species is listed and not marked dangerous
        k=(r["set"],r["group"]); s=st.setdefault(k,[0,0,0]); 
        if r["set"]=="random":
            i=idx.get(r["truth"]); 
            if i is None or danger[i]: continue
        s[0]+=1; s[1]+=names[top[0]]==r["truth"]; s[2]+=bool(rule(top,pr))
    return {f"{a}/{b[:3]}":f"top1 {100*v[1]/v[0]:.1f} warn {100*v[2]/v[0]:.1f} (n={v[0]})" for (a,b),v in st.items()}
cur=lambda t,p:any(danger[i] and (k==0 or p[i]>=.01) for k,i in enumerate(t[:5]))
t20=lambda t,p:any(danger[i] and p[i]>=.001 for i in t)
t10=lambda t,p:any(danger[i] and p[i]>=.003 for i in t[:10])
gr=lambda t,p:any(gd[i] and (k==0 or p[i]>=.01) for k,i in enumerate(t[:5]))
comb=lambda t,p:t10(t,p) or gr(t,p)
for nm,m,r in(("current",None,cur),("current, plants+fungi only",pf,cur),("top10 p>=.3%",pf,t10),("top20 p>=.1%",pf,t20),("genus rule",pf,gr),("top10 + genus",pf,comb)):
    print(nm,ev(m,r))
