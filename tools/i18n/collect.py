"""Finds tr()/tx() texts in the Kotlin code that are not in strings.json yet and appends them
(strings.json and en_list.txt). Never renumbers. Translate afterwards in tr/<lang>.txt, then run assemble.py."""
import re, json, glob, os
os.chdir(os.path.dirname(os.path.abspath(__file__)))
S = json.load(open("strings.json")); known = {x["en"] for x in S}
def calls(src):
    for m in re.finditer(r"\b(tr|tx)\(", src):
        i = m.end(); args = []; cur = ""; have = False; depth = 1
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
            if c == "(": depth += 1
            elif c == ")": depth -= 1
            elif c == "," and depth == 1: args.append(cur if have else None); cur = ""; have = False
            i += 1
        if have: args.append(cur)
        a = [x for x in args if x is not None]
        if m[1] == "tr" and len(a) >= 2: yield a[0], a[1]
        elif m[1] == "tx" and a: yield None, a[0]
def key(s):
    n = [-1]
    def f(_): n[0] += 1; return "{%d}" % n[0]
    return re.sub("\0", f, s).replace("\\n", "\n").replace('\\"', '"')
new = []
for f in sorted(glob.glob("../../app/src/main/java/**/*.kt", recursive=True)):
    for de, en in calls(open(f, encoding="utf-8").read()):
        k = key(en)
        if k in known or not re.search("[A-Za-z]{3}", k): continue
        known.add(k); new.append({"en": k, "de": key(de) if de else None, "files": ["v0.1"]})
json.dump(S + new, open("strings.json", "w", encoding="utf-8"), ensure_ascii=False, indent=1)
with open("en_list.txt", "a", encoding="utf-8") as o:
    for i, x in enumerate(new): o.write(f"{len(S) + i}|" + x["en"].replace("\n", "\\n") + "\n")
print(len(new), "new texts,", len(S) + len(new), "in total")
