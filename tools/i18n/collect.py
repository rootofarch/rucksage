"""Finds the tr("…") texts in the Kotlin code and brings strings.json and en_list.txt up to date: new texts are appended
(never renumbered), texts that are gone are marked "unused". Translate afterwards in tr/<lang>.txt, then run assemble.py."""
import re, json, glob, os, extras
os.chdir(os.path.dirname(os.path.abspath(__file__)))
S = json.load(open("strings.json")); known = {x["en"] for x in S}
def calls(src):
    for m in re.finditer(r"(?<![\w.])tr\(", src):
        i = m.end(); args = []; cur = ""; have = False; plain = True; depth = 1
        while depth and i < len(src):
            c = src[i]
            if c == '"':
                j = i + 1; s = ""
                while src[j] != '"':
                    if src[j] == "\\": s += src[j:j + 2]; j += 2; continue
                    if src[j] == "$" and src[j + 1] == "{":
                        d = 1; k = j + 2
                        while d:
                            if src[k] == "{": d += 1
                            elif src[k] == "}": d -= 1
                            elif src[k] == '"':
                                k += 1
                                while src[k] != '"': k += 1
                            k += 1
                        s += "\0"; j = k; continue
                    if src[j] == "$" and src[j + 1].isalpha():
                        k = j + 1
                        while src[k].isalnum() or src[k] == "_": k += 1
                        s += "\0"; j = k; continue
                    s += src[j]; j += 1
                cur += s; have = True; i = j + 1; continue
            if c == "(": depth += 1; plain = False
            elif c == ")": depth -= 1
            elif c == "," and depth == 1: args.append(cur if have else None); cur = ""; have = False
            elif not c.isspace() and c != "+": plain = False
            i += 1
        if have: args.append(cur)
        if args and args[0] is not None and plain: yield args[0]
def key(s):
    n = [-1]
    def f(_): n[0] += 1; return "{%d}" % n[0]
    return re.sub("\0", f, s).replace("\\n", "\n").replace('\\"', '"')
new = []; used = set()
for f in sorted(glob.glob("../../app/src/main/java/**/*.kt", recursive=True)):
    for en in calls(open(f, encoding="utf-8").read()):
        k = key(en)
        if not re.search("[A-Za-z]{2}", k): continue
        used.add(k)
        if k in known: continue
        known.add(k); new.append({"en": k, "files": [os.path.basename(f)]})
used |= {x.replace("{", "{{").replace("}", "}}") for x in extras.texts()}
for x in sorted(used - known): known.add(x); new.append({"en": x, "files": ["extras"]})
danger = {x.replace("{", "{{").replace("}", "}}") for x in extras.warnings()}
for x in S + new:
    x.pop("unused", None); x.pop("data", None)
    if x["en"] not in used: x["unused"] = True
    elif x["en"] in danger: x["data"] = True   # German comes from the species list itself
json.dump(S + new, open("strings.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
with open("en_list.txt", "a", encoding="utf-8") as o:
    for i, x in enumerate(new): o.write(f"{len(S) + i}|" + x["en"].replace("\n", "\\n") + "\n")
print(len(new), "new,", sum(1 for x in S if x.get("unused")), "unused,", len(S) + len(new), "in total")
