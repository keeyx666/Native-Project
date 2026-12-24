package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;
import static org.junit.Assert.*;

public class PesdbReleasePackIndexTest {
    private static byte[] bytes(String s){return s.getBytes(StandardCharsets.UTF_8);}
    private static String sha(byte[] b)throws Exception{
        byte[] d=MessageDigest.getInstance("SHA-256").digest(b);StringBuilder s=new StringBuilder();
        for(byte x:d)s.append(String.format(Locale.ROOT,"%02x",x&255));return s.toString();
    }
    private static byte[] mappings(String id)throws Exception{
        JSONObject row=new JSONObject().put("game_player_id","12345").put("game_player_serial",7)
                .put("pesdb_card_id",id).put("player_name","Example Player")
                .put("source_url","https://pesdb.net/efootball/players/example-"+id)
                .put("evidence","Nama dan klub cocok pada halaman pemain PESDB.")
                .put("verification_status","verified").put("verified_at","2026-12-24");
        return bytes(new JSONObject().put("schema_version",1).put("dataset_version","1.0.0")
                .put("mappings",new JSONArray().put(row)).toString());
    }
    private static void entry(ZipOutputStream z,String n,byte[] b)throws Exception{z.putNextEntry(new ZipEntry(n));z.write(b);z.closeEntry();}
    private static File archive(byte[] map,String hash)throws Exception{
        File f=File.createTempFile("pesdb-pack",".zip");
        JSONObject m=new JSONObject().put("schema_version",1).put("dataset_version","1.0.0")
                .put("mapping_count",1).put("mappings_file","mappings.json").put("mappings_sha256",hash)
                .put("photos_count",0).put("photos",new JSONArray());
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){
            entry(z,"pesdb/manifest.json",bytes(m.toString()));entry(z,"pesdb/mappings.json",map);
        }return f;
    }
    @Test public void acceptsValidArchiveAndRejectsBadMappingChecksum()throws Exception{
        byte[] map=mappings("123456");File ok=archive(map,sha(map)),bad=archive(map,"0".repeat(64));
        try{
            PesdbReleasePackIndex.validateArchive(ok);
            try{PesdbReleasePackIndex.validateArchive(bad);fail("checksum salah harus ditolak");}
            catch(java.io.IOException e){assertTrue(e.getMessage().contains("Checksum"));}
        }finally{ok.delete();bad.delete();}
    }
    @Test public void rejectsUnverifiedAndDuplicateProviderMappings()throws Exception{
        JSONObject root=new JSONObject(new String(mappings("123456"),StandardCharsets.UTF_8));
        JSONObject row=root.getJSONArray("mappings").getJSONObject(0);
        row.put("verification_status","candidate");
        try{PesdbReleasePackIndex.parseMappings(root);fail("candidate harus ditolak");}
        catch(java.io.IOException e){assertTrue(e.getMessage().contains("validasi"));}
        row.put("verification_status","verified");
        root.getJSONArray("mappings").put(new JSONObject(row.toString()).put("game_player_id","12346"));
        try{PesdbReleasePackIndex.parseMappings(root);fail("provider duplicate harus ditolak");}
        catch(java.io.IOException e){assertTrue(e.getMessage().contains("lebih dari satu"));}
    }
    @Test public void rejectsArchiveEntriesOutsidePesdbRoot()throws Exception{
        byte[] map=mappings("123456");File f=File.createTempFile("pesdb-path",".zip");
        JSONObject m=new JSONObject().put("schema_version",1).put("dataset_version","1.0.0")
                .put("mapping_count",1).put("mappings_file","mappings.json").put("mappings_sha256",sha(map))
                .put("photos_count",0).put("photos",new JSONArray());
        try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(f))){
            entry(z,"pesdb/manifest.json",bytes(m.toString()));entry(z,"pesdb/mappings.json",map);entry(z,"../outside.txt",bytes("bad"));
        }
        try{PesdbReleasePackIndex.validateArchive(f);fail("path traversal harus ditolak");}
        catch(java.io.IOException e){assertTrue(e.getMessage().contains("Path arsip"));}
        finally{f.delete();}
    }
}
