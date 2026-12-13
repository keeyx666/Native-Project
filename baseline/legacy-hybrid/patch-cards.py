"""Kartu atas editor pemain native (tahap K): pasang NativeCards.java, buka jembatan JS "AndroidCards" di MainActivity,
dan sisipkan native-cards.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-xi.py (anchor AndroidXi)
dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeCards.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidCards"' not in s:
    anchor = 'new NativeXi(this, getBridge().getWebView()), "AndroidXi");'
    assert s.count(anchor) == 1, "anchor AndroidXi tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeCards(this, getBridge().getWebView()), "AndroidCards");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeCardsJs"' not in s:
    js = open("native-cards.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeCardsJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeCardsJs"' in open(p, encoding="utf-8").read()
print("Kartu atas editor pemain native terpasang")
