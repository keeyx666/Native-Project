"""Pasang tombol volume melayang ke proyek Android hasil `npx cap add android`.
Dijalankan dari akar proyek (tempat folder android/ berada)."""
import os, shutil

JAVA = "android/app/src/main/java/com/x/keeyx"
RES = "android/app/src/main/res"

# 1) berkas Java + resource
shutil.copy("VolumeService.java", JAVA)
shutil.copy("VolumeBridge.java", JAVA)
# 2) manifest: daftarkan layanan aksesibilitas
p = "android/app/src/main/AndroidManifest.xml"
s = open(p, encoding="utf-8").read()
if ".VolumeService" not in s:
    svc = (
        '        <service android:name=".VolumeService" android:exported="false"\n'
        '            android:foregroundServiceType="specialUse">\n'
        '            <property android:name="android.app.PROPERTY_SPECIAL_USE_FGS_SUBTYPE"\n'
        '                android:value="Floating volume buttons" />\n'
        '        </service>\n'
    )
    assert "</application>" in s
    s = s.replace("</application>", svc + "    </application>", 1)
    for perm in ("SYSTEM_ALERT_WINDOW", "FOREGROUND_SERVICE", "FOREGROUND_SERVICE_SPECIAL_USE"):
        if 'android.permission.%s"' % perm not in s:
            s = s.replace("<application", '<uses-permission android:name="android.permission.%s" />\n    <application' % perm, 1)
    open(p, "w", encoding="utf-8").write(s)

# 3) MainActivity: buka jembatan JS "AndroidVolume"
p = JAVA + "/MainActivity.java"
s = open(p, encoding="utf-8").read()
anchor = 'getBridge().getWebView().addJavascriptInterface(new Music(), "AndroidMusic");'
assert anchor in s, "titik pasang AndroidMusic tidak ditemukan di MainActivity"
if "AndroidVolume" not in s:
    s = s.replace(anchor, anchor + '\n    getBridge().getWebView().addJavascriptInterface(new VolumeBridge(this), "AndroidVolume");', 1)
    open(p, "w", encoding="utf-8").write(s)
# 4) tiap aplikasi dibuka / kembali ke depan: hidupkan lagi tombol bila sempat mati
s = open(p, encoding="utf-8").read()
if "VolumeService.start(this)" not in s:
    assert s.count("super.onResume();") == 1, "onResume di MainActivity tidak ditemukan"
    s = s.replace("super.onResume();", "super.onResume();\n    VolumeService.start(this);", 1)
    open(p, "w", encoding="utf-8").write(s)
# 5) aplikasi ditutup (keluar / geser dari recents / timer tidur): tombol volume TETAP hidup.
#    hardExit() membunuh seluruh proses, yang ikut mematikan layanan tombol; lewati kalau tombol sedang aktif.
s = open(p, encoding="utf-8").read()
if "VolumeService.instance != null" not in s:
    kill = "try { android.os.Process.killProcess(android.os.Process.myPid()); } catch (Throwable t) {}"
    assert s.count(kill) == 1, "killProcess di hardExit tidak ditemukan"
    s = s.replace(kill, "if (VolumeService.instance != null) return; // tombol volume masih hidup: proses dibiarkan\n                  " + kill, 1)
    open(p, "w", encoding="utf-8").write(s)
print("OK: tombol volume terpasang")
