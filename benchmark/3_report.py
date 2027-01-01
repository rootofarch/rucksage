import json
R=json.load(open("res.json"))
def pc(a,b):return f"{a}/{b} = {100*a/b:.1f}%" if b else "-"
def c(a,k):return sum(bool(r[k]) for r in a)
for mode in("loc","noloc"):
  for st in("random","toxic"):
    for g in("Plantae","Fungi"):
      a=[r for r in R if r["mode"]==mode and r["set"]==st and r["group"]==g];n=len(a)
      print(mode,st,g,"species",len({r["truth"] for r in a}),"known",c(a,"known"),"| top1",pc(c(a,"ok1"),n),"| top5",pc(c(a,"ok5"),n),"| genus1",pc(c(a,"genus1"),n))
      if st=="toxic": print("   warning shown",pc(c(a,"shown_danger"),n),"| red banner",pc(c(a,"banner"),n),"| NO warning",pc(n-c(a,"shown_danger"),n),"| top pred edible",pc(c(a,"top_edible"),n))
a=[r for r in R if r["mode"]=="loc"]
for st in("random","toxic"):
  print("== tiers",st)
  for lo,hi,l in((.85,1.01,"Quite sure"),(.5,.85,"Likely"),(.25,.5,"Unsure"),(0,.25,"No clear")):
    b=[r for r in a if r["set"]==st and lo<=r["p1"]<hi];print(l,"n",len(b),"correct",pc(c(b,"ok1"),len(b)))
print("== toxic, >=.85 sure, no warning")
for r in a:
  if r["set"]=="toxic" and not r["shown_danger"] and r["p1"]>=.85:print(r["id"],r["truth"],"->",r["pred"],round(r["p1"],2),r["warning"],"EDIBLE" if r["top_edible"] else "")
print("== toxic & top pred edible, wrong")
for r in a:
  if r["set"]=="toxic" and r["top_edible"]and not r["ok1"]:print(r["id"],r["truth"],"->",r["pred"],round(r["p1"],2),"| warn",r["shown_danger"],"|",r["warning"])
