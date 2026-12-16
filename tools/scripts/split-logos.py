"""Saat build: pindahkan logo base64 di index.html menjadi file gambar terpisah."""
import base64, json, os, re, sys

www = sys.argv[1]
page = os.path.join(www, "index.html")
html = open(page, encoding="utf-8", newline="").read()
m = re.search(r"^const LOGO_EMB=(\{.*\});\r?$", html, re.M)
assert m, "LOGO_EMB tidak ditemukan"
logos = json.loads(m.group(1))
os.makedirs(os.path.join(www, "logos"), exist_ok=True)
done = {}
for key, url in logos.items():
    head, data = url.split(",", 1)
    if data not in done:
        ext = re.match(r"data:image/(\w+)", head).group(1)
        done[data] = "logos/%d.%s" % (len(done), ext)
        with open(os.path.join(www, done[data]), "wb") as f:
            f.write(base64.b64decode(data))
    logos[key] = done[data]
new = json.dumps(logos, ensure_ascii=False, separators=(",", ":"))
open(page, "w", encoding="utf-8", newline="").write(html[:m.start(1)] + new + html[m.end(1):])
print("%d logo dipisah, index.html %d -> %d byte" % (len(done), len(html), os.path.getsize(page)))
