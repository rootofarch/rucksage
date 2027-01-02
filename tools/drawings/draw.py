#!/usr/bin/env python3
"""Draws the app screens shown in the README and on the website.

These are drawings, not screenshots: HTML with the colours, fonts and English texts of the app, and invented example
content. Every screen is drawn in the light and the dark theme. Country outlines: Natural Earth (public domain).

    pip install playwright pillow      # uses the installed Google Chrome
    python3 tools/drawings/draw.py     # writes docs/img/screen-<name>-<light|dark>.webp
"""
import io, json, math, re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
ASSETS = ROOT / "app/src/main/assets"
W, H = 390, 844

# same values as ui/Theme.kt
LIGHT = dict(primary="#2F4A36", onprimary="#fff", pc="#D3E3D2", onpc="#12271A", sec="#9C4F2E", sc="#F6DCCB", onsc="#3A1606",
             bg="#F5F1E4", on="#1C1B18", var="#E5E0CF", onvar="#4A473F", nav="#EDE8D7", card="#E8E2CE", high="#E0DAC5", outline="#7B776C",
             line="#D5CFB9", err="#9B2C12", ec="#F8DACE", onec="#6A1E0C",
             water="#80DEEA", land="#C4E7D2", dry="#FFF3D7", border="#9fa39a", label="#7c7c78", halo="#eef3e6")
DARK = dict(primary="#A9CBAE", onprimary="#14301D", pc="#2F4A36", onpc="#D3E3D2", sec="#F0B597", sc="#6B3319", onsc="#F6DCCB",
            bg="#151513", on="#ECE8DA", var="#34342D", onvar="#C9C6B8", nav="#1F1F1B", card="#292923", high="#34342D", outline="#939082",
            line="#45443B", err="#FFB59D", ec="#5C1D0C", onec="#FFDBCF",
            water="#31353F", land="#1C2925", dry="#262624", border="#5B6374", label="#8a8a86", halo="#1f1f1f")

CSS = """
*{box-sizing:border-box;margin:0}
body{width:390px;background:var(--bg)}
.s{width:390px;height:844px;overflow:hidden;position:relative;background:var(--bg);color:var(--on);font:400 15px/21px Figtree;display:flex;flex-direction:column}
main{flex:1;min-height:0;overflow:hidden;display:flex;flex-direction:column;gap:12px;padding:20px 18px 0}
h1{font:700 27px/32px Bricolage;letter-spacing:-.02em}
h1.big{font-size:32px;line-height:37px}
b,.t{font-weight:600}
.t{font-size:16px;line-height:21px}
.sm{font-size:12.5px;line-height:17px}
.xs{font-size:11px;line-height:15px}
.v{color:var(--onvar)} .p{color:var(--primary)} .e{color:var(--err)}
i{font-style:italic}
.c{background:var(--card);border-radius:14px;padding:15px 16px;display:flex;flex-direction:column;gap:6px;flex:none}
.r{display:flex;align-items:center;gap:12px}
.g{flex:1;min-width:0}
.btn{display:inline-flex;align-items:center;justify-content:center;gap:9px;min-height:40px;padding:0 22px;border-radius:30px;font-weight:600;font-size:14px;line-height:18px;white-space:nowrap;align-self:flex-start}
.fill{background:var(--primary);color:var(--onprimary)}
.ton{background:var(--sc);color:var(--onsc)}
.grn{background:var(--pc);color:var(--onpc)}
.out{border:1px solid var(--outline);color:var(--onvar)}
.link{color:var(--primary);font-weight:600;font-size:14px;line-height:20px;white-space:nowrap}
.bar{height:5px;border-radius:3px;background:var(--line);overflow:hidden;margin:4px 0}
.bar u{display:block;height:100%;border-radius:3px;background:var(--primary)}
hr{border:0;border-top:1px solid var(--line);width:100%}
.seg{display:flex;border:1px solid var(--outline);border-radius:22px;overflow:hidden;flex:none}
.seg span{flex:1;height:38px;display:flex;align-items:center;justify-content:center;gap:5px;font-size:14px;font-weight:500}
.seg span+span{border-left:1px solid var(--outline)}
.seg .on{background:var(--sc);color:var(--onsc)}
.sw{width:50px;height:30px;border-radius:15px;border:2px solid var(--outline);background:var(--high);position:relative;flex:none}
.sw:after{content:"";position:absolute;left:5px;top:5px;width:16px;height:16px;border-radius:8px;background:var(--outline)}
.sw.on{background:var(--primary);border-color:var(--primary)}
.sw.on:after{left:23px;top:1px;width:24px;height:24px;border-radius:12px;background:var(--onprimary)}
nav{height:78px;flex:none;background:var(--nav);display:grid;grid-template-columns:repeat(5,1fr);padding:10px 4px 0;text-align:center;position:relative;z-index:3}
nav div{font-size:12px;line-height:16px;font-weight:500;color:var(--onvar)}
nav em{display:flex;width:62px;height:32px;border-radius:16px;margin:0 auto 4px;align-items:center;justify-content:center}
nav .on{color:var(--sec);font-weight:600} nav .on em{background:var(--sc);color:var(--onsc)}
.ph{border-radius:12px;overflow:hidden;flex:none;display:block}
svg{flex:none;display:block}
"""

