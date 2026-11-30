#!/usr/bin/env python3
"""Fetches Microsoft Fluent Emoji 3D (MIT licence) for the emoji Dotboard's picker uses and
stores them as 64 px WebP in app/src/main/assets/emoji/fluent/<codepoints>.webp.

Source: https://github.com/microsoft/fluentui-emoji  (MIT, © Microsoft Corporation)
Usage:  python3 tools/fetch_fluent_emoji.py <tree.json>   (tree from the GitHub trees API)
"""
import concurrent.futures as cf, io, json, os, re, sys, urllib.parse, urllib.request
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), "..")
OUT = os.path.join(ROOT, "app/src/main/assets/emoji/fluent")
RAW = "https://raw.githubusercontent.com/microsoft/fluentui-emoji/main/"
SIZE = 64

def key(s):  # codepoints without variation selectors
    return "_".join("%x" % ord(c) for c in s if ord(c) not in (0xFE0F, 0xFE0E))

def emoji_set():
    src = open(os.path.join(ROOT, "app/src/main/java/dev/dotboard/emoji/EmojiData.kt"), encoding="utf-8").read()
    blocks = re.findall(r'"""(.*?)"""', src, re.S)
    found = set()
    for b in blocks:
        for tok in b.split():
            if not tok.isascii(): found.add(tok)
    return found

def get(url, tries=6):
    import time
    for i in range(tries):
        try:
            with urllib.request.urlopen(url, timeout=30) as r: return r.read()
        except Exception:
            if i == tries - 1: raise
            time.sleep(1.5 * (i + 1))

def main(tree_path):
    tree = [x["path"] for x in json.load(open(tree_path))["tree"]]
    folders = sorted({p.rsplit("/", 1)[0] for p in tree if p.endswith("/metadata.json")})
    pngs = {}
    for p in tree:
        if p.endswith("_3d.png"):
            top = "/".join(p.split("/")[:2])
            # prefer the plain image, then the "Default" skin-tone variant
            if top not in pngs or "/Default/" in p: pngs[top] = p
    def meta(folder):
        try: return folder, json.loads(get(RAW + urllib.parse.quote(folder + "/metadata.json")))
        except Exception: return folder, None
    by_key = {}
    with cf.ThreadPoolExecutor(8) as ex:
        for folder, m in ex.map(meta, folders):
            if not m or folder not in pngs: continue
            uni = m.get("unicode") or ""
            k = "_".join(x for x in uni.lower().split() if x not in ("fe0f", "fe0e"))
            if k: by_key[k] = pngs[folder]
    wanted = {key(e) for e in emoji_set()}
    os.makedirs(OUT, exist_ok=True)
    todo = [(k, by_key[k]) for k in wanted if k in by_key]
    def fetch(item):
        k, path = item
        dest = os.path.join(OUT, k + ".webp")
        if os.path.exists(dest): return k
        try:
            data = get(RAW + urllib.parse.quote(path))
        except Exception:
            return None
        img = Image.open(io.BytesIO(data)).convert("RGBA").resize((SIZE, SIZE), Image.LANCZOS)
        img.save(dest, "WEBP", quality=82, method=6)
        return k
    with cf.ThreadPoolExecutor(8) as ex:
        done = [k for k in ex.map(fetch, todo) if k]
    print(f"metadata {len(by_key)}, wanted {len(wanted)}, saved {len(done)}, missing {len(wanted) - len(done)}")

if __name__ == "__main__":
    main(sys.argv[1])
