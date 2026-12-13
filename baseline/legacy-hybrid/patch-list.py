"""Daftar native (tahap H): pasang NativeList.java, buka jembatan JS "AndroidList" di MainActivity, dan sisipkan
native-list.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-prodlg.py (anchor AndroidProDlg)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeList.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidList"' not in s:
    anchor = 'new NativeProDialog(this, getBridge().getWebView()), "AndroidProDlg");'
    assert s.count(anchor) == 1, "anchor AndroidProDlg tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeList(this, getBridge().getWebView()), "AndroidList");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeListJs"' not in s:
    js = open("native-list.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeListJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeListJs"' in open(p, encoding="utf-8").read()
print("Daftar native (Ringkasan + Pemain) terpasang")
