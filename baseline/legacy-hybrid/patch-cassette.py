"""Tombol kaset native (tahap 13): pasang NativeCassette.java, buka jembatan JS "AndroidCass" di MainActivity, sisipkan
native-cassette.js ke www/index.html, dan ekspor window.__kxCass (status piringan untuk CassetteView) dari skrip musik.
Dijalankan dari akar repo, SETELAH patch-footer.py (anchor AndroidFooter) dan sebelum JS diperkecil."""
import shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
shutil.copy("NativeCassette.java", JAVA)

p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
if '"AndroidCass"' not in s:
    anchor = 'new NativeFooter(this, getBridge().getWebView()), "AndroidFooter");'
    assert s.count(anchor) == 1, "anchor AndroidFooter tidak ditemukan/ganda (urutan step berubah?)"
    s = s.replace(anchor, anchor + '\n              getBridge().getWebView().addJavascriptInterface('
                  'new NativeCassette(this, getBridge().getWebView()), "AndroidCass");', 1)
    open(p, "w", encoding="utf-8").write(s)

p = "www/index.html"
s = open(p, encoding="utf-8").read()
if "window.__kxCass=" not in s:
    a = "if(j===ovLast)return;ovLast=j;N.sync(j)}"
    assert s.count(a) == 1, "akhir ovSync tidak ditemukan/ganda"
    exp = ("\nwindow.__kxCass=function(){const R=document.documentElement;return JSON.stringify({btn:'mu-btn'+(mode&&!paused?' on spin':''),"
           "dpng:dkPng(),dlogo:dkLogo(),dlc:(window.__muLogoOn&&!window.__muLogoOn()?0:1),eqo:(window.__muEqOn&&!window.__muEqOn()?0:1),"
           "dla:Math.round((parseFloat(R.style.getPropertyValue('--glp'))||100)*.5)/100,ac:dkAc('--ac','#4a90e2'),ac2:dkAc('--ac2','#2f6fd6'),"
           "eqp:(window.__muEqList?window.__muEqList():[])[window.__muEqGet?window.__muEqGet():0],as:(window.__as==null?1:window.__as)})};")
    s = s.replace(a, a + exp, 1)
if 'id="nativeCassetteJs"' not in s:
    js = open("native-cassette.js", encoding="utf-8").read()
    assert "</script" not in js.lower()
    tag = '<script id="nativeCassetteJs">' + js + '</script>'
    i = s.rfind("</body>")
    s = (s[:i] + tag + s[i:]) if i >= 0 else (s + tag)
open(p, "w", encoding="utf-8").write(s)
assert 'id="nativeCassetteJs"' in s and "window.__kxCass=" in s
print("Tombol kaset native terpasang")
