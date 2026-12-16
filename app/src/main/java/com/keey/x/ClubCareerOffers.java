package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/** Random end-of-season managerial offers. Offer generation is idempotent per season. */
public final class ClubCareerOffers {
    public static final String KEY = "iml_manager_offers_v1";
    private ClubCareerOffers() { }

    public static JSONObject current(NativeCareerRepository repo) throws JSONException {
        JSONObject saved = repo.metaObject(KEY);
        int season = repo.summary().optInt("season", 0);
        if (saved != null && saved.optInt("season", -1) == season) return saved;
        return null;
    }

    /** Creates at most one offer batch per completed season; never rerolls on screen refresh. */
    public static JSONObject generateIfDue(NativeCareerRepository repo, SeasonData sd) throws JSONException {
        JSONObject old = current(repo);
        if (old != null) return old;
        JSONObject league = sd.myState();
        if (league == null) return null;
        List<SeasonData.Match> matches = sd.teamMatches(league, sd.myTeam());
        if (matches.isEmpty()) return null;
        int played = 0;
        for (SeasonData.Match m : matches) if (m.played()) played++;
        if (played < matches.size()) return null;

        List<SeasonData.Row> table = sd.standings(league, sd.competition());
        int rank = table.size();
        SeasonData.Row mine = null;
        for (int i = 0; i < table.size(); i++) if (table.get(i).id == sd.myTeam()) { mine = table.get(i); rank = i + 1; break; }
        if (mine == null) return null;
        double coach = TacticsStore.coachRating(repo);
        double ratio = matches.isEmpty() ? 0 : mine.w / (double) matches.size();
        double performance = (table.size() - rank + 1) / (double) Math.max(1, table.size());
        int reputation = (int)Math.round(Math.max(0, Math.min(100, coach * 0.55 + performance * 100 * 0.45)));
        int chance = Math.max(8, Math.min(78, 8 + reputation / 2 + (int)Math.round(ratio * 12)));
        long seed = (((long)sd.season()) << 32) ^ sd.myTeam() ^ ((long)mine.pts << 11) ^ (rank * 7919L);
        Random random = new Random(seed);
        JSONObject out = new JSONObject();
        out.put("season", sd.season()); out.put("source_club", sd.myTeam());
        out.put("rank", rank); out.put("points", mine.pts); out.put("reputation", reputation);
        out.put("chance_percent", chance); out.put("generated", true);
        JSONArray offers = new JSONArray();
        if (random.nextInt(100) < chance) {
            JSONObject world = repo.metaObject("iml_world_v1");
            JSONObject clubs = world == null ? null : world.optJSONObject("clubs");
            List<Long> candidates = new ArrayList<>();
            if (clubs != null) {
                java.util.Iterator<String> it = clubs.keys();
                while (it.hasNext()) {
                    String key = it.next();
                    try {
                        long id = Long.parseLong(key);
                        if (id != sd.myTeam() && !sd.clubName(id).isEmpty()) candidates.add(id);
                    } catch (NumberFormatException ignored) { }
                }
            }
            Collections.shuffle(candidates, random);
            int count = candidates.isEmpty() ? 0 : (random.nextInt(100) < Math.min(55, reputation / 2) ? 2 : 1);
            for (int i = 0; i < Math.min(count, candidates.size()); i++) {
                long id = candidates.get(i);
                JSONObject c = clubs.optJSONObject(String.valueOf(id));
                JSONObject offer = new JSONObject();
                offer.put("club_id", id);
                offer.put("club_name", sd.clubName(id));
                offer.put("league", c == null ? "" : c.optString("league", ""));
                offer.put("status", "pending");
                offers.put(offer);
            }
        }
        out.put("offers", offers);
        repo.putMeta(KEY, out);
        return out;
    }

    public static void decide(NativeCareerRepository repo, long clubId, String decision) throws JSONException {
        if (!"accepted".equals(decision) && !"rejected".equals(decision) && !"stayed".equals(decision))
            throw new IllegalArgumentException("Keputusan tidak dikenal");
        JSONObject batch = repo.metaObject(KEY);
        if (batch == null) throw new JSONException("Tawaran tidak ditemukan");
        JSONArray offers = batch.optJSONArray("offers");
        if (offers == null) return;
        for (int i = 0; i < offers.length(); i++) {
            JSONObject o = offers.optJSONObject(i);
            if (o != null && o.optLong("club_id") == clubId) o.put("status", decision);
        }
        batch.put("decision", decision);
        repo.commitMeta(KEY);
    }
}
