package com.keey.x;

import android.content.Context;
import android.content.BroadcastReceiver;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.res.AssetManager;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/** Soundtrack otomatis Non-VIP, terpisah dari playlist dan panel musik VIP. */
final class KxBackgroundSoundtrack {
    private static final String PREF="keeyx_background_soundtrack";
    private static final String ASSET_DIR="soundtrack";
    private static final String[] EXT={".m4a", ".mp3", ".ogg", ".wav", ".flac", ".aac"};
    private static final Random RNG=new Random();
    private static final Handler checkpointHandler=new Handler(Looper.getMainLooper());
    private static Context appContext;
    private static final Runnable checkpointPosition= new Runnable(){
        @Override public void run(){
            synchronized(KxBackgroundSoundtrack.class){
                if(!wanted || player==null) return;
                try{
                    if(player.isPlaying() && last>=0 && last<tracks.size() && appContext!=null){
                        appContext.getSharedPreferences(PREF,0).edit()
                            .putString("track_name",tracks.get(last).getName())
                            .putInt("position_ms",Math.max(0,player.getCurrentPosition()))
                            .apply();
                    }
                }catch(Exception ignored){}
                if(wanted && player!=null) checkpointHandler.postDelayed(this,2000);
            }
        }
    };
    private static MediaPlayer player;
    private static AudioManager audio;
    private static AudioFocusRequest focusRequest;
    private static boolean wanted;
    private static final ArrayList<File> tracks=new ArrayList<>();
    private static final ArrayList<Integer> bag=new ArrayList<>();
    private static int last=-1;
    private static Context receiverContext;
    private static BroadcastReceiver noisyReceiver;

    private static final AudioManager.OnAudioFocusChangeListener focusListener=change->{
        synchronized(KxBackgroundSoundtrack.class){
            if(change==AudioManager.AUDIOFOCUS_GAIN){
                if(wanted&&player!=null)try{player.start();}catch(Exception ignored){}
            }else if(change==AudioManager.AUDIOFOCUS_LOSS||change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT){
                if(player!=null)try{player.pause();}catch(Exception ignored){}
            }
        }
    };

    private KxBackgroundSoundtrack() {}

    static synchronized void start(Context context) {
        Context c=context.getApplicationContext();
        appContext=c;
        // VIP memakai playlist/player khusus; jangan jalankan soundtrack otomatis gratis bersamaan.
        if (VipStatus.active(c)) { stop(c); return; }
        if (!c.getSharedPreferences(PREF,0).getBoolean("enabled",true)) return;
        wanted=true;
        registerNoisyReceiver(c);
        if (player!=null) {
            try { if (player.isPlaying()) return; player.start(); return; }
            catch (IllegalStateException ignored) { return; }
        }
        if (tracks.isEmpty()) scan(c);
        if (tracks.isEmpty()) return;
        audio=(AudioManager)c.getSystemService(Context.AUDIO_SERVICE);
        if (!requestFocus()) return;
        android.content.SharedPreferences sp=c.getSharedPreferences(PREF,0);
        String savedName=sp.getString("track_name","");
        int savedPosition=Math.max(0,sp.getInt("position_ms",0));
        int savedIndex=-1;
        if(!savedName.isEmpty()) for(int i=0;i<tracks.size();i++) if(savedName.equals(tracks.get(i).getName())) { savedIndex=i; break; }
        if(savedIndex>=0) playTrack(c,savedIndex,savedPosition); else playNext(c);
    }

    static synchronized void stop(Context context) {
        wanted=false;
        checkpointHandler.removeCallbacks(checkpointPosition);
        // Simpan identitas lagu dan posisi sebelum melepas player agar Non-VIP
        // dapat melanjutkan soundtrack yang sama saat aplikasi dibuka kembali.
        if(player!=null) {
            try {
                android.content.SharedPreferences.Editor edit=context.getApplicationContext().getSharedPreferences(PREF,0).edit();
                int idx=last;
                if(idx>=0 && idx<tracks.size()) edit.putString("track_name",tracks.get(idx).getName());
                edit.putInt("position_ms",Math.max(0,player.getCurrentPosition())).commit();
            } catch(Exception ignored) {}
        }
        unregisterNoisyReceiver();
        releasePlayer();
        abandonFocus();
    }

    static synchronized boolean isEnabled(Context context) {
        return context.getApplicationContext().getSharedPreferences(PREF,0).getBoolean("enabled",true);
    }

    static synchronized void setEnabled(Context context, boolean enabled) {
        context.getApplicationContext().getSharedPreferences(PREF,0).edit().putBoolean("enabled",enabled).apply();
        if (!enabled) stop(context); else start(context);
    }

    /** Salin aset bawaan satu kali ke direktori privat aplikasi agar MediaPlayer dapat memutarnya. */
    private static void installBundledTracks(Context c, File dir) {
        InputStream in=null;
        FileOutputStream out=null;
        try {
            if (!dir.exists() && !dir.mkdirs()) return;
            AssetManager assets=c.getAssets();
            String[] names=assets.list(ASSET_DIR);
            if(names==null) return;
            byte[] buffer=new byte[32*1024];
            for(String name:names){
                if(!supported(name)) continue;
                File target=new File(dir,name);
                if(target.exists() && target.length()>0) continue;
                try {
                    in=assets.open(ASSET_DIR+"/"+name);
                    out=new FileOutputStream(target,false);
                    int count;
                    while((count=in.read(buffer))!=-1) out.write(buffer,0,count);
                    out.getFD().sync();
                } catch(Exception ignored) {
                    if(target.exists()) target.delete();
                } finally {
                    try{if(in!=null)in.close();}catch(Exception ignored){}
                    try{if(out!=null)out.close();}catch(Exception ignored){}
                    in=null;out=null;
                }
            }
        } catch(Exception ignored) {
        } finally {
            try{if(in!=null)in.close();}catch(Exception ignored){}
            try{if(out!=null)out.close();}catch(Exception ignored){}
        }
    }

