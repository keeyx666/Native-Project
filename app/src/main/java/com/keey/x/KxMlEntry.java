package com.keey.x;

import android.app.Activity;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Tiga layar pintu masuk Master League (Menu, Game baru, Simpanan) dengan tata letak
 * seperti referensi. Semua warna diambil dari tema aktif KeeyX ({@link KxUi}), bukan dari screenshot.
 */
final class KxMlEntry {
    static final String[] SLOT_IDS = {"1", "2", "3", "4", "5"};
    static final String AUTO = "auto", PRE = "pre";

    private final Activity a;
    private final KxUi ui;
    private final GameShell shell;
    private final GameScreens.Host host;
    private final GameScreens gs;
    private final SeasonData sd;
    private final NativeCareerRepository repo;

    // state layar Game baru
    private static int pickLeague = 0;
    private static int pickClub = -1;

    KxMlEntry(GameScreens gs, Activity a, KxUi ui, GameShell shell, GameScreens.Host host,
              NativeCareerRepository repo, SeasonData sd) {
        this.gs = gs; this.a = a; this.ui = ui; this.shell = shell; this.host = host;
        this.repo = repo; this.sd = sd;
    }

    // ================================================================== util

    private void toast(String m) { KxToast.make(a, Lang.t(m), Toast.LENGTH_SHORT).show(); }