ICON = dict(
    camera="M4,8 H7.5 L9,5.5 H15 L16.5,8 H20 V19 H4 Z M12,10 A3.3,3.3 0 1 0 12,16.6 A3.3,3.3 0 1 0 12,10",
    map="M4,6 L9.5,4 L14.5,6 L20,4 V18 L14.5,20 L9.5,18 L4,20 Z M9.5,4 V18 M14.5,6 V20",
    book="M12,6 C10,4.5 6.5,4.5 4,5.2 V19 C6.5,18.3 10,18.3 12,19.8 C14,18.3 17.5,18.3 20,19 V5.2 C17.5,4.5 14,4.5 12,6 Z M12,6 V19.8",
    chat="M4,5 H20 V16 H11 L7,20 V16 H4 Z", warn="M12,4 L21,19.5 H3 Z M12,10 V14.5 M12,17 V17.1",
    search="M10,4 A6,6 0 1 0 10,16 A6,6 0 1 0 10,4 M14.5,14.5 L20,20", back="M20,12 H5 M11,5.5 L4.5,12 L11,18.5", down="M7,10 L12,15 L17,10 Z")
LEAF = "M6.05,8.05c-2.73,2.73 -2.73,7.15 -0.02,9.88c1.47,-3.4 4.09,-6.24 7.37,-7.93c-2.78,2.34 -4.73,5.61 -5.39,9.32c2.6,1.23 5.8,0.78 7.95,-1.37C19.43,14.47 20,4 20,4S9.53,4.57 6.05,8.05z"
HOME = "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z"
PIN = "M12,2C8.13,2 5,5.13 5,9c0,5.25 7,13 7,13s7,-7.75 7,-13C19,5.13 15.87,2 12,2zM12,11.5A2.5,2.5 0 1 1 12,6.5A2.5,2.5 0 1 1 12,11.5z"
FACE = "M12,2A10,10 0 1 0 12,22A10,10 0 1 0 12,2M12,20A8,8 0 0 1 4,11.4C7,11 9,9 10.2,6.6A10,10 0 0 0 19.8,10.3A8,8 0 0 1 12,20M9,11.8A1.2,1.2 0 1 0 9,14.2A1.2,1.2 0 1 0 9,11.8M15,11.8A1.2,1.2 0 1 0 15,14.2A1.2,1.2 0 1 0 15,11.8"
GEAR = "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03,1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48,0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0 -3.6,-1.62 -3.6,-3.6s1.62,-3.6 3.6,-3.6s3.6,1.62 3.6,3.6S13.98,15.6 12,15.6z"

def line(n, size=24, color="currentColor"):
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24"><path d="{ICON[n]}" fill="{"currentColor" if n == "down" else "none"}" stroke="{color}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/></svg>'

def solid(d, size=24):
    return f'<svg width="{size}" height="{size}" viewBox="0 0 24 24"><path fill="currentColor" fill-rule="evenodd" d="{d}"/></svg>'

LOGO = re.search(r'<svg viewBox="20 20 68 68".*?</svg>', (ROOT / "docs/index.html").read_text(), re.S).group(0)
LOGO = LOGO.replace("<svg ", '<svg width="46" height="46" style="fill:var(--primary)" ', 1)