    private static void scan(Context c) {
        tracks.clear(); bag.clear(); last=-1;
        File dir=c.getExternalFilesDir(ASSET_DIR);
        if (dir==null) dir=new File(c.getFilesDir(),ASSET_DIR);
        installBundledTracks(c,dir);
        if(!dir.exists()) return;
        File[] files=dir.listFiles();
        if(files==null) return;
        for(File f:files) if(f.isFile() && f.length()>0 && supported(f.getName())) tracks.add(f);
        Collections.sort(tracks,(a,b)->a.getName().compareToIgnoreCase(b.getName()));
    }

    private static boolean supported(String name) {
        String n=name.toLowerCase(java.util.Locale.ROOT);
        for(String e:EXT) if(n.endsWith(e)) return true;
        return false;
    }

    private static void refillBag() {
        bag.clear();
        for(int i=0;i<tracks.size();i++) bag.add(i);
        Collections.shuffle(bag,RNG);
        if(bag.size()>1 && bag.get(bag.size()-1)==last) Collections.swap(bag,0,bag.size()-1);
    }

    private static synchronized void playNext(Context c) {
        if(!wanted || tracks.isEmpty()) return;
        if(bag.isEmpty()) refillBag();
        int idx=bag.remove(bag.size()-1);
        playTrack(c,idx,0);
    }

    private static synchronized void playTrack(Context c,int idx,int resumePositionMs) {
        if(!wanted || idx<0 || idx>=tracks.size()) return;
        last=idx;
        releasePlayer();
        try {
            MediaPlayer p=new MediaPlayer();
            player=p;
            p.setAudioAttributes(new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            p.setDataSource(tracks.get(idx).getAbsolutePath());
            p.setOnPreparedListener(mp->{ synchronized(KxBackgroundSoundtrack.class){
                if(!wanted || player!=mp){try{mp.release();}catch(Exception ignored){};return;}
                try {
                    int duration=mp.getDuration();
                    if(resumePositionMs>0 && duration>0) mp.seekTo(Math.min(resumePositionMs,Math.max(0,duration-1000)));
                    c.getSharedPreferences(PREF,0).edit().putString("track_name",tracks.get(idx).getName())
                        .putInt("position_ms",Math.max(0,resumePositionMs)).apply();
                    mp.start();
                    checkpointHandler.removeCallbacks(checkpointPosition);
                    checkpointHandler.postDelayed(checkpointPosition,2000);
                } catch(Exception failure) { releasePlayer(); if(wanted) playNext(c); }
            }});
            p.setOnCompletionListener(mp->{ synchronized(KxBackgroundSoundtrack.class){
                if(player==mp){
                    c.getSharedPreferences(PREF,0).edit().remove("track_name").putInt("position_ms",0).apply();
                    checkpointHandler.removeCallbacks(checkpointPosition);
                    releasePlayer(); if(wanted) playNext(c);
                }
            }});
            p.setOnErrorListener((mp,what,extra)->{ synchronized(KxBackgroundSoundtrack.class){
                if(player==mp){checkpointHandler.removeCallbacks(checkpointPosition); releasePlayer(); if(wanted) playNext(c);}
            } return true; });
            p.prepareAsync();
        } catch(Exception e) {
            releasePlayer();
            if(!bag.isEmpty() && wanted) playNext(c);
        }
    }

    /** Jangan alihkan soundtrack gratis ke speaker saat headset/Bluetooth audio terlepas. */
    private static void registerNoisyReceiver(Context context){
        if(noisyReceiver!=null)return;
        receiverContext=context.getApplicationContext();
        noisyReceiver=new BroadcastReceiver(){
            @Override public void onReceive(Context c,Intent intent){
                if(!AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()))return;
                synchronized(KxBackgroundSoundtrack.class){
                    wanted=false;
                    unregisterNoisyReceiver();
                    releasePlayer();
                    abandonFocus();
                }
            }
        };
        try{
            IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
            if(Build.VERSION.SDK_INT>=33)receiverContext.registerReceiver(noisyReceiver,filter,Context.RECEIVER_NOT_EXPORTED);
            else receiverContext.registerReceiver(noisyReceiver,filter);
        }catch(RuntimeException e){
            noisyReceiver=null;
            receiverContext=null;
        }
    }
    private static void unregisterNoisyReceiver(){
        if(noisyReceiver==null)return;
        try{receiverContext.unregisterReceiver(noisyReceiver);}catch(IllegalArgumentException ignored){}
        noisyReceiver=null;
        receiverContext=null;
    }

    private static boolean requestFocus() {
        if(audio==null) return false;
        try {
            if(Build.VERSION.SDK_INT>=26){
                focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                    .setOnAudioFocusChangeListener(focusListener).build();
                return audio.requestAudioFocus(focusRequest)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
            }
            return audio.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN)==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        } catch(Exception e){ return false; }
    }

    private static void abandonFocus() {
        if(audio==null) return;
        try { if(Build.VERSION.SDK_INT>=26 && focusRequest!=null) audio.abandonAudioFocusRequest(focusRequest); else audio.abandonAudioFocus(focusListener); } catch(Exception ignored){}
        focusRequest=null;
    }

    private static void releasePlayer() {
        MediaPlayer p=player; player=null;
        if(p!=null){ try{p.setOnPreparedListener(null);p.setOnCompletionListener(null);p.setOnErrorListener(null);p.stop();}catch(Exception ignored){} try{p.release();}catch(Exception ignored){} }
    }
}
