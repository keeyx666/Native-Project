package com.keey.x;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** HTTPS account-scoped cloud career snapshot transport. Call only from a background executor. */
public final class NativeCareerCloudSyncApi {
    public interface ConnectionFactory { HttpURLConnection open(URL url) throws Exception; }
    public static final class Result {
        public final boolean success, conflict;
        public final long revision;
        public final JSONObject snapshot;
        private Result(boolean ok, boolean conflict, long revision, JSONObject snapshot) {
            this.success=ok; this.conflict=conflict; this.revision=revision; this.snapshot=snapshot;
        }
    }
    private static final int MAX_BYTES=64*1024*1024;
    private final String endpoint;
    private final NativeAuthenticatedRequestGuard guard;
    private final ConnectionFactory connections;
    public NativeCareerCloudSyncApi(String endpoint, NativeAuthenticatedRequestGuard guard) {
        this(endpoint,guard,u->(HttpURLConnection)u.openConnection());
    }
    NativeCareerCloudSyncApi(String endpoint, NativeAuthenticatedRequestGuard guard, ConnectionFactory factory) {
        if(endpoint==null||!endpoint.startsWith("https://")||endpoint.length()>2048||guard==null||factory==null)
            throw new IllegalArgumentException("Cloud sync harus memakai endpoint HTTPS dan sesi terverifikasi");
        this.endpoint=endpoint;this.guard=guard;this.connections=factory;
    }
    public Result download() { return request("GET",null); }
    public Result upload(JSONObject snapshot,long baseRevision) {
        if(snapshot==null||baseRevision<0) return new Result(false,false,0,null);
        try {
            JSONObject body=new JSONObject().put("base_revision",baseRevision).put("snapshot",snapshot);
            if(body.toString().getBytes(StandardCharsets.UTF_8).length>MAX_BYTES) return new Result(false,false,0,null);
            return request("PUT",body);
        } catch(Exception invalid) { return new Result(false,false,0,null); }
    }
    private Result request(String method,JSONObject body) {
        NativeAuthenticatedRequestGuard.RequestCredential credential=guard.prepare(endpoint);
        if(credential==null) return new Result(false,false,0,null);
        HttpURLConnection c=null;
        try {
            c=connections.open(new URL(endpoint)); c.setRequestMethod(method); c.setConnectTimeout(15000); c.setReadTimeout(30000);
            c.setInstanceFollowRedirects(false); c.setUseCaches(false);
            c.setRequestProperty("Accept","application/json"); c.setRequestProperty("Authorization",credential.authorizationHeader);
            c.setRequestProperty("Cache-Control","no-store");
            if(body!=null) {
                c.setDoOutput(true); c.setRequestProperty("Content-Type","application/json; charset=utf-8");
                byte[] bytes=body.toString().getBytes(StandardCharsets.UTF_8); c.setFixedLengthStreamingMode(bytes.length);
                try(java.io.OutputStream out=c.getOutputStream()){out.write(bytes);}
            }
            int status=c.getResponseCode();
            if(status==404) return new Result(true,false,0,null);
            if(status==409) {
                JSONObject conflict=read(c.getErrorStream());
                return new Result(false,true,conflict==null?0:conflict.optLong("revision",0),conflict==null?null:conflict.optJSONObject("snapshot"));
            }
            if(status!=200) return new Result(false,false,0,null);
            JSONObject response=read(c.getInputStream()); if(response==null)return new Result(false,false,0,null);
            long serverRevision=response.optLong("revision",0);
            JSONObject snapshot=response.optJSONObject("snapshot");
            if(serverRevision<0||(method.equals("GET")&&snapshot==null)) return new Result(false,false,0,null);
            return new Result(true,false,serverRevision,snapshot);
        } catch(Exception failure) { return new Result(false,false,0,null); }
        finally { if(c!=null)c.disconnect(); }
    }
    private static JSONObject read(InputStream input)throws Exception {
        if(input==null)return null;
        try(InputStream in=input;ByteArrayOutputStream out=new ByteArrayOutputStream()) {
            byte[] b=new byte[8192];int n,total=0;
            while((n=in.read(b))!=-1){total+=n;if(total>MAX_BYTES)throw new IllegalArgumentException("Cloud snapshot terlalu besar");out.write(b,0,n);}
            return new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
        }
    }
}
