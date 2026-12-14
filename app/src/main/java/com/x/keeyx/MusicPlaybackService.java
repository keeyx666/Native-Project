package com.x.keeyx2;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.OpenableColumns;
import android.database.Cursor;
import android.content.ContentResolver;
import java.io.IOException;
import java.util.ArrayList;

/** Pemutar musik Android native: MediaPlayer, playlist SAF, notifikasi dan kontrol latar belakang. */
public final class MusicPlaybackService extends Service {
    public static final String ACTION_QUEUE="com.x.keeyx2.music.QUEUE", ACTION_PLAY="com.x.keeyx2.music.PLAY", ACTION_PAUSE="com.x.keeyx2.music.PAUSE", ACTION_NEXT="com.x.keeyx2.music.NEXT", ACTION_PREV="com.x.keeyx2.music.PREV", ACTION_STOP="com.x.keeyx2.music.STOP";
    public static final String EXTRA_URIS="uris", EXTRA_INDEX="index";
    private static final String CHANNEL="keeyx_music", PREF="keeyx_native_music";
    private final ArrayList<Uri> queue=new ArrayList<>();
    private final ArrayList<String> names=new ArrayList<>();
    private MediaPlayer player;
    private int index=0, volume=80;
    private boolean prepared=false;
    private AudioManager audio;
    private AudioFocusRequest focusRequest;

    @Override public void onCreate(){super.onCreate();audio=(AudioManager)getSystemService(AUDIO_SERVICE);volume=getSharedPreferences(PREF,0).getInt("volume",80);createChannel();}
    @Override public int onStartCommand(Intent in,int flags,int id){if(in==null)return START_NOT_STICKY;String a=in.getAction();
        if(ACTION_QUEUE.equals(a)){ArrayList<String> values=in.getStringArrayListExtra(EXTRA_URIS);queue.clear();names.clear();if(values!=null)for(String s:values){Uri u=Uri.parse(s);queue.add(u);names.add(resolveName(u));}index=Math.max(0,Math.min(in.getIntExtra(EXTRA_INDEX,0),Math.max(0,queue.size()-1)));if(!queue.isEmpty())playCurrent();}
        else if(ACTION_PLAY.equals(a)){if(player==null&&!queue.isEmpty())playCurrent();else if(player!=null&&prepared){requestFocus();player.start();notifyState();}}
        else if(ACTION_PAUSE.equals(a)){if(player!=null&&player.isPlaying()){player.pause();notifyState();}}
        else if(ACTION_NEXT.equals(a))next();else if(ACTION_PREV.equals(a))previous();else if(ACTION_STOP.equals(a)){releasePlayer();stopForeground(true);stopSelf();}
        else if("VOLUME".equals(a)){volume=Math.max(0,Math.min(100,in.getIntExtra("volume",volume)));getSharedPreferences(PREF,0).edit().putInt("volume",volume).apply();if(player!=null)player.setVolume(volume/100f,volume/100f);notifyState();}
        return START_NOT_STICKY;}
    private void playCurrent(){releasePlayer();if(queue.isEmpty())return;requestFocus();player=new MediaPlayer();prepared=false;try{player.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());player.setDataSource(this,queue.get(index));player.setOnPreparedListener(mp->{prepared=true;mp.setVolume(volume/100f,volume/100f);mp.start();notifyState();});player.setOnCompletionListener(mp->next());player.setOnErrorListener((mp,what,extra)->{next();return true;});player.prepareAsync();startForeground(41,buildNotification());}catch(IOException|SecurityException e){releasePlayer();stopForeground(true);}}
    private void next(){if(queue.isEmpty())return;index=(index+1)%queue.size();playCurrent();}
    private void previous(){if(queue.isEmpty())return;index=(index-1+queue.size())%queue.size();playCurrent();}
    public static void command(android.content.Context c,String action){Intent i=new Intent(c,MusicPlaybackService.class).setAction(action);c.startService(i);}
    private void requestFocus(){if(audio==null)return;int result;if(Build.VERSION.SDK_INT>=26){if(focusRequest==null)focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setOnAudioFocusChangeListener(change->{if(player==null)return;if(change==AudioManager.AUDIOFOCUS_LOSS)player.pause();else if(change==AudioManager.AUDIOFOCUS_GAIN&&prepared&&!player.isPlaying())player.start();}).build();result=audio.requestAudioFocus(focusRequest);}else result=audio.requestAudioFocus(change->{if(player==null)return;if(change<=AudioManager.AUDIOFOCUS_LOSS)player.pause();},AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN);}
    private void releasePlayer(){if(player!=null){try{player.setOnCompletionListener(null);player.setOnErrorListener(null);player.stop();}catch(Exception ignored){}try{player.release();}catch(Exception ignored){}player=null;}prepared=false;}
    private void createChannel(){if(Build.VERSION.SDK_INT>=26){NotificationChannel c=new NotificationChannel(CHANNEL,"KeeyX Music",NotificationManager.IMPORTANCE_LOW);c.setDescription("Kontrol pemutar musik KeeyX");((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).createNotificationChannel(c);}}
    private PendingIntent action(String a,int request){Intent i=new Intent(this,MusicPlaybackService.class).setAction(a);return PendingIntent.getService(this,request,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    private Notification buildNotification(){String title=queue.isEmpty()?"KeeyX Music":names.get(index);Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(this);b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText("KeeyX • Pemutar musik native").setOngoing(player!=null&&player.isPlaying()).addAction(android.R.drawable.ic_media_previous,"Sebelumnya",action(ACTION_PREV,1)).addAction(player!=null&&player.isPlaying()?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,player!=null&&player.isPlaying()?"Jeda":"Putar",action(player!=null&&player.isPlaying()?ACTION_PAUSE:ACTION_PLAY,2)).addAction(android.R.drawable.ic_media_next,"Berikutnya",action(ACTION_NEXT,3));Intent open=new Intent(this,MainActivity.class);PendingIntent pi=PendingIntent.getActivity(this,4,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setContentIntent(pi);return b.build();}
    private void notifyState(){((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(41,buildNotification());}
    private String resolveName(Uri uri){String n=uri.getLastPathSegment();try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int col=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(col>=0)n=c.getString(col);}}catch(Exception ignored){}return n==null?"Audio":n;}
    public static void setVolume(android.content.Context c,int v){c.getSharedPreferences(PREF,0).edit().putInt("volume",Math.max(0,Math.min(100,v))).apply();Intent i=new Intent(c,MusicPlaybackService.class).setAction("VOLUME").putExtra("volume",v);c.startService(i);}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onDestroy(){releasePlayer();if(audio!=null){if(Build.VERSION.SDK_INT>=26&&focusRequest!=null)audio.abandonAudioFocusRequest(focusRequest);else audio.abandonAudioFocus(null);}super.onDestroy();}
}