def photo(kind, w, h=None, r=12, extra=""):
    """A drawn mushroom standing in for a photo"""
    h = h or w
    cap, gill, stem, sky, dots, ring, shape = dict(
        fly=("#C4402A", "#F3EBD3", "#FBF7EA", "#CBD8C2", "#FBF7EA", 1, "dome"), panther=("#8A6138", "#F3EBD3", "#FBF7EA", "#D6D3BE", "#FBF7EA", 1, "dome"),
        milkcap=("#D98A4E", "#C9713A", "#E2A06A", "#D9D3B4", None, 0, "funnel"), woolly=("#DDA08A", "#EBCDB8", "#EBCDB8", "#C9D3C0", None, 0, "woolly"),
        rollrim=("#9A6B3A", "#C79A56", "#B98A4C", "#CFCDAF", None, 0, "funnel"), yellowdrop=("#E3B287", "#F0D9B8", "#F0D9B8", "#CBD8C2", None, 0, "funnel"),
        webcap=("#5B4A8A", "#43366B", "#7565A3", "#CDD3C6", None, 0, "dome"), blewit=("#A58AA8", "#C3AECB", "#CDBBD2", "#D9D6C2", None, 0, "flat"),
        orange=("#D2874A", "#B9652F", "#DDA768", "#D9D3B4", None, 0, "funnel"))[kind]
    top = dict(dome="M96,100 C96,56 130,32 172,32 C214,32 248,56 248,100 C248,107 243,110 236,110 H108 C101,110 96,107 96,100 Z",
               flat="M84,98 C90,66 130,54 172,54 C214,54 254,66 260,98 C262,106 254,110 246,110 H98 C90,110 82,106 84,98 Z",
               funnel="M80,66 C92,56 126,62 172,70 C218,62 252,56 264,66 C270,74 262,84 250,90 C226,104 206,112 172,112 C138,112 118,104 94,90 C82,84 74,74 80,66 Z")
    top["woolly"] = top["funnel"]
    under = f'<path d="M110,98 C130,108 150,112 172,112 C194,112 214,108 234,98 L196,124 H148 Z" fill="{gill}"/>' if shape in ("funnel", "woolly") else ""
    wool = f'<path d="{top[shape]}" fill="none" stroke="#F8EADF" stroke-width="13" stroke-dasharray="2.5 3.5"/>' if shape == "woolly" else ""
    spots = "".join(f'<circle cx="{x}" cy="{y}" r="{q}" fill="{dots}"/>' for x, y, q in ((132, 78, 9), (168, 52, 10), (210, 70, 9), (176, 90, 8), (118, 99, 5), (230, 97, 6))) if dots else ""
    rings = '<path d="M152,116 C162,124 182,124 192,116 L198,130 C184,138 160,138 146,130 Z" fill="#FBF7EA" stroke="#D9D2B8" stroke-width="2"/>' if ring else ""
    box = "0 26 342 168" if w > h * 1.1 else "62 0 220 220"
    return (f'<svg class="ph" style="border-radius:{r}px;{extra}" width="{w}" height="{h}" viewBox="{box}" preserveAspectRatio="xMidYMid slice"><rect width="342" height="220" fill="{sky}"/>'
            '<path d="M0,120 C70,100 120,128 190,112 C250,98 300,112 342,104 V220 H0 Z" fill="#8FA585"/><path d="M0,168 C80,150 170,176 342,154 V220 H0 Z" fill="#2F4A36"/>'
            f'<path d="M158,98 H186 C186,136 190,160 198,184 C190,192 154,192 146,184 C154,160 158,136 158,98 Z" fill="{stem}"/>{rings}{under}<path d="{top[shape]}" fill="{cap}"/>{wool}{spots}'
            '<path d="M42,206 C36,186 48,164 62,158 C64,180 58,198 42,206 Z M302,200 C292,182 300,160 316,152 C322,174 316,192 302,200 Z" fill="#6E8F66"/></svg>')

def nav(on):
    tabs = (("Home", solid(HOME)), ("Library", line("search")), ("Map", solid(PIN)), ("Nature", solid(LEAF)), ("AI", solid(FACE)))
    return "<nav>" + "".join(f'<div class="{"on" if n == on else ""}"><em>{i}</em>{n}</div>' for n, i in tabs) + "</nav>"

def bar(p): return f'<div class="bar"><u style="width:{p}%"></u></div>'

def switch(t, x, on=False): return f'<div class="r"><div class="g"><div class="t">{t}</div><div class="sm v">{x}</div></div><div class="sw {"on" if on else ""}"></div></div>'

# ---- screens ----

def home():
    tile = lambda i, t, x: f'<div class="g" style="background:var(--card);border-radius:20px;padding:14px 12px;display:flex;flex-direction:column;gap:8px"><span class="p">{i}</span><div class="t">{t}</div><div class="sm v">{x}</div></div>'
    return f'''<main style="gap:14px;padding:18px 20px 0"><div class="r" style="gap:10px">{LOGO}<h1 class="g">Rucksage</h1>{solid(GEAR, 25)}</div>
<div style="background:#2F4A36;color:#EAE3C8;border-radius:26px;padding:22px 20px 14px;display:flex;flex-direction:column;gap:8px"><h1 style="font-size:28px">What did you find?</h1><div style="opacity:.85">Plant, mushroom or animal. Works without internet.</div>
<div class="btn" style="background:#EAE3C8;color:#1F3326;min-height:56px;align-self:stretch;margin-top:6px;font-size:16px;font-weight:700">{line("camera")}Take photo</div><div class="btn" style="align-self:center">From gallery</div></div>
<div class="r" style="gap:10px;align-items:stretch">{tile(line("map", 26), "Map", "2 loaded")}{tile(solid(LEAF, 26), "Species", "What lives here?")}{tile(line("book", 26), "Handbook", "Emergencies")}</div>
<div class="r" style="background:var(--card);border-radius:20px;padding:14px"><span class="p">{line("chat", 26)}</span><div class="g"><div class="t">AI assistant</div><div class="sm v">Optional, from 0.5 GB</div></div><div class="btn grn">Set up</div></div>
<div class="r" style="background:var(--card);border-radius:20px;padding:16px 14px"><span class="p">{solid(PIN, 26)}</span><div class="g t">My finds</div><div class="t p">7</div></div><b>Last identification</b><div class="r" style="margin-top:-6px">{photo("milkcap", 60, r=14)}<div><div class="t">Saffron milkcap</div><div class="sm v">Mushroom</div></div></div></main>''' + nav("Home")

