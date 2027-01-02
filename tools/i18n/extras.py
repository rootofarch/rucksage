"""Texts that are not written as tr("…") in the code: labels of enums, continents, groups, AI models, warnings."""
import os, re
R = os.path.dirname(os.path.abspath(__file__)) + "/../../app/src/main/"
J, A = R + "java/app/rucksage/", R + "assets/"

def warnings():
    out = set()
    for line in open(A + "nature/species.tsv", encoding="utf-8"):
        c = line.rstrip("\n").split("\t")
        if len(c) > 6 and c[6]: out.add(c[6])
    return out

def texts():
    read = lambda f: open(J + f, encoding="utf-8").read()
    find = lambda rx, s: {x for m in re.finditer(rx, s, re.M) for x in m.groups()}
    out = find(r'^\s+[A-Z]+\("([^"]+)", ', read("ui/Root.kt"))
    out |= find(r'^\s+[A-Z]+\("[a-z]", [\d.]+f, 0x[0-9A-Fa-f]+\.toInt\(\), "([^"]+)"\)', read("places/Places.kt"))
    out |= find(r'^\s+[A-Z_]+\("([^"]+)", (?:true, |false, )?\{', read("ui/SpeciesUi.kt"))
    s = read("maps/Regions.kt")
    out |= find(r'^\s+[A-Z]+\(\d+, "([^"]+)", "([^"]+)"\),', s) | find(r'"[^"]+" -> "([^"]+)"', s)
    s = read("nature/SpeciesTable.kt")
    out |= find(r'"[^"]+" to "([^"]+)"', s[s.index("GROUP_EN"):])
    out |= find(r'about = "([^"]+)"', read("ai/Models.kt"))
    return out | warnings()
