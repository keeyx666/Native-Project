"""Tema klub gratis di Basic: warna tema klub, logo klub di header, logo di Ringkasan, dan watermark logo di panel
dibuka untuk Basic (sebelumnya hanya Pro). Fitur Pro lain TIDAK disentuh (aksen sendiri, logo di piringan musik,
mode Transparan, edit massal, backup, dst). Dijalankan dari akar repo, SETELAH split-logos.py dan sebelum JS diperkecil.
Untuk mengembalikan tema ke Pro saja: hapus langkah ini di build-apk.yml."""
p = "www/index.html"
s = open(p, encoding="utf-8").read()

def rep(a, b):
    global s
    assert s.count(a) == 1, "tidak ditemukan/ganda: " + a[:70]
    s = s.replace(a, b, 1)

# warna tema klub (applyTheme)
rep("||(window.__proOk&&!window.__proOk())){keys.forEach(k=>R.removeProperty(k));", "){keys.forEach(k=>R.removeProperty(k));")
# logo klub di header
rep("u=S&&S.summary&&(!window.__proOk||window.__proOk())?embLogo(S.summary):''", "u=S&&S.summary?embLogo(S.summary):''")
# logo klub di Ringkasan
rep("function clubLogoHTML(s){if(window.__proOk&&!window.__proOk())return '';", "function clubLogoHTML(s){")
# watermark logo klub di panel Pengaturan / Musik / dll
rep("const pro=!window.__proOk||window.__proOk();let h='';", "const pro=true;let h='';")
# daftar fitur VIP: baris tema dihapus (kini gratis)
rep("['Tema warna & logo klub mengikuti save (Basic: tampilan bawaan)','Club color theme & logo follow the save (Basic: default look)'],", "")

open(p, "w", encoding="utf-8").write(s)
print("Tema klub dibuka untuk Basic")
