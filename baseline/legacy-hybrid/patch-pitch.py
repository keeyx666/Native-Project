"""Lapangan XI native (tahap L): pasang NativePitch.java, buka jembatan JS "AndroidPitch" di MainActivity, dan sisipkan
native-pitch.js ke www/index.html. Dijalankan dari akar repo, SETELAH patch-cards.py (anchor AndroidCards)
dan sebelum JS diperkecil. NativeXi.java (diubah di tahap ini: rowAt/hover) disalin ulang oleh patch-xi.py."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativePitch.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidPitch"' not in s:
    anchor = 'new NativeCards(this, getBridge().getWebView()), "AndroidCards");'
    assert s.count(anchor) == 1, "anchor AndroidCards tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativePitch(this, getBridge().getWebView()), "AndroidPitch");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativePitchJs"' not in s:
    js = open("native-pitch.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativePitchJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativePitchJs"' in open(p, encoding="utf-8").read()
print("Lapangan XI native terpasang")
