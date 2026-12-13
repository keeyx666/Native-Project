"""Banner promo native (tahap M): pasang NativePromo.java, buka jembatan JS "AndroidPromo" di MainActivity, dan sisipkan
native-promo.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-pitch.py (anchor AndroidPitch) dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativePromo.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidPromo"' not in s:
    anchor = 'new NativePitch(this, getBridge().getWebView()), "AndroidPitch");'
    assert s.count(anchor) == 1, "anchor AndroidPitch tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativePromo(this, getBridge().getWebView()), "AndroidPromo");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativePromoJs"' not in s:
    js = open("native-promo.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativePromoJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativePromoJs"' in open(p, encoding="utf-8").read()
print("Banner promo native terpasang")
