"""Toast native: pasang NativeToast.java, buka jembatan JS "AndroidToast" di MainActivity, dan sisipkan
native-toast.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-settings.py (anchor AndroidPop)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeToast.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidToast"' not in s:
    anchor = 'new PopPanel(this, getBridge().getWebView()), "AndroidPop");'
    assert s.count(anchor) == 1, "anchor AndroidPop tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeToast(this, getBridge().getWebView()), "AndroidToast");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeToastJs"' not in s:
    js = open("native-toast.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeToastJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeToastJs"' in open(p, encoding="utf-8").read()
print("Toast native terpasang")
