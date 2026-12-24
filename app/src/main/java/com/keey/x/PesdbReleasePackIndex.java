package com.keey.x;

import android.content.Context;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.*;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Validates the checksum-protected PESDB release pack and resolves save identities. */
final class PesdbReleasePackIndex {
    private static final int SCHEMA = 1, MAX_ENTRIES = 100000;
    private static final int MAX_MANIFEST = 1024 * 1024, MAX_MAPPINGS = 32 * 1024 * 1024;
    private static final int MAX_PHOTO = 8 * 1024 * 1024;
    private static final long MAX_TOTAL = 512L * 1024 * 1024;
    private static final Pattern GAME = Pattern.compile("\\d{1,20}");
    private static final Pattern PROVIDER = Pattern.compile("\\d{4,18}");
    private static final Pattern VERSION = Pattern.compile("\\d+\\.\\d+\\.\\d+");
    private static final Pattern DATE = Pattern.compile("\\d{4}-\\d{2}-\\d{2}");
    private static final Pattern SHA = Pattern.compile("[0-9a-f]{64}");
    private static Map<String,String> index = Collections.emptyMap();
    private static long manifestTime=-1, mappingsTime=-1, manifestSize=-1, mappingsSize=-1;

    private PesdbReleasePackIndex() { }

    /** Called before extraction: an invalid ZIP is never marked installed. */
    static void validateArchive(File archive) throws IOException {
        if (archive == null || !archive.isFile()) throw new IOException("Arsip PESDB tidak ditemukan");
        try (ZipFile zip = new ZipFile(archive)) {
            Map<String,ZipEntry> entries = new HashMap<>();
            ZipEntry me=null, de=null;
            long declared=0;
            Enumeration<? extends ZipEntry> all=zip.entries();
            int count=0;
            while(all.hasMoreElements()) {
                ZipEntry e=all.nextElement();
                if(e.isDirectory()) continue;
                if(++count>MAX_ENTRIES) throw new IOException("Data Pack PESDB memiliki terlalu banyak file");
                String name=e.getName();
                if(!safePath(name)) throw new IOException("Path arsip PESDB tidak aman: "+name);
                if(entries.put(name,e)!=null) throw new IOException("Path arsip PESDB duplikat: "+name);
                if(e.getSize()>0) {
                    declared+=e.getSize();
                    if(declared>MAX_TOTAL) throw new IOException("Ukuran ekstrak Data Pack PESDB melebihi batas");
                }
                if("pesdb/manifest.json".equals(name)) me=e;
                else if("pesdb/mappings.json".equals(name)) de=e;
            }
            if(me==null||de==null) throw new IOException("ZIP wajib berisi pesdb/manifest.json dan pesdb/mappings.json");
            byte[] mb=read(zip.getInputStream(me),MAX_MANIFEST,"manifest PESDB");
            byte[] db=read(zip.getInputStream(de),MAX_MAPPINGS,"mapping PESDB");
            JSONObject manifest=json(mb,"manifest"), mappings=json(db,"mapping");
            validateManifest(manifest,mappings,db);
            Set<String> expected=new HashSet<>(Arrays.asList("pesdb/manifest.json","pesdb/mappings.json"));
            Set<String> mapped=providerIds(mappings), seen=new HashSet<>();
            JSONArray photos=manifest.optJSONArray("photos");
            if(photos==null||manifest.optInt("photos_count",-1)!=photos.length())
                throw new IOException("Daftar/jumlah foto pada manifest PESDB tidak cocok");
            long photoBytes=0;
            for(int i=0;i<photos.length();i++) {
                JSONObject p=photos.optJSONObject(i);
                if(p==null) throw new IOException("Metadata foto PESDB tidak valid");
                String rel=p.optString("path","");
                String leaf=rel.startsWith("photos/")?rel.substring(7):"";
                String id=leaf.replaceFirst("\\.(?i:png|jpg|jpeg|webp)$","");
                String full="pesdb/"+rel, hash=p.optString("sha256","").toLowerCase(Locale.ROOT);
                long size=p.optLong("size",-1);
                if(!leaf.matches("\\d{4,18}\\.(?i:png|jpg|jpeg|webp)")||!mapped.contains(id)||!seen.add(id))
                    throw new IOException("Nama/identitas foto PESDB tidak valid: "+rel);
                if(!SHA.matcher(hash).matches()||size<=0||size>MAX_PHOTO)
                    throw new IOException("Ukuran/checksum foto PESDB tidak valid: "+rel);
                ZipEntry e=entries.get(full);
                if(e==null||!expected.add(full)) throw new IOException("Foto PESDB hilang/duplikat: "+rel);
                byte[] image=read(zip.getInputStream(e),MAX_PHOTO,"foto PESDB");
                if(image.length!=size||!sha(image).equals(hash)) throw new IOException("Checksum foto PESDB gagal: "+rel);
                imageMagic(image,leaf);
                photoBytes+=image.length;
                if(photoBytes>MAX_TOTAL) throw new IOException("Total foto PESDB melebihi batas");
            }
            if(!entries.keySet().equals(expected)) {
                Set<String> extra=new HashSet<>(entries.keySet()); extra.removeAll(expected);
                if(!extra.isEmpty()) throw new IOException("File tak dikenal dalam Data Pack PESDB: "+extra.iterator().next());
            }
        } catch(JSONException e) {
            throw new IOException("Metadata Data Pack PESDB tidak valid: "+e.getMessage(),e);
        }
    }