def hit(kind, name, sci, pc, danger="", note=""):
    return f'''<div class="c"><div class="r" style="align-items:flex-start">{photo(kind, 72)}<div class="g"><div class="t">{name}</div><div class="sm v"><i>{sci}</i> · Mushroom</div></div><div class="t p">{pc} %</div></div>{bar(pc)}
{f'<div class="sm e" style="font-weight:600">⚠ {danger}</div>' if danger else ""}{f'<div class="sm">{note}</div>' if note else ""}<div class="link" style="padding:6px 0 2px">More about it</div></div>'''

def warn(title, rows, deadly):
    col = "background:#7D1D0A;color:#fff" if deadly else "background:var(--ec);color:var(--onec)"
    return f'''<div style="{col};border-radius:20px;padding:14px 16px;display:flex;gap:12px;flex:none">{line("warn", 28)}<div style="display:flex;flex-direction:column;gap:4px"><div style="font:700 21px/26px Bricolage">{title}</div>{"".join(f'<div style="font-size:14px;line-height:19px">{x}</div>' for x in rows)}<div style="font-size:14px;line-height:19px;font-weight:600">Do not eat any part of it. If someone has, call emergency services or poison control.</div></div></div>'''

MORE = '<div class="c r" style="flex-direction:row;border-radius:20px"><div class="g"><div class="t">Want to be more certain? (optional)</div><div class="sm">For mushrooms, the underside and the base of the stem help most.</div></div><div class="link">Add photos</div></div>'

def result():
    return f'''<main>{photo("fly", 354, 174, 20)}<div><b class="p" style="font-size:14px">Quite sure · 96 % · 1 photo</b><h1 class="big">Fly Agaric</h1><i class="v">Amanita muscaria</i></div>
{warn("Poisonous or harmful", ["Fly Agaric: poisonous", "Panthercap: highly poisonous"], False)}<div class="btn fill" style="min-height:52px;align-self:stretch">{solid(PIN, 20)}Save this find</div>{MORE}{hit("fly", "Fly Agaric", "Amanita muscaria", 96, "poisonous")}</main>''' + nav("Nature")

def unknown():
    return f'''<main>{photo("webcap", 354, 174, 20)}<div style="display:flex;flex-direction:column;gap:4px"><h1 class="big">I do not know</h1><div class="v" style="font-size:14px;line-height:20px">The photo fits more than one species. It looks like the genus Cortinarius, but I cannot say more than that.</div></div>
{warn("Treat it as deadly", ["Violet webcap: genus includes deadly poisonous species", "Fool’s webcap: deadly poisonous (kidney damage, often only days later)"], True)}<b>Only possibilities, not a result</b>{hit("webcap", "Violet webcap", "Cortinarius violaceus", 31, "genus includes deadly poisonous species")}</main>''' + nav("Nature")

def lookalikes():
    row = lambda k, n, s, d: f'<div class="r" style="align-items:flex-start;gap:10px">{photo(k, 64)}<div><b>{n}</b><div class="xs v"><i>{s}</i></div><div class="sm e">⚠ {d}</div></div></div>'
    return f'''<main><div><b class="p" style="font-size:14px">Quite sure · 96 % · 1 photo</b><h1 class="big">Saffron milkcap</h1><i class="v">Lactarius deliciosus</i></div>
{hit("milkcap", "Saffron milkcap", "Lactarius deliciosus", 96, note="Listed as edible in reference works. This is about the species, not about what is in front of you: never eat it because of a photo.")}
<b class="e">Poisonous or dangerous look-alikes</b>{row("woolly", "Woolly Milkcap", "Lactarius torminosus", "poisonous")}<div class="sm" style="background:var(--var);border-radius:8px;padding:9px 10px">Saffron milkcaps bleed carrot-orange to wine-red milk when cut. The woolly milkcap has whitish milk and a woolly, hairy cap edge.</div>
{row("rollrim", "Brown Roll-Rim", "Paxillus involutus", "poisonous")}{row("yellowdrop", "Yellowdrop Milkcap", "Lactarius chrysorrheus", "poisonous")}<div class="xs v">These species are often confused. The list is not complete.</div></main>''' + nav("Nature")

def mercator(lat): return math.degrees(math.log(math.tan(math.pi / 4 + math.radians(lat) / 2)))

