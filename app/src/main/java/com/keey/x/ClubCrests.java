package com.keey.x;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Logo klub dari FootyLogos (www.footylogos.com).
 *
 * Logo tidak dibundel di APK. Saat sebuah layar butuh logo, perangkat mengunduh PNG penuh
 * dari assets.footylogos.com (cadangan: pratinjau 320 px), menyimpannya HD (maks. 512 px) di cache
 * privat aplikasi, lalu mendekodenya seukuran yang dibutuhkan layar (128 px untuk logo kecil di
 * daftar, 512 px untuk logo besar; 256 px di mode ringan) supaya hemat memori. Peta ID klub → slug ada di
 * assets/club-logos/footylogos-slugs.json; pengguna bisa menimpa slug per klub.
 */
public final class ClubCrests {
    private static final String PREFS = "kx_crests";
    private static final String KEY_ENABLED = "enabled";
    private static final String KEY_OVERRIDE = "slug_";
    private static final String KEY_MISS = "miss_";
    private static final long MISS_RETRY_MS = 3L * 24 * 60 * 60 * 1000;
    private static final int MAX_BYTES = 4 * 1024 * 1024;
    private static final int TARGET_PX = 512;
    private static final int SMALL_PX = 128;
    private static ClubCrests instance;

    private final Context app;
    private final SharedPreferences prefs;
    private final Map<String, List<String>> slugs = new HashMap<>();
    private final LruCache<Long, Bitmap> memory;
    private final ExecutorService pool = Executors.newFixedThreadPool(2);
    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<Long, Long> inflight = new HashMap<>();
    private final ClubAssetGeneration generations = new ClubAssetGeneration();
    private final Map<CrestView, CrestRequest> waiting = new WeakHashMap<>();
    private final Map<Long, FetchRequest> fetchWaiters = new HashMap<>();
    private static final class CrestRequest {
        final long clubId, generation; final String name;
        CrestRequest(long clubId, long generation, String name) {
            this.clubId=clubId; this.generation=generation; this.name=name==null?"":name;
        }
    }
    private static final class FetchRequest {
        final long generation;
        final List<java.util.function.Consumer<Bitmap>> callbacks = new ArrayList<>();
        FetchRequest(long generation) { this.generation=generation; }
    }

    public static synchronized ClubCrests get(Context c) {
        if (instance == null) instance = new ClubCrests(c.getApplicationContext());
        return instance;
    }

    private ClubCrests(Context app) {
        this.app = app;
        this.prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        int cacheKb = KxPerf.lite(app)
                ? (int) Math.min(4 * 1024, Runtime.getRuntime().maxMemory() / 1024 / 24)
                : (int) Math.min(12 * 1024, Runtime.getRuntime().maxMemory() / 1024 / 16);
        this.memory = new LruCache<Long, Bitmap>(Math.max(2048, cacheKb)) {
            @Override protected int sizeOf(Long key, Bitmap value) { return value.getByteCount() / 1024; }
        };
        loadSlugTable();
    }

