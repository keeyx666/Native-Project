package com.keey.x;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.BroadcastReceiver;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioDeviceCallback;
import android.media.AudioDeviceInfo;
import android.os.Handler;
import android.os.Looper;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.MediaMetadata;
import android.media.session.MediaSession;
import android.media.session.PlaybackState;
import android.net.Uri;
import android.os.Build;
import android.os.IBinder;
import android.provider.OpenableColumns;
import android.database.Cursor;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArraySet;
import org.json.JSONArray;
import org.json.JSONException;

/** Pemutar musik Android native: MediaPlayer, playlist SAF, notifikasi dan kontrol latar belakang. */
public final class MusicPlaybackService extends Service {
    public static final String ACTION_QUEUE="com.keey.x.music.QUEUE", ACTION_PLAY="com.keey.x.music.PLAY", ACTION_PAUSE="com.keey.x.music.PAUSE", ACTION_NEXT="com.keey.x.music.NEXT", ACTION_PREV="com.keey.x.music.PREV", ACTION_STOP="com.keey.x.music.STOP", ACTION_EQ="com.keey.x.music.EQUALIZER";
    private static final String ACTION_ADD_ONLINE="com.keey.x.music.ADD_ONLINE", EXTRA_ONLINE_URI="online_uri", EXTRA_PLAY_NOW="play_now";
    private static volatile boolean RUNNING;
    private static volatile MusicPlaybackService INSTANCE;
    private static final CopyOnWriteArraySet<Runnable> PLAYBACK_STATE_LISTENERS = new CopyOnWriteArraySet<>();

    static void addPlaybackStateListener(Runnable listener) {
        if (listener != null) PLAYBACK_STATE_LISTENERS.add(listener);
    }

    static void removePlaybackStateListener(Runnable listener) {
        if (listener != null) PLAYBACK_STATE_LISTENERS.remove(listener);
    }

    private static void dispatchPlaybackStateChanged() {
        Handler main = new Handler(Looper.getMainLooper());
        for (Runnable listener : PLAYBACK_STATE_LISTENERS) main.post(listener);
    }

    /** Posisi putar saat ini (ms) atau -1 bila tak tersedia. */
    public static int positionMs(){MusicPlaybackService s=INSTANCE;if(s==null)return -1;try{if(s.player!=null&&s.prepared){int actual=s.pendingSeekPositionMs>=0?s.pendingSeekPositionMs:s.player.getCurrentPosition();return MusicOverlayProgressPolicy.displayedPositionMs(actual,-1);}}catch(Exception ignored){}return -1;}
    public static boolean isRunning(){return RUNNING;}
    /** Posisi lagu 0..1000 untuk panel piringan di luar aplikasi. */
    static int progressPermille(){return MusicOverlayProgressPolicy.toPermille(positionMs(),durationMs());}
    public static boolean isPlaying(){MusicPlaybackService s=INSTANCE;boolean playing=false;if(s!=null){try{playing=s.player!=null&&s.prepared&&s.player.isPlaying();}catch(Exception ignored){playing=false;}}KxMusicAnimationClock.setPlaying(playing);return playing;}

    /** Current routed MediaPlayer output, or null when no reliable route is available. */
    static AudioDeviceInfo routedOutputDevice() {
        MusicPlaybackService service = INSTANCE;
        if (service == null || Build.VERSION.SDK_INT < 28) return null;
        return service.readRoutedOutputDevice();
    }

    private AudioDeviceInfo readRoutedOutputDevice() {
        if (destroyed || player == null || !prepared || Build.VERSION.SDK_INT < 28) return null;
        try { return player.getRoutedDevice(); }
        catch (RuntimeException unavailable) { return null; }
    }

    /** Called only from the opt-in Android media-session observer. */
    static void onExternalMediaPlaybackChanged(boolean active) {
        MusicPlaybackService service = INSTANCE;
        if (service == null) return;
        service.stateHandler.post(() -> service.handleExternalMediaPlaybackChanged(active));
    }

    /** A disconnected observer is not proof that external playback has stopped. */
    static void onExternalMediaObserverUnavailable() {
        MusicPlaybackService service = INSTANCE;
        if (service == null) return;
        service.stateHandler.post(() -> {
            if (service.destroyed) return;
            service.externalMediaActive = false;
            service.externalResumeAttempts = 0;
            service.stateHandler.removeCallbacks(service.externalResumeRetry);
            // Do not request focus while observer state is unavailable. Android's
            // AUDIOFOCUS_GAIN callback remains the safe fallback.
        });
    }

    private void handleExternalMediaPlaybackChanged(boolean active) {
        if (destroyed) return;
        externalMediaActive = active;
        if (active) {
            stateHandler.removeCallbacks(externalResumeRetry);
            externalResumeAttempts = 0;
            if (playbackRequested) {
                resumeOnFocusGain = true;
                hasAudioFocus = false;
                focusRequestPending = false;
                stateHandler.removeCallbacks(completionNext);
                completionPending = false;
                if (player != null && prepared) {
                    try { if (player.isPlaying()) player.pause(); }
                    catch (IllegalStateException ignored) { }
                }
                persistPlaybackState();
                notifyState();
            }
        } else if (playbackRequested && resumeOnFocusGain
                && ExternalMediaSessionListener.isAccessEnabled(this)) {
            externalResumeAttempts = 0;
            stateHandler.removeCallbacks(externalResumeRetry);
            stateHandler.postDelayed(externalResumeRetry, 250L);
        }
    }
    /** Durasi lagu sekarang (ms), -1 bila belum siap. */
    public static int durationMs(){MusicPlaybackService s=INSTANCE;if(s==null)return -1;try{if(s.player!=null&&s.prepared)return s.player.getDuration();}catch(Exception ignored){}return -1;}
    /** Lompat ke posisi (ms) pada lagu sekarang (bilah waktu di overlay musik). */
    public static void seekTo(int ms){
        MusicPlaybackService s=INSTANCE;
        if(s==null)return;
        try{
            if(s.player!=null&&s.prepared){
                int target=MusicOverlayProgressPolicy.clampSeekPositionMs(ms,s.player.getDuration());
                s.requestSeek(s.player,target);
                s.persistPlaybackState();
                dispatchPlaybackStateChanged();
                KxMusicBubble.update(s);
            }
        }catch(Exception ignored){
            if(s!=null){s.clearPendingSeek();s.persistPlaybackState();s.dispatchPlaybackStateChanged();}
        }
    }
    public static final String EXTRA_URIS="uris", EXTRA_INDEX="index", EXTRA_MODE="mode", EXTRA_NAMES="names";
    /** Timer tidur: jeda musik otomatis setelah N menit (0 = matikan timer). */
    public static final String ACTION_SLEEP="com.keey.x.music.SLEEP", ACTION_SLEEP_EXPIRED="com.keey.x.music.SLEEP_EXPIRED", EXTRA_MINUTES="minutes";
    /** Lompat ke lagu ke-N di antrean yang sudah ada (tanpa mengirim & membaca ulang seluruh antrean). */
    public static final String ACTION_JUMP="com.keey.x.music.JUMP";
    private final Runnable sleepStop=new Runnable(){@Override public void run(){expireSleepTimer();}};
    private int sleepFadeStep=0;
    private boolean sleepFadeActive=false;
    private final Runnable sleepFadeTick=new Runnable(){
        @Override public void run(){
            if(destroyed||!sleepFadeActive)return;
            sleepFadeStep++;
            float factor=Math.max(0f,1f-(sleepFadeStep/6f));
            if(player!=null&&prepared){
                try{
                    float left=AudioVolumePolicy.left(100,audioDucked);
                    float right=AudioVolumePolicy.right(100,audioDucked);
                    player.setVolume(left*factor,right*factor);
                }catch(IllegalStateException ignored){}
            }
            if(sleepFadeStep>=6){
                sleepFadeActive=false;
                if(player!=null&&prepared){
                    try{
                        if(player.isPlaying())player.pause();
                        player.setVolume(AudioVolumePolicy.left(100,audioDucked),
                                AudioVolumePolicy.right(100,audioDucked));
                    }catch(IllegalStateException ignored){}
                }
                playbackRequested=false;resumeOnFocusGain=false;
                abandonFocus();persistPlaybackState();notifyState();
            }else stateHandler.postDelayed(this,500L);
        }
    };
    private void cancelSleepFade(){
        stateHandler.removeCallbacks(sleepFadeTick);
        sleepFadeActive=false;sleepFadeStep=0;
        if(player!=null&&prepared)applyPlayerVolume();
    }
    private void expireSleepTimer(){
        getSharedPreferences(PREF,0).edit().remove("sleep_at").apply();
        SleepTimerReceiver.cancel(this);
        if(destroyed)return;
        stateHandler.removeCallbacks(sleepFadeTick);
        sleepFadeActive=false;sleepFadeStep=0;
        boolean playing=false;
        try{playing=player!=null&&prepared&&player.isPlaying();}catch(IllegalStateException ignored){}
        if(!playing){
            playbackRequested=false;resumeOnFocusGain=false;
            abandonFocus();persistPlaybackState();notifyState();return;
        }
        // Fade only this MediaPlayer instance; never change global STREAM_MUSIC volume.
        sleepFadeActive=true;
        stateHandler.postDelayed(sleepFadeTick,500L);
    }
    public static final int MODE_NORMAL=0, MODE_SHUFFLE=1, MODE_REPEAT=2;
    private static final String CHANNEL="keeyx_music_hidden", PREF="keeyx_native_music";
    private static final String SOURCE_LOCAL="local", SOURCE_ONLINE="online";
    private static final String KEY_SOURCE="queue_source", KEY_LOCAL_URIS="local_queue_json", KEY_LOCAL_NAMES="local_queue_names", KEY_ONLINE_URIS="online_queue_json", KEY_ONLINE_NAMES="online_queue_names";
    private String queueSource=SOURCE_LOCAL;
    private final ArrayList<Uri> queue=new ArrayList<>();
    private final ArrayList<String> names=new ArrayList<>();
    // Shuffle bag: each track is selected once per cycle before the bag is refilled.
    private final ArrayList<Integer> shuffleBag=new ArrayList<>();
    // Riwayat lagu yang benar-benar diputar pada sesi shuffle; disimpan sebagai URI agar aman saat indeks berubah.
    private final ArrayList<String> shuffleHistory=new ArrayList<>();
    private MediaPlayer player;
    private MusicEqualizer musicEqualizer;
    private int index=0, playMode=MODE_NORMAL;
    private boolean prepared=false;
    private AudioManager audio;
    private MediaSession mediaSession;
    private AudioFocusRequest focusRequest;
    private final AudioManager.OnAudioFocusChangeListener focusListener=this::onAudioFocusChange;
    private AudioDeviceCallback outputDeviceCallback;
    private BroadcastReceiver noisyReceiver;
    private boolean resumeOnFocusGain=false;
    private boolean playbackRequested=false;
    private boolean hasAudioFocus=false;
    // Prevent duplicate requests while Android is still processing delayed focus gain.
    private boolean focusRequestPending=false;
    private boolean audioDucked=false;
    // Blocks late callbacks from reviving a service during teardown.
    private volatile boolean destroyed=false;
    private int consecutiveTrackFailures=0;
    private int restorePositionMs=0;
    // Keep a requested seek visible until MediaPlayer confirms the asynchronous operation.
    private volatile int pendingSeekPositionMs=-1;
    private volatile boolean externalMediaActive=false;
    private int externalResumeAttempts=0;
    private final Runnable externalResumeRetry = new Runnable() {
        @Override public void run() {
            if (destroyed || externalMediaActive || !playbackRequested || !resumeOnFocusGain
                    || !ExternalMediaSessionListener.isAccessEnabled(MusicPlaybackService.this)) {
                externalResumeAttempts=0;
                return;
            }
            // A delayed request is already registered. Wait for Android's gain callback.
            if (focusRequestPending) return;
            if (player == null || !prepared) {
                if (++externalResumeAttempts <= 20) stateHandler.postDelayed(this, 500L);
                else externalResumeAttempts=0;
                return;
            }
            if (requestFocus()) {
                if (hasAudioFocus) {
                    resumeOnFocusGain=false;
                    externalResumeAttempts=0;
                    startIfReady();
                }
                return;
            }
            if (focusRequestPending) return;
            if (++externalResumeAttempts <= 20) stateHandler.postDelayed(this, 500L);
            else externalResumeAttempts=0;
        }
    };
    private final Handler stateHandler=new Handler(Looper.getMainLooper());
    private final Runnable pendingSeekTimeout = () -> {
        if (destroyed || pendingSeekPositionMs < 0) return;
        // Never leave the overlay stuck on a requested value if MediaPlayer omits its callback.
        pendingSeekPositionMs = -1;
        persistPlaybackState();
        notifyState();
    };
    private final Runnable checkpointRunnable=new Runnable(){@Override public void run(){if(destroyed)return;persistPlaybackState();if(!destroyed&&player!=null&&prepared&&player.isPlaying())stateHandler.postDelayed(this,5000);}};
    private final Runnable vipExpiryCheck=new Runnable(){
        @Override public void run(){
            if(destroyed)return;
            if(!VipStatus.active(MusicPlaybackService.this)){
                playbackRequested=false;resumeOnFocusGain=false;
                stateHandler.removeCallbacks(completionNext);
                stateHandler.removeCallbacks(sleepStop);
                stateHandler.removeCallbacks(sleepFadeTick);sleepFadeActive=false;
                getSharedPreferences(PREF,0).edit().remove("sleep_at").apply();
                SleepTimerReceiver.cancel(MusicPlaybackService.this);
                abandonFocus();releasePlayer();persistPlaybackState();
                stopForeground(true);
                KxMusicBubble.update(MusicPlaybackService.this);
                stopSelf();
                return;
            }
            stateHandler.postDelayed(this,15000L);
        }
    };
    // Jeda singkat antar lagu saat auto-advance; perintah manual membatalkan jeda ini.
    private static final long TRACK_GAP_MS = 2000L;
    private boolean completionPending=false;
    private final Runnable completionNext = new Runnable() {
        @Override public void run() {
            completionPending=false;
            if (destroyed || !playbackRequested || queue.isEmpty()) return;
            next();
        }
    };