    private LinearLayout.LayoutParams wrapM(int rightDp) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.rightMargin = ui.dp(rightDp);
        return p;
    }

    private boolean hasCareer() { return host.save() != null && repo != null && sd != null; }

    private boolean hasOfficialRosterSource() {
        SaveFileCodec.SaveDocument source = host.save();
        if (source == null) return false;
        try {
            NativeCareerRepository repository = NativeCareerRepository.of(source);
            return NewCareer.isOfficialSourceWorld(repository.metaObject("iml_world_v1"));
        } catch (Exception ignored) {
            return false;
        }
    }

    private CrestView crest(long id, String name, int dp) {
        CrestView v = new CrestView(a);
        v.setLayoutParams(new LinearLayout.LayoutParams(ui.dp(dp), ui.dp(dp)));
        ClubCrests.get(a).bind(v, id, name);
        return v;
    }

    private TextView spaced(String s, float sp, int color, boolean bold, float spacing) {
        TextView t = ui.single(s, sp, color, bold);
        t.setLetterSpacing(spacing);
        return t;
    }

    /** Tombol kecil persegi bergaris (gaya referensi), aksen untuk yang utama. */
    private TextView smallButton(String label, boolean primary, boolean dim, View.OnClickListener l) {
        TextView t = spaced(label, 12.5f, primary ? ui.ON_ACCENT : dim ? ui.MUTED : ui.TEXT, true, 0.1f);
        t.setGravity(Gravity.CENTER);
        t.setPadding(ui.dp(14), ui.dp(9), ui.dp(14), ui.dp(9));
        t.setBackground(ui.ripple(primary
                ? ui.rect(ui.ACCENT, 14, KxUi.alpha(ui.ACCENT2, 0.75f))
                : ui.card(KxUi.alpha(ui.PANEL2, 0.82f), 14), 14));
        t.setOnClickListener(l);
        return t;
    }

    private View statCell(String label, String value) {
        LinearLayout c = ui.vbox();
        c.setGravity(Gravity.CENTER_HORIZONTAL);
        c.addView(spaced(label, 10.5f, ui.MUTED, false, 0.18f));
        TextView v = ui.num(value, 24, ui.TEXT);
        v.setPadding(0, ui.dp(4), 0, 0);
        c.addView(v);
        return c;
    }

    private String recordOf(JSONObject s) {
        return s.optInt("won") + "-" + s.optInt("drawn") + "-" + s.optInt("lost");
    }

    private void goMenu() { shell.open("ml", "Menu"); }

    private GradientDrawable heroBg() {
        GradientDrawable g = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{KxUi.mix(ui.ACCENT, ui.BG, 0.22f), ui.BG, ui.BG});
        return g;
    }

    // ================================================================== MENU

    View menu() {
        final boolean has = hasCareer();
        LinearLayout left = ui.vbox();
        left.setPadding(ui.dp(22), ui.dp(22), ui.dp(22), ui.dp(20));

        TextView back = ui.single("‹", 22, ui.TEXT, true);
        back.setGravity(Gravity.CENTER);
        back.setBackground(ui.ripple(ui.rect(KxUi.alpha(ui.PANEL, 0.5f), 22, ui.LINE), 22));
        back.setOnClickListener(v -> shell.open("mode-select", null));
        left.addView(back, new LinearLayout.LayoutParams(ui.dp(42), ui.dp(42)));

        LinearLayout tag = ui.hbox();
        tag.setGravity(Gravity.CENTER_VERTICAL);
        tag.addView(ui.num("KX", 22, ui.ACCENT));
        TextView ef = spaced("KEEYX", 13, ui.TEXT, true, 0.12f);
        ef.setPadding(ui.dp(8), 0, 0, 0);
        tag.addView(ef);
        left.addView(tag, ui.margins(0, 16, 0, 0));
        TextView title = spaced("Master League",40, ui.TEXT, true, 0.06f);
        left.addView(title, ui.margins(0, 6, 0, 0));
        left.addView(spaced("MASTER LEAGUE", 11, ui.MUTED, true, 0.45f), ui.margins(0, 8, 0, 0));
        left.addView(spaced("Three Worlds, One Universe", 11.5f, ui.ACCENT, true, 0.06f),
                ui.margins(0, 7, 0, 0));
        left.addView(spaced("Your Football, Your Control.", 10.5f, ui.MUTED, false, 0.02f),
                ui.margins(0, 4, 0, 18));

        left.addView(gs.menuItem("01", "play", "Lanjutkan",
                has ? sd.clubName(sd.myTeam()) + " · " + sd.myLeagueName() + " · Pekan "
                        + Math.max(1, sd.currentRound(sd.myState())) + " / " + sd.rounds()
                        : "Belum ada karier aktif · buka Simpanan atau buat karier baru", true,
                v -> { if (has) shell.open("ml", "Beranda"); else toast("Belum ada karier aktif. Buka Simpanan atau pilih Game baru."); }),
                ui.margins(0, 0, 0, 10));
        left.addView(gs.menuItem("02", "plus", "Game baru", "Pilih liga dan tim untuk memulai karier baru", false,
                v -> shell.showExternal(newGame())), ui.margins(0, 0, 0, 10));
        left.addView(gs.menuItem("03", "save", "Simpanan", "Simpan, muat, ekspor dan impor simpanan karier", false,
                v -> shell.showExternal(saves())), ui.margins(0, 0, 0, 10));
        left.addView(gs.menuItem("04", "settings", "Pengaturan KeeyX",
                "Atur akun, tampilan, bahasa, dan preferensi aplikasi", false,
                v -> shell.open("settings", "Umum")), ui.margins(0, 0, 0, 10));

        LinearLayout right = ui.vbox();
        right.setPadding(ui.dp(24), ui.dp(56), ui.dp(24), ui.dp(20));
        right.setBackground(ui.card(ui.PANEL, 22));
        right.addView(spaced("KARIER OFFLINE", 12, ui.MUTED, true, 0.4f));
        right.addView(ui.text("Karier lokal memakai file .Xsave dan tetap terpisah dari keanggotaan Liga Online.", 12.5f, ui.MUTED, false),
                ui.margins(0, 6, 0, 14));
        if (has) {
            try {
                long me = sd.myTeam();
                JSONObject s = repo.summary();
                LinearLayout id = ui.hbox();
                id.setGravity(Gravity.CENTER_VERTICAL);
                id.addView(crest(me, sd.clubName(me),72));
                LinearLayout nm = ui.vbox();
                nm.setPadding(ui.dp(14), 0, 0, 0);
                nm.addView(spaced(sd.clubName(me),22, ui.TEXT, true, 0.05f));
                nm.addView(ui.text(sd.myLeagueName() + " · Musim " + sd.season(), 12.5f, ui.MUTED, false),
                        ui.margins(0, 4, 0, 0));
                id.addView(nm, new LinearLayout.LayoutParams(0, -2, 1f));
                right.addView(id, ui.margins(0, 16, 0, 14));
                right.addView(ui.divider());
                LinearLayout st = ui.hbox();
                int cur = Math.min(sd.rounds(), Math.max(1, sd.currentRound(sd.myState())));
                String[][] cells = {{"Pekan", cur + "/" + sd.rounds()},
                        {"Peringkat", sd.displayRank() > 0 ? String.valueOf(sd.displayRank()) : "-"},
                        {"Poin", s.optString("points", "0")}, {"Rekor", recordOf(s)}};
                for (String[] c : cells) st.addView(statCell(c[0], c[1]), new LinearLayout.LayoutParams(0, -2, 1f));
                right.addView(st, ui.margins(0, 12, 0, 12));
                right.addView(ui.divider());
                SeasonData.Match nx = sd.nextMatch();
                if (nx != null) {
                    long opp = nx.home == me ? nx.away : nx.home;
                    LinearLayout nr = ui.hbox();
                    nr.setGravity(Gravity.CENTER_VERTICAL);
                    nr.addView(spaced("Laga berikutnya", 12, ui.MUTED, false, 0.12f));
                    LinearLayout on = ui.hbox();
                    on.setGravity(Gravity.CENTER_VERTICAL);
                    on.setPadding(ui.dp(12), 0, 0, 0);
                    on.addView(crest(opp, sd.clubName(opp), 28));
                    TextView on2 = ui.single(sd.clubName(opp), 14, ui.TEXT, true);
                    on2.setPadding(ui.dp(8), 0, 0, 0);
                    on.addView(on2);
                    nr.addView(on, new LinearLayout.LayoutParams(0, -2, 1f));
                    nr.addView(ui.outlineChip(nx.home == me ? "Kandang" : "Tandang", ui.TEXT));
                    right.addView(nr, ui.margins(0, 14, 0, 0));
                }
            } catch (Exception e) {
                right.addView(ui.text("Data karier tidak bisa dibaca.", 12.5f, ui.MUTED, false), ui.margins(0, 16, 0, 0));
            }
        } else {
            right.addView(ui.text("Belum ada save aktif. Pilih Game baru atau buka lewat Simpanan.", 13, ui.MUTED, false),
                    ui.margins(0, 16, 0, 0));
        }

        right.addView(spaced("AKSES CEPAT", 12, ui.MUTED, true, 0.4f),
                ui.margins(0, 18, 0, 8));
        right.addView(quickAccessTiles(has), ui.margins(0, 0, 0, 4));

        boolean landscape = a.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout body = ui.vbox();
        if (landscape) {
            LinearLayout columns = ui.hbox();
            columns.setGravity(Gravity.TOP);
            columns.addView(left, new LinearLayout.LayoutParams(0, -2, 1.2f));
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(0, -1, 1f);
            rp.setMargins(0, ui.dp(24), ui.dp(18), ui.dp(18));
            columns.addView(right, rp);
            body.addView(columns, new LinearLayout.LayoutParams(-1, -2));
        } else {
            // Portrait: menu dan ringkasan ditumpuk agar teks, tombol, dan statistik tidak terjepit.
            left.setPadding(ui.dp(18), ui.dp(16), ui.dp(18), ui.dp(12));
            right.setPadding(ui.dp(18), ui.dp(18), ui.dp(18), ui.dp(18));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.bottomMargin = ui.dp(10);
            body.addView(left, lp);
            LinearLayout.LayoutParams rp = new LinearLayout.LayoutParams(-1, -2);
            rp.setMargins(ui.dp(14), 0, ui.dp(14), ui.dp(18));
            body.addView(right, rp);
        }
        ScrollView sv = new ScrollView(a);
        sv.setFillViewport(true);
        sv.setVerticalScrollBarEnabled(false);
        sv.setBackground(heroBg());
        sv.addView(body, new FrameLayout.LayoutParams(-1, -2));
        return sv;
    }

    /** Six Master League actions from the X Legacy hub, each routed to an existing native page. */
    private View quickAccessTiles(boolean hasCareer) {
        String[][] items = {
                {"play", "Karier", "Ringkasan musim", "Beranda"},
                {"pitch", "Skuad", "Pemain & susunan XI", "Skuad"},
                {"transfer", "Transfer", "Pasar dan negosiasi", "Transfer"},
                {"tactics", "Taktik", "Formasi & instruksi", "Taktik"},
                {"dev", "Latihan", "Rencana mingguan", "Perkembangan"},
                {"editor", "Fasilitas & Aset", "Stadion, kit, bola", "assets"}
        };
        int widthDp = Math.round(a.getResources().getDisplayMetrics().widthPixels / ui.density);
        boolean landscape = a.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        int columns = landscape && widthDp >= 760 ? 3 : 2;
        LinearLayout grid = ui.vbox();
        for (int start = 0, rowIndex = 0; start < items.length; start += columns, rowIndex++) {
            LinearLayout row = ui.hbox();
            row.setGravity(Gravity.TOP);
            for (int col = 0; col < columns; col++) {
                final int index = start + col;
                if (index >= items.length) {
                    row.addView(new View(a), new LinearLayout.LayoutParams(0, ui.dp(92), 1f));
                    continue;
                }
                String[] item = items[index];
                String route = item[3];
                View tile = legacyActionTile(String.format(Locale.ROOT, "%02d", index + 1),
                        item[0], item[1], item[2], index == 0,
                        v -> {
                            if ("assets".equals(route)) {
                                shell.open("mods", "Mod PES");
                            } else if (!hasCareer) {
                                toast("Buat atau buka karier terlebih dahulu.");
                                shell.showExternal(newGame());
                            } else {
                                shell.open("ml", route);
                            }
                        });
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, ui.dp(92), 1f);
                if (col > 0) lp.leftMargin = ui.dp(7);
                row.addView(tile, lp);
            }
            grid.addView(row, ui.margins(0, rowIndex == 0 ? 0 : 8, 0, 0));
        }
        return grid;
    }

    /** Compact neon glass tile inspired by the PES 2018 Master League command cards. */
    private View legacyActionTile(String number, String icon, String title, String subtitle,
                                  boolean primary, View.OnClickListener action) {
        int accent = primary ? ui.ACCENT : KxUi.mix(ui.ACCENT, ui.ACCENT2, 0.38f);
        LinearLayout tile = ui.vbox();
        tile.setGravity(Gravity.CENTER_VERTICAL);
        tile.setPadding(ui.dp(11), ui.dp(9), ui.dp(10), ui.dp(9));
        GradientDrawable surface = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{KxUi.alpha(accent, primary ? 0.24f : 0.13f),
                        KxUi.mix(ui.PANEL, ui.BG2, 0.24f)});
        surface.setCornerRadius(ui.dp(13));
        surface.setStroke(Math.max(1, ui.dp(1)),
                KxUi.alpha(accent, primary ? 0.78f : 0.42f));
        tile.setBackground(ui.ripple(surface, 13));
        tile.setFocusable(true);
        tile.setClickable(true);
        tile.setContentDescription(title + " — " + subtitle);

        LinearLayout top = ui.hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        FrameLayout badge = new FrameLayout(a);
        badge.setBackground(ui.rect(KxUi.alpha(accent, 0.16f), 9,
                KxUi.alpha(accent, 0.58f)));
        badge.addView(new KxIconView(a, icon, accent),
                new FrameLayout.LayoutParams(ui.dp(22), ui.dp(22), Gravity.CENTER));
        top.addView(badge, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(34)));
        View spacer = new View(a);
        top.addView(spacer, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView no = ui.num(number, 10.5f, primary ? ui.ACCENT : ui.MUTED);
        top.addView(no);
        tile.addView(top);

        TextView name = ui.single(title, 13.5f, ui.TEXT, true);
        name.setPadding(0, ui.dp(7), 0, 0);
        tile.addView(name);
        TextView desc = ui.single(subtitle, 10.5f, ui.MUTED, false);
        desc.setPadding(0, ui.dp(2), 0, 0);
        tile.addView(desc);
        tile.setOnClickListener(action);
        return tile;
    }

    // ================================================================== GAME BARU

    private LinearLayout topBar(String title, String sub) {
        LinearLayout bar = ui.hbox();
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(ui.dp(24), ui.dp(10), ui.dp(24), ui.dp(10));
        bar.setBackgroundColor(KxUi.alpha(ui.BG2, 0.7f));
        bar.addView(ui.num("KX", 20, ui.ACCENT));
        TextView t = spaced(title,24, ui.TEXT, true, 0.08f);
        t.setPadding(ui.dp(12), 0, ui.dp(12), 0);
        bar.addView(t);
        if (sub != null) bar.addView(ui.single(sub, 12.5f, ui.MUTED, false));
        View sp = new View(a);
        bar.addView(sp, new LinearLayout.LayoutParams(0, 1, 1f));
        TextView mu = spaced("‹  Menu utama", 12.5f, ui.TEXT, true, 0.1f);
        mu.setPadding(ui.dp(14), ui.dp(9), ui.dp(14), ui.dp(9));
        mu.setBackground(ui.ripple(ui.rect(KxUi.alpha(ui.PANEL, 0.6f), 4, ui.LINE), 4));
        mu.setOnClickListener(v -> goMenu());
        bar.addView(mu);
        return bar;
    }

    View newGame() {
        final NewCareer.League[] leagues = NewCareer.LEAGUES;
        if (pickLeague < 0 || pickLeague >= leagues.length) pickLeague = 0;
        final NewCareer.League lg = leagues[pickLeague];

        LinearLayout page = ui.vbox();
        page.setBackgroundColor(ui.BG);
        page.addView(topBar("Game baru", "Pilih liga dan klub"), ui.match());

        // Mode Offline: karier lokal tetap terpisah dari keanggotaan Liga Online.
        LinearLayout seg = ui.hbox();
        seg.setBackground(ui.rect(KxUi.alpha(ui.PANEL, 0.7f), 18, ui.LINE));
        TextView s1 = ui.single("OFFLINE CAREER", 12.5f, ui.ON_ACCENT, true);
        s1.setPadding(ui.dp(16), ui.dp(7), ui.dp(16), ui.dp(7));
        s1.setBackground(ui.rect(ui.ACCENT, 18, 0));
        seg.addView(s1);
        LinearLayout segRow = ui.hbox();
        segRow.setPadding(ui.dp(24), ui.dp(8), ui.dp(12), ui.dp(4));
        segRow.addView(seg);
        page.addView(segRow, ui.match());
        boolean hasSourceSave = hasOfficialRosterSource();
        TextView modeNote = ui.text(hasSourceSave
                ? "Klub pilihan memakai 30 pemain resmi dari save sumber. Klub lain memakai roster resmi bila tersedia dan dilengkapi skuad KeeyX jika data kurang. Simpan hasil karier sebagai .Xsave."
                : "Belum ada save sumber. Kamu tetap bisa mulai dengan skuad fiktif KeeyX, atau buka .Xsave resmi untuk memakai pemain asli. Liga Online memakai katalog server KeeyX.",
                11.5f, ui.MUTED, false);
        modeNote.setPadding(ui.dp(24), ui.dp(2), ui.dp(24), ui.dp(8));
        page.addView(modeNote, ui.match());

        // Daftar liga dan grid klub responsif: dua kolom di ponsel, empat di lanskap/tablet.
        final boolean landscape = a.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE;
        LinearLayout leagueList = landscape ? ui.vbox() : ui.hbox();
        for (int i = 0; i < leagues.length; i++) {
            final int li = i;
            boolean on = i == pickLeague;
            LinearLayout r = ui.hbox();
            r.setGravity(Gravity.CENTER_VERTICAL);
            r.setPadding(ui.dp(14), ui.dp(landscape ? 13 : 10), ui.dp(14), ui.dp(landscape ? 13 : 10));
            r.setBackground(on ? ui.rect(KxUi.alpha(ui.ACCENT, 0.18f), 0, 0) : null);
            TextView n = ui.single(leagues[i].name, landscape ? 15 : 12.5f, on ? ui.TEXT : ui.MUTED, true);
            n.setLetterSpacing(0.04f);
            r.addView(n, new LinearLayout.LayoutParams(landscape ? 0 : -2, -2, landscape ? 1f : 0f));
            TextView c = ui.single(String.valueOf(leagues[i].clubs.length), 12, ui.MUTED, true);
            c.setPadding(ui.dp(8), 0, 0, 0);
            r.addView(c);
            r.setOnClickListener(v -> { pickLeague = li; pickClub = -1; shell.showExternal(newGame()); });
            LinearLayout.LayoutParams lp = landscape
                    ? new LinearLayout.LayoutParams(-1, -2)
                    : new LinearLayout.LayoutParams(-2, -2);
            leagueList.addView(r, lp);
        }

        // Grid klub diurutkan menurut kekuatan; kartu dipadatkan khusus layar potret.
        final Integer[] order = new Integer[lg.clubs.length];
        for (int i = 0; i < order.length; i++) order[i] = i;
        java.util.Arrays.sort(order, (x, y) -> lg.power[y] != lg.power[x] ? lg.power[y] - lg.power[x]
                : lg.clubs[x].compareToIgnoreCase(lg.clubs[y]));
        int maxP = 1, minP = 100;
        for (int p : lg.power) { maxP = Math.max(maxP, p); minP = Math.min(minP, p); }
        int cols = landscape ? 4 : 2;
        LinearLayout grid = ui.vbox();
        grid.setPadding(ui.dp(landscape ? 16 : 10), ui.dp(8), ui.dp(landscape ? 16 : 10), ui.dp(12));
        LinearLayout row = null;
        for (int k = 0; k < order.length; k++) {
            if (k % cols == 0) {
                row = ui.hbox();
                grid.addView(row, ui.margins(0, 0, 0, 10));
            }
            final int ci = order[k];
            boolean sel = ci == pickClub;
            LinearLayout cell = ui.hbox();
            cell.setGravity(Gravity.CENTER_VERTICAL);
            int pad = landscape ? 12 : 8;
            cell.setPadding(ui.dp(pad), ui.dp(pad), ui.dp(pad), ui.dp(pad));
            cell.setBackground(ui.ripple(ui.rect(sel ? KxUi.alpha(ui.ACCENT, 0.16f) : ui.PANEL, 6,
                    sel ? ui.ACCENT : ui.LINE), 6));
            cell.addView(crest(NewCareer.clubId(pickLeague, ci), lg.clubs[ci], landscape ? 44 : 34));
            LinearLayout tx = ui.vbox();
            tx.setPadding(ui.dp(landscape ? 10 : 6), 0, 0, 0);
            TextView nm = ui.single(lg.clubs[ci], landscape ? 14 : 12, ui.TEXT, true);
            nm.setEllipsize(android.text.TextUtils.TruncateAt.END);
            nm.setMaxLines(1);
            tx.addView(nm);
            android.widget.ProgressBar bar = new android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal);
            bar.setMax(Math.max(1, maxP - minP + 6));
            bar.setProgress(lg.power[ci] - minP + 6);
            bar.setProgressTintList(android.content.res.ColorStateList.valueOf(sel ? ui.ACCENT : ui.TEXT));
            bar.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(ui.LINE));
            tx.addView(bar, new LinearLayout.LayoutParams(-1, ui.dp(5)));
            ((LinearLayout.LayoutParams) bar.getLayoutParams()).topMargin = ui.dp(6);
            cell.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView pw = ui.num(String.valueOf(lg.power[ci]), landscape ? 20 : 16, ui.MUTED);
            pw.setPadding(ui.dp(6), 0, 0, 0);
            cell.addView(pw);
            cell.setOnClickListener(v -> { pickClub = ci; shell.showExternal(newGame()); });
            LinearLayout.LayoutParams cl = new LinearLayout.LayoutParams(0, -2, 1f);
            if (k % cols != 0) cl.leftMargin = ui.dp(8);
            row.addView(cell, cl);
        }
        while (row != null && row.getChildCount() < cols) {
            row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        }
        ScrollView gridScroll = new ScrollView(a);
        gridScroll.setFillViewport(true);
        gridScroll.setVerticalScrollBarEnabled(false);
        gridScroll.addView(grid);

        LinearLayout body = landscape ? ui.hbox() : ui.vbox();
        if (landscape) {
            ScrollView ls = new ScrollView(a);
            ls.setBackgroundColor(KxUi.alpha(ui.PANEL, 0.35f));
            ls.addView(leagueList);
            body.addView(ls, new LinearLayout.LayoutParams(ui.dp(230), -1));
            body.addView(gridScroll, new LinearLayout.LayoutParams(0, -1, 1f));
        } else {
            HorizontalScrollView ls = new HorizontalScrollView(a);
            ls.setHorizontalScrollBarEnabled(false);
            ls.setFillViewport(false);
            ls.setBackgroundColor(KxUi.alpha(ui.PANEL, 0.35f));
            ls.addView(leagueList);
            body.addView(ls, new LinearLayout.LayoutParams(-1, -2));
            body.addView(gridScroll, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
        page.addView(body, new LinearLayout.LayoutParams(-1, 0, 1f));

        // bilah bawah
        LinearLayout foot = ui.hbox();
        foot.setGravity(Gravity.CENTER_VERTICAL);
        foot.setPadding(ui.dp(24), ui.dp(10), ui.dp(24), ui.dp(10));
        foot.setBackgroundColor(KxUi.alpha(ui.BG2, 0.8f));
        String info = pickClub >= 0 ? lg.clubs[pickClub] + " · " + lg.name : "Pilih klub";
        foot.addView(spaced(info, 13, pickClub >= 0 ? ui.TEXT : ui.MUTED, pickClub >= 0, 0.1f),
                new LinearLayout.LayoutParams(0, -2, 1f));
        boolean ready = pickClub >= 0;
        TextView go = spaced("Mulai musim  ›", 14, ready ? ui.ON_ACCENT : ui.MUTED, true, 0.14f);
        go.setPadding(ui.dp(22), ui.dp(12), ui.dp(22), ui.dp(12));
        go.setBackground(ui.ripple(ui.rect(ready ? ui.ACCENT : KxUi.alpha(ui.PANEL2, 0.8f), 4, 0), 4));
        go.setOnClickListener(v -> { if (pickClub >= 0) gs.askCoachName(pickLeague, pickClub); else toast("Pilih klub dulu"); });
        foot.addView(go);
        page.addView(foot, ui.match());
        return page;
    }

    // ================================================================== SIMPANAN

    private static File dir(Activity a) {
        File d = new File(a.getFilesDir(), "slots");
        if (!d.exists() && !d.mkdirs()) throw new IllegalStateException("Folder slot tidak bisa dibuat");
        return d;
    }

    /**
     * Ganti file slot melalui sibling temp file. renameTo berada pada filesystem yang sama,
     * sehingga file tujuan lama tidak dibuka/truncate sebelum payload baru selesai di-flush.
     */
    private static void writeAtomically(File target, byte[] bytes) throws Exception {
        File parent = target.getParentFile();
        if (parent == null || (!parent.exists() && !parent.mkdirs())) {
            throw new java.io.IOException("Folder slot tidak tersedia");
        }
        File temp = new File(parent, target.getName() + ".tmp");
        try {
            try (FileOutputStream out = new FileOutputStream(temp, false)) {
                out.write(bytes);
                out.flush();
                out.getFD().sync();
            }
            // Jangan hapus target sebagai fallback: kegagalan rename harus mempertahankan file lama.
            if (!temp.renameTo(target)) {
                throw new java.io.IOException("Tidak dapat mengganti file slot secara atomik");
            }
        } finally {
            if (temp.exists()) temp.delete();
        }
    }

    /** Tulis dokumen ke slot beserta ringkasannya (untuk kartu slot). Aman dipanggil dari mana saja. */
    static synchronized void writeSlot(Activity a, String id, SaveFileCodec.SaveDocument doc) throws Exception {
        byte[] bytes = SaveFileCodec.toGzipBytes(doc);
        File d = dir(a);
        JSONObject m = new JSONObject();
        try {
            NativeCareerRepository r = NativeCareerRepository.of(doc);
            SeasonData s = SeasonData.of(r);
            JSONObject sum = r.summary();
            m.put("club", s.myTeam()).put("name", s.clubName(s.myTeam())).put("league", s.myLeagueName())
                    .put("season", s.season()).put("round", Math.max(1, s.currentRound(s.myState())))
                    .put("rounds", s.rounds()).put("date", s.date()).put("rank", s.displayRank())
                    .put("points", sum.optString("points", "0"))
                    .put("rec", sum.optInt("won") + "-" + sum.optInt("drawn") + "-" + sum.optInt("lost"));
        } catch (Exception ignored) { }
        m.put("ts", new SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US).format(new Date()));

        // Data utama dipasang dahulu. Metadata hanya cache kartu dan boleh dibangun ulang.
        writeAtomically(new File(d, id + ".json.gz"), bytes);
        writeAtomically(new File(d, id + ".meta.json"), m.toString().getBytes(StandardCharsets.UTF_8));
    }

    private JSONObject meta(String id) {
        File data = new File(dir(a), id + ".json.gz");
        if (!data.isFile()) return null;
        File metadata = new File(dir(a), id + ".meta.json");
        try {
            long length = metadata.length();
            if (!metadata.isFile() || length <= 0 || length > 16 * 1024)
                throw new java.io.IOException("Metadata slot tidak valid");
            byte[] b = new byte[(int) length];
            try (FileInputStream in = new FileInputStream(metadata)) {
                int offset = 0;
                while (offset < b.length) {
                    int count = in.read(b, offset, b.length - offset);
                    if (count < 0) throw new java.io.EOFException("Metadata slot terpotong");
                    offset += count;
                }
            }
            return new JSONObject(new String(b, StandardCharsets.UTF_8));
        } catch (Exception e) {
            // Jangan tampilkan slot berisi data sebagai slot kosong hanya karena cache metadata rusak.
            JSONObject placeholder = new JSONObject();
            try {
                placeholder.put("name", "Data tersimpan · metadata perlu diperbarui");
                placeholder.put("ts", "Ringkasan tidak tersedia");
                placeholder.put("club", -1);
            } catch (org.json.JSONException ignored) { }
            android.util.Log.w("KeeyXSlots", "Metadata slot tidak dapat dibaca: " + id, e);
            return placeholder;
        }
    }

    private void delete(String id) {
        new File(dir(a), id + ".json.gz").delete();
        new File(dir(a), id + ".meta.json").delete();
    }

    private void refresh() { shell.showExternal(saves()); }

    private void saveHere(String id) {
        if (host.save() == null) { toast("Belum ada karier aktif untuk disimpan."); return; }
        try { writeSlot(a, id, host.save()); toast("Disimpan ke slot"); refresh(); }
        catch (Exception e) { toast("Gagal menyimpan: " + GameLabels.msg(e)); }
    }

    private void loadSlot(String id, boolean thenExport) {
        try {
            File f = new File(dir(a), id + ".json.gz");
            SaveFileCodec.SaveDocument doc;
            byte[] slotBytes;
            // Read and fully validate the requested slot BEFORE changing PRE or active state.
            try (FileInputStream in = new FileInputStream(f);
                 java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = in.read(buffer)) != -1) {
                    if (bytes.size() + count > 70 * 1024 * 1024) {
                        throw new java.io.IOException("Ukuran slot melebihi batas aman");
                    }
                    bytes.write(buffer, 0, count);
                }
                slotBytes = bytes.toByteArray();
            }
            boolean migratedLegacy = false;
            try {
                doc = SaveFileCodec.readXsave(new ByteArrayInputStream(slotBytes));
            } catch (Exception strictFailure) {
                // Kompatibilitas hanya untuk slot privat lama; import file eksternal tetap strict.
                doc = SaveFileCodec.read(new ByteArrayInputStream(slotBytes));
                if (!doc.isLegacySource()) throw strictFailure;
                migratedLegacy = true;
            }

            // Only a validated destination may trigger a PRE snapshot of the active career.
            if (host.save() != null && !PRE.equals(id)) writeSlot(a, PRE, host.save());

            if (migratedLegacy) {
                // Normalize only after the destination and current-career backup are valid.
                writeSlot(a, id, doc);
            }
            doc.markDirty();
            host.loadDocument(doc);
            if (thenExport) host.exportSave(); else shell.open("ml", "Beranda");
        } catch (Exception e) { toast("Gagal memuat: " + GameLabels.msg(e)); }
    }

    private void confirm(String title, String msg, String yes, Runnable r) {
        new KxDialog(a).setTitle(title).setMessage(msg).setNegativeButton("Batal", null)
                .setPositiveButton(yes, (d, w) -> r.run()).show();
    }

    private View slotCard(final String id, String title, boolean numbered) {
        final JSONObject m = meta(id);
        LinearLayout c = ui.vbox();
        c.setPadding(ui.dp(16), ui.dp(14), ui.dp(16), ui.dp(14));
        GradientDrawable bg = ui.rect(m == null ? KxUi.alpha(ui.PANEL, 0.4f) : ui.PANEL, 4, ui.LINE);
        if (m == null) bg.setStroke(Math.max(1, ui.dp(1)), ui.LINE, ui.dp(4), ui.dp(3));
        c.setBackground(bg);
        LinearLayout head = ui.hbox();
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(spaced(title, 15, ui.TEXT, true, 0.1f), new LinearLayout.LayoutParams(0, -2, 1f));
        if (m != null) head.addView(ui.single(m.optString("ts"), 11.5f, ui.MUTED, false));
        c.addView(head);
        LinearLayout btns = ui.hbox();
        if (m == null) {
            c.addView(ui.text("Slot kosong", 13, ui.MUTED, false), ui.margins(0, 16, 0, 14));
            btns.addView(smallButton("Simpan di sini", false, false, v -> saveHere(id)));
            View sp = new View(a);
            btns.addView(sp, new LinearLayout.LayoutParams(ui.dp(8), 1));
            btns.addView(smallButton("Impor", false, false, v -> {
                toast("Pilih file .Xsave. Setelah terbuka, tekan Simpan di sini pada slot ini.");
                host.openSave();
            }));
        } else {
            LinearLayout who = ui.hbox();
            who.setGravity(Gravity.CENTER_VERTICAL);
            who.addView(crest(m.optLong("club", -1), m.optString("name"), 44));
            LinearLayout tx = ui.vbox();
            tx.setPadding(ui.dp(12), 0, 0, 0);
            tx.addView(ui.single(m.optString("name", "-"), 15, ui.TEXT, true));
            tx.addView(ui.text(m.optString("league") + " · Musim " + m.optInt("season") + " · "
                    + m.optInt("round") + " / " + m.optInt("rounds") + " · " + m.optString("date"), 11.5f, ui.MUTED, false),
                    ui.margins(0, 3, 0, 0));
            who.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
            c.addView(who, ui.margins(0, 12, 0, 10));
            LinearLayout st = ui.hbox();
            String[][] cells = {{"Peringkat", m.optInt("rank") > 0 ? String.valueOf(m.optInt("rank")) : "-"},
                    {"Poin", m.optString("points", "0")}, {"Rekor", m.optString("rec", "-")}};
            for (String[] x : cells) {
                LinearLayout cc = ui.vbox();
                cc.addView(spaced(x[0], 10.5f, ui.MUTED, false, 0.15f));
                TextView v = ui.num(x[1], 18, ui.TEXT);
                v.setPadding(0, ui.dp(3), 0, 0);
                cc.addView(v);
                st.addView(cc, new LinearLayout.LayoutParams(0, -2, 1f));
            }
            c.addView(st, ui.margins(0, 0, 0, 12));
            if (numbered) btns.addView(smallButton("Timpa", false, false, v -> confirm("Timpa slot?",
                    "Isi slot ini diganti dengan karier aktif.", "Timpa", () -> saveHere(id))), wrapM(8));
            btns.addView(smallButton("Muat", true, false, v -> confirm("Muat simpanan?",
                    "Karier aktif diganti isi slot ini. Karier aktif lebih dulu dicadangkan.", "Muat",
                    () -> loadSlot(id, false))), wrapM(8));
            btns.addView(smallButton("Ekspor", false, false, v -> confirm("Ekspor slot?",
                    "Slot dimuat sebagai karier aktif lalu diekspor ke file .Xsave.", "Ekspor",
                    () -> loadSlot(id, true))), wrapM(8));
            if (numbered) btns.addView(smallButton("Impor", false, false, v -> {
                toast("Pilih file .Xsave. Setelah terbuka, tekan Timpa pada slot ini.");
                host.openSave();
            }), wrapM(8));
            btns.addView(smallButton("Hapus", false, true, v -> confirm("Hapus slot?",
                    "Isi slot dihapus permanen.", "Hapus", () -> { delete(id); refresh(); })));
        }
        HorizontalScrollView hs = new HorizontalScrollView(a);
        hs.setHorizontalScrollBarEnabled(false);
        hs.addView(btns);
        c.addView(hs);
        return c;
    }

    View saves() {
        LinearLayout page = ui.vbox();
        page.setBackgroundColor(ui.BG);
        page.addView(topBar("Simpanan", "Simpan, muat, dan ekspor karier Anda"), ui.match());

        LinearLayout body = ui.vbox();
        body.setPadding(ui.dp(24), ui.dp(12), ui.dp(24), ui.dp(24));

        LinearLayout cur = ui.hbox();
        cur.setGravity(Gravity.CENTER_VERTICAL);
        cur.setPadding(0, 0, 0, ui.dp(14));
        cur.addView(spaced("Karier saat ini", 11.5f, ui.MUTED, true, 0.3f));
        if (hasCareer()) {
            long me = sd.myTeam();
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(ui.dp(40), ui.dp(40));
            cp.leftMargin = ui.dp(14);
            cp.rightMargin = ui.dp(10);
            cur.addView(crest(me, sd.clubName(me), 40), cp);
            LinearLayout tx = ui.vbox();
            tx.addView(ui.single(sd.clubName(me), 15, ui.TEXT, true));
            tx.addView(ui.text(sd.myLeagueName() + " · Musim " + sd.season() + " · "
                    + Math.max(1, sd.currentRound(sd.myState())) + " / " + sd.rounds() + " · " + sd.date(), 11.5f, ui.MUTED, false),
                    ui.margins(0, 3, 0, 0));
            cur.addView(tx, new LinearLayout.LayoutParams(0, -2, 1f));
        } else {
            TextView none = ui.text("Belum ada karier aktif", 13, ui.MUTED, false);
            none.setPadding(ui.dp(14), 0, 0, 0);
            cur.addView(none, new LinearLayout.LayoutParams(0, -2, 1f));
            cur.addView(smallButton("Buka .Xsave", false, false, v -> host.openSave()));
        }
        body.addView(cur);

        // Slot cards need readable metadata and controls on narrow phones.
        int cols = a.getResources().getConfiguration().orientation
                == android.content.res.Configuration.ORIENTATION_LANDSCAPE ? 3 : 1;
        String[][] cards = {{"1", "Simpanan 1", "1"}, {"2", "Simpanan 2", "1"}, {"3", "Simpanan 3", "1"},
                {"4", "Simpanan 4", "1"}, {"5", "Simpanan 5", "1"}, {AUTO, "Simpan otomatis", "0"}, {PRE, "Cadangan sebelum memuat", "0"}};
        LinearLayout row = null;
        for (int i = 0; i < cards.length; i++) {
            if (i % cols == 0) { row = ui.hbox(); row.setBaselineAligned(false); body.addView(row, ui.margins(0, 0, 0, 12)); }
            View cardView = slotCard(cards[i][0], cards[i][1], "1".equals(cards[i][2]));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, -1, 1f);
            if (i % cols != 0) lp.leftMargin = ui.dp(12);
            row.addView(cardView, lp);
        }
        while (row != null && row.getChildCount() < cols) row.addView(new View(a), new LinearLayout.LayoutParams(0, 1, 1f));
        body.addView(spaced("Memuat dan menimpa selalu dikonfirmasi sekali lagi", 11.5f, ui.MUTED, false, 0.12f));

        ScrollView sv = new ScrollView(a);
        sv.addView(body);
        page.addView(sv, new LinearLayout.LayoutParams(-1, 0, 1f));
        return page;
    }
}