    private void loadSlugTable() {
        try (InputStream in = app.getAssets().open("club-logos/footylogos-slugs.json")) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            JSONObject root = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
            JSONObject map = root.optJSONObject("slugs");
            if (map == null) return;
            java.util.Iterator<String> it = map.keys();
            while (it.hasNext()) {
                String id = it.next();
                JSONArray arr = map.optJSONArray(id);
                List<String> list = new ArrayList<>();
                if (arr != null) for (int i = 0; i < arr.length(); i++) {
                    String s = arr.optString(i, "");
                    if (isSlug(s)) list.add(s);
                }
                if (!list.isEmpty()) slugs.put(id, list);
            }
        } catch (Exception ignored) {
            // Tanpa tabel slug, klub tetap mendapat lambang cadangan.
        }
    }

    // ------------------------------------------------------------------ pengaturan

    /** Klub aktif (save yang terbuka); dipakai logo samar di dialog & overlay musik seperti index.html. */
    public static volatile long activeClub = -1;
    public static volatile String activeName = "";

    /** Logo yang sudah ada di memori (tanpa memuat apa pun), atau null. */
    public Bitmap peek(long clubId) {
        if (clubId <= 0) return null;
        Bitmap b = memory.get(clubId * 4 + 1);
        return b != null ? b : memory.get(clubId * 4);
    }

    private long generation(long clubId) { return generations.current(clubId); }
    private long invalidateGeneration(long clubId) { return generations.invalidate(clubId); }
    private boolean isGenerationCurrent(long clubId, long expected) { return generations.isCurrent(clubId, expected); }
    private synchronized void writeCacheIfCurrent(long clubId, long expected, Bitmap bitmap) {
        if (bitmap == null || !isGenerationCurrent(clubId, expected)) return;
        File target=cacheFile(clubId), temp=new File(target.getParentFile(),target.getName()+"."+expected+".tmp");
        try (FileOutputStream out = new FileOutputStream(temp)) {
            if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
                //noinspection ResultOfMethodCallIgnored
                temp.delete();
                return;
            }
            out.getFD().sync();
        } catch (Exception ignored) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return;
        }
        if (temp.length() > MAX_BYTES || !isGenerationCurrent(clubId, expected)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
            return;
        }
        if (!temp.renameTo(target)) {
            //noinspection ResultOfMethodCallIgnored
            temp.delete();
        }
    }
    public boolean enabled() { return prefs.getBoolean(KEY_ENABLED, true); }

    public void setEnabled(boolean on) { prefs.edit().putBoolean(KEY_ENABLED, on).apply(); }

    public String override(long clubId) { return prefs.getString(KEY_OVERRIDE + clubId, ""); }

    /** Slug FootyLogos manual (mis. "fc-barcelona"); kosong = otomatis. */
    public void setOverride(long clubId, String slug) {
        String s = slug == null ? "" : slug.trim().toLowerCase(Locale.ROOT);
        if (s.startsWith("https://www.footylogos.com/logos/")) s = s.substring("https://www.footylogos.com/logos/".length());
        if (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if(!s.isEmpty()&&!isSlug(s))throw new IllegalArgumentException("Slug FootyLogos tidak valid");
        synchronized(this){
            invalidateGeneration(clubId);
            SharedPreferences.Editor e=prefs.edit();
            if(s.isEmpty())e.remove(KEY_OVERRIDE+clubId);else e.putString(KEY_OVERRIDE+clubId,s);
            e.remove(KEY_MISS+clubId).apply();
            memory.remove(clubId*4);memory.remove(clubId*4+1);
            //noinspection ResultOfMethodCallIgnored
            cacheFile(clubId).delete();
        }
    }

    public int cachedCount() {
        File[] f = dir().listFiles();
        return f == null ? 0 : f.length;
    }

    public void clearCache() {
        Set<Long> affected=new HashSet<>();
        synchronized(inflight){affected.addAll(inflight.keySet());}
        synchronized(waiting){for(CrestRequest request:waiting.values())affected.add(request.clubId);}
        synchronized(fetchWaiters){affected.addAll(fetchWaiters.keySet());}
        File[] existing=dir().listFiles();
        if(existing!=null)for(File file:existing){String name=file.getName();if(name.endsWith(".png"))try{
            affected.add(Long.parseLong(name.substring(0,name.length()-4)));
        }catch(NumberFormatException ignored){}}
        synchronized(this){
            for(Long id:affected)invalidateGeneration(id);
            memory.evictAll();
            File[] f=dir().listFiles();if(f!=null)for(File x:f){//noinspection ResultOfMethodCallIgnored
                x.delete();
            }
            SharedPreferences.Editor e=prefs.edit();
            for(String k:prefs.getAll().keySet())if(k.startsWith(KEY_MISS))e.remove(k);
            e.apply();
        }
    }

    // ------------------------------------------------------------------ pemuatan

    /** Pasang logo ke view: cache memori → cache disk → unduh FootyLogos. */
    public void bind(CrestView view, long clubId, String name) {
        view.setClub(clubId, name);
        if (clubId <= 0) return;
        final int target = targetFor(view);
        final long key = clubId * 4 + (target > SMALL_PX ? 1 : 0);
        final boolean preferPatchPack = override(clubId).isEmpty()
                && Pes18TeamFlagPack.hasEmbeddedPack(app);
        // Reuse decoded bitmaps even when the bundled PES18 flag pack is present. The pack remains
        // the first disk/network source on a cold cache, but must not force a decode on every bind.
        Bitmap hit = memory.get(key);
        // Logo resolusi besar juga dapat dipakai untuk view kecil tanpa decode disk kedua.
        if (hit == null && target <= SMALL_PX) hit = memory.get(clubId * 4 + 1);
        if (hit != null) { view.setCrest(clubId, hit); return; }
        final long requestGeneration=generation(clubId);
        synchronized(waiting){waiting.put(view,new CrestRequest(clubId,requestGeneration,name));}
        synchronized(inflight){
            Long active=inflight.get(clubId);
            if(active!=null&&active==requestGeneration)return;
            inflight.put(clubId,requestGeneration);
        }
        final boolean network = enabled();
        pool.execute(() -> {
            Bitmap b = null;
            try {
                if (preferPatchPack) b = readTeamFlagPack(clubId, target, requestGeneration);
                if (b == null) {
                    b = memory.get(key);
                    if (b == null && target <= SMALL_PX) b = memory.get(clubId * 4 + 1);
                }
                if (b == null) b = readDisk(clubId, target);
                if (b == null && !preferPatchPack && override(clubId).isEmpty()) {
                    b = readTeamFlagPack(clubId, target, requestGeneration);
                }
                if (b == null && network && !recentlyMissed(clubId)) {
                    b = download(clubId, name, requestGeneration);
                    if (b == null) prefs.edit().putLong(KEY_MISS + clubId, System.currentTimeMillis()).apply();
                    else {
                        Bitmap sized = readDisk(clubId, target);
                        if (sized != null) b = sized;
                    }
                }
            } catch (Throwable ignored) {
                b = null;
            }
            final Bitmap result=isGenerationCurrent(clubId,requestGeneration)?b:null;
            if(result!=null)synchronized(this){if(isGenerationCurrent(clubId,requestGeneration))memory.put(key,result);}
            main.post(()->{
                synchronized(inflight){Long active=inflight.get(clubId);if(active!=null&&active==requestGeneration)inflight.remove(clubId);}
                List<CrestView> targets=new ArrayList<>();
                synchronized(waiting){
                    java.util.Iterator<Map.Entry<CrestView,CrestRequest>> it=waiting.entrySet().iterator();
                    while(it.hasNext()){
                        Map.Entry<CrestView,CrestRequest> entry=it.next();CrestRequest request=entry.getValue();
                        if(request.clubId==clubId&&request.generation==requestGeneration){targets.add(entry.getKey());it.remove();}
                    }
                }
                if(result!=null)for(CrestView targetView:targets)targetView.setCrest(clubId,result);
                if(!isGenerationCurrent(clubId,requestGeneration))retryWaiting(clubId);
            });
        });
    }

    /** Muat logo (cache memori → cache disk → unduh) di latar, lalu kirim ke semua pemanggil. */
    public void fetch(final long clubId, final String name, final java.util.function.Consumer<Bitmap> done) {
        if (clubId <= 0) {
            main.post(() -> done.accept(null));
            return;
        }

        final long observedGeneration=generation(clubId);
        final boolean preferPatchPack = override(clubId).isEmpty()
                && Pes18TeamFlagPack.hasEmbeddedPack(app);
        // Warm memory cache always wins after the first validated pack/network decode.
        Bitmap cached = memory.get(clubId * 4 + 1);
        if (cached == null) cached = memory.get(clubId * 4);
        if(cached!=null){final Bitmap hit=cached;main.post(()->{
            try{done.accept(isGenerationCurrent(clubId,observedGeneration)?hit:null);}catch(RuntimeException ignored){}
        });return;}
        final long requestGeneration=generation(clubId);
        final FetchRequest flight;boolean launch;
        synchronized(fetchWaiters){
            FetchRequest request=fetchWaiters.get(clubId);launch=request==null||request.generation!=requestGeneration;
            if(launch){request=new FetchRequest(requestGeneration);fetchWaiters.put(clubId,request);}
            flight=request;flight.callbacks.add(done);
        }
        if(!launch)return;

        pool.execute(() -> {
            Bitmap b = null;
            try {
                if (preferPatchPack) b = readTeamFlagPack(clubId, TARGET_PX / 2, requestGeneration);
                if (b == null) {
                    b = memory.get(clubId * 4 + 1);
                    if (b == null) b = memory.get(clubId * 4);
                }
                if (b == null) b = readDisk(clubId, TARGET_PX / 2);
                if (b == null && !preferPatchPack && override(clubId).isEmpty()) {
                    b = readTeamFlagPack(clubId, TARGET_PX / 2, requestGeneration);
                }
                if (b == null && enabled() && !recentlyMissed(clubId)) {
                    b = download(clubId, name, requestGeneration);
                    if (b == null) {
                        prefs.edit().putLong(KEY_MISS + clubId, System.currentTimeMillis()).apply();
                    } else {
                        Bitmap sized = readDisk(clubId, TARGET_PX / 2);
                        if (sized != null) b = sized;
                    }
                }
            } catch (Throwable ignored) {
                b = null;
            }
            final Bitmap result=isGenerationCurrent(clubId,requestGeneration)?b:null;
            if(result!=null)synchronized(this){if(isGenerationCurrent(clubId,requestGeneration))memory.put(clubId*4+1,result);}
            main.post(()->{
                synchronized(fetchWaiters){if(fetchWaiters.get(clubId)==flight)fetchWaiters.remove(clubId);}
                for(java.util.function.Consumer<Bitmap> callback:flight.callbacks){
                    if(callback==null)continue;try{callback.accept(result);}catch(RuntimeException ignored){}
                }
            });
        });
    }

    private void retryWaiting(long clubId) {
        List<CrestView> retry=new ArrayList<>();
        synchronized(waiting){for(Map.Entry<CrestView,CrestRequest> entry:waiting.entrySet()){
            CrestRequest request=entry.getValue();
            if(request.clubId==clubId&&request.generation==generation(clubId))retry.add(entry.getKey());
        }}
        for(CrestView view:retry){String name;synchronized(waiting){CrestRequest request=waiting.get(view);name=request==null?"":request.name;}
            bind(view,clubId,name);
        }
    }
    private boolean recentlyMissed(long clubId) {
        long at = prefs.getLong(KEY_MISS + clubId, 0L);
        return at > 0 && System.currentTimeMillis() - at < MISS_RETRY_MS;
    }

    private File dir() {
        File d = new File(app.getFilesDir(), "crests");
        if (!d.exists()) //noinspection ResultOfMethodCallIgnored
            d.mkdirs();
        return d;
    }

    private File cacheFile(long clubId) { return new File(dir(), clubId + ".png"); }

    /** Berkas logo di cache disk (bisa belum ada). Dipakai tombol volume melayang. */
    public File cachedFile(long clubId) { return cacheFile(clubId); }

    /** Ukuran dekode yang cukup untuk view ini (px). Logo kecil 128 px; besar 512 px (256 px di mode ringan). */
    private int targetFor(CrestView v) {
        android.view.ViewGroup.LayoutParams lp = v.getLayoutParams();
        int need = Math.max(lp == null ? 0 : Math.max(lp.width, lp.height), Math.max(v.getWidth(), v.getHeight()));
        if (need <= SMALL_PX) return SMALL_PX;
        return KxPerf.lite(app) ? TARGET_PX / 2 : TARGET_PX;
    }

    private Bitmap readTeamFlagPack(long clubId, int target, long requestGeneration) {
        File flag = Pes18TeamFlagPack.find(app, clubId);
        if (flag == null || !flag.isFile()) return null;
        Bitmap decoded = readBitmapFile(flag, target);
        if (decoded != null) writeCacheIfCurrent(clubId, requestGeneration, decoded);
        return decoded;
    }

    private Bitmap readBitmapFile(File f, int target) {
        if (f == null || !f.isFile()) return null;
        long length = f.length();
        if (length <= 0 || length > MAX_BYTES) {
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
        if (!ClubImageValidation.validBounds(bounds.outWidth, bounds.outHeight)) return null;
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        return BitmapFactory.decodeFile(f.getAbsolutePath(), o);
    }

    private Bitmap readDisk(long clubId, int target) {
        File f = cacheFile(clubId);
        if (!f.isFile()) return null;
        long length = f.length();
        if (length <= 0 || length > MAX_BYTES) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            return null;
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(f.getAbsolutePath(), bounds);
        if (!ClubImageValidation.validBounds(bounds.outWidth, bounds.outHeight)) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
            return null;
        }
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= target) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap decoded = BitmapFactory.decodeFile(f.getAbsolutePath(), o);
        if (decoded == null) {
            //noinspection ResultOfMethodCallIgnored
            f.delete();
        }
        return decoded;
    }

    /** Urutan slug yang dicoba: manual → tabel terverifikasi → turunan nama klub. */
    public List<String> candidates(long clubId, String name) {
        LinkedHashSet<String> out = new LinkedHashSet<>();
        String manual = override(clubId);
        if (isSlug(manual)) out.add(manual);
        if (ClubSlugPolicy.isReserveTeam(clubId)) return new ArrayList<>(out);
        List<String> table = slugs.get(String.valueOf(clubId));
        if (table != null) out.addAll(table);
        if (out.isEmpty()) {
            String base = slugify(SeasonData.cleanClubName(name));
            if (base.length() >= 3) {
                out.add(base);
                out.add(base + "-fc");
                out.add("fc-" + base);
            }
        }
        return new ArrayList<>(out);
    }

    private Bitmap download(long clubId, String name, long requestGeneration) {
        for (String slug : candidates(clubId, name)) {
            // PNG penuh dulu supaya logo tetap HD; pratinjau 320 px hanya cadangan.
            String[] urls = {
                "https://assets.footylogos.com/logos/" + slug + "/" + slug + "-logo-footylogos.png",
                "https://assets.footylogos.com/previews/" + slug + "/" + slug + "-logo-footylogos-320.webp"
            };
            for (String u : urls) {
                byte[] data = fetch(u);
                if (data == null) continue;
                Bitmap b = decodeScaled(data);
                if (b == null) continue;
                writeCacheIfCurrent(clubId,requestGeneration,b);
                return isGenerationCurrent(clubId,requestGeneration)?b:null;
            }
        }
        return null;
    }

    private static byte[] fetch(String url) {
        HttpURLConnection c = null;
        try {
            URL requested=new URL(url);if(!ClubImageValidation.isAllowedImageUrl(requested))return null;
            c=(HttpURLConnection)requested.openConnection();
            c.setConnectTimeout(8000);
            c.setReadTimeout(12000);
            c.setInstanceFollowRedirects(true);
            c.setRequestProperty("User-Agent", "KeeyX-Android/1.0 (+https://www.footylogos.com)");
            c.setRequestProperty("Accept", "image/webp,image/png,image/*");
            if(c.getResponseCode()!=200||!ClubImageValidation.isAllowedImageUrl(c.getURL()))return null;
            int declaredLength=c.getContentLength();if(declaredLength>MAX_BYTES)return null;
            String type = c.getContentType();
            if (type != null && !type.toLowerCase(Locale.ROOT).startsWith("image/")) return null;
            try (InputStream in = c.getInputStream()) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buf = new byte[16384];
                int n;
                while ((n = in.read(buf)) > 0) {
                    if (out.size() + n > MAX_BYTES) return null;
                    out.write(buf, 0, n);
                }
                return out.toByteArray();
            }
        } catch (Exception e) {
            return null;
        } finally {
            if (c != null) c.disconnect();
        }
    }

    private static Bitmap decodeScaled(byte[] data) {
        if (data == null || data.length == 0 || data.length > MAX_BYTES) return null;
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(data, 0, data.length, bounds);
        if (!ClubImageValidation.validBounds(bounds.outWidth, bounds.outHeight)) return null;
        int sample = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= TARGET_PX) sample *= 2;
        BitmapFactory.Options o = new BitmapFactory.Options();
        o.inSampleSize = sample;
        Bitmap b = BitmapFactory.decodeByteArray(data, 0, data.length, o);
        if (b == null) return null;
        int max = Math.max(b.getWidth(), b.getHeight());
        if (max > TARGET_PX) {
            float k = TARGET_PX / (float) max;
            Bitmap s = Bitmap.createScaledBitmap(b, Math.max(1, Math.round(b.getWidth() * k)),
                    Math.max(1, Math.round(b.getHeight() * k)), true);
            if (s != b) b.recycle();
            b = s;
        }
        return b;
    }

    static boolean isSlug(String s) {
        return s != null && s.matches("[a-z0-9]+(-[a-z0-9]+)*") && s.length() <= 80;
    }

    /** "Atlético Madrid" → "atletico-madrid". */
    static String slugify(String name) {
        if (name == null) return "";
        String n = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        n = n.toLowerCase(Locale.ROOT).replace("&", " and ").replaceAll("[^a-z0-9]+", "-");
        return n.replaceAll("^-+|-+$", "");
    }
}
