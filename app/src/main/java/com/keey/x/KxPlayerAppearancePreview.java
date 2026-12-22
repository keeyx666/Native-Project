package com.keey.x;

import android.content.Context;
import android.content.Intent;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Reusable appearance-preview panel for the player editor.
 * Pilihan penampilan disimpan sebagai metadata; tanpa preview figur.
 */
public final class KxPlayerAppearancePreview extends LinearLayout {
    public interface Listener {
        void onAppearanceChanged(String kitId, String bootsId, String hairId, String tattooId, String sleeveId, String accessoriesId);
        default void onAccessoriesChanged(String accessoriesId) {}
    }

    private final Listener listener;
    private final int[] kitColors;
    private String kitId="home_red", bootsId="classic_black", hairId="default", tattooId="none", sleeveId="short", accessoriesId="none";
    private final LinearLayout options;
    private final String[][] ids = {{"home_red","away_white","goalkeeper"},{"classic_black","white","red"},{"default","short","curly"},{"none","pattern_01","pattern_02"},{"short","long"},{"none","wristband","gloves","captain_armband","face_mask"}};
    private final String[][] labels = {{"Kandang","Tandang","Kiper"},{"Hitam klasik","Putih","Merah"},{"Default","Pendek","Keriting"},{"Tanpa tato","Pola 1","Pola 2"},{"Pendek","Panjang"},{"Tanpa aksesori","Wristband","Sarung tangan","Ban kapten","Face mask"}};
    private final int[] selected = {0,0,0,0,0,0};
    private final LinearLayout[] rows = new LinearLayout[6];
    private final KxUi uiRef;

    public KxPlayerAppearancePreview(Context context, KxUi ui, String playerId, String playerName, int number,
                                     boolean goalkeeper, String cardId, int heightCm, int weightKg, int[] colors, Listener callback) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        setBackground(ui.rect(ui.PANEL, 16, ui.LINE));
        listener=callback;
        uiRef=ui;
        kitColors=(colors==null||colors.length<2)?new int[]{ui.ACCENT,Color.WHITE}:colors.clone();

        TextView heading=ui.text("PENAMPILAN",12,ui.MUTED,true);
        addView(heading,ui.margins(0,0,0,8));

        options=ui.vbox();
        addGroup(ui,"SERAGAM",0);
        addGroup(ui,"LENGAN",4);
        addGroup(ui,"SEPATU",1);
        addGroup(ui,"RAMBUT",2);
        addGroup(ui,"TATO",3);
        addGroup(ui,"AKSESORIS PEMAIN",5);
        addView(options,new LayoutParams(-1,-2));
    }

    /** Pulihkan pilihan metadata agar kontrol dan preview sesuai data pemain yang tersimpan. */
    public void setInitialAppearance(String kit, String boots, String hair, String tattoo, String sleeve) { setInitialAppearance(kit, boots, hair, tattoo, sleeve, "none"); }

    public void setInitialAppearance(String kit, String boots, String hair, String tattoo, String sleeve, String accessories) {
        String[] values={kit,boots,hair,tattoo,sleeve,accessories};
        for(int g=0;g<6;g++){
            for(int i=0;i<ids[g].length;i++) if(ids[g][i].equals(values[g])) selected[g]=i;
            if(rows[g]!=null) paintRow(g);
        }
        kitId=ids[0][selected[0]]; bootsId=ids[1][selected[1]];
        hairId=ids[2][selected[2]]; tattooId=ids[3][selected[3]]; sleeveId=ids[4][selected[4]]; accessoriesId=ids[5][selected[5]];
    }

    private void addGroup(KxUi ui,String title,int type){
        LinearLayout group=ui.section(title,null);
        rows[type]=ui.hbox();
        paintRow(type);
        HorizontalScrollView scroller = new HorizontalScrollView(getContext());
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setFillViewport(false);
        scroller.addView(rows[type], new HorizontalScrollView.LayoutParams(-2, -2));
        group.addView(scroller, new LayoutParams(-1, -2));
        options.addView(group,ui.margins(0,0,0,8));
    }

    private void paintRow(int type){
        LinearLayout row=rows[type]; if(row==null)return;
        row.removeAllViews();
        for(int i=0;i<labels[type].length;i++){
            final int index=i;
            android.widget.Button b=uiRef.button(labels[type][i],selected[type]==i);
            b.setTextSize(13);
            if(selected[type]!=i){ b.setBackground(uiRef.ripple(uiRef.rect(uiRef.PANEL2,10,uiRef.LINE),10)); b.setTextColor(uiRef.MUTED); }
            b.setOnClickListener(v->{
                selected[type]=index;
                if(type==0) kitId=ids[type][index];
                else if(type==1) bootsId=ids[type][index];
                else if(type==2) hairId=ids[type][index];
                else if(type==3) tattooId=ids[type][index];
                else if(type==4) sleeveId=ids[type][index];
                else if(type==5) accessoriesId=ids[type][index];
                paintRow(type);
                        notifyChanged();
            });
            b.setMinWidth(uiRef.dp(96));
            LinearLayout.LayoutParams lp=new LayoutParams(-2,uiRef.dp(40));
            if(i>0) lp.leftMargin=uiRef.dp(5);
            row.addView(b,lp);
        }
    }

    private void notifyChanged(){ if(listener!=null) { listener.onAppearanceChanged(kitId,bootsId,hairId,tattooId,sleeveId,accessoriesId); listener.onAccessoriesChanged(accessoriesId); } }
    public String kitId(){return kitId;}
    public String bootsId(){return bootsId;}
    public String hairId(){return hairId;}
    public String tattooId(){return tattooId;}
    public String sleeveId(){return sleeveId;}
    public String accessoriesId(){return accessoriesId;}
}
