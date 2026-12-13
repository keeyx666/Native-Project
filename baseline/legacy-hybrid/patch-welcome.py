"""Layar awal native (tahap N): pasang NativeWelcome.java, buka jembatan JS "AndroidWelcome" di MainActivity, dan sisipkan
native-welcome.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-promo.py (anchor AndroidPromo) dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeWelcome.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidWelcome"' not in s:
    anchor = 'new NativePromo(this, getBridge().getWebView()), "AndroidPromo");'
    assert s.count(anchor) == 1, "anchor AndroidPromo tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeWelcome(this, getBridge().getWebView()), "AndroidWelcome");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeWelcomeJs"' not in s:
    js = open("native-welcome.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeWelcomeJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeWelcomeJs"' in open(p, encoding="utf-8").read()
print("Layar awal native terpasang")
