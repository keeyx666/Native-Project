package com.keey.x;

import android.app.Activity;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Two-team lineup preview backed only by the active career and preserved source-save rosters. */
final class KxMlLineupCompare {
    private static final float[][] AWAY_433 = {
            {50f, 8f},
            {16f, 27f}, {38f, 29f}, {62f, 29f}, {84f, 27f},
            {27f, 51f}, {50f, 54f}, {73f, 51f},
            {23f, 78f}, {50f, 82f}, {77f, 78f}
    };

    private static final class Player {
        final String name, position;
        final int overall;
        final float left, bottom;
        final boolean available;

        Player(String name, String position, int overall, float left, float bottom, boolean available) {
            this.name = name == null || name.trim().isEmpty() ? "—" : name.trim();
            this.position = position == null ? "" : position;
            this.overall = Math.max(0, overall);
            this.left = left;
            this.bottom = bottom;
            this.available = available;
        }
    }

    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;

    KxMlLineupCompare(KxMasterLeague ml, Activity a, KxUi ui,
                      NativeCareerRepository repo, SeasonData sd) {
        this.ml = ml;
        this.a = a;
        this.ui = ui;
        this.repo = repo;
        this.sd = sd;
    }

    View view() throws JSONException {
        LinearLayout root = new LinearLayout(a);
        root.setOrientation(LinearLayout.VERTICAL);

        SeasonData.Match next = sd.nextMatch();
        if (next == null) {
            root.addView(ml.emptyPanel("Tidak ada laga berikutnya untuk dibandingkan."));
            return ml.scroll(root);
        }

        long mine = sd.myTeam();
        boolean mineHome = next.home == mine;
        long rival = mineHome ? next.away : next.home;
        root.addView(header(next, rival, mineHome), new LinearLayout.LayoutParams(-1, -2));

        List<Player> ours = currentLineup();
        SourceLineup source = sourceLineup(rival);
        LinearLayout pair = new LinearLayout(a);
        boolean wide = ml.useLandscapeColumns();
        pair.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        pair.addView(teamPanel(mine, sd.clubName(mine), ours, "SKUAD AKTIF",
                "Susunan klub kamu dari save karier", true, 30),
                panelParams(wide, 1f, false));
        View away = source == null
                ? missingSourcePanel(rival)
                : teamPanel(rival, sd.clubName(rival), source.players,
                        source.complete ? "SUMBER RESMI · 30/30" : "SUMBER PARSIAL · " + source.count + "/30",
                        "Diambil dari roster save sumber; pemain buatan tidak dicampurkan",
                        false, source.count);
        pair.addView(away, panelParams(wide, 1f, true));
        root.addView(pair, new LinearLayout.LayoutParams(-1, -2));
        root.addView(KxMasterLeague.label(a,
                "Pratinjau lawan hanya menampilkan pemain yang tersimpan pada katalog roster sumber. Jika klub tidak memiliki data sumber, KeeyX tidak membuat nama atau rating pengganti.",
                10.5f, KxMasterLeague.MUT, false), margins(0, 8, 0, 4));
        return ml.scroll(root);
    }

    private LinearLayout.LayoutParams panelParams(boolean horizontal, float weight, boolean gap) {
        LinearLayout.LayoutParams p = horizontal
                ? new LinearLayout.LayoutParams(0, -2, weight)
                : new LinearLayout.LayoutParams(-1, -2);
        if (gap) {
            if (horizontal) p.leftMargin = ui.dp(10);
            else p.topMargin = ui.dp(10);
        }
        return p;
    }

