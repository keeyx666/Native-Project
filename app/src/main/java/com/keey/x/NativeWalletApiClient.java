package com.keey.x;

import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Authenticated IDR wallet client. Balance and ledger are always server-authoritative. */
public final class NativeWalletApiClient {
    public static final class Wallet { public final long balance; public Wallet(long balance){this.balance=balance;} }
    public static final class Topup {
        public final String id,status,checkoutUrl,provider,paymentReference,reviewNote;
        public final long amount;
        public Topup(String id,String status,long amount,String url,String provider,String paymentReference,String reviewNote){
            this.id=id;this.status=status;this.amount=amount;this.checkoutUrl=url;this.provider=provider;
            this.paymentReference=paymentReference;this.reviewNote=reviewNote;
        }
    }
    public static final class TopupInstructions {
        public final String bankName,accountName,accountNumber,instructions;
        public TopupInstructions(String bankName,String accountName,String accountNumber,String instructions){
            this.bankName=bankName;this.accountName=accountName;this.accountNumber=accountNumber;this.instructions=instructions;
        }
    }
    public static final class VipPurchase { public final String id,planId,status; public final long amount,balance,vipExpiresAt; public VipPurchase(String id,String planId,String status,long amount,long balance,long expiry){this.id=id;this.planId=planId;this.status=status;this.amount=amount;this.balance=balance;this.vipExpiresAt=expiry;} }
    public static final class Transaction { public final String id,type,status,description,createdAt; public final long amount; public Transaction(String id,String type,String status,String description,String createdAt,long amount){this.id=id;this.type=type;this.status=status;this.description=description;this.createdAt=createdAt;this.amount=amount;} }
    private final String baseUrl;
    public NativeWalletApiClient(String apiBaseUrl){NativeBackendConfig c=new NativeBackendConfig(apiBaseUrl,null);if(!c.hasApiEndpoint())throw new IllegalArgumentException("Backend HTTPS belum dikonfigurasi");baseUrl=c.apiBaseUrl;}
    public Wallet getWallet(String token)throws Exception{JSONObject j=request("GET","/v1/wallet",token,null);if(!"IDR".equals(j.optString("currency")))throw new IllegalStateException("Mata uang wallet tidak valid");long b=j.optLong("balance",-1);if(b<0)throw new IllegalStateException("Saldo wallet tidak valid");return new Wallet(b);}
    public TopupInstructions getTopupInstructions(String token)throws Exception{
        JSONObject response=request("GET","/v1/wallet/topup-instructions",token,null);
        JSONObject i=response.optJSONObject("instructions");
        if(i==null)throw new IllegalStateException("Instruksi transfer belum tersedia.");
        String bank=i.optString("bank_name",""),name=i.optString("account_name",""),number=i.optString("account_number",""),note=i.optString("instructions","");
        if(blank(bank)||blank(name)||blank(number)||number.length()>40)throw new IllegalStateException("Rekening tujuan top-up belum dikonfigurasi.");
        return new TopupInstructions(bank,name,number,note);
    }
    public Topup createTopup(String token,long amount,String payerName,String paymentReference)throws Exception{
        if(amount<10000||amount>5000000)throw new IllegalArgumentException("Top-up minimal Rp10.000 dan maksimal Rp5.000.000");
        if(blank(payerName)||payerName.trim().length()<2||payerName.trim().length()>80)throw new IllegalArgumentException("Nama pengirim harus 2–80 karakter.");
        if(blank(paymentReference)||paymentReference.trim().length()<3||paymentReference.trim().length()>100)throw new IllegalArgumentException("Referensi transaksi bank harus 3–100 karakter.");
        JSONObject p=new JSONObject();p.put("amount",amount);p.put("payer_name",payerName.trim());p.put("payment_reference",paymentReference.trim());
        JSONObject j=request("POST","/v1/wallet/topups",token,p);JSONObject t=j.optJSONObject("topup");
        String id=t==null?null:t.optString("id",null);long a=t==null?0:t.optLong("amount",0);
        String provider=t==null?"":t.optString("provider",j.optString("provider",""));
        if(t==null||blank(id)||a!=amount||!"IDR".equals(t.optString("currency"))||!"manual".equals(provider))
            throw new IllegalStateException("Respons top-up manual tidak valid.");
        return new Topup(id,t.optString("status","pending"),a,null,provider,t.optString("payment_reference",paymentReference),t.optString("review_note",""));
    }
    public Topup getTopupStatus(String token,String id)throws Exception{
        if(blank(id)||id.length()>64||!id.matches("[A-Za-z0-9-]+"))throw new IllegalArgumentException("ID top-up tidak valid");
        JSONObject j=request("GET","/v1/wallet/topups/"+id+"/status",token,null);JSONObject t=j.optJSONObject("topup");
        if(t==null||!id.equals(t.optString("id",null))||!"IDR".equals(t.optString("currency")))throw new IllegalStateException("Respons status top-up tidak valid");
        return new Topup(id,t.optString("status","unknown"),t.optLong("amount",0),null,t.optString("provider",""),t.optString("payment_reference",""),t.optString("review_note",""));
    }
    /** Debits the server wallet and grants VIP atomically on the backend. A fresh key is used for each user-initiated purchase. */
    public VipPurchase purchaseVipWithWallet(String token,String planId)throws Exception{
        if(blank(planId)||!planId.matches("vip-(7d|14d|30d|90d|120d|180d|365d)"))throw new IllegalArgumentException("Paket VIP tidak valid");
        JSONObject payload=new JSONObject();payload.put("plan_id",planId);
        JSONObject response=request("POST","/v1/wallet/vip-purchases",token,payload,UUID.randomUUID().toString());
        JSONObject purchase=response.optJSONObject("purchase");
        if(purchase==null||!planId.equals(purchase.optString("plan_id"))||!"paid".equals(purchase.optString("status"))||!"IDR".equals(purchase.optString("currency")))throw new IllegalStateException("Konfirmasi pembelian VIP tidak valid");
        long amount=purchase.optLong("amount",-1),balance=response.optLong("balance",-1),expiry=purchase.optLong("vip_expires_at",0);
        if(amount<=0||balance<0||expiry<=0)throw new IllegalStateException("Data pembelian VIP tidak lengkap");
        return new VipPurchase(purchase.optString("id",""),planId,"paid",amount,balance,expiry);
    }
    public Transaction[] getTransactions(String token)throws Exception{JSONObject j=request("GET","/v1/wallet/transactions",token,null);JSONArray a=j.optJSONArray("transactions");if(a==null)return new Transaction[0];int n=Math.min(100,a.length());Transaction[] out=new Transaction[n];for(int i=0;i<n;i++){JSONObject x=a.optJSONObject(i);if(x==null)continue;out[i]=new Transaction(x.optString("id",""),x.optString("entry_type",""),"posted",x.optString("description",""),x.optString("created_at",""),x.optLong("amount",0));}return out;}
    private JSONObject request(String method,String path,String token,JSONObject payload)throws Exception{return request(method,path,token,payload,null);}
    private JSONObject request(String method,String path,String token,JSONObject payload,String idempotencyKey)throws Exception{if(blank(token)||token.length()>8192)throw new IllegalArgumentException("Sesi akun tidak valid");HttpURLConnection c=(HttpURLConnection)new URL(baseUrl+path).openConnection();try{c.setRequestMethod(method);c.setConnectTimeout(10000);c.setReadTimeout(15000);c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("Accept","application/json");c.setRequestProperty("Cache-Control","no-store");c.setRequestProperty("Authorization","Bearer "+token);if(!blank(idempotencyKey))c.setRequestProperty("Idempotency-Key",idempotencyKey);if(payload!=null){c.setDoOutput(true);c.setRequestProperty("Content-Type","application/json; charset=utf-8");try(OutputStream o=c.getOutputStream()){o.write(payload.toString().getBytes(StandardCharsets.UTF_8));}}int code=c.getResponseCode();InputStream in=code>=200&&code<300?c.getInputStream():c.getErrorStream();if(in==null)throw new IllegalStateException("Backend tidak memberikan respons");ByteArrayOutputStream b=new ByteArrayOutputStream();byte[] buf=new byte[2048];int n,total=0;try(InputStream s=in){while((n=s.read(buf))!=-1){total+=n;if(total>65536)throw new IllegalStateException("Respons backend terlalu besar");b.write(buf,0,n);}}JSONObject j=new JSONObject(new String(b.toByteArray(),StandardCharsets.UTF_8));if(code<200||code>=300){String e=j.optString("error","");if("unauthorized".equals(e))throw new IllegalStateException("Sesi akun berakhir. Login kembali.");if("manual_topup_not_configured".equals(e))throw new IllegalStateException("Rekening top-up manual belum dikonfigurasi oleh server.");if("duplicate_payment_reference".equals(e))throw new IllegalStateException("Nomor referensi transaksi sudah pernah digunakan.");if("insufficient_balance".equals(e))throw new IllegalStateException("Saldo Wallet tidak mencukupi untuk paket ini.");throw new IllegalStateException("Permintaan wallet gagal (HTTP "+code+").");}return j;}finally{c.disconnect();}}
    private static boolean validHttps(String s){return s!=null&&s.length()<=4096&&s.startsWith("https://")&&!s.contains("\n")&&!s.contains("\r");}
    private static boolean blank(String s){return s==null||s.trim().isEmpty();}
}
