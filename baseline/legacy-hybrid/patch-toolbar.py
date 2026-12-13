"""Toolbar Pemain native: pasang NativeToolbar.java, buka jembatan JS "AndroidToolbar" di MainActivity, dan sisipkan
native-toolbar.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-toast.py (anchor AndroidToast)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeToolbar.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidToolbar"' not in s:
    anchor = 'new NativeToast(this, getBridge().getWebView()), "AndroidToast");'
    assert s.count(anchor) == 1, "anchor AndroidToast tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeToolbar(this, getBridge().getWebView()), "AndroidToolbar");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeToolbarJs"' not in s:
    js = open("native-toolbar.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeToolbarJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeToolbarJs"' in open(p, encoding="utf-8").read()
print("Toolbar native terpasang")
