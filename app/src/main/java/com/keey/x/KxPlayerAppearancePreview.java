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

    public KxPlayerAppearancePreview(Context context, KxUi ui, String playerId, String playerName, int number,
                                     boolean goalkeeper, String cardId, int heightCm, int weightKg, int[] colors, Listener callback) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        setBackground(ui.rect(ui.PANEL, 16, ui.LINE));
        listener=callback;
        kitColors=(colors==null||colors.length<2)?new int[]{ui.ACCENT,Color.WHITE}:colors.clone();

        TextView heading=ui.text("PREVIEW PENAMPILAN",12,ui.MUTED,true);
        addView(heading,ui.margins(0,0,0,8));
        figure=new KxPlayerFigure(context);
        figure.setPlayer(playerName,number,goalkeeper);
        figure.setKit(kitColors[0],kitColors[1]);
        figure.setCard(cardId);
        figure.setTattoos(false);
        figure.setBackground(ui.rect(ui.PANEL2,14,ui.LINE));
        addView(figure,new LayoutParams(-1,ui.dp(260)));
        android.widget.Button open3d=ui.button("Buka Preview GLB 360°",false);
        open3d.setOnClickListener(v->{
            // These are preview references only; they are not identity-matched player models.
            String asset=goalkeeper?"players/kevin.glb":"players/hernan_crespo.glb";
            Intent intent=new Intent(getContext(),KxGlbViewerActivity.class);
            intent.putExtra("asset",asset);
            intent.putExtra("player_id",playerId==null?"unknown":playerId);
            intent.putExtra("player_name",playerName==null?"Pemain":playerName);
            intent.putExtra("model_status", "MODEL REFERENSI · BELUM COCOK IDENTITAS");
            intent.putExtra("height_cm", Math.max(140, Math.min(220, heightCm)));
            intent.putExtra("weight_kg", Math.max(40, Math.min(150, weightKg)));
            getContext().startActivity(intent);
        });
        addView(open3d,ui.margins(0,8,0,8));

        TextView hint=ui.text("Geser model untuk melihat sisi depan dan belakang.",11,ui.MUTED,false);
        addView(hint,ui.margins(0,6,0,10));
        android.widget.Button rotate=ui.button("Putar 180°",false);
        rotate.setOnClickListener(v->figure.flip());
        addView(rotate,ui.margins(0,0,0,12));

        options=ui.vbox();
        addGroup(ui,"SERAGAM",new String[]{"Kandang","Tandang","Kiper"},0);
        addGroup(ui,"SEPATU",new String[]{"Hitam klasik","Putih","Merah"},1);
        addGroup(ui,"RAMBUT",new String[]{"Default","Pendek","Keriting"},2);
        addGroup(ui,"TATO",new String[]{"Tanpa tato","Pola 1","Pola 2"},3);
        addView(options,new LayoutParams(-1,-2));
    }

    private void addGroup(KxUi ui,String title,String[] labels,int type){
        LinearLayout group=ui.section(title,null);
        LinearLayout row=ui.hbox();
        for(int i=0;i<labels.length;i++){
            final int index=i;
            android.widget.Button b=ui.button(labels[i],false);
            b.setOnClickListener(v->{
                switch(type){
                    case 0:
                        kitId=new String[]{"home_red","away_white","goalkeeper"}[index];
                        if(index==0) figure.setKit(kitColors[0],kitColors[1]);
                        else if(index==1) figure.setKit(0xFFF2F2F2,0xFF222222);
                        else figure.setKit(0xFF20A060,0xFFFFFFFF);
                        break;
                    case 1: bootsId=new String[]{"classic_black","white","red"}[index]; break;
                    case 2: hairId=new String[]{"default","short","curly"}[index]; break;
                    case 3:
                        tattooId=new String[]{"none","pattern_01","pattern_02"}[index];
                        figure.setTattoos(index!=0);
                        break;
                }
                notifyChanged();
            });
            row.addView(b,new LayoutParams(0,ui.dp(40),1f));
        }
        group.addView(row);
        options.addView(group,ui.margins(0,0,0,8));
    }

    private void notifyChanged(){ if(listener!=null) listener.onAppearanceChanged(kitId,bootsId,hairId,tattooId); }
    public String kitId(){return kitId;}
    public String bootsId(){return bootsId;}
    public String hairId(){return hairId;}
    public String tattooId(){return tattooId;}
}