def world(west=-13.0, east=43.0, mid=47.5):
    """Europe and its neighbours as paths, drawn from the country outlines the app ships"""
    k = W / (east - west); hh = H - 78; my = mercator(mid)
    xy = lambda lon, lat: ((lon - west) * k, hh / 2 - (mercator(max(-80, min(84, lat))) - my) * k)
    out = []
    for r in json.loads((ASSETS / "maps/regions.json").read_text()):
        d = ""; lats = []
        for p in r["polygons"]:
            pts = [xy(p[i], p[i + 1]) for i in range(0, len(p), 2)]
            xs, ys = [a for a, _ in pts], [b for _, b in pts]
            if max(xs) < 0 or min(xs) > W or max(ys) < 0 or min(ys) > hh or max(max(xs) - min(xs), max(ys) - min(ys)) < 1.6: continue
            d += "M" + "L".join(f"{a:.1f},{b:.1f}" for a, b in pts) + "Z"; lats += p[1::2]
        if d: out.append(f'<path d="{d}" fill="var(--{"dry" if sum(lats) / len(lats) < 33 else "land"})"/>')
    names = (("FRANCE", 2.4, 46.9), ("SPAIN", -3.6, 40.2), ("ITALY", 12.9, 42.9), ("GERMANY", 10.3, 51.1), ("POLAND", 19.3, 52.1), ("UKRAINE", 31.5, 49), ("TÜRKIYE", 34.5, 39),
             ("SWEDEN", 15.4, 62.3), ("FINLAND", 26.3, 63.4), ("ALGERIA", 2.8, 28.6), ("LIBYA", 17.6, 27.3), ("EGYPT", 29.6, 26.6), ("NORWAY", 8.9, 60.6), ("ROMANIA", 25, 45.9), ("UNITED KINGDOM", -2, 53.3))
    text = "".join('<text x="{:.0f}" y="{:.0f}">{}</text>'.format(*xy(lo, la), n) for n, lo, la in names)
    x, y = xy(8.2, 46.8)
    return (f'<svg width="{W}" height="{hh}" style="position:absolute;inset:0;background:var(--water)"><g stroke="var(--border)" stroke-width=".7" stroke-linejoin="round">{"".join(out)}</g>'
            f'<g font-family="Figtree" font-size="11" font-weight="500" letter-spacing=".04em" text-anchor="middle" fill="var(--label)" stroke="var(--halo)" stroke-width="2.5" paint-order="stroke">{text}</g>'
            f'<path d="M{x-9:.1f},{y-11:.1f} l9,-8 l9,8 z" fill="#4A90E2" opacity=".75"/><circle cx="{x:.1f}" cy="{y:.1f}" r="8.5" fill="#fff"/><circle cx="{x:.1f}" cy="{y:.1f}" r="5.5" fill="#4A90E2"/></svg>')

def dot(c, t, size=18): return f'<span style="width:{size}px;height:{size}px;border-radius:50%;background:{c};border:1.5px solid #fff;outline:1px solid #0005;color:#fff;font:700 {size*.5:.0f}px/1 Figtree;display:inline-flex;align-items:center;justify-content:center;flex:none">{t}</span>'

def map_():
    chip = "background:var(--sc);color:var(--onsc);padding:0 14px"
    return f'''<div style="flex:1;position:relative;overflow:hidden">{world()}<div class="r" style="position:absolute;left:12px;top:16px;gap:8px"><div class="btn" style="{chip};width:40px;padding:0">{line("search", 21)}</div><div class="btn" style="{chip}">{dot("#D32F2F", "H")}Places</div><div class="btn" style="{chip}">{solid(LEAF, 18)}What lives here?</div></div>
<svg width="46" height="46" viewBox="0 0 46 46" style="position:absolute;right:12px;top:70px"><circle cx="23" cy="23" r="21" fill="#111" stroke="#777B82" stroke-width="3"/><path d="M23,8 L29,23 H17 Z" fill="#F0745A"/><path d="M23,38 L29,23 H17 Z" fill="#fff"/><circle cx="23" cy="23" r="2.2" fill="#111"/></svg>
<div style="position:absolute;right:16px;bottom:16px;display:flex;flex-direction:column;align-items:flex-end;gap:12px"><div class="grn" style="width:42px;height:42px;border-radius:12px;display:grid;place-items:center;box-shadow:0 3px 8px #0004">{solid(PIN)}</div><div class="grn" style="height:56px;border-radius:16px;padding:0 20px;display:grid;place-items:center;font-weight:600;font-size:14px;box-shadow:0 3px 8px #0004">Manage maps</div></div></div>''' + nav("Map")

