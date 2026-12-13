"""Tab bawah native: pasang NativeTabBar.java, buka jembatan "AndroidTabs" di MainActivity, dan sisipkan
native-tabs.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-sheetbar.py (anchor AndroidSheetBar)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeTabBar.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidTabs"' not in s:
    anchor = 'new NativeSheetBar(this, getBridge().getWebView()), "AndroidSheetBar");'
    assert s.count(anchor) == 1, "anchor AndroidSheetBar tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeTabBar(this, getBridge().getWebView()), "AndroidTabs");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeTabsJs"' not in s:
    js = open("native-tabs.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeTabsJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeTabsJs"' in open(p, encoding="utf-8").read()
print("Tab bawah native terpasang")
