"""Builds docs/results/ from the result files. Usage: python page.py"""
import collections, csv, html, json, os, re
import identify as app, score
OUT = os.path.join(app.HERE, "../../docs/results"); os.makedirs(OUT, exist_ok=True)
VERSION = "0.4.0"; R = list(csv.DictReader(open("results.csv", encoding="utf8"))); T = [r for r in R if r["half"] == "test"]
S = json.load(open("summary.json")); OLD = json.load(open("summary_0.3.0.json")); SMALL = json.load(open("summary_lite.json")); CONF = json.load(open("confusions.json"))
CMP = json.load(open("compare.json")) if os.path.exists("compare.json") else {}
e = html.escape; pc = lambda x, d=0: "–" if not x else f"{x['rate'] * 100:.{d}f}%"; n = lambda x: f"{x:,}"
bar = lambda x, cls="": f'<td class="b {cls}" style="--v:{x["rate"] * 100:.0f}"><span>{pc(x)}</span><small>{x["low"] * 100:.0f} to {x["high"] * 100:.0f}%</small></td>' if x and x["n"] else '<td class="na">–</td>'
common = lambda s: (app.ROWS[app.INDEX[s]][2] if s in app.INDEX else "")
both = lambda s: (f"{e(common(s)[0].upper() + common(s)[1:])} <i>{e(s)}</i>" if common(s) else f"<i>{e(s)}</i>")
sub = lambda **k: [r for r in T if all(r[a] == b for a, b in k.items())]
def rows(items, warn=True):
    out = ""
    for label, a in items:
        s = score.stats(a); out += f'<tr><th scope="row">{label} <small>{n(s["photos"])} photos, {n(s["species"])} species</small></th>{bar(s["first"])}<td>{pc(s["genus"])}</td>'
        if warn: out += f'<td>{pc(s["no_warning"], 1)}</td><td>{pc(s["needless"], 1)}</td>'
        out += "</tr>"
    return out
HEAD = lambda first, warn=True: f'<thead><tr><th scope="col">{first}</th><th scope="col">Species right</th><th scope="col">Genus right</th>' + ('<th scope="col">Warning missing</th><th scope="col">Needless warning</th>' if warn else "") + "</tr></thead>"
G = (("Poisonous mushrooms", dict(group="Fungi", poisonous="1")), ("Other mushrooms", dict(group="Fungi", poisonous="0")), ("Poisonous plants", dict(group="Plantae", poisonous="1")), ("Other plants", dict(group="Plantae", poisonous="0")))
main = rows([(l, sub(**k)) for l, k in G] + [("All photos", T)])
def split(key, order):
    out = ""
    for v in order:
        f, p = score.stats(sub(**{key: v, "group": "Fungi"})), score.stats(sub(**{key: v, "group": "Plantae"})); a = score.stats(sub(**{key: v}))
        out += f'<tr><th scope="row">{v} <small>{n(a["photos"])} photos</small></th>{bar(f["first"])}{bar(p["first"])}<td>{pc(a["no_warning"], 1)}</td></tr>'
    return out
lev = ""
for k, l, d in (("sure", "Quite sure", "from 95%"), ("likely", "Likely", "50 to 95%"), ("unknown", "I do not know", "below 50%, no species is named")):
    a = [r for r in T if r["level"] == k]; s = score.stats(a); lev += f'<tr><th scope="row">{l} <small>{d}</small></th>{bar(s["first"])}<td>{pc(s["genus"])}</td><td>{len(a) / len(T):.0%}</td></tr>'
bins = ""
for b in range(10):
    a = [r for r in T if b / 10 <= float(r["probability"]) < (b + 1) / 10 + (b == 9)]
    if a: bins += f'<tr><th scope="row">{b * 10} to {b * 10 + 10}% <small>{len(a)} photos</small></th><td>{sum(float(r["probability"]) for r in a) / len(a):.0%}</td><td>{sum(map(score.right, a)) / len(a):.0%}</td></tr>'