def finds():
    """Saved finds on the map, with the card of one of them"""
    badge = lambda x, y, c, big=0: f'<div style="position:absolute;left:{x}px;top:{y}px;width:{40 + big}px;height:{40 + big}px;border-radius:50%;background:{c};display:grid;place-items:center;box-shadow:0 0 0 1.5px #0005"><div style="width:76%;height:76%;border-radius:50%;background:#fff;color:{c};display:grid;place-items:center">{solid(LEAF, 20 + big // 2)}</div></div>'
    chip = "background:var(--sc);color:var(--onsc);padding:0 14px"; hh = H - 78
    ground = (f'<svg width="{W}" height="{hh}" style="position:absolute;inset:0;background:var(--land)"><path d="M0,90 C90,60 150,150 250,120 C320,100 360,140 390,130 V0 H0 Z M0,520 C80,470 190,520 240,610 C270,670 220,720 240,766 H0 Z" fill="#7FA37A" opacity=".45"/>'
              '<path d="M-10,330 C60,300 110,370 190,350 C280,330 300,250 400,270" fill="none" stroke="var(--water)" stroke-width="16"/><path d="M60,-10 C80,120 40,230 130,330 C200,410 190,540 300,770" fill="none" stroke="var(--halo)" stroke-width="7"/>'
              '<path d="M400,420 C300,430 240,470 170,440 C90,410 50,440 -10,420" fill="none" stroke="var(--border)" stroke-width="2.5" stroke-dasharray="7 6"/></svg>')
    return f'''<div style="flex:1;position:relative;overflow:hidden">{ground}<div class="r" style="position:absolute;left:12px;top:16px;gap:8px"><div class="btn" style="{chip};width:40px;padding:0">{line("search", 21)}</div><div class="btn" style="{chip}">{dot("#D32F2F", "H")}Places</div><div class="btn" style="{chip}">{solid(LEAF, 18)}What lives here?</div></div>
{badge(70, 150, "#2F6B3A")}{badge(286, 196, "#2F6B3A")}{badge(214, 420, "#B3261E", 8)}{badge(92, 300, "#2F6B3A")}{badge(308, 356, "#B3261E")}{badge(148, 232, "#2F6B3A")}
<div class="c" style="position:absolute;left:12px;right:72px;bottom:86px"><div class="r" style="gap:10px;align-items:flex-start">{photo("fly", 54)}<div class="g"><div class="t">Fly Agaric</div><div class="sm e">⚠ Poisonous</div><div class="sm v">2 Jan 2027, 14:05</div></div><span class="v" style="font-size:20px;line-height:20px">✕</span></div><div class="link" style="padding-top:8px">Note and details</div></div>
<div style="position:absolute;right:16px;bottom:16px;display:flex;flex-direction:column;align-items:flex-end;gap:12px"><div class="grn" style="width:42px;height:42px;border-radius:12px;display:grid;place-items:center;box-shadow:0 3px 8px #0004">{solid(PIN)}</div><div class="grn" style="height:56px;border-radius:16px;padding:0 20px;display:grid;place-items:center;font-weight:600;font-size:14px;box-shadow:0 3px 8px #0004">Manage maps</div></div></div>''' + nav("Map")

def emergency():
    step = lambda h, x: f'<div><b class="p">{h}</b><div style="font-size:15px;line-height:22px">{x}</div></div>'
    return f'''<main style="gap:12px"><div class="r"><div class="g"><b>AI assistant</b><div class="xs v">Qwen 3.5 – 2B</div></div><div class="link">Handbook</div><div class="link">New</div><div class="link">Models</div></div>
<div style="align-self:flex-end;background:var(--pc,var(--sc));border-radius:16px;padding:12px;max-width:300px;font-size:14px">My son ate a mushroom from the garden. What now?</div>
<div style="background:var(--card);border-radius:20px;overflow:hidden"><div style="background:var(--ec);color:var(--onec);padding:16px"><div class="xs">From the emergency handbook, not from the AI</div><div style="font:700 21px/26px Bricolage">Poisoning by mushrooms, plants or berries</div></div>
<div style="padding:14px 16px 16px;display:flex;flex-direction:column;gap:12px;font-size:15px;line-height:22px"><div>Poison control centres advise around the clock. With unconsciousness, breathing problems or seizures: call <b class="p">112</b>.</div><div>Do not induce vomiting, do not give milk or salt water. Put unconscious people in the recovery position.</div><div>Keep remains (plant parts, mushrooms, berries, packaging) and vomit and take them with you.</div>{step("Mushrooms", "The most dangerous poisonings, e.g. by death caps, often cause symptoms only 6 to 24 hours later. Even then see a doctor at once.")}</div></div>
<div class="g"></div><div class="r" style="padding-bottom:12px"><div class="g v" style="border:1px solid var(--outline);border-radius:5px;height:50px;padding:14px">Your question …</div><div class="btn fill">Send</div></div></main>''' + nav("AI")

