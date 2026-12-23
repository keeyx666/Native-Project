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

/** Kotak masuk ML: peringatan turunan kondisi save disimpan sebagai metadata UI non-gameplay. */
final class KxMlInbox {
    private final KxMasterLeague ml;
    private final Activity a;
    private final KxUi ui;
    private final NativeCareerRepository repo;
    private final SeasonData sd;
    private final KxMasterLeague.Actions act;

    KxMlInbox(KxMasterLeague ml, Activity a, KxUi ui, NativeCareerRepository repo, SeasonData sd, KxMasterLeague.Actions act) {
        this.ml=ml; this.a=a; this.ui=ui; this.repo=repo; this.sd=sd; this.act=act;
    }

    MlInbox.Input collect() throws JSONException {
        MlInbox.Input in=new MlInbox.Input();
        NativeCareerRepository.SquadView sv=repo.squad();
        Map<String,Integer> idxOf=new HashMap<>();
        for(int i=0;i<repo.playerCount();i++) idxOf.put(repo.cardAt(i),i);
        java.util.Set<String> starterCards=new java.util.HashSet<>();
        for(int s=0;s<11;s++) {
            int k=sv.listIndexOfSlot(s);
            String c=k<0?null:sv.cardOf(k);
            Integer i=c==null?null:idxOf.get(c);
            if(i==null) { in.emptyStarterSlots++; continue; }
            starterCards.add(c);
            in.starters.add(new MlInbox.Player(repo.displayName(i),repo.isInjured(c),repo.fatigue(c)));
        }
        int season=sd.season();
        for(int i=0;i<repo.playerCount();i++) {
            String c=repo.cardAt(i);
            if(!starterCards.contains(c)&&repo.isInjured(c)) in.injuredOthers++;
            JSONObject ct=repo.playerView(i).optJSONObject("_iml_contract");
            if(ct!=null&&ct.optInt("until")<=season) in.expiring.add(repo.displayName(i));
        }
        JSONObject mk=repo.metaObject("iml_market_v1");
        JSONArray bids=mk==null?null:mk.optJSONArray("bids");
        if(bids!=null) for(int i=0;i<bids.length();i++) {
            JSONObject b=bids.optJSONObject(i);
            if(b!=null&&b.optString("state","").isEmpty()) in.waitingBids++;
        }
        return in;
    }

