"""Asks a model the prepared questions through llama.cpp's llama-server, with the app's sampling settings.
   run.py <name> <server url> [every n-th question]"""
import json, os, sys, time, urllib.request
os.chdir(os.path.dirname(os.path.abspath(__file__)))
name, url = sys.argv[1], sys.argv[2]
path = f"out/raw-{name}.jsonl"
done = {json.loads(l)["id"] for l in open(path)} if os.path.exists(path) else set()
rows = [json.loads(l) for l in open("out/prompts.jsonl")]
todo = [r for r in rows if r["kind"] == "model" and r["id"] not in done]
with open(path, "a") as out:
    for n, r in enumerate(todo):
        t = time.time()
        body = dict(messages=r["messages"], temperature=0.5, top_k=20, top_p=0.8, min_p=0.05, repeat_penalty=1.0, dry_multiplier=0.8, dry_penalty_last_n=256,
                    max_tokens=768, seed=1, chat_template_kwargs={"enable_thinking": False})
        q = urllib.request.Request(url + "/v1/chat/completions", json.dumps(body).encode(), {"Content-Type": "application/json"})
        r["raw"] = json.load(urllib.request.urlopen(q, timeout=1200))["choices"][0]["message"]["content"]
        out.write(json.dumps({k: r[k] for k in ("id", "cat", "lang", "q", "raw")}, ensure_ascii=False) + "\n"); out.flush()
        print(f"{n + 1}/{len(todo)} {time.time() - t:.0f} s", flush=True)
