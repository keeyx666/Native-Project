package com.keey.x;

import android.app.Activity;
import android.content.res.Configuration;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Kotak masuk Master League. Save tidak punya data inbox, jadi daftar ini dihitung dari kondisi save
 * (lihat {@link MlInbox}). Hanya membaca save; tombol hanya membuka tab terkait.
 */
final class KxMlInbox {
    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlInbox(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo, SeasonData sd, KxMasterLeague.Actions act) {
        this.ml = ml; this.a = a; this.ui = ui; this.repo = repo; this.sd = sd; this.act = act;
    }

    MlInbox.Input collect() throws JSONException {
        MlInbox.Input in = new MlInbox.Input();
        NativeCareerRepository.SquadView sv = repo.squad();
        Map<String, Integer> idxOf = new HashMap<>();
        for (int i = 0; i < repo.playerCount(); i++) idxOf.put(repo.cardAt(i), i);
        java.util.Set<String> starterCards = new java.util.HashSet<>();
        for (int s = 0; s < 11; s++) {
            int k = sv.listIndexOfSlot(s);
            String c = k < 0 ? null : sv.cardOf(k);
            Integer i = c == null ? null : idxOf.get(c);
            if (i == null) { in.emptyStarterSlots++; continue; }
            starterCards.add(c);
            in.starters.add(new MlInbox.Player(repo.displayName(i), repo.isInjured(c), repo.fatigue(c)));
        }
        int season = sd.season();
        for (int i = 0; i < repo.playerCount(); i++) {
            String c = repo.cardAt(i);
            if (!starterCards.contains(c) && repo.isInjured(c)) in.injuredOthers++;
            JSONObject ct = repo.playerView(i).optJSONObject("_iml_contract");
            if (ct != null && ct.optInt("until") <= season) in.expiring.add(repo.displayName(i));
        }
        JSONObject mk = repo.metaObject("iml_market_v1");
        JSONArray bids = mk == null ? null : mk.optJSONArray("bids");
        if (bids != null) for (int i = 0; i < bids.length(); i++) {
            JSONObject b = bids.optJSONObject(i);
            if (b != null && b.optString("state", "").isEmpty()) in.waitingBids++;
        }
        return in;
    }

    View page() throws JSONException {
        LinearLayout p = ml.pageBox();
        p.addView(ml.title("Kotak masuk"));
        TextView note = new TextView(a);
        note.setTextColor(KxMasterLeague.MUT);
        note.setTextSize(11.5f);
        note.setText(Lang.t("Daftar ini dihitung dari kondisi save (cedera, kelelahan, susunan, kontrak, tawaran). Save tidak menyimpan pesan inbox asli."));
        p.addView(note, ml.margins(0, 0, 0, 10));
        List<MlInbox.Item> items = MlInbox.build(collect());
        if (items.isEmpty()) {
            p.addView(ml.emptyPanel("Tidak ada yang perlu ditangani"));
            return ml.scroll(p);
        }
        boolean portrait = a.getResources().getConfiguration().orientation == Configuration.ORIENTATION_PORTRAIT;
        for (final MlInbox.Item it : items) {
            int col = it.severity == MlInbox.CRITICAL ? KxMasterLeague.RED : it.severity == MlInbox.WARN ? KxMasterLeague.YEL : KxMasterLeague.MUT;
            LinearLayout row = new LinearLayout(a);
            row.setOrientation(portrait ? LinearLayout.VERTICAL : LinearLayout.HORIZONTAL);
            row.setGravity(portrait ? Gravity.START : Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
            row.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.9f), 4, col));
            row.setContentDescription("kx-inbox:" + it.tab);
            LinearLayout txt = new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.addView(KxMasterLeague.label(a, it.title, 14, KxMasterLeague.TXT, true));
            txt.addView(KxMasterLeague.label(a, it.detail, 11.5f, KxMasterLeague.MUT, false));
            row.addView(txt, portrait
                    ? new LinearLayout.LayoutParams(-1, -2)
                    : new LinearLayout.LayoutParams(0, -2, 1f));
            TextView go = KxMasterLeague.blueButton(a, ui, it.action, true);
            go.setOnClickListener(v -> act.openTab(it.tab));
            LinearLayout.LayoutParams gl = new LinearLayout.LayoutParams(-2, ui.dp(36));
            if (portrait) {
                gl.topMargin = ui.dp(9);
                gl.gravity = Gravity.END;
            } else {
                gl.leftMargin = ui.dp(10);
            }
            row.addView(go, gl);
            p.addView(row, ml.margins(0, 0, 0, 8));
        }
        return ml.scroll(p);
    }
}