    View page() throws JSONException {
        LinearLayout p=ml.pageBox();
        p.addView(ml.title("Kotak masuk"));
        List<MlInbox.Item> current=MlInbox.build(collect());
        boolean readOnly=repo.readOnlyReason()!=null;
        JSONObject inbox=repo.metaObject(MlInboxStore.KEY);
        if(!readOnly && (inbox!=null || !current.isEmpty())) {
            JSONObject updated=MlInboxStore.sync(inbox,current,System.currentTimeMillis());
            if(inbox==null || !inbox.toString().equals(updated.toString())) {
                repo.putSystemMeta(MlInboxStore.KEY,updated);
                inbox=updated;
            }
        }
        TextView note=new TextView(a);
        note.setTextColor(KxMasterLeague.MUT);
        note.setTextSize(11.5f);
        note.setText(Lang.t(readOnly
                ? "Save hanya-baca: peringatan ditampilkan tanpa mengubah file."
                : "Riwayat peringatan disimpan di .Xsave. Pesan akan ditandai selesai saat kondisi pemicunya tidak aktif."));
        p.addView(note,ml.margins(0,0,0,10));

        if(readOnly) {
            if(current.isEmpty()) p.addView(ml.emptyPanel("Tidak ada yang perlu ditangani"));
            else for(MlInbox.Item item:current) addLiveItem(p,item);
            return ml.scroll(p);
        }

        List<MlInboxStore.Record> records=MlInboxStore.records(inbox);
        if(records.isEmpty()) {
            p.addView(ml.emptyPanel("Belum ada pesan atau peringatan"));
            return ml.scroll(p);
        }
        p.addView(ml.label(a,"BELUM DIBACA · "+MlInboxStore.unreadCount(inbox),11,KxMasterLeague.BLUE_HI,true),
                ml.margins(0,0,0,8));
        boolean portrait=a.getResources().getConfiguration().orientation==Configuration.ORIENTATION_PORTRAIT;
        for(final MlInboxStore.Record record:records) {
            int col=record.severity==MlInbox.CRITICAL?KxMasterLeague.RED:
                    record.severity==MlInbox.WARN?KxMasterLeague.YEL:KxMasterLeague.MUT;
            LinearLayout row=new LinearLayout(a);
            row.setOrientation(portrait?LinearLayout.VERTICAL:LinearLayout.HORIZONTAL);
            row.setGravity(portrait?Gravity.START:Gravity.CENTER_VERTICAL);
            row.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(10));
            row.setBackground(KxMasterLeague.rect(ui,KxMasterLeague.panelA(0.9f),4,col));
            row.setContentDescription("kx-inbox:"+record.tab);
            LinearLayout txt=new LinearLayout(a);
            txt.setOrientation(LinearLayout.VERTICAL);
            txt.addView(KxMasterLeague.label(a,record.title,14,KxMasterLeague.TXT,true));
            txt.addView(KxMasterLeague.label(a,record.detail,11.5f,KxMasterLeague.MUT,false));
            String state=!record.active?"Selesai":record.read?"Sudah dibaca":"Baru · belum dibaca";
            txt.addView(KxMasterLeague.label(a,state,10,record.active&&!record.read?KxMasterLeague.BLUE_HI:KxMasterLeague.MUT,true));
            row.addView(txt,portrait?new LinearLayout.LayoutParams(-1,-2):new LinearLayout.LayoutParams(0,-2,1f));
            LinearLayout actions=new LinearLayout(a);
            actions.setOrientation(portrait?LinearLayout.HORIZONTAL:LinearLayout.VERTICAL);
            actions.setGravity(portrait?Gravity.END:Gravity.CENTER_VERTICAL);
            if(record.active) {
                TextView go=KxMasterLeague.blueButton(a,ui,record.action,true);
                go.setOnClickListener(v->{
                    try { markRead(record.id); } catch(Exception ignored) { }
                    act.openTab(record.tab);
                });
                actions.addView(go,new LinearLayout.LayoutParams(-2,ui.dp(36)));
            }
            if(record.active&&!record.read) {
                TextView read=KxMasterLeague.whiteButton(a,ui,"Tandai dibaca");
                read.setTextSize(11);
                read.setOnClickListener(v->{try{markRead(record.id);act.refresh();}catch(Exception e){act.toast("Tidak bisa memperbarui kotak masuk");}});
                LinearLayout.LayoutParams rp=new LinearLayout.LayoutParams(-2,ui.dp(34));
                if(portrait) rp.leftMargin=ui.dp(8); else rp.topMargin=ui.dp(6);
                actions.addView(read,rp);
            }
            if(actions.getChildCount()>0) {
                LinearLayout.LayoutParams ap=new LinearLayout.LayoutParams(-2,-2);
                if(portrait) { ap.topMargin=ui.dp(9); ap.gravity=Gravity.END; }
                else ap.leftMargin=ui.dp(10);
                row.addView(actions,ap);
            }
            p.addView(row,ml.margins(0,0,0,8));
        }
        return ml.scroll(p);
    }

    private void addLiveItem(LinearLayout p,MlInbox.Item it) {
        int col=it.severity==MlInbox.CRITICAL?KxMasterLeague.RED:
                it.severity==MlInbox.WARN?KxMasterLeague.YEL:KxMasterLeague.MUT;
        LinearLayout row=new LinearLayout(a);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(ui.dp(12),ui.dp(10),ui.dp(12),ui.dp(10));
        row.setBackground(KxMasterLeague.rect(ui,KxMasterLeague.panelA(0.9f),4,col));
        row.addView(KxMasterLeague.label(a,it.title,14,KxMasterLeague.TXT,true));
        row.addView(KxMasterLeague.label(a,it.detail,11.5f,KxMasterLeague.MUT,false));
        TextView go=KxMasterLeague.blueButton(a,ui,it.action,true);
        go.setOnClickListener(v->act.openTab(it.tab));
        row.addView(go,ml.margins(0,8,0,0));
        p.addView(row,ml.margins(0,0,0,8));
    }

    private void markRead(String id) throws JSONException {
        JSONObject current=repo.metaObject(MlInboxStore.KEY);
        repo.putSystemMeta(MlInboxStore.KEY,MlInboxStore.markRead(current,id));
    }
}
