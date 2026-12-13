"""Bar lembar native: pasang NativeSheetBar.java, buka jembatan JS "AndroidSheetBar" di MainActivity, dan sisipkan
native-sheetbar.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-toolbar.py (anchor AndroidToolbar)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeSheetBar.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidSheetBar"' not in s:
    anchor = 'new NativeToolbar(this, getBridge().getWebView()), "AndroidToolbar");'
    assert s.count(anchor) == 1, "anchor AndroidToolbar tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeSheetBar(this, getBridge().getWebView()), "AndroidSheetBar");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeSheetBarJs"' not in s:
    js = open("native-sheetbar.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeSheetBarJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeSheetBarJs"' in open(p, encoding="utf-8").read()
print("Bar lembar native terpasang")
