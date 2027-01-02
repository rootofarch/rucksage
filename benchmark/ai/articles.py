"""Downloads the start of the Wikipedia articles named in questions.txt (what the app would show the model as a source).
The texts are CC BY-SA and are not stored in the repository; articles.json only exists locally."""
import json, os, re, time, urllib.parse, urllib.request
os.chdir(os.path.dirname(os.path.abspath(__file__)))
want = set()
for line in [l for f in ("questions.txt", "fresh.txt", "fresh2.txt", "fresh3.txt") for l in open(f, encoding="utf-8")]:
    if line.startswith("#") or not line.strip(): continue
    _, lang, _, titles = line.rstrip("\n").split("|")
    want |= {(lang, t) for t in titles.split(";") if t}
out = json.load(open("articles.json")) if os.path.exists("articles.json") else {}
def get(lang, titles):
    """Up to 20 titles in one request; Wikipedia limits how many requests are allowed."""
    q = urllib.parse.urlencode(dict(action="query", prop="extracts", explaintext=1, exintro=1, exlimit=20, redirects=1, titles="|".join(titles), format="json"))
    r = urllib.request.Request(f"https://{lang}.wikipedia.org/w/api.php?{q}", headers={"User-Agent": "RucksageBench/0.5 (https://github.com/rootofarch/rucksage)"})
    d = json.load(urllib.request.urlopen(r, timeout=30))["query"]
    moved = {x["from"]: x["to"] for k in ("normalized", "redirects") for x in d.get(k, [])}
    text = {p["title"]: p.get("extract", "") for p in d["pages"].values()}
    def follow(t):
        while t in moved: t = moved[t]
        return t
    return {t: text.get(follow(t), "") for t in titles}
for lang in sorted({l for l, _ in want}):
    todo = [t for l, t in sorted(want) if l == lang and not out.get(f"{l}:{t}")]
    for i in range(0, len(todo), 20):
        for n in range(12):
            try:
                for t, x in get(lang, todo[i:i + 20]).items(): out[f"{lang}:{t}"] = x
                break
            except Exception as e: print(lang, e); time.sleep(120)
        json.dump(out, open("articles.json", "w"), ensure_ascii=False, indent=1)
print(len([1 for v in out.values() if v]), "articles of", len(want))
print("missing:", [f"{l}:{t}" for l, t in sorted(want) if not out.get(f"{l}:{t}")])