    private LinearLayout.LayoutParams margins(int left, int top, int right, int bottom) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
        p.setMargins(ui.dp(left), ui.dp(top), ui.dp(right), ui.dp(bottom));
        return p;
    }

    private View header(SeasonData.Match m, long rival, boolean mineHome) {
        LinearLayout box = new LinearLayout(a);
        box.setGravity(Gravity.CENTER_VERTICAL);
        box.setPadding(ui.dp(12), ui.dp(10), ui.dp(12), ui.dp(10));
        box.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.panelA(0.94f),
                KxDesignSystem.CARD_RADIUS, KxMasterLeague.LINE));
        LinearLayout copy = new LinearLayout(a);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.addView(KxMasterLeague.label(a, "LINEUP / EDIT POSITION", 10,
                KxMasterLeague.BLUE_HI, true));
        copy.addView(KxMasterLeague.label(a, sd.clubName(mineHome ? sd.myTeam() : rival)
                + "  vs  " + sd.clubName(mineHome ? rival : sd.myTeam()),
                15, KxMasterLeague.TXT, true));
        String date = m.date == null || m.date.trim().isEmpty() ? "Pekan " + m.round : m.date;
        copy.addView(KxMasterLeague.label(a, date + "  ·  " + (mineHome ? "KANDANG" : "TANDANG"),
                10.5f, KxMasterLeague.MUT, false));
        box.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        TextView round = KxMasterLeague.label(a, "MD " + m.round, 12,
                KxMasterLeague.ON_BTN, true);
        round.setPadding(ui.dp(10), ui.dp(7), ui.dp(10), ui.dp(7));
        round.setBackground(KxMasterLeague.rect(ui, KxMasterLeague.BLUE_HI, 8, 0));
        box.addView(round);
        return box;
    }

    private List<Player> currentLineup() throws JSONException {
        List<Player> out = new ArrayList<>();
        NativeCareerRepository.SquadView squad = repo.squad();
        for (int slot = 0; slot < 11; slot++) {
            JSONObject formation = squad.formation.optJSONObject(slot);
            double py = formation == null ? 52 : formation.optDouble("position_y", 52);
            double px = formation == null ? 3 : formation.optDouble("position_x", 3);
            float left = (float) (0.93 * py + 1.1);
            float bottom = (float) (6.5 + 1.85 * px);
            int listIndex = squad.listIndexOfSlot(slot);
            String card = listIndex < 0 ? null : squad.cardOf(listIndex);
            int playerIndex = card == null ? -1 : repo.indexOfCard(card);
            if (playerIndex < 0) {
                String role = formation == null ? "" :
                        GameData.positionName(formation.optInt("role", -1));
                out.add(new Player("Belum diisi", role, 0, left, bottom, false));
                continue;
            }
            JSONObject p = repo.playerView(playerIndex);
            String pos = GameData.positionName(NativeCareerRepository.param(p, 0));
            out.add(new Player(repo.displayName(playerIndex), pos,
                    p.optInt("_overall", 0), left, bottom, true));
        }
        return out;
    }

    private static final class SourceLineup {
        final List<Player> players;
        final int count;
        final boolean complete;
        SourceLineup(List<Player> players, int count, boolean complete) {
            this.players = players;
            this.count = count;
            this.complete = complete;
        }
    }

    private SourceLineup sourceLineup(long clubId) throws JSONException {
        JSONObject catalog = repo.metaObject("iml_source_rosters_v1");
        JSONObject clubs = catalog == null ? null : catalog.optJSONObject("clubs");
        JSONObject club = clubs == null ? null : clubs.optJSONObject(String.valueOf(clubId));
        JSONArray rows = club == null ? null : club.optJSONArray("players");
        if (rows == null || rows.length() == 0) return null;
        List<Player> out = new ArrayList<>();
        for (int i = 0; i < Math.min(11, rows.length()); i++) {
            JSONObject p = rows.optJSONObject(i);
            if (p == null) continue;
            out.add(new Player(p.optString("name", ""),
                    p.optString("position", ""), p.optInt("overall", 0),
                    AWAY_433[i][0], AWAY_433[i][1], true));
        }
        if (out.isEmpty()) return null;
        return new SourceLineup(out, club.optInt("source_player_count", rows.length()),
                club.optBoolean("complete_30", false));
    }

    private View missingSourcePanel(long clubId) {
        LinearLayout box = panelBase();
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ml.crest(clubId, 36));
        LinearLayout name = new LinearLayout(a);
        name.setOrientation(LinearLayout.VERTICAL);
        name.setPadding(ui.dp(9), 0, 0, 0);
        name.addView(KxMasterLeague.label(a, sd.clubName(clubId), 14,
                KxMasterLeague.TXT, true));
        name.addView(KxMasterLeague.label(a, "ROSTER SUMBER TIDAK TERSEDIA", 9.5f,
                KxMasterLeague.RED, true));
        head.addView(name);
        box.addView(head);
        box.addView(KxMasterLeague.emptyPanel(
                "Klub ini tidak memiliki daftar pemain di save sumber. KeeyX sengaja tidak menampilkan pemain contoh."),
                margins(0, 10, 0, 0));
        return box;
    }

    private View teamPanel(long clubId, String clubName, List<Player> players,
                           String badge, String note, boolean mine, int sourceCount) {
        LinearLayout box = panelBase();
        LinearLayout head = new LinearLayout(a);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.addView(ml.crest(clubId, 36));
        LinearLayout copy = new LinearLayout(a);
        copy.setOrientation(LinearLayout.VERTICAL);
        copy.setPadding(ui.dp(8), 0, 0, 0);
        copy.addView(KxMasterLeague.label(a, clubName, 14, KxMasterLeague.TXT, true));
        copy.addView(KxMasterLeague.label(a, badge, 9.5f,
                mine || sourceCount >= 30 ? KxMasterLeague.GRN : KxMasterLeague.YEL, true));
        head.addView(copy, new LinearLayout.LayoutParams(0, -2, 1f));
        box.addView(head);
        box.addView(KxMasterLeague.label(a, note, 10, KxMasterLeague.MUT, false),
                margins(0, 3, 0, 8));

        int average = 0, count = 0;
        for (Player p : players) if (p.available && p.overall > 0) {
            average += p.overall;
            count++;
        }
        TextView strength = KxMasterLeague.label(a,
                count == 0 ? "Rata-rata OVR  —" : "Rata-rata OVR  " + Math.round(average / (float) count),
                11, KxMasterLeague.TXT, true);
        strength.setPadding(ui.dp(8), ui.dp(5), ui.dp(8), ui.dp(5));
        strength.setBackground(KxMasterLeague.rect(ui,
                KxUi.alpha(KxMasterLeague.BLUE_HI, 0.12f), 7, KxMasterLeague.LINE));
        box.addView(strength, margins(0, 0, 0, 8));

        boolean split = ml.useLandscapeColumns()
                && ml.availableContentWidthPx() / ui.density >= 760f;
        LinearLayout body = new LinearLayout(a);
        body.setOrientation(split ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        View field = pitch(players, split ? 154 : -1);
        if (split) {
            body.addView(field, new LinearLayout.LayoutParams(ui.dp(154), ui.dp(246)));
            LinearLayout.LayoutParams list = new LinearLayout.LayoutParams(0, ui.dp(246), 1f);
            list.leftMargin = ui.dp(8);
            body.addView(playerList(players, sourceCount), list);
        } else {
            body.addView(field, new LinearLayout.LayoutParams(-1, ui.dp(246)));
            body.addView(playerList(players, sourceCount), margins(0, 8, 0, 0));
        }
        box.addView(body);
        return box;
    }

    private LinearLayout panelBase() {
        LinearLayout box = new LinearLayout(a);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(ui.dp(10), ui.dp(10), ui.dp(10), ui.dp(10));
        box.setBackground(KxMasterLeague.rect(ui,
                KxMasterLeague.panelA(0.96f), KxDesignSystem.CARD_RADIUS,
                KxMasterLeague.LINE));
        return box;
    }

    private View pitch(List<Player> players, int widthDp) {
        FrameLayout holder = new FrameLayout(a);
        holder.setBackground(KxMasterLeague.rect(ui,
                KxUi.alpha(KxMasterLeague.BG_BOT, 0.30f), 8, KxMasterLeague.LINE));
        KxMasterLeague.Pct pitch = new KxMasterLeague.Pct(a, 1.08f);
        pitch.fitHeight = true;
        pitch.setBackground(new KxMasterLeague.Pitch(ui.dp(1)));
        FrameLayout.LayoutParams pitchLp = new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER);
        holder.addView(pitch, pitchLp);
        for (Player p : players) {
            LinearLayout badge = new LinearLayout(a);
            badge.setOrientation(LinearLayout.VERTICAL);
            badge.setGravity(Gravity.CENTER);
            badge.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
            badge.setBackground(KxMasterLeague.rect(ui,
                    KxUi.alpha(KxMasterLeague.PANEL, 0.96f), 6,
                    KxUi.alpha(KxMasterLeague.BLUE_HI, 0.66f)));
            TextView playerName = KxMasterLeague.label(a,
                    p.available ? shortPlayer(p.name) : "—", 7.5f,
                    p.available ? KxMasterLeague.TXT : KxMasterLeague.MUT, true);
            playerName.setGravity(Gravity.CENTER);
            badge.addView(playerName, new LinearLayout.LayoutParams(-1, -2));
            if (p.available && p.overall > 0) {
                TextView rating = KxMasterLeague.label(a, String.valueOf(p.overall),
                        8, KxMasterLeague.YEL, true);
                rating.setGravity(Gravity.CENTER);
                badge.addView(rating, new LinearLayout.LayoutParams(-1, -2));
            }
            badge.setContentDescription(p.position + " " + p.name + " " + p.overall);
            pitch.add(badge, p.left, p.bottom,
                    ui.dp(widthDp > 0 ? 40 : 46), ui.dp(34));
        }
        return holder;
    }

    private View playerList(List<Player> players, int sourceCount) {
        LinearLayout list = new LinearLayout(a);
        list.setOrientation(LinearLayout.VERTICAL);
        int shown = Math.min(11, players.size());
        for (int i = 0; i < shown; i++) {
            Player p = players.get(i);
            LinearLayout row = new LinearLayout(a);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(4), ui.dp(3), ui.dp(4), ui.dp(3));
            TextView pos = KxMasterLeague.label(a, p.position, 9,
                    KxMasterLeague.BLUE_HI, true);
            pos.setGravity(Gravity.CENTER);
            pos.setBackground(KxMasterLeague.rect(ui,
                    KxUi.alpha(KxMasterLeague.BLUE_HI, 0.12f), 5, 0));
            row.addView(pos, new LinearLayout.LayoutParams(ui.dp(34), ui.dp(24)));
            TextView name = KxMasterLeague.label(a, p.name, 10.5f,
                    p.available ? KxMasterLeague.TXT : KxMasterLeague.MUT, p.available);
            name.setPadding(ui.dp(6), 0, ui.dp(3), 0);
            row.addView(name, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView ovr = KxMasterLeague.label(a,
                    p.available && p.overall > 0 ? String.valueOf(p.overall) : "—",
                    11, p.available ? KxMasterLeague.YEL : KxMasterLeague.MUT, true);
            ovr.setGravity(Gravity.CENTER);
            row.addView(ovr, new LinearLayout.LayoutParams(ui.dp(28), -2));
            list.addView(row);
            View divider = new View(a);
            divider.setBackgroundColor(KxUi.alpha(KxMasterLeague.LINE, 0.82f));
            list.addView(divider, new LinearLayout.LayoutParams(-1, ui.dp(1)));
        }
        if (sourceCount > 11) {
            list.addView(KxMasterLeague.label(a,
                    "Cadangan sumber: " + (sourceCount - 11), 10,
                    KxMasterLeague.MUT, false), margins(2, 5, 0, 0));
        }
        return list;
    }

    private String shortPlayer(String name) {
        String s = name == null ? "" : name.trim();
        if (s.length() <= 12) return s;
        String[] parts = s.split("\\s+");
        if (parts.length > 1) {
            String value = parts[0] + " " + parts[parts.length - 1].charAt(0) + ".";
            return value.length() <= 13 ? value : value.substring(0, 12);
        }
        return s.substring(0, 12);
    }
}
