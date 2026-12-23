package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Inbox ML persisten yang hanya menyimpan notifikasi turunan; tidak mengubah data gameplay. */
final class MlInboxStore {
    static final String KEY = "iml_inbox_v1";
    static final int MAX_RECORDS = 100;

    static final class Record {
        final String id, title, detail, tab, action;
        final int severity;
        final boolean active, read;
        final long firstSeen, updatedAt;
        Record(JSONObject o) {
            id=o.optString("id"); title=o.optString("title"); detail=o.optString("detail");
            tab=o.optString("tab"); action=o.optString("action"); severity=o.optInt("severity");
            active=o.optBoolean("active"); read=o.optBoolean("read");
            firstSeen=o.optLong("first_seen"); updatedAt=o.optLong("updated_at");
        }
    }

    private MlInboxStore() { }

    static JSONObject sync(JSONObject source, List<MlInbox.Item> current, long now) throws JSONException {
        JSONObject root = source == null ? new JSONObject() : new JSONObject(source.toString());
        JSONArray old = root.optJSONArray("items");
        if (old == null) old = new JSONArray();
        JSONObject byId = new JSONObject();
        for (int i=0;i<old.length();i++) {
            JSONObject r=old.optJSONObject(i);
            if (r == null) continue;
            r.put("active", false);
            byId.put(r.optString("id"), r);
        }
        for (MlInbox.Item item : current) {
            String id = idOf(item);
            JSONObject prior=byId.optJSONObject(id);
            boolean wasActive=prior != null && prior.optBoolean("active");
            JSONObject r=prior == null ? new JSONObject() : new JSONObject(prior.toString());
            boolean changed = prior == null || !wasActive
                    || !item.title.equals(prior.optString("title"))
                    || !item.detail.equals(prior.optString("detail"))
                    || !item.tab.equals(prior.optString("tab"))
                    || !item.action.equals(prior.optString("action"))
                    || item.severity != prior.optInt("severity");
            r.put("id",id).put("title",item.title).put("detail",item.detail)
                    .put("tab",item.tab).put("action",item.action).put("severity",item.severity)
                    .put("active",true).put("read",wasActive && r.optBoolean("read"))
                    .put("first_seen",prior == null ? now : prior.optLong("first_seen",now))
                    .put("updated_at",changed ? now : prior.optLong("updated_at",now));
            byId.put(id,r);
        }
        List<JSONObject> all=new ArrayList<>();
        java.util.Iterator<String> keys=byId.keys();
        while(keys.hasNext()) { JSONObject r=byId.optJSONObject(keys.next()); if(r!=null) all.add(r); }
        Collections.sort(all, Comparator.comparingLong(o -> o.optLong("first_seen")));
        while(all.size()>MAX_RECORDS) all.remove(0);
        JSONArray result=new JSONArray();
        for(JSONObject r:all) result.put(r);
        root.put("version",1).put("items",result);
        return root;
    }

    static List<Record> records(JSONObject root) {
        List<Record> out=new ArrayList<>();
        JSONArray a=root==null?null:root.optJSONArray("items");
        if(a!=null) for(int i=0;i<a.length();i++) {
            JSONObject o=a.optJSONObject(i);
            if(o!=null) out.add(new Record(o));
        }
        Collections.sort(out,(x,y)-> {
            if(x.active!=y.active) return x.active?-1:1;
            if(x.read!=y.read) return x.read?1:-1;
            return Long.compare(y.updatedAt,x.updatedAt);
        });
        return out;
    }

    static JSONObject markRead(JSONObject source, String id) throws JSONException {
        JSONObject root=source==null?new JSONObject():new JSONObject(source.toString());
        JSONArray a=root.optJSONArray("items");
        if(a!=null) for(int i=0;i<a.length();i++) {
            JSONObject o=a.optJSONObject(i);
            if(o!=null && id.equals(o.optString("id"))) o.put("read",true);
        }
        return root;
    }

    static int unreadCount(JSONObject root) {
        int n=0;
        for(Record r:records(root)) if(r.active && !r.read) n++;
        return n;
    }

    private static String idOf(MlInbox.Item item) {
        try {
            String raw=item.tab+"\n"+item.title+"\n"+item.detail;
            byte[] digest=MessageDigest.getInstance("SHA-256").digest(raw.getBytes(StandardCharsets.UTF_8));
            StringBuilder b=new StringBuilder();
            for(int i=0;i<12;i++) b.append(String.format(java.util.Locale.ROOT,"%02x",digest[i]));
            return b.toString();
        } catch(Exception e) { return Integer.toHexString((item.tab+"|"+item.title+"|"+item.detail).hashCode()); }
    }
}