    static String findProviderCard(Context context,String gameId,long serial) {
        if(context==null||gameId==null||!GAME.matcher(gameId).matches()||serial<0) return "";
        File root=DataPackManager.pesdbFolder(context);
        File mf=new File(root,"manifest.json"), df=new File(root,"mappings.json");
        if(!mf.isFile()||!df.isFile()) return "";
        synchronized(PesdbReleasePackIndex.class) {
            if(manifestTime!=mf.lastModified()||manifestSize!=mf.length()
                    ||mappingsTime!=df.lastModified()||mappingsSize!=df.length()) {
                index=loadFolder(mf,df);
                manifestTime=mf.lastModified(); manifestSize=mf.length();
                mappingsTime=df.lastModified(); mappingsSize=df.length();
            }
            String value=index.get(gameId+":"+serial);
            return value==null?"":value;
        }
    }

    static synchronized void invalidate() {
        index=Collections.emptyMap();
        manifestTime=mappingsTime=manifestSize=mappingsSize=-1;
    }

    private static Map<String,String> loadFolder(File mf,File df) {
        try {
            byte[] mb=read(new FileInputStream(mf),MAX_MANIFEST,"manifest");
            byte[] db=read(new FileInputStream(df),MAX_MAPPINGS,"mapping");
            JSONObject manifest=json(mb,"manifest"), mappings=json(db,"mapping");
            validateManifest(manifest,mappings,db);
            return parseMappings(mappings);
        } catch(Exception ignored) { return Collections.emptyMap(); }
    }

    static Map<String,String> parseMappings(JSONObject mappings) throws IOException {
        JSONArray rows=mappings.optJSONArray("mappings");
        if(rows==null||rows.length()==0||rows.length()>MAX_ENTRIES) throw new IOException("Daftar mapping PESDB kosong/tidak valid");
        Map<String,String> result=new HashMap<>();
        Set<String> provider=new HashSet<>();
        for(int i=0;i<rows.length();i++) {
            JSONObject r=rows.optJSONObject(i);
            if(r==null) throw new IOException("Baris mapping PESDB tidak valid");
            String game=r.optString("game_player_id","").trim();
            String pesdb=r.optString("pesdb_card_id","").trim();
            long serial=r.optLong("game_player_serial",-1);
            String name=r.optString("player_name","").trim(), source=r.optString("source_url","").trim();
            String evidence=r.optString("evidence","").trim(), status=r.optString("verification_status","");
            String date=r.optString("verified_at","");
            if(!GAME.matcher(game).matches()||serial<0||!PROVIDER.matcher(pesdb).matches()
                    ||name.isEmpty()||name.length()>120||evidence.length()<12||!"verified".equals(status)
                    ||!DATE.matcher(date).matches()||!sourceMatches(source,pesdb))
                throw new IOException("Identitas mapping PESDB tidak lolos validasi pada baris "+(i+1));
            if(result.put(game+":"+serial,pesdb)!=null) throw new IOException("ID internal + serial PESDB duplikat");
            if(!provider.add(pesdb)) throw new IOException("PESDB ID dipakai lebih dari satu mapping");
        }
        return result;
    }

