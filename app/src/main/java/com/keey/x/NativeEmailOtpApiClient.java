package com.keey.x;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** HTTPS-only email OTP transport. The server must rate-limit, expire, and single-use challenges. */
public final class NativeEmailOtpApiClient {
    public interface ConnectionFactory { HttpURLConnection open(URL url) throws Exception; }
    public interface Backend {
        Challenge requestCode(String email) throws Exception;
        NativeAccountAuthCoordinator.SessionGrant verifyCode(String challengeId, String code) throws Exception;
    }
    public static final class Challenge {
        public final String challengeId;
        public final long expiresAtEpochSeconds;
        Challenge(String id, long expiry) { challengeId = id; expiresAtEpochSeconds = expiry; }
    }
    private static final int LIMIT = 16 * 1024;
    private final String requestEndpoint, verifyEndpoint;
    private final ConnectionFactory connections;

    public NativeEmailOtpApiClient(String requestEndpoint, String verifyEndpoint) {
        this(requestEndpoint, verifyEndpoint, u -> (HttpURLConnection) u.openConnection());
    }
    NativeEmailOtpApiClient(String requestEndpoint, String verifyEndpoint, ConnectionFactory factory) {
        requireHttps(requestEndpoint); requireHttps(verifyEndpoint);
        if (factory == null) throw new IllegalArgumentException("Connection factory wajib tersedia");
        this.requestEndpoint=requestEndpoint; this.verifyEndpoint=verifyEndpoint; this.connections=factory;
    }
    public Challenge requestCode(String email) {
        if (!validEmail(email)) return null;
        try {
            JSONObject body=new JSONObject(); body.put("email", email.trim());
            JSONObject response=post(requestEndpoint, body);
            if (response==null) return null;
            String id=response.getString("challenge_id"); long expiry=response.getLong("expires_at");
            if (blank(id) || id.length()>256 || hasBreak(id) || expiry<=0) return null;
            return new Challenge(id, expiry);
        } catch(Exception e) { return null; }
    }
    public NativeAccountAuthCoordinator.SessionGrant verifyCode(String challengeId, String code) {
        if (blank(challengeId)||challengeId.length()>256||hasBreak(challengeId)||code==null||!code.matches("[0-9]{6,8}")) return null;
        try {
            JSONObject body=new JSONObject(); body.put("challenge_id",challengeId); body.put("code",code);
            JSONObject r=post(verifyEndpoint,body); if(r==null)return null;
            String account=r.getString("account_id"), access=r.getString("access_token");
            String refresh=r.optString("refresh_token",null); long expiry=r.getLong("expires_at");
            if(blank(account)||blank(access)||account.length()>256||access.length()>8192||hasBreak(account)||hasBreak(access)||expiry<=0
                    ||(refresh!=null&&(blank(refresh)||refresh.length()>8192||hasBreak(refresh)))) return null;
            return new NativeAccountAuthCoordinator.SessionGrant(account,access,refresh,expiry);
        } catch(Exception e) { return null; }
    }
    private JSONObject post(String endpoint, JSONObject payload) throws Exception {
        HttpURLConnection c=null;
        try {
            c=connections.open(new URL(endpoint)); c.setRequestMethod("POST"); c.setConnectTimeout(10000); c.setReadTimeout(10000);
            c.setInstanceFollowRedirects(false); c.setUseCaches(false); c.setDoOutput(true);
            c.setRequestProperty("Accept","application/json"); c.setRequestProperty("Content-Type","application/json; charset=utf-8"); c.setRequestProperty("Cache-Control","no-store");
            byte[] data=payload.toString().getBytes(StandardCharsets.UTF_8); c.setFixedLengthStreamingMode(data.length);
            try(java.io.OutputStream out=c.getOutputStream()){out.write(data);} if(c.getResponseCode()!=200)return null;
            try(InputStream in=c.getInputStream();ByteArrayOutputStream out=new ByteArrayOutputStream()){
                byte[] b=new byte[1024];int n,total=0;while((n=in.read(b))!=-1){total+=n;if(total>LIMIT)return null;out.write(b,0,n);}
                return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            }
        } finally { if(c!=null)c.disconnect(); }
    }
    private static void requireHttps(String s){if(s==null||!s.startsWith("https://")||s.length()>2048)throw new IllegalArgumentException("Endpoint OTP wajib HTTPS");}
    private static boolean validEmail(String s){return s!=null&&s.length()<=254&&s.trim().matches("(?i)[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+");}
    private static boolean blank(String s){return s==null||s.trim().isEmpty();}
    private static boolean hasBreak(String s){return s.indexOf('\r')>=0||s.indexOf('\n')>=0;}
}
