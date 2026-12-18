package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/** Authenticated IDR payment API client. Provider secrets remain exclusively on KeeyX backend. */
public final class NativeMidtransPaymentApiClient {
    public static final class Order {
        public final String id, planId, status, checkoutUrl;
        public final long amount;
        public Order(String id, String planId, String status, long amount, String checkoutUrl) {
            this.id=id; this.planId=planId; this.status=status; this.amount=amount; this.checkoutUrl=checkoutUrl;
        }
    }
    public static final class HistoryItem {
        public final String id, planId, status, createdAt;
        public final long amount;
        public HistoryItem(String id,String planId,String status,long amount,String createdAt){this.id=id;this.planId=planId;this.status=status;this.amount=amount;this.createdAt=createdAt;}
    }
    private final String baseUrl;
    public NativeMidtransPaymentApiClient(String apiBaseUrl) {
        NativeBackendConfig checked = new NativeBackendConfig(apiBaseUrl, null);
        if (!checked.hasApiEndpoint()) throw new IllegalArgumentException("Backend HTTPS belum dikonfigurasi");
        this.baseUrl=checked.apiBaseUrl;
    }
    public static final class VipPlan {
        public final String id,tier,currency;
        public final int days;
        public final long amount;
        public VipPlan(String id,String tier,int days,long amount,String currency){this.id=id;this.tier=tier;this.days=days;this.amount=amount;this.currency=currency;}
    }
    /** Fetches the server-owned Silver/Gold/Ultimate catalog; prices are never hardcoded in the APK. */
    public VipPlan[] getVipTierCatalog(String accessToken) throws Exception {
        JSONObject result=request("GET","/v1/payments/vip-tiers",accessToken,null);
        JSONArray rows=result.optJSONArray("plans");
        if(rows==null)throw new IllegalStateException("Katalog VIP tidak tersedia");
        int n=Math.min(rows.length(),50);VipPlan[] plans=new VipPlan[n];
        for(int i=0;i<n;i++){
            JSONObject p=rows.optJSONObject(i);if(p==null)throw new IllegalStateException("Data paket VIP tidak valid");
            String id=p.optString("id",""),tier=p.optString("tier",""),currency=p.optString("currency","");
            int days=p.optInt("days",0);long amount=p.optLong("amount",0);
            if(!id.matches("(silver|gold|ultimate)-(30|90|365)d")||
                    !("silver".equals(tier)||"gold".equals(tier)||"ultimate".equals(tier))||
                    days<=0||amount<=0||!"IDR".equals(currency))throw new IllegalStateException("Paket VIP tidak valid");
            plans[i]=new VipPlan(id,tier,days,amount,currency);
        }
        return plans;
    }
    public Order createOrder(String accessToken, String planId) throws Exception {
        if (blank(accessToken) || blank(planId) || planId.length()>32) throw new IllegalArgumentException("Sesi atau paket tidak valid");
        JSONObject body=new JSONObject(); body.put("plan_id",planId);
        JSONObject result=request("POST","/v1/payments/orders",accessToken,body);
        JSONObject order=result.optJSONObject("order");
        String id=order==null?null:order.optString("id",null);
        String returnedPlan=order==null?null:order.optString("plan_id",null);
        String checkout=result.optString("checkout_url",null);
        long amount=order==null?0:order.optLong("amount",0);
        if (!"midtrans".equals(result.optString("provider")) || !"IDR".equals(result.optString("currency"))
                || blank(id)||!planId.equals(returnedPlan)||amount<=0||!validHttps(checkout))
            throw new IllegalStateException("Respons checkout tidak valid");
        return new Order(id,returnedPlan,order.optString("status","pending"),amount,checkout);
    }
    public HistoryItem getOrderStatus(String accessToken, String orderId) throws Exception {
        if (blank(accessToken) || blank(orderId) || orderId.length() > 64 || !orderId.matches("[A-Za-z0-9-]+"))
            throw new IllegalArgumentException("Sesi atau nomor order tidak valid");
        JSONObject result=request("GET","/v1/payments/orders/"+orderId+"/status",accessToken,null);
        JSONObject order=result.optJSONObject("order");
        if(order==null || !orderId.equals(order.optString("id",null)) || !"IDR".equals(order.optString("currency")))
            throw new IllegalStateException("Respons status pembayaran tidak valid");
        return new HistoryItem(orderId,order.optString("plan_id",""),order.optString("status","unknown"),order.optLong("amount",0),order.optString("created_at",""));
    }
    public HistoryItem[] getHistory(String accessToken) throws Exception {
        JSONObject result=request("GET","/v1/payments/orders",accessToken,null);
        JSONArray rows=result.optJSONArray("orders");
        if(rows==null) return new HistoryItem[0];
        int n=Math.min(rows.length(),50); HistoryItem[] items=new HistoryItem[n];
        for(int i=0;i<n;i++){JSONObject o=rows.optJSONObject(i);if(o==null)continue;
            items[i]=new HistoryItem(o.optString("id",""),o.optString("plan_id",""),o.optString("status","unknown"),o.optLong("amount",0),o.optString("created_at",""));}
        return items;
    }
    private JSONObject request(String method,String path,String token,JSONObject payload)throws Exception{
        HttpURLConnection c=(HttpURLConnection)new URL(baseUrl+path).openConnection();
        try{
            c.setRequestMethod(method);c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);
            c.setUseCaches(false);c.setRequestProperty("Accept","application/json");c.setRequestProperty("Cache-Control","no-store");
            c.setRequestProperty("Authorization","Bearer "+token);
            if(payload!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");byte[] bytes=payload.toString().getBytes(StandardCharsets.UTF_8);try(OutputStream out=c.getOutputStream()){out.write(bytes);}}
            int status=c.getResponseCode();InputStream in=status>=200&&status<300?c.getInputStream():c.getErrorStream();
            if(in==null)throw new IllegalStateException("Backend tidak memberikan respons");
            ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[2048];int total=0,n;
            try(InputStream stream=in){while((n=stream.read(buf))!=-1){total+=n;if(total>65536)throw new IllegalStateException("Respons backend terlalu besar");out.write(buf,0,n);}}
            JSONObject json=new JSONObject(new String(out.toByteArray(),StandardCharsets.UTF_8));
            if(status<200||status>=300)throw new IllegalStateException(messageFor(status,json));
            return json;
        }finally{c.disconnect();}
    }
    private static String messageFor(int status,JSONObject json){String code=json.optString("error","");if("unauthorized".equals(code))return "Sesi akun berakhir. Login kembali.";if("midtrans_not_configured".equals(code))return "Checkout belum diaktifkan oleh server.";return "Permintaan pembayaran gagal (HTTP "+status+").";}
    private static boolean validHttps(String value){try{return value!=null&&value.length()<=4096&&value.startsWith("https://")&&!value.contains("\n")&&!value.contains("\r");}catch(Exception e){return false;}}
    private static boolean blank(String s){return s==null||s.trim().isEmpty();}
}
