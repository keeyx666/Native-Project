"""Tombol popup Pro native: pasang NativeProDialog.java, buka jembatan "AndroidProDlg" di MainActivity, dan sisipkan
native-prodialog.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-header.py (anchor AndroidHeader)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeProDialog.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidProDlg"' not in s:
    anchor = 'new NativeHeader(this, getBridge().getWebView()), "AndroidHeader");'
    assert s.count(anchor) == 1, "anchor AndroidHeader tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeProDialog(this, getBridge().getWebView()), "AndroidProDlg");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeProJs"' not in s:
    js = open("native-prodialog.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeProJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeProJs"' in open(p, encoding="utf-8").read()
print("Tombol popup Pro native terpasang")
