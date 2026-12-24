package com.keey.x;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream; import java.io.InputStream; import java.net.HttpURLConnection; import java.net.URL; import java.nio.charset.StandardCharsets;

/** HTTPS-only refresh/revoke API. Expected endpoints: POST /v1/auth/refresh and /v1/auth/logout. */
public final class NativeAccountTokenApiClient implements NativeAccountTokenLifecycle.Backend {
    public interface ConnectionFactory { HttpURLConnection open(URL url) throws Exception; }
    private final String refreshUrl, logoutUrl, logoutAllUrl; private final ConnectionFactory factory;
    public NativeAccountTokenApiClient(String refreshUrl,String logoutUrl){this(refreshUrl,logoutUrl,deriveLogoutAllUrl(logoutUrl),u->(HttpURLConnection)u.openConnection());}
    public NativeAccountTokenApiClient(String refreshUrl,String logoutUrl,String logoutAllUrl){this(refreshUrl,logoutUrl,logoutAllUrl,u->(HttpURLConnection)u.openConnection());}
    NativeAccountTokenApiClient(String refreshUrl,String logoutUrl,ConnectionFactory factory){this(refreshUrl,logoutUrl,deriveLogoutAllUrl(logoutUrl),factory);}
    NativeAccountTokenApiClient(String refreshUrl,String logoutUrl,String logoutAllUrl,ConnectionFactory factory){
        if(!https(refreshUrl)||!https(logoutUrl)||!https(logoutAllUrl)||factory==null)throw new IllegalArgumentException("Endpoint token wajib HTTPS");
        this.refreshUrl=refreshUrl;this.logoutUrl=logoutUrl;this.logoutAllUrl=logoutAllUrl;this.factory=factory;
    }
    private static String deriveLogoutAllUrl(String logoutUrl){
        if(logoutUrl==null||!logoutUrl.endsWith("/v1/auth/logout"))throw new IllegalArgumentException("Endpoint logout tidak valid");
        return logoutUrl.substring(0,logoutUrl.length()-"/v1/auth/logout".length())+"/v1/auth/logout-all";
    }
    @Override public NativeAccountTokenLifecycle.TokenGrant refresh(String refreshToken) throws Exception {
        if(blank(refreshToken)||refreshToken.length()>8192)return null;
        JSONObject req=new JSONObject();req.put("refresh_token",refreshToken);
        JSONObject res=post(refreshUrl,req); if(res==null)return null;
        String account=res.optString("account_id",""); String access=res.optString("access_token","");
        String rotated=res.optString("refresh_token",""); long expiry=res.optLong("expires_at",0L);
        if(blank(account)||blank(access)||blank(rotated)||expiry<=0||account.length()>256||access.length()>8192||rotated.length()>8192
                ||lines(account)||lines(access)||lines(rotated))return null;
        return new NativeAccountTokenLifecycle.TokenGrant(account,access,rotated,expiry);
    }
    @Override public boolean revoke(String accessToken,String refreshToken) throws Exception {
        JSONObject req=new JSONObject(); if(!blank(accessToken))req.put("access_token",accessToken); if(!blank(refreshToken))req.put("refresh_token",refreshToken);
        return post(logoutUrl,req,null)!=null;
    }
    @Override public boolean revokeAll(String accessToken) throws Exception {
        if(blank(accessToken)||accessToken.length()>8192)return false;
        JSONObject response=post(logoutAllUrl,new JSONObject(),"Bearer "+accessToken);
        return response!=null&&response.optBoolean("revoked",false);
    }
    private JSONObject post(String endpoint,JSONObject body)throws Exception{return post(endpoint,body,null);}
    private JSONObject post(String endpoint,JSONObject body,String authorization)throws Exception{
        HttpURLConnection c=null;try{c=factory.open(new URL(endpoint));c.setRequestMethod("POST");c.setConnectTimeout(10000);c.setReadTimeout(10000);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setDoOutput(true);c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Content-Type","application/json; charset=utf-8");c.setRequestProperty("Cache-Control","no-store");
            if(!blank(authorization))c.setRequestProperty("Authorization",authorization);
            byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8);c.setFixedLengthStreamingMode(bytes.length);
            try(java.io.OutputStream out=c.getOutputStream()){out.write(bytes);}
            int status=c.getResponseCode();
            if(status==401) throw new NativeAccountTokenLifecycle.InvalidSessionException("Refresh token ditolak server");
            if(status!=200) throw new java.io.IOException("Backend token sementara tidak tersedia (HTTP "+status+")");
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[1024];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>16384)return null;out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));}
        }finally{if(c!=null)c.disconnect();}}
    private static boolean https(String s){return s!=null&&s.startsWith("https://");}
    private static boolean blank(String s){return s==null||s.trim().isEmpty();}
    private static boolean lines(String s){return s.indexOf('\r')>=0||s.indexOf('\n')>=0;}
}
