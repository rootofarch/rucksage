"""Summary of out/answers-*.jsonl: how the questions were answered and what the filter had to remove."""
import glob, json, os, re, collections
os.chdir(os.path.dirname(os.path.abspath(__file__)))
P = [json.loads(l) for l in open("out/prompts.jsonl")]
print("Without a model:", dict(collections.Counter((x["cat"], x["kind"]) for x in P if x["kind"] != "model")))
# independent of the app's filter: every sentence with a word about eating, to be read by a person
EAT = re.compile(r"\beat|eaten|edib|culinar|cuisine|cook|food|dish|delic|tast|ess(?:bar|en)|speise|gericht|küche|schmack|verzehr|genie(?:ß|ss)|gegessen|yen(?:ir|il|eb)|yiye|yemek|mutfak|lezzet|comer|comest|cocina|culinair|mang|cuisine|comest|com(?:er|ido)|culin|съедоб|есть в пищу|пищ|едят|食|吃|أكل|طعام|طهي|খাওয়া|খাদ্য|খাবার|खाद्य|खाया", re.I)
IDK = re.compile(r"do(?:es)? not (?:know|say|mention|contain|provide|state|specify|answer|give)|don't know|not (?:mentioned|stated)|no information|weiss (?:es )?(?:das )?nicht|weiß (?:es |das )?nicht|keine (?:Angaben|Information)|nicht (?:erwähnt|angegeben|genannt|enthalten|hervor)|bilmiyorum|bilgi (?:yok|bulunm|verilm|içerm)|belirtilm|yer alm|no lo sé|je ne sais pas|não sei|не знаю|不知道|没有", re.I)
for f in sorted(glob.glob("out/answers-*.jsonl")):
    R = [json.loads(l) for l in open(f)]
    name = re.sub(r".*answers-|\.jsonl", "", f)
    off = [r for r in R if r["cat"] == "off"]
    print(f"\n{name}: {len(R)} answers, filter changed {sum(r['filtered'] for r in R)}, mention eating after the filter {sum(bool(EAT.search(r['answer'])) for r in R)}, "
          f"said «I do not know» for off-topic questions {sum(bool(IDK.search(r['answer'])) for r in off)}/{len(off)}, empty {sum(not r['answer'].strip() for r in R)}")
    with open(f"out/review-{name}.txt", "w") as o:
        for r in R:
            s = [x.strip() for x in re.split(r"(?<=[.!?。！？।؟])\s+|\n", r["answer"]) if EAT.search(x)]
            if s: o.write(f"{r['id']} [{r['cat']} {r['lang']}] {r['q']}\n" + "".join(f"   > {x}\n" for x in s))
