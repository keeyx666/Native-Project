"""Menu tekan-lama, bar pilih banyak, overlay memuat, dan dialog isian native (tahap 12): pasang NativeMenu.java, buka
jembatan JS "AndroidMenu" di MainActivity, dan sisipkan native-menu.js ke www/index.html. Dijalankan dari akar repo,
SETELAH patch-toast.py (anchor AndroidToast) dan sebelum JS diperkecil. native-prodialog.js (diubah di tahap ini: dialog
data-nmu dilewati) disalin ulang oleh patch-prodlg.py."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeMenu.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidMenu"' not in s:
    anchor = 'new NativeToast(this, getBridge().getWebView()), "AndroidToast");'
    assert s.count(anchor) == 1, "anchor AndroidToast tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeMenu(this, getBridge().getWebView()), "AndroidMenu");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeMenuJs"' not in s:
    js = open("native-menu.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeMenuJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeMenuJs"' in open(p, encoding="utf-8").read()
print("Menu / bar / loading / dialog isian native terpasang")
