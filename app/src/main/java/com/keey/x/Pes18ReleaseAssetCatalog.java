package com.keey.x;
import android.content.Context;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Categorized verified-download index for PES2018 source assets; none are runtime-ready by default. */
public final class Pes18ReleaseAssetCatalog {
    public enum Category {
        STADIUM_AND_PITCH, SCOREBOARD, MASTER_LEAGUE_PRESENTATION,
        GAMEPLAY_PATCH_SOURCE, PLAYERS_BODY_FACE_AND_KIT, FACE_ANIMATION,
        AUDIO_AND_COMMENTARY, LANGUAGE, CORE_GAME_DATA, SUPPORT
    }
    public static final class Item {
        public final String assetName;
        public final Category category;
        public final boolean runtimeReady;
        private Item(String name, Category group) { assetName=name; category=group; runtimeReady=false; }
    }
    private static final List<Item> ITEMS=build();
    private Pes18ReleaseAssetCatalog() { }
    private static void add(List<Item> out, Category group, String... names) {
        for (String name:names) out.add(new Item(name,group));
    }
    private static List<Item> build() {
        List<Item> out=new ArrayList<>();
        add(out,Category.STADIUM_AND_PITCH,"dt10_x36.cpk","dt30_x36.cpk","GRAFICOS.cpk","GRAMADOS.zip","PATCH.TURF_PITCH_RUMPUT.zip");
        add(out,Category.SCOREBOARD,"SCOREBOARD.PES2018.PORT.zip");
        add(out,Category.MASTER_LEAGUE_PRESENTATION,"ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip","COACH-MANAGER.MASTERLEAGUE.zip");
        add(out,Category.GAMEPLAY_PATCH_SOURCE,"MINI.PATCH.PES18.V1.zip","pes18_elitevippatch_upd2627_callname.1.zip");
        add(out,Category.PLAYERS_BODY_FACE_AND_KIT,"dt32_x36.cpk","dt33_x36.cpk","dt34_x36.cpk","dt35_x36.cpk","dt36_x36.cpk");
        add(out,Category.FACE_ANIMATION,"dt13_x36.cpk","pes18-x360-face-animation-source-v1.zip");
        add(out,Category.AUDIO_AND_COMMENTARY,"KeeyX-NonVIP-Soundtrack-Pack.zip","dt40_all.cpk","dt41_bra_all.cpk","dt41_eng_all.cpk","dt42_x36.cpk","dt43_bra_x36.cpk","dt43_eng_x36.cpk");
        add(out,Category.LANGUAGE,"bahasa_indo.zip","dt20_bra_x36.cpk","dt20_use_x36.cpk");
        add(out,Category.CORE_GAME_DATA,"dt00_x36.cpk","dt10_x36.cpk","dt11_x36.cpk","dt12_x36.cpk","dt15_x36.cpk","dt16_x36.cpk","dt17_x36.cpk","dt18_x36.cpk","dt19_x36.cpk","dt44_all.cpk","dt70_x36.cpk","dt90_x36.cpk");
        add(out,Category.SUPPORT,"nxeart","su2008d200_00000000");
        return Collections.unmodifiableList(out);
    }
    public static List<Item> all(){return ITEMS;}
    public static List<Item> inCategory(Category category){
        if(category==null)return Collections.emptyList();
        List<Item> result=new ArrayList<>();
        for(Item item:ITEMS)if(item.category==category)result.add(item);
        return Collections.unmodifiableList(result);
    }
    public static Item find(String name){
        if(name==null)return null;
        for(Item item:ITEMS)if(item.assetName.equals(name))return item;
        return null;
    }
    public static ReleaseAssetManager.Asset releaseAsset(Item item){
        return item==null?null:ReleaseAssetManager.findByName(item.assetName);
    }
    public static void download(Context context,Item item,ReleaseAssetManager.Listener listener){
        ReleaseAssetManager.Asset asset=releaseAsset(item);
        if(asset==null){if(listener!=null)listener.onError(null,"Aset PES2018 tidak terdaftar.");return;}
        ReleaseAssetManager.download(context,asset,listener);
    }
}
