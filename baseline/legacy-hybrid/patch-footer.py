"""Footer kredit native (tahap 13): pasang NativeFooter.java, buka jembatan JS "AndroidFooter" di MainActivity, dan sisipkan
native-footer.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-promo.py (anchor AndroidPromo) dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeFooter.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidFooter"' not in s:
    anchor = 'new NativePromo(this, getBridge().getWebView()), "AndroidPromo");'
    assert s.count(anchor) == 1, "anchor AndroidPromo tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeFooter(this, getBridge().getWebView()), "AndroidFooter");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeFooterJs"' not in s:
    js = open("native-footer.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeFooterJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeFooterJs"' in open(p, encoding="utf-8").read()
print("Footer kredit native terpasang")