    private static void validateManifest(JSONObject m,JSONObject d,byte[] mappingBytes) throws IOException {
        String ver=m.optString("dataset_version",""), hash=m.optString("mappings_sha256","").toLowerCase(Locale.ROOT);
        if(m.optInt("schema_version",-1)!=SCHEMA||!VERSION.matcher(ver).matches()
                ||!"mappings.json".equals(m.optString("mappings_file",""))||!SHA.matcher(hash).matches())
            throw new IOException("Schema/versi manifest PESDB tidak didukung");
        if(!sha(mappingBytes).equals(hash)) throw new IOException("Checksum mappings.json PESDB gagal");
        if(d.optInt("schema_version",-1)!=SCHEMA||!ver.equals(d.optString("dataset_version","")))
            throw new IOException("Versi mapping PESDB tidak sama dengan manifest");
        JSONArray rows=d.optJSONArray("mappings");
        if(rows==null||m.optInt("mapping_count",-1)!=rows.length()) throw new IOException("Jumlah mapping PESDB tidak sama dengan manifest");
        parseMappings(d);
    }

    private static Set<String> providerIds(JSONObject d) throws IOException {
        Set<String> ids=new HashSet<>();
        try {
            JSONArray rows=d.getJSONArray("mappings");
            for(int i=0;i<rows.length();i++) ids.add(rows.getJSONObject(i).optString("pesdb_card_id",""));
            return ids;
        } catch(JSONException e) { throw new IOException("Daftar PESDB ID tidak valid",e); }
    }

    private static boolean sourceMatches(String s,String id) {
        try {
            URL u=new URL(s); String h=u.getHost().toLowerCase(Locale.ROOT);
            return "https".equals(u.getProtocol())&&(h.equals("pesdb.net")||h.equals("www.pesdb.net"))
                    &&Pattern.compile("(?:^|\\D)"+Pattern.quote(id)+"(?:$|\\D)").matcher(u.getPath()+"?"+u.getQuery()).find();
        } catch(Exception e) { return false; }
    }

    private static boolean safePath(String p) {
        if(p==null||!p.startsWith("pesdb/")||p.startsWith("/")||p.contains("\\")) return false;
        for(String part:p.split("/")) if(part.equals(".")||part.equals("..")) return false;
        return true;
    }

    private static void imageMagic(byte[] b,String name) throws IOException {
        String ext=name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        boolean ok=ext.equals("png")&&b.length>=8&&b[0]==(byte)0x89&&b[1]=='P'&&b[2]=='N'&&b[3]=='G'
                &&b[4]==13&&b[5]==10&&b[6]==26&&b[7]==10
                ||(ext.equals("jpg")||ext.equals("jpeg"))&&b.length>=3&&b[0]==(byte)0xff&&b[1]==(byte)0xd8&&b[2]==(byte)0xff
                ||ext.equals("webp")&&b.length>=12&&b[0]=='R'&&b[1]=='I'&&b[2]=='F'&&b[3]=='F'
                &&b[8]=='W'&&b[9]=='E'&&b[10]=='B'&&b[11]=='P';
        if(!ok) throw new IOException("Format foto PESDB tidak sesuai: "+name);
    }

    private static JSONObject json(byte[] b,String label) throws IOException {
        try { return new JSONObject(new String(b,StandardCharsets.UTF_8)); }
        catch(JSONException e) { throw new IOException(label+" bukan JSON valid",e); }
    }

    private static byte[] read(InputStream in,int max,String label) throws IOException {
        try(InputStream input=in;ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] buf=new byte[16384]; int n;
            while((n=input.read(buf))!=-1) {
                if(out.size()+n>max) throw new IOException(label+" melebihi batas ukuran");
                out.write(buf,0,n);
            }
            return out.toByteArray();
        }
    }

    private static String sha(byte[] b) throws IOException {
        try {
            byte[] d=MessageDigest.getInstance("SHA-256").digest(b);
            StringBuilder s=new StringBuilder(64);
            for(byte x:d) s.append(String.format(Locale.ROOT,"%02x",x&255));
            return s.toString();
        } catch(Exception e) { throw new IOException("SHA-256 tidak tersedia",e); }
    }
}