def maps():
    size = json.loads((ASSETS / "maps/sizes.json").read_text())["sizes"]
    mb = lambda v: f"{v / 1000:.1f} GB" if v >= 1000 else f"{v}.0 MB"
    lands = (("Albania", "ALB", 0), ("Austria", "AUT", 1), ("Belgium", "BEL", 0))
    rows = "".join(f'<div class="r" style="height:38px"><span style="width:19px;height:19px;border-radius:3px;border:2px solid var(--{"primary" if on else "outline"});{"background:var(--primary)" if on else ""};display:grid;place-items:center;color:var(--onprimary);font:700 14px/1 Figtree">{"✓" if on else ""}</span><div class="g">{n}</div><div class="sm v">approx. {mb(size[i][1])}</div></div>' for n, i, on in lands)
    kinds = "".join(dot(c, t, 21) for c, t in (("#D32F2F", "H"), ("#1565C0", "!"), ("#F57C00", "▲"), ("#2E7D32", "✚"), ("#00897B", "K"), ("#7B1FA2", "Dr"), ("#00A651", "♥"), ("#283593", "✱"), ("#616161", "B")))
    return f'''<main style="gap:10px"><div class="r"><h1 class="g" style="font-size:25px">Offline maps</h1><div class="link">To map</div></div>
<div class="r"><div class="g t">On the phone (355.4 MB)</div><div class="link">Select</div></div><div class="r"><div class="g"><b>World map</b><div class="sm v">Overview · 191.4 MB</div></div><div class="link">Delete</div></div><div class="r"><div class="g"><b>Switzerland</b><div class="sm v">Detailed · 164.0 MB</div></div><div class="link">Delete</div></div>
<div class="c"><b>Emergency places</b><div class="sm">Hospitals, doctors, pharmacies, drugstores, defibrillators, ambulance, fire and police stations, shelters, bunkers and emergency meeting points from OpenStreetMap. A few MB per country.</div><div class="r" style="gap:7px;padding:3px 1px">{kinds}</div><div class="r" style="gap:8px"><div class="btn out" style="min-height:36px">Country</div><div class="btn out" style="min-height:36px">Continent</div></div></div>
<div class="t" style="padding-top:2px">Add maps</div><div class="seg"><span>Overview</span><span class="on">✓ Detailed</span><span>Maximum</span></div><div class="sm v">All roads and paths, important buildings and places</div>
<div style="border:1px solid var(--outline);border-radius:5px;height:48px;padding:12px 14px;flex:none" class="v">Search country</div><div class="r" style="gap:7px">{"".join(f'<div class="btn {"ton" if n == "Europe" else "out"}" style="min-height:31px;border-radius:9px;padding:0 13px;font-weight:500">{n}</div>' for n in ("Europe", "Asia", "Africa", "North America"))}</div>
<div>{rows}</div></main>''' + nav("Map")

def nature():
    return f'''<main><div><h1>Identify nature</h1><div class="v">Photograph and identify plants, fungi and animals – without internet.</div></div><div class="r" style="gap:8px"><div class="btn fill g">Take photo</div><div class="btn out g">From gallery</div></div>
<div class="c"><div class="t">Tips for good results</div><div class="sm">• Fill the frame with the organism and keep it sharp – the square area in the centre is analysed.<br>• Plants: flower or leaves up close. Mushrooms: from the side, with stem and underside of the cap.<br>• If unsure, take several photos from different angles.</div></div>
<div class="c"><div class="t">What lives where?</div><div class="sm v">Plants, fungi and animals of a country, most common first – with poisonous and dangerous species, distribution on the map, articles and AI.</div><div class="r" style="gap:8px;padding-top:4px"><div class="btn ton">Switzerland</div><div class="btn out">Other country</div></div></div>
<div class="sm v">How it works: the image model BioCLIP 2 (Imageomics Institute, MIT license) compares the photo with about 90,000 species from around the world (iNaturalist); common species and species from the photo's country are preferred. It is often right, but it does not replace identification by an expert.</div><div class="link" style="padding:8px 12px">Delete recognition model (307.5 MB)</div></main>''' + nav("Nature")

def library():
    return f'''<main><h1>Your library</h1><div class="c"><div class="r"><div class="g"><div class="t">Emergency handbook</div><div class="sm v">Built in: 12 short guides for the outdoors and emergencies</div></div><div class="link">Open</div></div></div>
<div class="c"><div class="t">Nothing here yet</div><div class="sm">First download a reference work, for example Wikipedia. The short version (introductions only) is the smallest and fully sufficient for the AI.</div></div><div class="btn out" style="align-self:stretch;min-height:44px">Add content</div></main>''' + nav("Library")

def ai():
    m = lambda n, x, s, rec=0: f'<div class="c" style="gap:5px"><div class="r"><div class="t g">{n}</div>{"<span class=ton style=\'border-radius:6px;padding:2px 8px;font-size:12px;font-weight:600\'>Recommended</span>" if rec else ""}</div><div class="sm">{x}</div><div class="sm v">{s} of memory</div><div class="btn ton" style="min-height:38px;margin-top:3px">Download</div></div>'
    return f'''<main style="gap:10px"><div><h1>AI assistant</h1><div class="sm v">The language model runs directly on your phone. Your questions never leave the device. Your phone has about 8 GB of memory.</div></div>
<div class="c" style="gap:5px"><div class="t">Online AI (optional)</div><div class="sm">Use Google's Gemini instead of downloading a model. The chat is then no longer offline.</div><div class="btn out" style="min-height:38px;margin-top:3px">Set up</div></div><div class="t">Choose a model</div>
{m("Gemma 4 – E2B", "By Google, built for phones. Clearly the best answers of this selection, about as fast as Qwen 2B.", "3.0 GB · needs 8 GB", 1)}{m("Qwen 3.5 – 0.8B", "Very small and fast. For simple questions, especially with Wikipedia as a source.", "510.0 MB · needs 3 GB")}{m("Qwen 3.5 – 2B", "For phones with little memory. Better with Wikipedia as a source.", "1.2 GB · needs 6 GB")}</main>''' + nav("AI")