    @Override public void onCreate(){
        super.onCreate();
        // Android 8+ starts a strict deadline after startForegroundService().
        // Enter foreground immediately, before MediaSession/playlist/URI restoration work.
        RUNNING=true;INSTANCE=this;
        createChannel();
        try{
            startForeground(41, buildBootstrapNotification());
        }catch(RuntimeException startFailure){
            android.util.Log.e("KeeyXMusic", "Unable to enter foreground immediately", startFailure);
            stopSelf();
            return;
        }
        KxMusicBubble.update(this);audio=(AudioManager)getSystemService(AUDIO_SERVICE);
        registerAudioBecomingNoisyReceiver();
        // MediaSession dan seluruh pemutaran musik hanya tersedia untuk VIP.
        // Akun Free dihentikan oleh gerbang service sebelum player dapat dibuat.
        if(VipStatus.active(this)){
            mediaSession=new MediaSession(this,"KeeyXMusic");
            mediaSession.setCallback(new MediaSession.Callback(){
                @Override public void onPlay(){command(MusicPlaybackService.this,ACTION_PLAY);}
                @Override public void onPause(){command(MusicPlaybackService.this,ACTION_PAUSE);}
                @Override public void onSkipToNext(){command(MusicPlaybackService.this,ACTION_NEXT);}
                @Override public void onSkipToPrevious(){command(MusicPlaybackService.this,ACTION_PREV);}
                @Override public void onStop(){command(MusicPlaybackService.this,ACTION_STOP);}
            });
            mediaSession.setActive(true);
            MusicNow.listener=()->{if(!destroyed&&player!=null&&!queue.isEmpty())notifyState();};
        }
        stateHandler.postDelayed(vipExpiryCheck,15000L);
        playMode=getSharedPreferences(PREF,0).getInt("play_mode",MODE_NORMAL);if(playMode<MODE_NORMAL||playMode>MODE_REPEAT)playMode=MODE_NORMAL;restorePlaybackState();
        restoreSleepTimer();
        // Restore playlist and position as paused: never start audio unexpectedly after process death.
        // Biarkan Android memilih rute media (speaker/kabel/Bluetooth). Saat perangkat
        // output berubah, sinkronkan ulang level volume tanpa memaksa speakerphone.
        if(Build.VERSION.SDK_INT>=23&&audio!=null){
            outputDeviceCallback=new AudioDeviceCallback(){
                @Override public void onAudioDevicesAdded(AudioDeviceInfo[] added){refreshOutputAfterRouteChange();}
                @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] removed){refreshOutputAfterRouteChange();}
            };
            audio.registerAudioDeviceCallback(outputDeviceCallback,new Handler(Looper.getMainLooper()));
        }
    }
    /** Pulihkan timer dari waktu akhir absolut agar tidak hilang saat Android membuat ulang service. */
    private void restoreSleepTimer(){
        android.content.SharedPreferences sp=getSharedPreferences(PREF,0);
        long endAt=sp.getLong("sleep_at",0L);
        if(endAt<=0L){stateHandler.removeCallbacks(sleepStop);return;}
        stateHandler.removeCallbacks(sleepStop);
        long remaining=Math.max(0L,endAt-System.currentTimeMillis());
        stateHandler.postDelayed(sleepStop,remaining);
        SleepTimerReceiver.schedule(this,endAt);
    }
    /** Jeda otomatis saat headset/Bluetooth audio terlepas agar suara tidak tiba-tiba keluar speaker. */
    private void registerAudioBecomingNoisyReceiver(){
        if(noisyReceiver!=null)return;
        noisyReceiver=new BroadcastReceiver(){
            @Override public void onReceive(android.content.Context context,Intent intent){
                if(destroyed||!AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction()))return;
                playbackRequested=false;
                resumeOnFocusGain=false;
                stateHandler.removeCallbacks(completionNext);
                if(player!=null&&prepared){
                    try{if(player.isPlaying())player.pause();}catch(IllegalStateException ignored){}
                }
                abandonFocus();
                persistPlaybackState();
                notifyState();
            }
        };
        IntentFilter filter=new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        try{
            if(Build.VERSION.SDK_INT>=33)registerReceiver(noisyReceiver,filter,android.content.Context.RECEIVER_NOT_EXPORTED);
            else registerReceiver(noisyReceiver,filter);
        }catch(RuntimeException registrationFailure){
            android.util.Log.w("KeeyXMusic","Unable to register audio route safety receiver",registrationFailure);
            noisyReceiver=null;
        }
    }
    private void unregisterAudioBecomingNoisyReceiver(){
        if(noisyReceiver==null)return;
        try{unregisterReceiver(noisyReceiver);}catch(IllegalArgumentException ignored){}
        noisyReceiver=null;
    }
    private void applyEqualizerOutputRoute(MediaPlayer target, AudioDeviceInfo route) {
        if (destroyed || target == null || target != player || musicEqualizer == null) return;
        boolean bluetoothSpeaker = KxAudioOut.isBluetoothSpeakerOutput(this, route);
        musicEqualizer.setBluetoothSpeakerOutput(this, bluetoothSpeaker);
    }

    private void refreshOutputAfterRouteChange(){
        if(destroyed||player==null||!prepared)return;
        try{
            AudioDeviceInfo route = Build.VERSION.SDK_INT >= 28 && player.isPlaying()
                    ? player.getRoutedDevice() : null;
            applyEqualizerOutputRoute(player, route);
            applyPlayerVolume();
            notifyState();
        }catch(IllegalStateException ignored){}
    }
    @Override public int onStartCommand(Intent in,int flags,int id){
        if(destroyed)return START_NOT_STICKY;
        String requestedAction=in==null?null:in.getAction();
        // Free tetap boleh memakai pemutar dasar di dalam aplikasi (Basic: maksimal 2 lagu).
        // Hak background/media-session eksternal tetap VIP; ACTION_STOP selalu diizinkan.
        if(!VipStatus.active(this) && !ACTION_STOP.equals(requestedAction)){
            boolean foregroundPlayback = "com.keey.x.music.QUEUE".equals(requestedAction)
                    || ACTION_PLAY.equals(requestedAction)
                    || ACTION_PAUSE.equals(requestedAction)
                    || ACTION_NEXT.equals(requestedAction)
                    || ACTION_PREV.equals(requestedAction)
                    || ACTION_JUMP.equals(requestedAction)
                    || "MUTE".equals(requestedAction)
                    || "VOLUME".equals(requestedAction)
                    || ACTION_EQ.equals(requestedAction)
                    || ACTION_SLEEP.equals(requestedAction)
                    || ACTION_SLEEP_EXPIRED.equals(requestedAction);
            if(!foregroundPlayback){
                cancelSleepFade();playbackRequested=false;resumeOnFocusGain=false;abandonFocus();releasePlayer();
                stateHandler.removeCallbacks(sleepStop);
                getSharedPreferences(PREF,0).edit().remove("sleep_at").apply();
                SleepTimerReceiver.cancel(this);
                persistPlaybackState();
                if(mediaSession!=null){try{mediaSession.setActive(false);mediaSession.release();}catch(RuntimeException ignored){}mediaSession=null;}
                MusicNow.listener=null;
                stopForeground(true);
                try{((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(41);}catch(RuntimeException ignored){}
                stopSelf();return START_NOT_STICKY;
            }
        }
        if(in==null){
            // Android recreated the service after process pressure. Restore the saved queue
            // in a paused state; never resume audio without an explicit user Play action.
            playbackRequested=false;resumeOnFocusGain=false;
            if(!queue.isEmpty()){
                goForeground();
                if(player==null)playCurrent();
            }
            return START_NOT_STICKY;
        }
        String a=in.getAction();
        if(ACTION_SLEEP.equals(a)){
            cancelSleepFade();
            int minutes=Math.max(0,Math.min(600,in.getIntExtra(EXTRA_MINUTES,0)));
            stateHandler.removeCallbacks(sleepStop);
            if(minutes>0){
                long endAt=System.currentTimeMillis()+minutes*60000L;
                getSharedPreferences(PREF,0).edit().putLong("sleep_at",endAt).apply();
                stateHandler.postDelayed(sleepStop,minutes*60000L);
                SleepTimerReceiver.schedule(this,endAt);
            }else{
                getSharedPreferences(PREF,0).edit().remove("sleep_at").apply();
                SleepTimerReceiver.cancel(this);
            }
            return START_NOT_STICKY;
        }
        if(ACTION_SLEEP_EXPIRED.equals(a)){
            stateHandler.removeCallbacks(sleepStop);
            expireSleepTimer();
            return START_NOT_STICKY;
        }
        if(ACTION_JUMP.equals(a)){cancelSleepFade();int n=in.getIntExtra(EXTRA_INDEX,-1);if(n>=0&&n<queue.size()){goForeground();index=n;consecutiveTrackFailures=0;playbackRequested=true;restorePositionMs=0;persistPlaybackState();playCurrent();}else{goForeground();if(queue.isEmpty()){stopForeground(true);stopSelf();}}}
        else if(ACTION_ADD_ONLINE.equals(a)){
            // Audius disimpan di antrean online tersendiri. Tidak pernah ditambahkan
            // ke antrean lokal yang sedang aktif.
            String raw=in.getStringExtra(EXTRA_ONLINE_URI);
            if(raw!=null&&!raw.isEmpty()){
                Uri online=Uri.parse(raw);
                if(quickAccess(online,persistedReadable()) && isAllowedAudiusUri(online)){
                    android.content.SharedPreferences sp=getSharedPreferences(PREF,0);
                    ArrayList<String> onlineUris=readStringArray(sp.getString(KEY_ONLINE_URIS,"[]"));
                    ArrayList<String> onlineNames=readStringArray(sp.getString(KEY_ONLINE_NAMES,"[]"));
                    String value=online.toString();
                    if(!onlineUris.contains(value)){
                        onlineUris.add(value);
                        onlineNames.add(resolveName(online));
                        sp.edit().putString(KEY_ONLINE_URIS,new JSONArray(onlineUris).toString())
                                .putString(KEY_ONLINE_NAMES,new JSONArray(onlineNames).toString()).apply();
                    }
                    if(in.getBooleanExtra(EXTRA_PLAY_NOW,false)){
                        cancelSleepFade();
                        // Simpan antrean aktif sesuai sumbernya sebelum beralih.
                        persistPlaybackState();
                        if(!SOURCE_ONLINE.equals(queueSource))shuffleHistory.clear();
                        else if(!queue.isEmpty())ShuffleHistoryPolicy.record(shuffleHistory,queue.get(index).toString());
                        queueSource=SOURCE_ONLINE;
                        loadQueue(onlineUris,onlineNames);
                        int addedAt=queue.indexOf(online);
                        index=Math.max(0,addedAt);
                        shuffleBag.clear();consecutiveTrackFailures=0;
                        playbackRequested=true;restorePositionMs=0;
                        goForeground();persistPlaybackState();playCurrent();
                    }
                }
            }
        }
        else if(ACTION_QUEUE.equals(a)){cancelSleepFade();goForeground();shuffleHistory.clear();queueSource=SOURCE_LOCAL;getSharedPreferences(PREF,0).edit().putString(KEY_SOURCE,SOURCE_LOCAL).apply();ArrayList<String> values=in.getStringArrayListExtra(EXTRA_URIS);ArrayList<String> suppliedNames=in.getStringArrayListExtra(EXTRA_NAMES);java.util.HashMap<String,String> known=knownNames();java.util.HashSet<String> perm=persistedReadable();queue.clear();names.clear();shuffleBag.clear();int basicLimit=VipStatus.active(this)?Integer.MAX_VALUE:2;if(values!=null)for(int sourceIndex=0;sourceIndex<values.size()&&queue.size()<basicLimit;sourceIndex++){String s=values.get(sourceIndex);Uri u=Uri.parse(s);if(quickAccess(u,perm)&&!"https".equalsIgnoreCase(u.getScheme())){queue.add(u);String nm=suppliedNames!=null&&sourceIndex<suppliedNames.size()?suppliedNames.get(sourceIndex):null;if(nm==null||nm.trim().isEmpty())nm=known.get(s);if(nm==null||nm.trim().isEmpty())nm=resolveName(u);nm=nm.trim();if(nm.length()>180)nm=nm.substring(0,180);names.add(nm);}}index=Math.max(0,Math.min(in.getIntExtra(EXTRA_INDEX,0),Math.max(0,queue.size()-1)));if(!queue.isEmpty()){consecutiveTrackFailures=0;playbackRequested=true;restorePositionMs=0;persistPlaybackState();playCurrent();}else{playbackRequested=false;restorePositionMs=0;abandonFocus();releasePlayer();persistPlaybackState();stopForeground(true);stopSelf();}}
        else if("REMOVE".equals(a)){
            int r=in.getIntExtra(EXTRA_INDEX,-1);
            String expected=in.getStringExtra("expected_uri");
            if(expected!=null&&!expected.isEmpty()){
                if(r<0||r>=queue.size()||!expected.equals(queue.get(r).toString())){
                    r=-1;
                    for(int n=0;n<queue.size();n++)if(expected.equals(queue.get(n).toString())){r=n;break;}
                }
            }
            if(r>=0&&r<queue.size()){
                boolean wasCurrent=r==index;
                if(wasCurrent)cancelSleepFade();
                String removedUri=queue.get(r).toString();
                queue.remove(r);if(r<names.size())names.remove(r);
                ShuffleHistoryPolicy.remove(shuffleHistory,removedUri);
                shuffleBag.clear();
                if(queue.isEmpty()){
                    index=0;playbackRequested=false;restorePositionMs=0;resumeOnFocusGain=false;
                    abandonFocus();releasePlayer();persistPlaybackState();stopForeground(true);stopSelf();
                }else if(r<index){
                    index--;if(playMode==MODE_SHUFFLE)rebuildShuffleBag();persistPlaybackState();notifyState();
                }else if(wasCurrent){
                    // Lagu yang diputar dihapus: lanjut ke lagu yang menggantikan posisinya (status putar/jeda dipertahankan).
                    index=Math.min(r,queue.size()-1);restorePositionMs=0;consecutiveTrackFailures=0;
                    if(playMode==MODE_SHUFFLE)rebuildShuffleBag();
                    persistPlaybackState();playCurrent();
                }else{
                    if(playMode==MODE_SHUFFLE)rebuildShuffleBag();persistPlaybackState();notifyState();
                }
            }
        }
        else if(ACTION_PLAY.equals(a)){
            // A deliberate Play action cancels the final sleep fade.
            cancelSleepFade();
            if(completionPending){
                // Play during the automatic track gap means continue immediately with the next track.
                completionPending=false;
                stateHandler.removeCallbacks(completionNext);
                next();
                return START_NOT_STICKY;
            }
            if(queue.isEmpty()){
                playbackRequested=false;
                android.widget.Toast.makeText(this,"Playlist Native kosong atau izin file lagu sudah tidak tersedia. Pilih ulang file melalui Choose Music Files.",android.widget.Toast.LENGTH_LONG).show();
                persistPlaybackState();
                notifyState();
                return START_NOT_STICKY;
            }
            playbackRequested=true;
            if(player==null)playCurrent();
            else if(prepared){if(requestFocus())startIfReady();else notifyState();}
        }
        else if(ACTION_PAUSE.equals(a)){cancelSleepFade();playbackRequested=false;resumeOnFocusGain=false;if(player!=null&&player.isPlaying()){try{player.pause();}catch(IllegalStateException ignored){}}abandonFocus();persistPlaybackState();notifyState();}
        else if(ACTION_NEXT.equals(a)){cancelSleepFade();next();}else if(ACTION_PREV.equals(a)){cancelSleepFade();previous();}else if("MODE".equals(a)){int nextMode=Math.max(MODE_NORMAL,Math.min(MODE_REPEAT,in.getIntExtra(EXTRA_MODE,MODE_NORMAL)));if(nextMode!=playMode){playMode=nextMode;shuffleHistory.clear();if(playMode==MODE_SHUFFLE)rebuildShuffleBag();else shuffleBag.clear();persistPlaybackState();getSharedPreferences(PREF,0).edit().putInt("play_mode",playMode).apply();}notifyState();}else if(ACTION_STOP.equals(a)){cancelSleepFade();stateHandler.removeCallbacks(sleepStop);getSharedPreferences(PREF,0).edit().remove("sleep_at").apply();SleepTimerReceiver.cancel(this);playbackRequested=false;resumeOnFocusGain=false;abandonFocus();releasePlayer();persistPlaybackState();stopForeground(true);stopSelf();}
        else if("MUTE".equals(a)){setMuted(this,in.getBooleanExtra("muted",false));notifyState();}
        else if("VOLUME".equals(a)){setVolume(this,in.getIntExtra("volume",getVolumePercent(this)));notifyState();}
        else if(ACTION_EQ.equals(a)){
            // Settings may be changed after MediaPlayer preparation or after an effect lost control.
            // Recreate the effect against the current player session before applying new values.
            if(player!=null&&prepared){
                int session=0;
                try{session=player.getAudioSessionId();}catch(IllegalStateException ignored){}
                if(musicEqualizer==null||musicEqualizer.getSessionId()!=session||!musicEqualizer.isAvailable()){
                    if(musicEqualizer!=null){musicEqualizer.release(this);musicEqualizer=null;}
                    try{musicEqualizer=MusicEqualizer.attach(this,session);}catch(RuntimeException e){
                        android.util.Log.e("KeeyXMusic","Unable to attach Equalizer to active session "+session,e);
                    }
                }else musicEqualizer.apply(this);
                // Recreated Android effects must inherit the currently active route.
                try {
                    if (Build.VERSION.SDK_INT >= 28 && player.isPlaying())
                        applyEqualizerOutputRoute(player, player.getRoutedDevice());
                } catch (RuntimeException ignored) { }
            }
        }
        return START_NOT_STICKY;}
    private void playCurrent(){
        if(destroyed)return;
        releasePlayer();
        if(queue.isEmpty())return;
        final MediaPlayer candidate;
        try{ candidate=new MediaPlayer(); }
        catch(RuntimeException createFailure){
            android.util.Log.e("KeeyXMusic","Unable to create MediaPlayer",createFailure);
            playbackRequested=false;abandonFocus();persistPlaybackState();notifyState();return;
        }
        player=candidate;prepared=false;
        try{
            candidate.setAudioAttributes(new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build());
            // Keep the CPU available during background playback and release the wake lock
            // automatically when MediaPlayer is released.
            // Tanpa izin WAKE_LOCK, MediaPlayer.start() melempar SecurityException: pasang hanya bila diizinkan.
            if (checkSelfPermission(android.Manifest.permission.WAKE_LOCK) == android.content.pm.PackageManager.PERMISSION_GRANTED)
                candidate.setWakeMode(this, android.os.PowerManager.PARTIAL_WAKE_LOCK);
            if (Build.VERSION.SDK_INT >= 23) {
                candidate.addOnRoutingChangedListener(router -> {
                    AudioDeviceInfo routedDevice = null;
                    if (Build.VERSION.SDK_INT >= 28) {
                        try { routedDevice = router.getRoutedDevice(); }
                        catch (RuntimeException ignored) { }
                    }
                    applyEqualizerOutputRoute(candidate, routedDevice);
                }, stateHandler);
            }
            Uri src=queue.get(index);if("https".equalsIgnoreCase(src.getScheme()))src=src.buildUpon().fragment(null).build();
            candidate.setDataSource(this,src);
            candidate.setOnPreparedListener(mp->{
                if(destroyed||mp!=player)return;
                prepared=true;consecutiveTrackFailures=0;
                if(musicEqualizer!=null){musicEqualizer.release(this);musicEqualizer=null;}
                try{musicEqualizer=MusicEqualizer.attach(MusicPlaybackService.this,mp.getAudioSessionId());}catch(RuntimeException ignored){musicEqualizer=null;}
                mp.setVolume(0f,0f);
                if(restorePositionMs>0){int seek=restorePositionMs;restorePositionMs=0;int target=Math.min(seek,Math.max(0,mp.getDuration()-1000));try{requestSeek(mp,target);}catch(IllegalStateException ignored){clearPendingSeek();}}
                persistPlaybackState();
                if(playbackRequested){if(requestFocus())startIfReady();else notifyState();}else notifyState();
            });
            candidate.setOnSeekCompleteListener(this::completePendingSeek);
            candidate.setOnCompletionListener(mp->{
                if(destroyed||mp!=player)return;
                restorePositionMs=0;
                if(PlaybackModePolicy.shouldAdvanceAfterCompletion(playMode,index,queue.size())){
                    // Sisakan jeda 2 detik agar perpindahan lagu tidak terasa menempel/mengejutkan.
                    stateHandler.removeCallbacks(completionNext);
                    completionPending=true;
                    notifyState();
                    stateHandler.postDelayed(completionNext, TRACK_GAP_MS);
                }else{
                    // Mode Normal selesai setelah lagu terakhir; jangan diam-diam kembali ke lagu pertama.
                    playbackRequested=false;restorePositionMs=0;
                    abandonFocus();persistPlaybackState();notifyState();
                }
            });
            candidate.setOnErrorListener((mp,what,extra)->{if(!destroyed&&mp==player)skipFailedTrack();return true;});
            candidate.prepareAsync();
            goForeground();
        }catch(IOException|RuntimeException e){
            android.util.Log.e("KeeyXMusic","Unable to start track at index "+index,e);
            if(candidate==player)skipFailedTrack();
            else{
                try{candidate.release();}catch(RuntimeException ignored){}
                playbackRequested=false;
                abandonFocus();
                persistPlaybackState();
                notifyState();
            }
        }
    }
    private void skipFailedTrack(){
        if(destroyed)return;
        releasePlayer();
        consecutiveTrackFailures++;
        if(!playbackRequested||queue.isEmpty()||consecutiveTrackFailures>=queue.size()){
            playbackRequested=false;abandonFocus();stopForeground(true);notifyState();return;
        }
        if(playMode==MODE_SHUFFLE&&queue.size()>1){
            index=takeShuffleIndex();
        }else if(PlaybackModePolicy.shouldAdvanceAfterFailure(playMode,index,queue.size())){
            index=(index+1)%queue.size();
        }else{
            playbackRequested=false;restorePositionMs=0;
            abandonFocus();persistPlaybackState();notifyState();return;
        }
        playCurrent();
    }
    private void startIfReady(){
        if(destroyed||player==null||!prepared||!playbackRequested||!hasAudioFocus)return;
        try{
            if(!player.isPlaying()){
                // Terapkan volume akhir sebelum audio dimulai. Tidak ada fade-in per lagu,
                // karena ramp dari nol membuat volume terdengar naik sendiri setelah track berganti.
                // Satu gain tetap untuk setiap track: volume hanya mengikuti slider,
                // mute, dan ducking Audio Focus. Tidak ada fade per track.
                applyPlayerVolume();
                player.start();
                // Route may already be connected before this service was created.
                if (Build.VERSION.SDK_INT >= 28) {
                    try { applyEqualizerOutputRoute(player, player.getRoutedDevice()); }
                    catch (RuntimeException ignored) { }
                }
            }
            stateHandler.removeCallbacks(checkpointRunnable);
            stateHandler.postDelayed(checkpointRunnable,5000);
            persistPlaybackState();
            notifyState();
        }catch(IllegalStateException ignored){}
    }
    private void rebuildShuffleBag(){
        shuffleBag.clear();
        shuffleBag.addAll(ShuffleQueuePolicy.createBag(queue.size(),index,new Random()));
    }
    private int takeShuffleIndex(){
        if(queue.size()<=1)return index;
        if(shuffleBag.isEmpty())rebuildShuffleBag();
        return ShuffleQueuePolicy.takeNext(shuffleBag,queue.size(),index,new Random());
    }
    private void next(){
        completionPending=false;
        stateHandler.removeCallbacks(completionNext);
        if(queue.isEmpty())return;
        persistPlaybackState();consecutiveTrackFailures=0;
        if(!PlaybackModePolicy.shouldAdvanceManually(playMode,index,queue.size())){
            // Normal mode ends at the final item even when Next is pressed manually.
            playbackRequested=false;restorePositionMs=0;
            if(player!=null&&prepared){try{if(player.isPlaying())player.pause();}catch(IllegalStateException ignored){}}
            abandonFocus();persistPlaybackState();notifyState();return;
        }
        if(playMode==MODE_SHUFFLE&&queue.size()>1){
            ShuffleHistoryPolicy.record(shuffleHistory,queue.get(index).toString());
            index=takeShuffleIndex();
        }else index=(index+1)%queue.size();
        restorePositionMs=0;persistPlaybackState();playCurrent();
    }
    private void previous(){
        completionPending=false;
        stateHandler.removeCallbacks(completionNext);
        if(queue.isEmpty())return;
        persistPlaybackState();consecutiveTrackFailures=0;
        if(playMode==MODE_SHUFFLE&&queue.size()>1){
            int target=ShuffleHistoryPolicy.takePrevious(shuffleHistory,queueUris(),queue.get(index).toString());
            if(target<0){
                // Belum ada riwayat shuffle: Previous mengulang lagu aktif, bukan menebak indeks daftar.
                restorePositionMs=0;
                if(player!=null&&prepared){
                    try{player.seekTo(0);if(playbackRequested&&requestFocus())startIfReady();else notifyState();}
                    catch(IllegalStateException ignored){}
                }else playCurrent();
                persistPlaybackState();return;
            }
            index=target;
            for(int i=shuffleBag.size()-1;i>=0;i--)if(shuffleBag.get(i)==index)shuffleBag.remove(i);
            restorePositionMs=0;persistPlaybackState();playCurrent();return;
        }
        int target=PlaybackModePolicy.previousIndex(playMode,index,queue.size());
        if(target<0)return;
        if(target==index&&playMode==MODE_NORMAL){
            // Previous at the first track restarts it instead of wrapping to the end.
            restorePositionMs=0;
            if(player!=null&&prepared){try{player.seekTo(0);if(playbackRequested&&requestFocus())startIfReady();else notifyState();}catch(IllegalStateException ignored){}}
            else playCurrent();
            persistPlaybackState();return;
        }
        index=target;
        // Keep shuffle's selected item out of the remaining bag.
        if(playMode==MODE_SHUFFLE&&queue.size()>1){
            for(int i=shuffleBag.size()-1;i>=0;i--)if(shuffleBag.get(i)==index)shuffleBag.remove(i);
            if(shuffleBag.isEmpty())rebuildShuffleBag();
        }
        restorePositionMs=0;persistPlaybackState();playCurrent();
    }
    /** Samakan saklar index.html: lanjutkan playlist lokal saat app dibuka, bila VIP aktif. */
    public static void autoStartIfEnabled(android.content.Context context) {
        if (context == null || isRunning() || !VipStatus.active(context)
                || !KxMusicOverlay.installed(context)) return;
        android.content.SharedPreferences sp = context.getSharedPreferences(PREF, 0);
        if (!sp.getBoolean("auto_play_on_launch", true)) return;
        ArrayList<String> uris = new ArrayList<>();
        ArrayList<String> trackNames = new ArrayList<>();
        try {
            org.json.JSONArray stored = new org.json.JSONArray(sp.getString(KEY_LOCAL_URIS, "[]"));
            org.json.JSONArray storedNames = new org.json.JSONArray(sp.getString(KEY_LOCAL_NAMES, "[]"));
            for (int i = 0; i < stored.length(); i++) {
                String uri = stored.optString(i, "");
                if (uri != null && !uri.trim().isEmpty()) {
                    uris.add(uri);
                    trackNames.add(i < storedNames.length() ? storedNames.optString(i, "") : "");
                }
            }
        } catch (org.json.JSONException ignored) { }
        if (uris.isEmpty()) return;
        Intent intent = new Intent(context, MusicPlaybackService.class)
                .setAction(ACTION_QUEUE)
                .putStringArrayListExtra(EXTRA_URIS, uris)
                .putStringArrayListExtra(EXTRA_NAMES, trackNames)
                .putExtra(EXTRA_INDEX, 0);
        startQueue(context, intent);
    }

    /** Mulai memutar antrean dari layar (tombol). Bila Android menolak layanan latar, tampilkan pesan, jangan crash. */
    public static boolean startQueue(android.content.Context context,Intent i){
        if(context==null||i==null)return false;
        android.content.Context app=context.getApplicationContext();
        if(app==null)app=context;
        try{
            if(Build.VERSION.SDK_INT>=26)app.startForegroundService(i);else app.startService(i);
            return true;
        }catch(IllegalStateException|SecurityException e){
            android.widget.Toast.makeText(context,Lang.t("Musik belum bisa diputar. Buka KeeyX lalu coba lagi."),android.widget.Toast.LENGTH_LONG).show();
            return false;
        }
    }

    /** Android 13+: izin notifikasi supaya kontrol musik tampil. Diminta sekali saja, saat mulai memutar. */
    public static void askNotificationPermission(android.app.Activity a){
        if(android.os.Build.VERSION.SDK_INT<33)return;
        if(a.checkSelfPermission("android.permission.POST_NOTIFICATIONS")==android.content.pm.PackageManager.PERMISSION_GRANTED)return;
        android.content.SharedPreferences sp=a.getSharedPreferences(PREF,0);
        if(sp.getBoolean("asked_notif",false))return;
        sp.edit().putBoolean("asked_notif",true).apply();
        a.requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},4301);
    }
    /**
     * Antrean dikirim lewat startForegroundService: layanan WAJIB memanggil startForeground, termasuk bila
     * antrean ternyata kosong atau lagu gagal dibuka (kalau tidak, Android menutup aplikasi).
     */
    private Notification buildBootstrapNotification(){
        android.content.Context ctx=localizedContext();
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(ctx);
        b.setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("KeeyX Music")
            .setContentText("Menyiapkan pemutar musik…")
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setShowWhen(false)
            .setOngoing(true)
            .setOnlyAlertOnce(true);
        if(Build.VERSION.SDK_INT>=31)b.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_DEFERRED);
        else b.setPriority(Notification.PRIORITY_MIN);
        return b.build();
    }
    private void goForeground(){
        // Foreground status is established in onCreate; update content without delaying startup.
        try{((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(41,buildNotification());}
        catch(RuntimeException updateFailure){android.util.Log.w("KeeyXMusic","Notification refresh failed",updateFailure);}
    }

    /** Perintah ke layanan (volume, mode, timer) tidak boleh menutup aplikasi bila Android menolaknya. */
    private static void safeStart(android.content.Context c,Intent i){try{c.startService(i);}catch(IllegalStateException|SecurityException ignored){}}

    public static void setSleepTimer(android.content.Context c,int minutes){Intent i=new Intent(c,MusicPlaybackService.class).setAction(ACTION_SLEEP).putExtra(EXTRA_MINUTES,minutes);safeStart(c,i);}
    /** Waktu (epoch ms) timer tidur berakhir, atau 0 bila tidak aktif. */
    public static long sleepAt(android.content.Context c){long at=c.getSharedPreferences(PREF,0).getLong("sleep_at",0L);return at>System.currentTimeMillis()?at:0L;}
    /** Lompat ke lagu idx; bila layanan belum punya antrean (baru dibuka), kembalikan false supaya pemanggil mengirim antrean penuh. */
    public static boolean jump(android.content.Context c,int idx){MusicPlaybackService s=INSTANCE;if(s==null||s.queue.isEmpty())return false;Intent i=new Intent(c,MusicPlaybackService.class).setAction(ACTION_JUMP).putExtra(EXTRA_INDEX,idx);safeStart(c,i);return true;}
    /** Tambahkan stream online tanpa mengganti playlist lokal; playNow=true langsung memutar pilihan. */
    public static void addOnlineTrack(android.content.Context c,String uri,boolean playNow){
        if(c==null||uri==null||uri.isEmpty())return;
        Intent i=new Intent(c,MusicPlaybackService.class).setAction(ACTION_ADD_ONLINE)
                .putExtra(EXTRA_ONLINE_URI,uri).putExtra(EXTRA_PLAY_NOW,playNow);
        safeStart(c,i);
    }
    public static void command(android.content.Context c,String action){Intent i=new Intent(c,MusicPlaybackService.class).setAction(action);safeStart(c,i);}
    public static void setPlayMode(android.content.Context c,int mode){Intent i=new Intent(c,MusicPlaybackService.class).setAction("MODE").putExtra(EXTRA_MODE,mode);safeStart(c,i);}
    public static int getPlayMode(android.content.Context c){int m=c.getSharedPreferences(PREF,0).getInt("play_mode",MODE_NORMAL);return m<MODE_NORMAL||m>MODE_REPEAT?MODE_NORMAL:m;}
    public static String playModeLabel(int mode){switch(mode){case MODE_SHUFFLE:return "Acak lagu";case MODE_REPEAT:return "Ulang playlist";default:return "Normal";}}
    // ---- Gain stabil: tidak ada fade-in/fade-out otomatis saat pergantian track ----
    private void applyPlayerVolume(){
        if(player==null||!prepared)return;
        try{
            // Android STREAM_MUSIC is the single volume authority. MediaPlayer stays at
            // unity gain except for audio-focus ducking, so hardware keys and system UI
            // control KeeyX exactly like every other media app.
            player.setVolume(
                    AudioVolumePolicy.left(100,audioDucked),
                    AudioVolumePolicy.right(100,audioDucked)
            );
        }catch(IllegalStateException ignored){}
    }
    private void onAudioFocusChange(int change){
        if(destroyed)return;
        if(change==AudioManager.AUDIOFOCUS_GAIN){
            focusRequestPending=false;
            if(!playbackRequested){abandonFocus();notifyState();return;}
            // An external media session can outlive a late Android focus callback.
            if(externalMediaActive){
                hasAudioFocus=false;
                resumeOnFocusGain=true;
                notifyState();
                return;
            }
            hasAudioFocus=true;
            audioDucked=false;
            resumeOnFocusGain=false;
            if(player!=null&&prepared)startIfReady();
            else notifyState();
            return;
        }
        // Ducking is not a pause: keep playback and apply Android's transient attenuation.
        if(change==AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK){
            audioDucked=true;
            applyPlayerVolume();
            return;
        }
        if(MusicAudioFocusPolicy.shouldPauseForInterruption(change)){
            boolean shouldResume=playbackRequested;
            resumeOnFocusGain=shouldResume;
            hasAudioFocus=false;
            focusRequestPending=false;
            audioDucked=false;
            completionPending=false;
            stateHandler.removeCallbacks(completionNext);
            stateHandler.removeCallbacks(checkpointRunnable);
            if(player!=null&&prepared){
                try{if(player.isPlaying())player.pause();}catch(IllegalStateException ignored){}
            }
            // Keep the intent and focus listener: Android may send AUDIOFOCUS_GAIN
            // when a short video/app releases focus, including after permanent LOSS.
            persistPlaybackState();
            notifyState();
            if(resumeOnFocusGain&&!externalMediaActive
                    &&ExternalMediaSessionListener.isAccessEnabled(this)){
                externalResumeAttempts=0;
                stateHandler.removeCallbacks(externalResumeRetry);
                // Let the observer publish the external session before requesting focus.
                stateHandler.postDelayed(externalResumeRetry,1200L);
            }
        }
    }

    /** Release focus only at a terminal stop; cancel every pending external retry. */
    private void abandonFocus(){
        stateHandler.removeCallbacks(externalResumeRetry);
        externalResumeAttempts=0;
        if(audio!=null){
            try{
                if(Build.VERSION.SDK_INT>=26&&focusRequest!=null)audio.abandonAudioFocusRequest(focusRequest);
                else audio.abandonAudioFocus(focusListener);
            }catch(RuntimeException ignored){}
        }
        hasAudioFocus=false;audioDucked=false;resumeOnFocusGain=false;focusRequestPending=false;
    }
    private boolean requestFocus(){
        if(destroyed||audio==null)return false;
        // Keep the existing grant while switching tracks. Re-requesting focus for
        // every MediaPlayer instance can briefly duck or interrupt audio on some
        // Bluetooth/headset routes and can reset the effective output level.
        if(hasAudioFocus)return true;
        // A delayed request is already registered with Android. Do not issue a
        // second request when MediaPlayer finishes preparing before focus arrives.
        if(focusRequestPending)return false;
        final int result;
        if(Build.VERSION.SDK_INT>=26){
            if(focusRequest==null){AudioAttributes attrs=new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();focusRequest=new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(attrs).setOnAudioFocusChangeListener(focusListener).setWillPauseWhenDucked(false).setAcceptsDelayedFocusGain(true).build();}
            result=audio.requestAudioFocus(focusRequest);
        }else{result=audio.requestAudioFocus(focusListener,AudioManager.STREAM_MUSIC,AudioManager.AUDIOFOCUS_GAIN);}
        hasAudioFocus=result==AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        if(result==AudioManager.AUDIOFOCUS_REQUEST_DELAYED){
            focusRequestPending=true;
            resumeOnFocusGain=true;
        }else if(result!=AudioManager.AUDIOFOCUS_REQUEST_GRANTED){
            focusRequestPending=false;
        }
        return hasAudioFocus;
    }
    private void requestSeek(MediaPlayer targetPlayer,int targetMs){
        if(targetPlayer==null||targetPlayer!=player)return;
        pendingSeekPositionMs=MusicOverlayProgressPolicy.clampSeekPositionMs(targetMs,
                prepared?targetPlayer.getDuration():-1);
        stateHandler.removeCallbacks(pendingSeekTimeout);
        stateHandler.postDelayed(pendingSeekTimeout,MusicOverlayProgressPolicy.PENDING_SEEK_TIMEOUT_MS);
        targetPlayer.seekTo(pendingSeekPositionMs);
    }
    private void completePendingSeek(MediaPlayer completedPlayer){
        if(destroyed||completedPlayer!=player)return;
        int pending=pendingSeekPositionMs;
        if(pending<0)return;
        final int actual;
        try{actual=completedPlayer.getCurrentPosition();}catch(IllegalStateException ignored){return;}
        if(!MusicOverlayProgressPolicy.seekCompleted(actual,pending))return;
        clearPendingSeek();
        persistPlaybackState();
        notifyState();
    }
    private void clearPendingSeek(){
        stateHandler.removeCallbacks(pendingSeekTimeout);
        pendingSeekPositionMs=-1;
    }
    private void releasePlayer(){clearPendingSeek();completionPending=false;stateHandler.removeCallbacks(completionNext);stateHandler.removeCallbacks(checkpointRunnable);if(musicEqualizer!=null){musicEqualizer.release(this);musicEqualizer=null;}if(player!=null){try{player.setOnCompletionListener(null);player.setOnErrorListener(null);player.stop();}catch(Exception ignored){}try{player.release();}catch(Exception ignored){}player=null;}prepared=false;}
    private android.content.Context localizedContext(){return KeeyXLocale.wrap(this);}
    private void createChannel(){if(Build.VERSION.SDK_INT>=26){android.content.Context ctx=localizedContext();NotificationChannel c=new NotificationChannel(CHANNEL,ctx.getString(R.string.music_channel_name),NotificationManager.IMPORTANCE_NONE);c.setDescription(ctx.getString(R.string.music_channel_description));NotificationManager nmg=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);try{nmg.deleteNotificationChannel("keeyx_music");}catch(RuntimeException ignored){}nmg.createNotificationChannel(c);}}
    private PendingIntent action(String a,int request){Intent i=new Intent(this,MusicPlaybackService.class).setAction(a);return PendingIntent.getService(this,request,i,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);}
    private Notification buildNotification(){
        android.content.Context ctx=localizedContext();boolean playing=safeIsPlaying();
        String title=queue.isEmpty()?ctx.getString(R.string.music_channel_name):names.get(index);
        String state=playing?"Playing":(prepared?"Paused":"Preparing");
        String modeLabel=playModeLabel(playMode);
        String statusLine=state+" • "+modeLabel;
        MusicNow.Snap now=MusicNow.poll(this);
        boolean same=!queue.isEmpty()&&queue.get(index).toString().equals(now.uri);
        android.graphics.Bitmap art=same?now.art:null;
        String artist=same&&now.artist.length()>0?now.artist:"KeeyX Playlist";
        // Judul dari metadata lagu (bukan nama file "Artis - Judul"), sama dengan yang tampil di overlay KeeyX.
        if(same&&now.title!=null&&now.title.length()>0)title=now.title;
        if(same&&now.artist.length()>0&&title.toLowerCase(java.util.Locale.ROOT).startsWith(now.artist.toLowerCase(java.util.Locale.ROOT)+" - "))title=title.substring(now.artist.length()+3).trim();
        // Keep original album artwork untouched; blue is reserved for control accents.
        android.graphics.Bitmap notificationArt = art;
        int notificationAccent = notificationArt != null && !notificationArt.isRecycled()
                ? KxArtworkPalette.accent(notificationArt, 0xFFE6EAF0) : 0xFFE6EAF0;
        updateMediaSession(playing,title,artist,notificationArt);
        Notification.Builder b=Build.VERSION.SDK_INT>=26?new Notification.Builder(this,CHANNEL):new Notification.Builder(ctx);
        if(Build.VERSION.SDK_INT>=26)b.setColor(notificationAccent).setColorized(false);
        b.setSmallIcon(android.R.drawable.ic_media_play).setContentTitle(title).setContentText(statusLine)
            .setVisibility(Notification.VISIBILITY_SECRET).setShowWhen(false).setOngoing(playing).setOnlyAlertOnce(true)
            .addAction(android.R.drawable.ic_media_previous,ctx.getString(R.string.music_previous),action(ACTION_PREV,1))
            .addAction(playing?android.R.drawable.ic_media_pause:android.R.drawable.ic_media_play,ctx.getString(playing?R.string.music_pause:R.string.music_play),action(playing?ACTION_PAUSE:ACTION_PLAY,2))
            .addAction(android.R.drawable.ic_media_next,ctx.getString(R.string.music_next),action(ACTION_NEXT,3))
            .addAction(android.R.drawable.ic_menu_close_clear_cancel,ctx.getString(R.string.music_stop_player),action(ACTION_STOP,5));
        if(Build.VERSION.SDK_INT>=21&&mediaSession!=null){
            b.setStyle(new Notification.MediaStyle().setMediaSession(mediaSession.getSessionToken()).setShowActionsInCompactView(0,1,2));
        }
        if(notificationArt!=null)b.setLargeIcon(notificationArt);
        Intent open=new Intent(this,MainActivity.class);PendingIntent pi=PendingIntent.getActivity(this,4,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);b.setContentIntent(pi);return b.build();
    }
    private void updateMediaSession(boolean playing,String title,String artist,android.graphics.Bitmap art){
        if(mediaSession==null)return;
        try{
            MediaMetadata.Builder meta=new MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE,title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST,artist)
                .putString(MediaMetadata.METADATA_KEY_ALBUM,"Mode: "+playModeLabel(playMode))
                .putLong(MediaMetadata.METADATA_KEY_DURATION,player!=null&&prepared?Math.max(0,player.getDuration()):0);
            if(art!=null)meta.putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART,art);
            mediaSession.setMetadata(meta.build());
            long actions=PlaybackState.ACTION_PLAY|PlaybackState.ACTION_PAUSE|PlaybackState.ACTION_PLAY_PAUSE|PlaybackState.ACTION_SKIP_TO_NEXT|PlaybackState.ACTION_SKIP_TO_PREVIOUS|PlaybackState.ACTION_STOP;
            int state=playing?PlaybackState.STATE_PLAYING:(prepared?PlaybackState.STATE_PAUSED:PlaybackState.STATE_BUFFERING);
            long position=player!=null&&prepared?Math.max(0,player.getCurrentPosition()):restorePositionMs;
            mediaSession.setPlaybackState(new PlaybackState.Builder().setActions(actions).setState(state,position,playing?1f:0f).build());
        }catch(RuntimeException ignored){}
    }
    private void notifyState(){
        persistPlaybackState();
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(41,buildNotification());
        // Segarkan panel native pada perubahan Play/Pause/track/focus tanpa menunggu polling berikutnya.
        dispatchPlaybackStateChanged();
        KxMusicBubble.update(this);
    }
    // ---- Pemeriksaan massal playlist (tanpa IPC per lagu) ----
    // Dulu tiap lagu memanggil getPersistedUriPermissions() + openFileDescriptor() + query nama di thread utama, dua kali
    // (onCreate lalu antrean pertama). Untuk ratusan lagu itu membuat aplikasi macet saat play pertama sampai ANR.
    /** Semua URI yang izin bacanya tersimpan, diambil SEKALI per proses muat antrean. */
    private java.util.HashSet<String> persistedReadable(){
        java.util.HashSet<String> set=new java.util.HashSet<>();
        try{for(android.content.UriPermission p:getContentResolver().getPersistedUriPermissions())if(p.isReadPermission())set.add(p.getUri().toString());}catch(Exception ignored){}
        return set;
    }
    /** Akses lagu cukup dicek dari daftar izin di memori; file yang hilang ditangani saat lagu dimuat (gagal -> lewati). */
    private boolean quickAccess(Uri uri,java.util.HashSet<String> persisted){
        String sc=uri.getScheme();
        if("https".equalsIgnoreCase(sc)||"file".equalsIgnoreCase(sc))return hasReadableAccess(uri);
        return persisted.contains(uri.toString());
    }
    /** URI -> nama lagu yang sudah diketahui (antrean sekarang + antrean tersimpan), supaya tidak query ulang ke provider. */
    private java.util.HashMap<String,String> knownNames(){
        java.util.HashMap<String,String> map=new java.util.HashMap<>();
        try{
            for(int i=0;i<queue.size()&&i<names.size();i++)map.put(queue.get(i).toString(),names.get(i));
            android.content.SharedPreferences sp=getSharedPreferences(PREF,0);
            JSONArray qa=new JSONArray(sp.getString("queue_json","[]")),na=new JSONArray(sp.getString("queue_names","[]"));
            if(qa.length()==na.length())for(int i=0;i<qa.length();i++){String nm=na.optString(i,"");if(!nm.isEmpty()&&!map.containsKey(qa.getString(i)))map.put(qa.getString(i),nm);}
        }catch(Exception ignored){}
        return map;
    }
    private boolean hasReadableAccess(Uri uri){
        try {
            if ("https".equalsIgnoreCase(uri.getScheme())) return AudiusApi.isAllowedHost(uri.getScheme(), uri.getHost());
            if ("file".equalsIgnoreCase(uri.getScheme())) {
                java.io.File file = new java.io.File(uri.getPath()).getCanonicalFile();
                java.io.File root = new java.io.File(getFilesDir(), "music-import").getCanonicalFile();
                return file.getPath().startsWith(root.getPath() + java.io.File.separator) && file.isFile() && file.canRead();
            }
            boolean persisted=false;
            for(android.content.UriPermission permission:getContentResolver().getPersistedUriPermissions()){
                if(uri.equals(permission.getUri())&&permission.isReadPermission()){persisted=true;break;}
            }
            if(!persisted)return false;
            try(android.os.ParcelFileDescriptor fd=getContentResolver().openFileDescriptor(uri,"r")){return fd!=null;}
        }catch(Exception denied){return false;}
    }
    private String resolveName(Uri uri){if("https".equalsIgnoreCase(uri.getScheme())){String t=AudiusApi.titleFromFragment(uri.getFragment());return t==null?"Online":t;}String n=uri.getLastPathSegment();try(Cursor c=getContentResolver().query(uri,null,null,null,null)){if(c!=null&&c.moveToFirst()){int col=c.getColumnIndex(OpenableColumns.DISPLAY_NAME);if(col>=0)n=c.getString(col);}}catch(Exception ignored){}return n==null?"Audio":n;}
    /** Hapus satu lagu dari playlist (file di HP tidak dihapus). */
    public static void removeAt(android.content.Context c,int idx){removeAt(c,idx,null);}
    public static void removeAt(android.content.Context c,int idx,String expectedUri){
        Intent i=new Intent(c,MusicPlaybackService.class).setAction("REMOVE").putExtra(EXTRA_INDEX,idx);
        if(expectedUri!=null)i.putExtra("expected_uri",expectedUri);
        safeStart(c,i);
    }
    /** Hapus item hanya dari antrean Audius tersimpan; tidak menyentuh playlist lokal. */
    /** Hapus dari daftar lokal tanpa pernah menghapus item Audius. */
    public static void removeLocalTrackAt(android.content.Context c,int idx,String expectedUri){
        if(c==null)return;
        android.content.SharedPreferences p=c.getSharedPreferences(PREF,0);
        if(SOURCE_LOCAL.equals(p.getString(KEY_SOURCE,SOURCE_LOCAL))){
            removeAt(c,idx,expectedUri);
            return;
        }
        ArrayList<String> u=readStringArray(p.getString(KEY_LOCAL_URIS,"[]"));
        ArrayList<String> n=readStringArray(p.getString(KEY_LOCAL_NAMES,"[]"));
        if(idx<0||idx>=u.size()||(expectedUri!=null&&!expectedUri.equals(u.get(idx))))return;
        u.remove(idx);if(idx<n.size())n.remove(idx);
        p.edit().putString(KEY_LOCAL_URIS,new JSONArray(u).toString())
                .putString(KEY_LOCAL_NAMES,new JSONArray(n).toString()).apply();
    }
    public static void removeOnlineTrackAt(android.content.Context c,int idx){
        removeOnlineTrackAt(c,idx,null);
    }
    /** Hapus lagu Audius berdasarkan URI agar indeks daftar yang sudah berubah tidak salah sasaran. */
    public static void removeOnlineTrackAt(android.content.Context c,int idx,String expectedUri){
        if(c==null)return;
        android.content.SharedPreferences p=c.getSharedPreferences(PREF,0);
        MusicPlaybackService active=INSTANCE;
        if(SOURCE_ONLINE.equals(p.getString(KEY_SOURCE,SOURCE_LOCAL))
                &&active!=null&&SOURCE_ONLINE.equals(active.queueSource)){
            removeAt(c,idx,expectedUri);
            return;
        }
        ArrayList<String> u=readStringArray(p.getString(KEY_ONLINE_URIS,"[]"));
        ArrayList<String> n=readStringArray(p.getString(KEY_ONLINE_NAMES,"[]"));
        int at=idx;
        if(expectedUri!=null&&!expectedUri.isEmpty()){
            at=u.indexOf(expectedUri);
        }
        if(at<0||at>=u.size())return;
        u.remove(at);if(at<n.size())n.remove(at);
        p.edit().putString(KEY_ONLINE_URIS,new JSONArray(u).toString())
                .putString(KEY_ONLINE_NAMES,new JSONArray(n).toString()).apply();
    }
    /** Current Android media-stream volume normalized to 0..100. */
    public static int getVolumePercent(android.content.Context c){
        try{
            AudioManager am=(AudioManager)c.getSystemService(android.content.Context.AUDIO_SERVICE);
            if(am==null)return 0;
            int max=am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            return max<=0?0:Math.max(0,Math.min(100,Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC)*100f/max)));
        }catch(RuntimeException ignored){return 0;}
    }
    public static boolean isMuted(android.content.Context c){return getVolumePercent(c)==0;}
    /** Mute/unmute the actual Android STREAM_MUSIC channel, remembering its previous level. */
    public static void setMuted(android.content.Context c,boolean on){
        try{
            AudioManager am=(AudioManager)c.getSystemService(android.content.Context.AUDIO_SERVICE);
            if(am==null)return;
            int current=am.getStreamVolume(AudioManager.STREAM_MUSIC);
            android.content.SharedPreferences sp=c.getSharedPreferences(PREF,0);
            if(on){
                if(current>0)sp.edit().putInt("system_volume_before_mute",current).apply();
                am.setStreamVolume(AudioManager.STREAM_MUSIC,0,0);
            }else if(current==0){
                int max=am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
                int restore=Math.max(1,Math.min(max,sp.getInt("system_volume_before_mute",Math.max(1,max/2))));
                am.setStreamVolume(AudioManager.STREAM_MUSIC,restore,0);
            }
        }catch(RuntimeException ignored){}
    }
    /** Set the shared Android media volume from a normalized 0..100 slider. */
    public static void setVolume(android.content.Context c,int percent){
        try{
            AudioManager am=(AudioManager)c.getSystemService(android.content.Context.AUDIO_SERVICE);
            if(am==null)return;
            int max=am.getStreamMaxVolume(AudioManager.STREAM_MUSIC);
            int level=Math.max(0,Math.min(max,Math.round(Math.max(0,Math.min(100,percent))*max/100f)));
            am.setStreamVolume(AudioManager.STREAM_MUSIC,level,0);
        }catch(RuntimeException ignored){}
    }
    private static ArrayList<String> readStringArray(String raw){
        ArrayList<String> out=new ArrayList<>();
        try{JSONArray a=new JSONArray(raw);for(int i=0;i<a.length();i++){String v=a.optString(i,"");if(!v.isEmpty())out.add(v);}}catch(JSONException ignored){}
        return out;
    }
    private static boolean isAllowedAudiusUri(Uri uri){
        if(uri==null||!"https".equalsIgnoreCase(uri.getScheme()))return false;
        String host=uri.getHost();
        return host!=null&&(host.equalsIgnoreCase("audius.co")||host.toLowerCase(java.util.Locale.ROOT).endsWith(".audius.co"));
    }
    private void loadQueue(ArrayList<String> uris,ArrayList<String> labels){
        queue.clear();names.clear();shuffleBag.clear();
        java.util.HashSet<String> perm=persistedReadable();
        for(int i=0;i<uris.size();i++){
            Uri u=Uri.parse(uris.get(i));
            if(quickAccess(u,perm)&&((SOURCE_ONLINE.equals(queueSource)&&isAllowedAudiusUri(u))||
                    (SOURCE_LOCAL.equals(queueSource)&&!"https".equalsIgnoreCase(u.getScheme())))){
                queue.add(u);
                names.add(i<labels.size()?labels.get(i):resolveName(u));
            }
        }
    }
    private void migrateLegacyQueues(android.content.SharedPreferences sp){
        ArrayList<String> localU=new ArrayList<>(),localN=new ArrayList<>(),onlineU=new ArrayList<>(),onlineN=new ArrayList<>();
        ArrayList<String> oldU=readStringArray(sp.getString("queue_json","[]"));
        ArrayList<String> oldN=readStringArray(sp.getString("queue_names","[]"));
        int oldIndex=oldU.isEmpty()?0:Math.max(0,Math.min(sp.getInt("queue_index",0),oldU.size()-1));
        String current=oldU.isEmpty()?null:oldU.get(oldIndex);
        int activeIndex=0;
        for(int i=0;i<oldU.size();i++){
            String u=oldU.get(i),n=i<oldN.size()?oldN.get(i):MusicNow.cleanName(Uri.parse(u).getLastPathSegment());
            boolean online=isAllowedAudiusUri(Uri.parse(u));
            if(online){if(i==oldIndex)activeIndex=onlineU.size();onlineU.add(u);onlineN.add(n);}
            else if(!"https".equalsIgnoreCase(Uri.parse(u).getScheme())){if(i==oldIndex)activeIndex=localU.size();localU.add(u);localN.add(n);}
        }
        String src=current!=null&&isAllowedAudiusUri(Uri.parse(current))?SOURCE_ONLINE:SOURCE_LOCAL;
        sp.edit().putString(KEY_LOCAL_URIS,new JSONArray(localU).toString()).putString(KEY_LOCAL_NAMES,new JSONArray(localN).toString())
                .putString(KEY_ONLINE_URIS,new JSONArray(onlineU).toString()).putString(KEY_ONLINE_NAMES,new JSONArray(onlineN).toString())
                .putInt("queue_index",activeIndex).putString(KEY_SOURCE,src).apply();
    }
    private void persistPlaybackState(){
        try{
            JSONArray arr=new JSONArray();for(Uri u:queue)arr.put(u.toString());
            int pos=pendingSeekPositionMs>=0?pendingSeekPositionMs:restorePositionMs;
            if(pendingSeekPositionMs<0&&player!=null&&prepared){try{pos=player.getCurrentPosition();}catch(IllegalStateException ignored){}}
            boolean playingNow=playbackRequested&&player!=null&&prepared&&safeIsPlaying();
            String currentTitle=queue.isEmpty()?"Belum ada lagu":names.get(Math.max(0,Math.min(index,names.size()-1)));
            android.content.SharedPreferences.Editor editor=getSharedPreferences(PREF,0).edit();
            if(SOURCE_ONLINE.equals(queueSource)) editor.putString(KEY_ONLINE_URIS,arr.toString()).putString(KEY_ONLINE_NAMES,new JSONArray(names).toString());
            else editor.putString(KEY_LOCAL_URIS,arr.toString()).putString(KEY_LOCAL_NAMES,new JSONArray(names).toString());
            editor.putString(KEY_SOURCE,queueSource).putString("queue_json",arr.toString())
                .putInt("queue_index",index).putInt("position_ms",Math.max(0,pos))
                .putString("shuffle_bag",shuffleBagJson().toString())
                .putString("shuffle_history",ShuffleHistoryPolicy.toJson(shuffleHistory).toString())
                .putBoolean("was_playing",playingNow)
                .putString("ui_title",currentTitle).putString("ui_state",playingNow?"Playing":(prepared||player==null?"Paused":"Preparing"))
                .putInt("ui_queue_size",queue.size()).putInt("play_mode",playMode)
                .putString("queue_names",new JSONArray(names).toString())
                .apply();
        }catch(Exception ignored){}
    }
    private JSONArray shuffleBagJson(){JSONArray a=new JSONArray();for(Integer v:shuffleBag)a.put(v);return a;}
    private void restoreShuffleBag(android.content.SharedPreferences sp){
        shuffleBag.clear();
        try{JSONArray a=new JSONArray(sp.getString("shuffle_bag","[]"));for(int i=0;i<a.length();i++){int v=a.optInt(i,-1);if(v>=0&&v<queue.size()&&v!=index&&!shuffleBag.contains(v))shuffleBag.add(v);}}
        catch(JSONException ignored){}
        if(playMode==MODE_SHUFFLE&&queue.size()>1&&shuffleBag.isEmpty())rebuildShuffleBag();
    }
    private void restoreShuffleHistory(android.content.SharedPreferences sp){
        shuffleHistory.clear();
        if(playMode!=MODE_SHUFFLE||queue.isEmpty())return;
        try{
            JSONArray saved=new JSONArray(sp.getString("shuffle_history","[]"));
            ArrayList<String> validQueue=queueUris();
            String current=queue.get(index).toString();
            for(int i=0;i<saved.length();i++){
                String uri=saved.optString(i,"");
                if(!uri.isEmpty()&&!uri.equals(current)&&validQueue.contains(uri))
                    ShuffleHistoryPolicy.record(shuffleHistory,uri);
            }
        }catch(JSONException ignored){}
    }
    private ArrayList<String> queueUris(){
        ArrayList<String> values=new ArrayList<>();
        for(Uri uri:queue)values.add(uri.toString());
        return values;
    }
    private boolean safeIsPlaying(){try{return player!=null&&player.isPlaying();}catch(IllegalStateException e){return false;}}
    private void restorePlaybackState(){
        android.content.SharedPreferences sp=getSharedPreferences(PREF,0);
        queueSource=sp.getString(KEY_SOURCE,SOURCE_LOCAL);
        if(!SOURCE_ONLINE.equals(queueSource))queueSource=SOURCE_LOCAL;
        // Migrasi sekali dari antrean lama: pisahkan URL Audius dari file lokal.
        if(!sp.contains(KEY_LOCAL_URIS)&&!sp.contains(KEY_ONLINE_URIS)){
            migrateLegacyQueues(sp);
            queueSource=sp.getString(KEY_SOURCE,SOURCE_LOCAL);
        }
        int storedIndex=Math.max(0,sp.getInt("queue_index",0));
        String storedCurrentUri=null;
        boolean queueFiltered=false;
        try{
            java.util.HashMap<String,String> known=knownNames();
            java.util.HashSet<String> perm=persistedReadable();
            String sourceUris=SOURCE_ONLINE.equals(queueSource)?sp.getString(KEY_ONLINE_URIS,"[]"):sp.getString(KEY_LOCAL_URIS,"[]");
            String legacyOrActive=sp.getString("queue_json","[]");
            JSONArray arr=new JSONArray(sp.contains(SOURCE_ONLINE.equals(queueSource)?KEY_ONLINE_URIS:KEY_LOCAL_URIS)?sourceUris:legacyOrActive);
            if(storedIndex<arr.length())storedCurrentUri=arr.optString(storedIndex,null);
            for(int i=0;i<arr.length();i++){
                String us=arr.getString(i);Uri u=Uri.parse(us);
                if(quickAccess(u,perm)){
                    queue.add(u);String nm=known.get(us);names.add(nm!=null?nm:resolveName(u));
                }else queueFiltered=true;
            }
        }catch(JSONException ignored){queue.clear();names.clear();queueFiltered=true;}
        index=0;
        if(!queue.isEmpty()){
            int restoredIndex=-1;
            if(storedCurrentUri!=null){
                for(int i=0;i<queue.size();i++)if(storedCurrentUri.equals(queue.get(i).toString())){restoredIndex=i;break;}
            }
            index=restoredIndex>=0?restoredIndex:Math.min(storedIndex,queue.size()-1);
        }
        if(queueFiltered){
            // Stored shuffle indexes refer to the old queue. Rebuild rather than applying stale indexes.
            shuffleBag.clear();
            if(playMode==MODE_SHUFFLE&&queue.size()>1)rebuildShuffleBag();
        }else restoreShuffleBag(sp);
        if(queueFiltered)shuffleHistory.clear();
        else restoreShuffleHistory(sp);
        restorePositionMs=restoredIndexStillPresent(storedCurrentUri)?Math.max(0,sp.getInt("position_ms",0)):0;
        // Pemulihan selalu dimulai dalam keadaan jeda. Sinkronkan juga status UI
        // agar tombol Play/Pause tidak tertinggal menampilkan "Playing" setelah proses dibuat ulang.
        playbackRequested=false;resumeOnFocusGain=false;
        persistPlaybackState();
    }
    private boolean restoredIndexStillPresent(String uri){
        if(uri==null)return false;
        for(Uri u:queue)if(uri.equals(u.toString()))return true;
        return false;
    }
    private int safeStoredQueueSize(android.content.SharedPreferences sp){try{return new JSONArray(sp.getString("queue_json","[]")).length();}catch(JSONException e){return 0;}}
    @Override public IBinder onBind(Intent i){return null;}
    @Override public void onDestroy(){MusicNow.listener=null;
        // Mark teardown first: callbacks racing with release must become no-ops.
        destroyed=true;
        stateHandler.removeCallbacksAndMessages(null);
        // Jangan hapus sleep_at saat teardown: Android dapat menghentikan service karena tekanan memori.
        // Jika service dibuat ulang, restoreSleepTimer() akan melanjutkan sisa waktunya.
        persistPlaybackState();playbackRequested=false;resumeOnFocusGain=false;
        releasePlayer();
        if(mediaSession!=null){try{mediaSession.setActive(false);mediaSession.release();}catch(RuntimeException ignored){}mediaSession=null;}
        unregisterAudioBecomingNoisyReceiver();
        if(audio!=null&&Build.VERSION.SDK_INT>=23&&outputDeviceCallback!=null){
            try{audio.unregisterAudioDeviceCallback(outputDeviceCallback);}catch(IllegalArgumentException ignored){}
            outputDeviceCallback=null;
        }
        // Use the same idempotent cleanup path as Pause/Stop/playlist completion.
        // This also clears delayed-focus and ducking flags during service teardown.
        abandonFocus();
        focusRequest=null;
        RUNNING=false;if(INSTANCE==this)INSTANCE=null;
        dispatchPlaybackStateChanged();
        KxMusicBubble.update(this);
        super.onDestroy();
    }
}