old, new, small = OLD["test"], S["test"], SMALL["test"]; K = (("Species right", "first"), ("Genus right", "genus"), ("Right when “quite sure”", "sure"), ("Says “quite sure”", "answered_sure"), ("Warning missing on poisonous species", "no_warning"), ("Needless warning on other species", "needless"))
cmpv = "".join(f'<tr><th scope="row">{l}</th><td>{pc(old[k], 1)}</td><td>{pc(new[k], 1)}</td></tr>' for l, k in K); packs = "".join(f'<tr><th scope="row">{l}</th><td>{pc(new[k], 1)}</td><td>{pc(small[k], 1)}</td></tr>' for l, k in K)
pairs = "".join(f'<tr{" class=more" if i >= 25 else ""}><td>{both(p["poisonous"])}<small>{e(p["warning"])}</small></td><td>{both(p["other"])}</td><td>{p["first"]} of {p["photos"]}</td><td>{p["warned"]} of {p["first"]}</td></tr>' for i, p in enumerate([p for p in CONF["pairs"] if p["first"]][:150]))
models = ""
if CMP:
    A = CMP["BioCLIP 2 without location"]; L = CMP["BioCLIP 2 (app)"]
    line = lambda l, d, a, p, f: f'<tr><th scope="row">{l} <small>{d}</small></th>' + "".join(bar(a.get(k, {}).get("first")) for k in ("Fungi", "Plantae")) + f"<td>{p}</td></tr>"
    one = line("Rucksage 0.3, with country", "BioCLIP 2, 307 MB", L["all"], "91% and 95%".replace("91% and 95%", f"{pc(L['all']['Fungi']['listed'])} / {pc(L['all']['Plantae']['listed'])}"), 0) + line("Rucksage 0.3, photo only", "BioCLIP 2, 307 MB", A["all"], f"{pc(A['all']['Fungi']['listed'])} / {pc(A['all']['Plantae']['listed'])}", 0); two = ""
    for t in ("iNat21 ResNet-50", "BioCLIP 1 ViT-B/16", "BioCLIP 2.5 Mobile FastViT"):
        c = CMP[t]; a = c["all"]; one += line(t + ", photo only", c["size"], a, f"{pc(a.get('Fungi', {}).get('listed'))} / {pc(a['Plantae']['listed'])}", 0)
        two += f'<tr><th scope="row">{t} <small>{n(c["shared_species"])} shared species, {n(c["shared"]["all"]["first"]["n"])} photos</small></th>{bar(c["shared"]["all"]["first"])}{bar(c["ours_shared"]["all"]["first"])}</tr>'
    o = CMP["OpenWild (Southeast Asia)"]
    models = f'''<section class="wrap"><h2>Against other offline models</h2>
<p class="lead">Same photos, {n(len(R))} of them. A model can only name species on its list, so a species that is missing counts as wrong. The last column shows how many photos it had a chance on. Half of these photos helped to set our own weights.</p>
<div class="scroll"><table><thead><tr><th scope="col">Model</th><th scope="col">Mushrooms, species right</th><th scope="col">Plants, species right</th><th scope="col">Species on the list, mushrooms / plants</th></tr></thead><tbody>{one}</tbody></table></div>
<h3>Only species both know</h3><p>Here every model chooses among the same species and sees only the photo. This shows how good the model itself is, without the advantage of a longer list.</p>
<div class="scroll"><table><thead><tr><th scope="col">Compared with</th><th scope="col">That model</th><th scope="col">Our model</th></tr></thead><tbody>{two}</tbody></table></div>
<h3>OpenWild</h3><p>OpenWild is another open-source app for plants and mushrooms. When we looked, its photo identification covered Southeast Asia only, so we compared both apps on {o["photos"]} photos from Thailand, Vietnam, the Philippines, Malaysia and Indonesia. We replayed its built-in model and its region packs as its source code describes; its optional larger model was not tested.</p>
<div class="scroll"><table><thead><tr><th scope="col">{o["photos"]} photos from Southeast Asia</th><th scope="col">OpenWild</th><th scope="col">Rucksage 0.3</th></tr></thead><tbody>
<tr><th scope="row">Species right</th>{bar(o["all"]["all"]["first"])}{bar(o["ours_all"]["all"]["first"])}</tr>
<tr><th scope="row">Species right, where both know it <small>{o["shared"]["all"]["first"]["n"]} photos</small></th>{bar(o["shared"]["all"]["first"])}{bar(o["ours_shared"]["all"]["first"])}</tr>
<tr><th scope="row">Right at its highest confidence</th>{bar(o["high"])}{bar(o["ours_sure"])}</tr>
<tr><th scope="row">How often it is that confident</th><td>{pc(o["high_share"])}</td><td>{pc(o["ours_sure_share"])}</td></tr></tbody></table></div></section>'''
# one entry per species: photos, right, genus right, poisonous, most frequent other answer
D = collections.defaultdict(list); [D[r["species"]].append(r) for r in R]
species = [[s, common(s), len(a), sum(map(score.right, a)), sum(map(score.genus, a)), app.WARNING[app.INDEX[s]] if s in app.INDEX else "", int(s in app.INDEX), (collections.Counter(r["first"] for r in a if not score.right(r)).most_common(1) or [("", 0)])[0][0]] for s, a in sorted(D.items())]
json.dump(species, open(OUT + "/species.json", "w", encoding="utf8"), ensure_ascii=False, separators=(",", ":"))
site = open(os.path.join(app.HERE, "../../docs/index.html"), encoding="utf8").read(); logo = re.search(r'<a class="brand" href="./">(<svg.*?</svg>)', site, re.S)[1]
known = sum(r["known"] == "1" for r in R) / len(R)
B = lambda s, g, k: pc(s['by'][g][k], 1)
PAGE = (f'''<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Rucksage results: how often is it right?</title>
<meta name="description" content="Open measurement of the Rucksage plant and mushroom identification on {n(len(R))} photos: accuracy, missing warnings, confused species, other models.">
<meta name="theme-color" content="#2F4A36">
<link rel="icon" href="../img/logo.svg" type="image/svg+xml">
<link rel="canonical" href="https://rootofarch.github.io/rucksage/results/">
<link rel="stylesheet" href="../style.css"><link rel="stylesheet" href="results.css">
</head>
<body class="report">
<!-- made by benchmark/v3/page.py -->
<div class="top"><header class="wrap bar"><a class="brand" href="../">{logo}Rucksage</a><nav><a href="#warnings">Warnings</a><a href="#pairs">Confused species</a><a href="#lookup">Look up</a></nav></header>
<div class="wrap intro"><h1>How often is it right?</h1><p>We ran the identification of Rucksage {VERSION} on {n(len(R))} photos of {n(len(D))} species that people posted on iNaturalist in 2026: as many from each continent and season, half of them poisonous. The tables use the {n(len(T))} photos whose species played no part in setting the rules.</p></div></div>
<main>
<section class="wrap" id="warnings"><h2>Species, genus, warning</h2>
<div class="scroll"><table>{HEAD("Photos of")}<tbody>{main}</tbody></table></div>
<p class="fine">“Warning missing” counts poisonous species for which no danger card appeared at all. “Needless warning” counts species without a known danger for which one did. The small range under each bar is the 95% interval: with other photos the value would most likely fall in there. “Poisonous” means that our species list carries a warning, from “poisonous when raw” to “deadly”.</p></section>
<section class="tint"><div class="wrap"><h2>Does it know when it knows?</h2>
<p class="lead">The app gives one of three answers. Below 50% it says “I do not know” and names the genus at most.</p>
<div class="scroll"><table><thead><tr><th scope="col">Answer</th><th scope="col">Species right</th><th scope="col">Genus right</th><th scope="col">Share of photos</th></tr></thead><tbody>{lev}</tbody></table></div>
<details><summary>Are the percentages honest?</summary><p>For each group of answers: the average percentage shown, and how often the first guess was right.</p><div class="scroll"><table class="narrow"><thead><tr><th scope="col">App says</th><th scope="col">On average</th><th scope="col">Right</th></tr></thead><tbody>{bins}</tbody></table></div></details></div></section>
<section class="wrap" id="lite"><h2>Full or Lite</h2><p class="lead">Lite is for older phones: 40 MB instead of 410 MB, and only plants and fungi. It learned from the full model.</p>
<div class="scroll"><table class="narrow"><thead><tr><th scope="col">Same {n(len(T))} photos</th><th scope="col">Full</th><th scope="col">Lite</th></tr></thead><tbody>{packs}</tbody></table></div>
<p class="fine">All other tables on this page are about Full. Lite does not know animals. When a photo does not look like any plant or fungus it knows, it says “I do not know”. Of 583 animal photos it still named a plant or fungus as likely in 10%.</p></section>
<section class="wrap"><h2>Where and when</h2>
<div class="scroll"><table><thead><tr><th scope="col">Continent</th><th scope="col">Mushrooms, species right</th><th scope="col">Plants, species right</th><th scope="col">Warning missing</th></tr></thead><tbody>{split("continent", ("Europe", "North America", "South America", "Asia", "Africa", "Oceania"))}</tbody></table></div>
<div class="scroll"><table><thead><tr><th scope="col">Months</th><th scope="col">Mushrooms, species right</th><th scope="col">Plants, species right</th><th scope="col">Warning missing</th></tr></thead><tbody>{split("quarter", ("Dec-Feb", "Mar-May", "Jun-Aug", "Sep-Nov"))}</tbody></table></div></section>
<section class="tint" id="pairs"><div class="wrap"><h2>Poisonous, taken for something else</h2>
<p class="lead">On {n(CONF["poisonous_photos"])} photos of poisonous species, the first guess was a species without a warning {n(CONF["first_without_warning_species"])} times. In {n(CONF["still_warned"])} of these cases the danger card still appeared, because the app looks at the 20 most likely species. These pairs came up most.</p>
<div class="scroll"><table class="pairs"><thead><tr><th scope="col">Poisonous species</th><th scope="col">Was taken for</th><th scope="col">Photos</th><th scope="col">Card still shown</th></tr></thead><tbody>{pairs}</tbody></table></div>
<button type="button" class="solid" id="more">Show all 150 pairs</button></div></section>
{models}
<section class="tint" id="lookup"><div class="wrap"><h2>Look up a species</h2><label for="q">English or scientific name</label><input id="q" type="search" autocomplete="off" placeholder="Fly agaric"><div id="hits" aria-live="polite"></div>
<p class="fine">Most species have one to eight photos here. That says little about a single species; the tables above are the reliable part.</p></div></section>
<section class="wrap"><h2>From 0.3 to 0.4</h2>
<div class="scroll"><table class="narrow"><thead><tr><th scope="col">Same {n(len(T))} photos</th><th scope="col">0.3.0</th><th scope="col">{VERSION}, Full</th></tr></thead><tbody>{cmpv}</tbody></table></div>
<p class="fine">The model is the same. New is a second list for plants and fungi that also knows the average of real photos of each species, about one million in total, none of them from this test. Both columns use the list of warnings of 0.4, which has 1,582 more than that of 0.3. Three things got worse: on plants without a known danger a needless warning came up in PLANT_OLD before and PLANT_NEW now, and the species was right in FIRST_OLD before and FIRST_NEW now. On poisonous mushrooms “quite sure” was right in SURE_OLD before and SURE_NEW now. Animals are identified as before: 79% right on 583 photos of eight animal groups.</p></section>
<section class="tint"><div class="wrap"><h2>Limits, and how to check us</h2>
<ul class="plain"><li>The photos come from iNaturalist, where people photograph for identification. A hurried photo will do worse.</li><li>The names were agreed on by iNaturalist users, mostly from photos. Some will be wrong.</li><li>{1 - known:.0%} of the photos show species that are not on our list. They count as wrong.</li><li>Our model learned from iNaturalist photos too, but from before these were posted.</li><li>This was measured on a computer with the app’s model, list and rules, not on a phone.</li></ul>
<p>One command repeats the measurement. It downloads the model and the photos, and counts everything again. We did that on a fresh machine: all rates stayed within about half a percentage point, but the first guess differed on 273 of the 6,044 photos, because the compressed model rounds differently from one processor to another.</p><pre><code>git clone https://github.com/rootofarch/rucksage
cd rucksage/benchmark/v3
pip install numpy onnxruntime pillow
python ../../tools/packs.py fetch
python measure.py --fresh</code></pre>
<p><a href="https://github.com/rootofarch/rucksage/tree/main/benchmark/v3">Scripts, photo list with authors and licenses, and every single answer</a></p></div></section>
</main>
<footer><div class="wrap"><p class="safety">Never eat a plant or mushroom because of an app, whatever the percentage says. If someone may have been poisoned, call emergency services or poison control.</p><p><a href="../">Rucksage</a> · Photos belong to their authors on iNaturalist and are linked, not copied. This page sets no cookies.</p></div></footer>
<script>
document.getElementById('more').addEventListener('click',e=>{{document.querySelectorAll('.more').forEach(r=>r.classList.remove('more'));e.target.remove()}});
const q=document.getElementById('q'),hits=document.getElementById('hits');let data;
const el=(t,x)=>{{const n=document.createElement(t);n.textContent=x;return n}};
async function find(){{const s=q.value.trim().toLowerCase();hits.replaceChildren();if(s.length<3)return;data=data||await(await fetch('species.json')).json();
if(s!==q.value.trim().toLowerCase())return;const m=data.filter(d=>d[0].toLowerCase().includes(s)||d[1].toLowerCase().includes(s));if(!m.length){{hits.append(el('p','No photo of this species in the set.'));return}}
const u=document.createElement('ul');m.slice(0,20).forEach(d=>{{const l=document.createElement('li');l.append(el('b',d[1]||d[0]),' ');if(d[1])l.append(el('i',d[0]));
l.append(el('span',`${{d[3]}} of ${{d[2]}} photos right, genus ${{d[4]}} of ${{d[2]}}.`+(d[7]?` Also taken for ${{d[7]}}.`:'')+(d[6]?'':' Not on the app’s list.')));if(d[5])l.append(el('em',d[5]));u.append(l)}});hits.append(u);if(m.length>20)hits.append(el('p',`${{m.length-20}} more. Type a longer name.`))}}
q.addEventListener('input',find);
</script>
</body>
</html>
''')
for a, b in (("PLANT_OLD", B(OLD, "group/Plantae/other", "needless")), ("PLANT_NEW", B(S, "group/Plantae/other", "needless")), ("FIRST_OLD", B(OLD, "group/Plantae/other", "first")), ("FIRST_NEW", B(S, "group/Plantae/other", "first")), ("SURE_OLD", B(OLD, "group/Fungi/poisonous", "sure")), ("SURE_NEW", B(S, "group/Fungi/poisonous", "sure"))): PAGE = PAGE.replace(a, b)
open(OUT + "/index.html", "w", encoding="utf8").write(PAGE)
open(OUT + "/results.css", "w").write('''.report main>section{padding-block:72px}.report .tint{background:var(--cream)}
.intro{padding-block:36px 64px;display:flex;flex-direction:column;gap:22px}.intro p{font-size:20px;line-height:1.5;max-width:38em}
.report h2{max-width:20em}.report h3{font:700 26px/1.2 Bricolage,system-ui,sans-serif;letter-spacing:-.01em;margin:44px 0 10px}.report p{max-width:44em}
.scroll{overflow-x:auto}.scroll table{min-width:600px;margin-top:32px}.scroll .narrow{min-width:0;max-width:640px}
.report tbody th{width:auto;min-width:190px}.report td.b{width:24%;min-width:130px}.report td.b span{height:30px;min-width:56px;padding-left:12px;font-size:16px}.report td.b small{margin-top:3px}
.pairs td{min-width:120px}.pairs i,#hits i{color:#4D5146}.more{display:none}
.solid{min-height:48px;padding:0 24px;border:0;border-radius:24px;background:var(--forest);color:var(--cream);font:600 16px/1 Figtree,system-ui,sans-serif;cursor:pointer}
details{margin-top:28px}summary{cursor:pointer;font-weight:600;min-height:44px;display:flex;align-items:center}summary:before{content:"+";width:1.2em;font-size:22px}details[open] summary:before{content:"–"}
label{display:block;font-weight:600;margin:28px 0 8px}#q{width:min(460px,100%);height:54px;border:2px solid var(--forest);border-radius:14px;background:var(--paper);padding:0 16px;font:400 18px/1 Figtree,system-ui,sans-serif;color:var(--ink)}
#hits{margin:16px 0 24px}#hits ul{list-style:none;margin:0;padding:0}#hits li{padding:14px 0;border-top:1px solid #C9C09E}#hits span,#hits em{display:block;font-size:16px}#hits em{font-style:normal;color:#8A2A12;font-weight:600}
.plain{padding-left:1.2em;max-width:44em;margin:24px 0}.plain li{margin:8px 0}pre{background:var(--deep);color:var(--cream);border-radius:16px;padding:20px;overflow-x:auto;font-size:15px;line-height:1.6}
@media(max-width:520px){.report main>section{padding-block:52px}.report .bar nav{gap:14px}}
''')
print("page written", len(species), "species,", os.path.getsize(OUT + "/species.json") // 1000, "KB")
