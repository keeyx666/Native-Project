"""Splash native (tahap 14): pasang NativeSplash.java, ambil gambar splash (logo + foto stadium) dari www/index.html ke
android/app/src/main/assets (splash_logo.webp, splash_bg.webp), buka jembatan JS "AndroidSplash" di MainActivity, dan sisipkan
native-splash.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-footer.py (anchor AndroidFooter) dan sebelum JS diperkecil.
Kalau gambar tidak ketemu, splash native tetap tampil (gradasi + teks) tanpa foto/logo."""
import base64
import os
import re
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
ASSETS = "android/app/src/main/assets"
shutil.copy("NativeSplash.java", JAVA)
os.makedirs(ASSETS, exist_ok=True)

p = "www/index.html"
s = open(p, encoding="utf-8").read()

# 1) gambar dari index.html
i = s.find('<div id="splash"')
m = re.compile(r'<img[^>]*?src="data:image/(?:webp|png|jpeg);base64,([A-Za-z0-9+/=]+)"').search(s, i, i + 600000) if i >= 0 else None
if m:
    open(ASSETS + "/splash_logo.webp", "wb").write(base64.b64decode(m.group(1)))
else:
    print("PERINGATAN: logo splash tidak ditemukan di index.html")
m = re.search(r"#splash::before\{[^}]*?url\(data:image/(?:webp|png|jpeg);base64,([A-Za-z0-9+/=]+)\)", s)
if m:
    open(ASSETS + "/splash_bg.webp", "wb").write(base64.b64decode(m.group(1)))
else:
    print("PERINGATAN: foto latar splash tidak ditemukan di index.html")

# 2) MainActivity: daftarkan jembatan
p2 = JAVA + "/MainActivity.java"
t = open(p2, encoding="utf-8").read()
if '"AndroidSplash"' not in t:
    anchor = 'new NativeFooter(this, getBridge().getWebView()), "AndroidFooter");'
    assert t.count(anchor) == 1, "anchor AndroidFooter tidak ditemukan/ganda (urutan step berubah?)"
    t = t.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeSplash(this, getBridge().getWebView()), "AndroidSplash");', 1)
    open(p2, "w", encoding="utf-8").write(t)

# 3) JS
if 'id="nativeSplashJs"' not in s:
    js = open("native-splash.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeSplashJs">' + js + '</script>'
    k = s.rfind("</body>")
    s = (s[:k] + tag + s[k:]) if k >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeSplashJs"' in open(p, encoding="utf-8").read()
print("Splash native terpasang")