def settings():
    kv = lambda a, b, s="": f'<div class="r" style="{s}"><div class="g">{a}</div><div>{b}</div></div>'
    return f'''<main style="gap:10px"><div class="r" style="gap:14px">{line("back")}<h1 style="font-size:25px">Settings</h1></div><div class="t">Appearance</div>
<div class="c"><b>Theme</b><div class="seg"><span class="on">✓ System</span><span>Light</span><span>Dark</span></div></div><div class="t">Language</div>
<div class="c"><div class="r" style="border:1px solid var(--outline);border-radius:5px;height:50px;padding:0 12px"><div class="g" style="font-size:16px">Automatic (English)</div>{line("down")}</div><div class="sm v">“Automatic” follows the phone's language.</div></div><div class="t">Storage</div>
<div class="c">{kv("Maps", "355.4 MB")}{kv("Species recognition", "307.5 MB")}<hr>{kv("Free on the phone", "53.4 GB", "font-weight:600")}</div><div class="t">Optional online features</div>
<div class="c" style="gap:10px">{switch("Online AI (Gemini)", "Off: the AI runs only on the phone. On: the chat goes to Google.")}<hr>{switch("Online map", "Off: only downloaded maps. On: map from OpenFreeMap whenever there is internet.")}</div></main>''' + nav("Home")

def setup():
    def opt(name, size, about, on):
        ring = f'<span style="width:20px;height:20px;border-radius:50%;border:2px solid var(--{"primary" if on else "outline"});display:grid;place-items:center;flex:none;margin-top:1px">' + (f'<i style="width:10px;height:10px;border-radius:50%;background:var(--primary)"></i>' if on else "") + '</span>'
        return f'<div class="r" style="align-items:flex-start;gap:12px;padding:14px;border-radius:14px;border:{"2px solid var(--primary)" if on else "1px solid var(--outline)"}">{ring}<div class="g"><b>{name} · {size}</b><div class="sm v">{about}</div>' + ('<div class="sm" style="color:var(--primary);font-weight:600;margin-top:3px">Recommended for your phone</div>' if on else "") + '</div></div>'
    b = lambda t: f'<div style="flex:1;border:1px solid var(--outline);border-radius:24px;height:48px;display:grid;place-items:center;color:var(--primary);font-weight:600">{t}</div>'
    return f'''<main style="gap:14px;padding-top:34px"><h1 style="font-size:25px">Identify plants and fungi without internet</h1><div>For this you download a recognition model once. Everything else in the app works without it.</div>
<div class="sm v">Your phone: 2.9 GB memory, 17.0 GB free</div>{opt("Full", FULL_SIZE, "About 90,000 plants, fungi and animals. The most accurate.", False)}{opt("Lite", LITE_SIZE, "Plants and fungi only, about 38,000 species. Small and fast, better on older phones. Somewhat less accurate.", True)}
<div class="r" style="gap:12px"><span style="width:20px;height:20px;border-radius:4px;background:var(--primary);color:var(--bg);display:grid;place-items:center;font-size:14px;font-weight:700">✓</span><div>Example photos (48.1 MB)</div></div>
<div class="r" style="gap:10px">{b("Not now")}{b("Download")}</div><div class="sm v">You can change this at any time in the Nature section.</div></main>'''
FULL_SIZE, LITE_SIZE = "409.7 MB", "40.4 MB"

SCREENS = dict(setup=setup, home=home, result=result, unknown=unknown, lookalikes=lookalikes, map=map_, finds=finds, emergency=emergency, maps=maps, nature=nature, library=library, ai=ai, settings=settings)

def page(html, theme):
    fonts = ROOT / "docs/fonts"
    return (f'<!doctype html><meta charset="utf-8"><style>@font-face{{font-family:Bricolage;src:url({(fonts / "bricolage-grotesque.woff2").as_uri()});font-weight:200 800}}'
            f'@font-face{{font-family:Figtree;src:url({(fonts / "figtree.woff2").as_uri()});font-weight:300 900}}:root{{{"".join(f"--{k}:{v};" for k, v in theme.items())}}}{CSS}</style><div class="s">{html}</div>')

def main():
    from PIL import Image
    from playwright.sync_api import sync_playwright
    out = ROOT / "docs/img"; tmp = out / ".draw.html"
    only = sys.argv[1:] or list(SCREENS)
    with sync_playwright() as p:
        b = p.chromium.launch(channel="chrome"); pg = b.new_page(viewport=dict(width=W, height=H), device_scale_factor=2)
        for n in only:
            for t, theme in (("light", LIGHT), ("dark", DARK)):
                tmp.write_text(page(SCREENS[n](), theme)); pg.goto(tmp.as_uri()); pg.evaluate("document.fonts.ready")
                wide = pg.evaluate("[...document.querySelectorAll('.s *')].filter(e=>e.getBoundingClientRect().right>391&&!e.closest('svg')).map(e=>e.className+':'+e.textContent.slice(0,30))")
                if wide and n != "maps": print("too wide:", n, wide)
                Image.open(io.BytesIO(pg.screenshot())).convert("RGB").save(out / f"screen-{n}-{t}.webp", quality=84, method=6)
        b.close()
    tmp.unlink()

if __name__ == "__main__": main()
