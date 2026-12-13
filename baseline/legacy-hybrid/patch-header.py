"""Tombol header native: pasang NativeHeader.java, buka jembatan "AndroidHeader" di MainActivity, dan sisipkan
native-header.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-tabs.py (anchor AndroidTabs)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeHeader.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidHeader"' not in s:
    anchor = 'new NativeTabBar(this, getBridge().getWebView()), "AndroidTabs");'
    assert s.count(anchor) == 1, "anchor AndroidTabs tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeHeader(this, getBridge().getWebView()), "AndroidHeader");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeHeaderJs"' not in s:
    js = open("native-header.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeHeaderJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeHeaderJs"' in open(p, encoding="utf-8").read()
print("Tombol header native terpasang")
