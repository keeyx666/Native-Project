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
 * Current preview uses KxPlayerFigure (Canvas 2.5D); asset IDs are staged as metadata
 * until GLB garment/boot/hair meshes are connected to a 3D renderer.
 */
public final class KxPlayerAppearancePreview extends LinearLayout {
    public interface Listener { void onAppearanceChanged(String kitId, String bootsId, String hairId, String tattooId); }

    private final KxPlayerFigure figure;
    private final Listener listener;
    private final int[] kitColors;
    private String kitId="home_red", bootsId="classic_black", hairId="default", tattooId="none";
    private final LinearLayout options;
    private final String[][] ids = {{"home_red","away_white","goalkeeper"},{"classic_black","white","red"},{"default","short","curly"},{"none","pattern_01","pattern_02"}};
    private final String[][] labels = {{"Kandang","Tandang","Kiper"},{"Hitam klasik","Putih","Merah"},{"Default","Pendek","Keriting"},{"Tanpa tato","Pola 1","Pola 2"}};
    private final int[] selected = {0,0,0,0};
    private final LinearLayout[] rows = new LinearLayout[4];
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

        TextView heading=ui.text("PREVIEW PENAMPILAN",12,ui.MUTED,true);
        addView(heading,ui.margins(0,0,0,8));
        figure=new KxPlayerFigure(context);
        figure.setPlayer(playerName,number,goalkeeper);
        figure.setKit(kitColors[0],kitColors[1]);
        figure.setCard(cardId);
        figure.setTattoos(false);
        figure.setBackground(ui.rect(ui.PANEL2,14,ui.LINE));
        addView(figure,new LayoutParams(-1,ui.dp(280)));
        TextView hint=ui.text("Geser figur untuk melihat sisi depan dan belakang.",10,ui.MUTED,false);
        hint.setGravity(Gravity.CENTER);
        addView(hint,ui.margins(0,6,0,10));
        android.widget.Button rotate=ui.button("Putar 180°",false);
        rotate.setOnClickListener(v->figure.flip());
        addView(rotate,ui.margins(0,0,0,12));

        options=ui.vbox();
        addGroup(ui,"SERAGAM",0);
        addGroup(ui,"SEPATU",1);
        addGroup(ui,"RAMBUT",2);
        addGroup(ui,"TATO",3);
        addView(options,new LayoutParams(-1,-2));
    }

    /** Pulihkan pilihan metadata agar kontrol dan preview sesuai data pemain yang tersimpan. */
    public void setInitialAppearance(String kit, String boots, String hair, String tattoo) {
        String[] values={kit,boots,hair,tattoo};
        for(int g=0;g<4;g++){
            for(int i=0;i<ids[g].length;i++) if(ids[g][i].equals(values[g])) selected[g]=i;
            if(rows[g]!=null) paintRow(g);
        }
        kitId=ids[0][selected[0]]; bootsId=ids[1][selected[1]];
        hairId=ids[2][selected[2]]; tattooId=ids[3][selected[3]];
        applyPreview();
    }

    private void addGroup(KxUi ui,String title,int type){
        LinearLayout group=ui.section(title,null);
        rows[type]=ui.hbox();
        paintRow(type);
        group.addView(rows[type]);
        options.addView(group,ui.margins(0,0,0,8));
    }

    private void paintRow(int type){
        LinearLayout row=rows[type]; if(row==null)return;
        row.removeAllViews();
        for(int i=0;i<labels[type].length;i++){
            final int index=i;
            android.widget.Button b=uiRef.button(labels[type][i],selected[type]==i);
            b.setOnClickListener(v->{
                selected[type]=index;
                if(type==0) kitId=ids[type][index];
                else if(type==1) bootsId=ids[type][index];
                else if(type==2) hairId=ids[type][index];
                else tattooId=ids[type][index];
                paintRow(type);
                applyPreview();
                notifyChanged();
            });
            LinearLayout.LayoutParams lp=new LayoutParams(0,uiRef.dp(40),1f);
            if(i>0) lp.leftMargin=uiRef.dp(5);
            row.addView(b,lp);
        }
    }

    private void applyPreview(){
        if(selected[0]==0) figure.setKit(kitColors[0],kitColors[1]);
        else if(selected[0]==1) figure.setKit(0xFFF2F2F2,0xFF222222);
        else figure.setKit(0xFF20A060,0xFFFFFFFF);
        figure.setAppearance(bootsId, hairId);
        figure.setTattoos(selected[3]!=0);
    }

    private void notifyChanged(){ if(listener!=null) listener.onAppearanceChanged(kitId,bootsId,hairId,tattooId); }
    public String kitId(){return kitId;}
    public String bootsId(){return bootsId;}
    public String hairId(){return hairId;}
    public String tattooId(){return tattooId;}
}
