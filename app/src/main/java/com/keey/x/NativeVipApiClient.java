package com.keey.x;

import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** HTTPS-only authenticated client for signed VIP entitlement. */
public final class NativeVipApiClient {
    private static final int CONNECT_TIMEOUT_MS=10000,READ_TIMEOUT_MS=10000,MAX_RESPONSE_BYTES=16384;
    public interface ConnectionFactory { HttpURLConnection open(URL url)throws Exception; }
    private final String endpoint;
    private final ConnectionFactory connectionFactory;
    public NativeVipApiClient(String endpoint){this(endpoint,url->(HttpURLConnection)url.openConnection());}
    NativeVipApiClient(String endpoint,ConnectionFactory factory){
        if(endpoint==null||!endpoint.startsWith("https://")||factory==null)throw new IllegalArgumentException("Endpoint VIP wajib HTTPS");
        this.endpoint=endpoint;connectionFactory=factory;
    }
    public NativeVipEntitlement.EntitlementResponse fetch(String token){
        if(token==null||token.trim().isEmpty()||token.indexOf('\r')>=0||token.indexOf('\n')>=0)return null;
        HttpURLConnection c=null;
        try{
            c=connectionFactory.open(new URL(endpoint));c.setRequestMethod("GET");c.setConnectTimeout(CONNECT_TIMEOUT_MS);c.setReadTimeout(READ_TIMEOUT_MS);
            c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("Accept","application/json");
            c.setRequestProperty("Authorization","Bearer "+token);c.setRequestProperty("Cache-Control","no-store");
            if(c.getResponseCode()!=HttpURLConnection.HTTP_OK)return null;
            JSONObject j=new JSONObject(readLimited(c.getInputStream()));
            String account=j.getString("account_id");boolean active=j.getBoolean("active");long expiry=j.getLong("expires_at");
            String tier=j.isNull("tier")?null:j.getString("tier");String legacy=j.optString("signature","");String tierSig=j.optString("tier_signature","");
            if(account.trim().isEmpty()||expiry<=0||tierSig.trim().isEmpty())return null;
            return new NativeVipEntitlement.EntitlementResponse(account,active,tier,expiry,legacy,tierSig);
        }catch(Exception e){return null;}finally{if(c!=null)c.disconnect();}
    }
    private static String readLimited(InputStream input)throws Exception{
        try(InputStream in=input;ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] buf=new byte[2048];int total=0,n;while((n=in.read(buf))!=-1){total+=n;if(total>MAX_RESPONSE_BYTES)throw new IllegalArgumentException("Respons VIP terlalu besar");out.write(buf,0,n);}
            return new String(out.toByteArray(),StandardCharsets.UTF_8);
        }
    }
}
