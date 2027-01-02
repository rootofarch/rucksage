import subprocess, re, time, json, sys, html, atexit
@atexit.register
def _log():
    print("CRASHLOG", subprocess.run(["adb", "logcat", "-d", "-b", "crash"], capture_output=True, text=True).stdout[-5000:])
    print("AMLOG", "\n".join(l for l in subprocess.run(["adb", "logcat", "-d"], capture_output=True, text=True).stdout.splitlines() if re.search("ActivityManager.*rucksage|lowmemorykiller|ANR in", l))[-4000:])
def sh(*a, **k): return subprocess.run(["adb", *a], capture_output=True, text=True, **k).stdout
def dump():
    for _ in range(4):
        sh("shell", "uiautomator", "dump", "/sdcard/d.xml"); x = sh("shell", "cat", "/sdcard/d.xml")
        if "<node" in x: return x
        time.sleep(2)
    return ""
n = 0
def shot(name):
    global n; n += 1
    open(f"shots/{n:02d}-{name}.png", "wb").write(subprocess.run(["adb", "exec-out", "screencap", "-p"], capture_output=True).stdout)
def texts(x): return [html.unescape(t) for t in re.findall(r'(?:text|content-desc)="([^"]+)"', x)]
def find(t, x):
    for m in re.finditer(r"<node[^>]*>", x):
        a = m[0]; tx = [html.unescape(v) for v in re.findall(r'(?:text|content-desc)="([^"]*)"', a)]
        if any(v == t or (t.endswith("*") and v.startswith(t[:-1])) for v in tx):
            b = [int(v) for v in re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', a).groups()]
            if b[2] > b[0] and b[3] > b[1]: return (b[0] + b[2]) // 2, (b[1] + b[3]) // 2
W, HH = map(int, re.findall(r"(\d+)x(\d+)", sh("shell", "wm", "size"))[-1]); print("size", W, HH, flush=True)
def swipe(): sh("shell", "input", "swipe", str(W // 2), str(HH * 7 // 10), str(W // 2), str(HH * 35 // 100), "300")
def tap(t, wait=20, scroll=True, must=True):
    end = time.time() + wait; k = 0
    while time.time() < end:
        x = dump(); p = find(t, x)
        if p: sh("shell", "input", "tap", *map(str, p)); time.sleep(1.5); print("tap", t, flush=True); return True
        k += 1
        if scroll and k % 2 == 0: swipe()
        time.sleep(1)
    shot("MISSING-" + re.sub(r"\W+", "_", t)); print("NOT FOUND", t, texts(x)[:60], flush=True)
    if must: sys.exit(1)
def see(t, wait=20):
    end = time.time() + wait
    while time.time() < end:
        x = dump()
        if find(t, x): print("see", t, flush=True); return True
        time.sleep(1)
    shot("UNSEEN"); print("NOT SEEN", t, texts(x)[:60], flush=True); return False
P = "app.rucksage"
ok = []
def check(name, v): ok.append((name, bool(v))); print("CHECK", name, bool(v), flush=True)
sh("install", "-r", "app/build/outputs/apk/debug/app-debug.apk")
for p in ("ACCESS_FINE_LOCATION", "ACCESS_COARSE_LOCATION"): sh("shell", "pm", "grant", P, "android.permission." + p)
sh("emu", "geo", "fix", "29.25", "41.15")
sh("shell", "am", "start", "-n", P + "/.MainActivity"); time.sleep(12); shot("start")
tap("I have read this notice and agree.", 60); tap("Agree and continue"); time.sleep(3); shot("setup")
tap("Lite*", must=False); tap("Download", 30); time.sleep(5); shot("after-setup")
# photo with a known species into the gallery
print(sh("push", "emu/fly.jpg", "/sdcard/Download/fly.jpg"), sh("shell", "ls", "-la", "/sdcard/Download"))
for u in ("file:///storage/emulated/0/Download/fly.jpg", "file:///sdcard/Download/fly.jpg"): print(sh("shell", "am", "broadcast", "-a", "android.intent.action.MEDIA_SCANNER_SCAN_FILE", "-d", u))
print(sh("shell", "content", "call", "--uri", "content://media", "--method", "scan_volume", "--arg", "external_primary"))
time.sleep(5); print("MEDIA", sh("shell", "content", "query", "--uri", "content://media/external/images/media", "--projection", "_id:_display_name:_data"))
tap("Nature"); 
for i in range(40):
    x = dump()
    if find("From gallery", x): break
    time.sleep(5)
shot("nature-ready")
tap("From gallery"); time.sleep(5); shot("picker")
tap("Show roots", 10, False, False); time.sleep(2); shot("roots"); tap("Downloads", 10, False, False); time.sleep(2); shot("album"); tap("fly*", 10, False, False) or tap("Photo*", 5, False, False)
time.sleep(3); shot("picked")
see("Quite sure*", 60); shot("result"); tap("Save this find", 60); time.sleep(2); shot("saved")
check("gallery photo without a position is saved without one", see("Saved without a location.", 5))
tap("Note and details"); time.sleep(2); shot("detail")
tap("For example: by the stream, under beech trees*", 10, must=False) or tap("Note", 10)
sh("shell", "input", "text", "under%sbeech%strees"); time.sleep(2); sh("shell", "input", "keyevent", "111"); time.sleep(1)
tap("I am standing there now", 20); time.sleep(6); shot("located")
tap("Show on the map", 30); time.sleep(10); shot("map")
see("under", 1)
check("map shows the card of the find", see("Note and details", 15))
j = sh("shell", "run-as", P, "cat", "files/finds/finds.json"); print(j)
d = json.loads(j)["finds"][0]
check("note stored", d["note"] == "under beech trees"); check("place stored", abs(d["place"]["lat"] - 41.15) < 0.01)
tap("Close", must=False); time.sleep(3); shot("map-after-close"); tap("Use the online map", 10, must=False); time.sleep(2); shot("online-dialog"); tap("Turn on the online map", 6, False, False); time.sleep(12); shot("map-online")
sh("shell", "input", "tap", str(W // 2), str(int(HH * 0.44))); time.sleep(3); shot("marker-tapped"); check("marker can be tapped", see("Note and details", 5))
tap("Places"); time.sleep(1); shot("places-menu"); check("menu has my finds", see("My finds (1)", 5)); sh("shell", "input", "keyevent", "4"); time.sleep(1)
tap("Home"); time.sleep(2); shot("home"); tap("My finds"); time.sleep(2); shot("list")
tap("Export"); time.sleep(1); shot("export"); tap("GPX for map apps (1)"); time.sleep(4); shot("share")
print(sh("shell", "run-as", P, "ls", "-la", "cache/export")); g = sh("shell", "run-as", P, "sh", "-c", "'cat cache/export/*.gpx'"); print(g); check("gpx written", "<wpt" in g)
sh("shell", "input", "keyevent", "4"); time.sleep(2)
# restart: find still there
sh("shell", "am", "force-stop", P); sh("shell", "am", "start", "-n", P + "/.MainActivity"); time.sleep(10)
tap("My finds"); time.sleep(2); shot("after-restart")
x = dump(); check("find after restart", any("under beech trees" in t for t in texts(x)))
p = find("under beech trees", x); sh("shell", "input", "tap", *map(str, p)); time.sleep(2)
tap("Delete this find", 20); tap("Delete"); time.sleep(2); shot("deleted")
check("deleted with its photo", '"finds":[]' in sh("shell", "run-as", P, "cat", "files/finds/finds.json") and not sh("shell", "run-as", P, "ls", "files/finds/photos").strip())
c = sh("logcat", "-d", "-b", "crash"); print(c[-3000:]); check("no crash", P not in c)
bad = [n for n, v in ok if not v]; print("FAILED:", bad); sys.exit(bool(bad))
