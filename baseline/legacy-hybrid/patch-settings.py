"""Pengaturan native: pasang SettingsPanel.java, buka jembatan JS "AndroidSettings" di MainActivity,
dan sisipkan native-settings.js ke www/index.html. Dijalankan dari akar repo (tempat android/ dan www/ berada),
SETELAH patch ProBridge (anchor AndroidPro) dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"

# 1) berkas Java
shutil.copy("SettingsPanel.java", JAVA)
shutil.copy("PopPanel.java", JAVA)

# 2) MainActivity: daftarkan jembatan
p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidSettings"' not in s:
    anchor = 'getBridge().getWebView().addJavascriptInterface(new ProBridge(this), "AndroidPro");'
    assert s.count(anchor) == 1, "anchor AndroidPro tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(
        anchor,
        anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                 'new SettingsPanel(this, getBridge().getWebView()), "AndroidSettings");'
                 '\n              getBridge().getWebView().addJavascriptInterface('
                 'new PopPanel(this, getBridge().getWebView()), "AndroidPop");',
        1)
    open(p, "w", encoding="utf-8").write(s)

# 3) JS: sisipkan di akhir body (setelah semua skrip yang menambah baris Pengaturan)
p = "www/index.html"
s = open(p, encoding="utf-8").read()
if 'id="nativeSettingsJs"' not in s:
    js = open("native-settings.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeSettingsJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
    open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeSettingsJs"' in open(p, encoding="utf-8").read()
print("Pengaturan native terpasang")
