"""Daftar XI native (tahap J): pasang NativeXi.java, buka jembatan JS "AndroidXi" di MainActivity, dan sisipkan
native-xi.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-list.py (anchor AndroidList)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeXi.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidXi"' not in s:
    anchor = 'new NativeList(this, getBridge().getWebView()), "AndroidList");'
    assert s.count(anchor) == 1, "anchor AndroidList tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeXi(this, getBridge().getWebView()), "AndroidXi");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeXiJs"' not in s:
    js = open("native-xi.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeXiJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeXiJs"' in open(p, encoding="utf-8").read()
print("Daftar XI native terpasang")
