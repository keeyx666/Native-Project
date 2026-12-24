package com.keey.x;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Resolves the newest stable PESDB data release, independently from APK releases. */
final class PesdbReleaseCatalog {
    private static final String API="https://api.github.com/repos/keeyx666/Native-Project/releases?per_page=50";
    private static final String ASSET="KeeyX-PESDB-Release-Data-Pack.zip";
    private static final Pattern TAG=Pattern.compile("^pesdb-data-v(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})\\.(0|[1-9]\\d{0,8})$");
    private static final int MAX_RESPONSE=2*1024*1024;

    static final class ReleaseInfo {
        final String version,tag,assetUrl;
        final long assetSize;
        ReleaseInfo(String v,String t,String u,long s){version=v;tag=t;assetUrl=u;assetSize=s;}
    }
    private PesdbReleaseCatalog(){}

    static ReleaseInfo fetchLatest() throws IOException {
        HttpURLConnection c=(HttpURLConnection)new URL(API).openConnection();
        c.setConnectTimeout(12000); c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent","KeeyX-Native-PESDB-Pack/1.0");
        c.setRequestProperty("Accept","application/vnd.github+json");
        c.setRequestProperty("X-GitHub-Api-Version","2022-11-28");
        byte[] body;
        try {
            int code=c.getResponseCode();
            if(code!=200) throw new IOException("GitHub Release API membalas HTTP "+code);
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] buf=new byte[8192]; int n;
                while((n=in.read(buf))!=-1){if(out.size()+n>MAX_RESPONSE)throw new IOException("Daftar GitHub Release terlalu besar");out.write(buf,0,n);}
                body=out.toByteArray();
            }
        } finally { c.disconnect(); }
        try {
            JSONArray releases=new JSONArray(new String(body,java.nio.charset.StandardCharsets.UTF_8));
            ReleaseInfo best=null;
            for(int i=0;i<releases.length();i++){
                JSONObject r=releases.optJSONObject(i);
                if(r==null||r.optBoolean("draft",true)||r.optBoolean("prerelease",true)) continue;
                String tag=r.optString("tag_name",""); Matcher m=TAG.matcher(tag);
                if(!m.matches()) continue;
                String version=m.group(1)+"."+m.group(2)+"."+m.group(3);
                JSONArray assets=r.optJSONArray("assets"); if(assets==null) continue;
                for(int j=0;j<assets.length();j++){
                    JSONObject a=assets.optJSONObject(j);
                    if(a==null||!ASSET.equals(a.optString("name",""))) continue;
                    String url=a.optString("browser_download_url",""); long size=a.optLong("size",-1);
                    if(!validAssetUrl(url,tag)||size<=0||size>512L*1024*1024) continue;
                    ReleaseInfo candidate=new ReleaseInfo(version,tag,url,size);
                    if(best==null||compareVersions(candidate.version,best.version)>0) best=candidate;
                }
            }
            if(best==null) throw new IOException("Belum ada PESDB Release Data Pack stabil yang valid di GitHub Releases");
            return best;
        } catch(JSONException e){throw new IOException("Respons GitHub Release bukan JSON valid",e);}
    }

    static int compareVersions(String a,String b){
        String[] x=a.split("\\."),y=b.split("\\.");
        for(int i=0;i<3;i++){long p=Long.parseLong(x[i]),q=Long.parseLong(y[i]);if(p!=q)return p<q?-1:1;}
        return 0;
    }

    static boolean validAssetUrl(String value,String tag){
        try{
            URL u=new URL(value);
            String expected="/keeyx666/Native-Project/releases/download/"+tag+"/"+ASSET;
            return "https".equals(u.getProtocol())&&"github.com".equals(u.getHost().toLowerCase(Locale.ROOT))
                    &&u.getPort()==-1&&u.getUserInfo()==null&&u.getQuery()==null&&u.getRef()==null
                    &&expected.equals(u.getPath());
        }catch(Exception e){return false;}
    }
}
