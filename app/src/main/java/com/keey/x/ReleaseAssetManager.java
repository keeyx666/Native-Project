package com.keey.x;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.StatFs;
import java.io.*;
import java.net.HttpURLConnection;
import java.net.URL;
import java.security.MessageDigest;
import java.util.*;
/** Verified on-demand downloader for the 24 assets in Release leeyx-body-v11. */
public final class ReleaseAssetManager {
 public static final String RELEASE_TAG="leeyx-body-v11";
 public static final long TOTAL_BYTES=7770277572L;
 private static final List<Asset> ASSETS=Collections.unmodifiableList(Arrays.asList(
        new Asset(1, "COACH-MANAGER.MASTERLEAGUE.zip", 237506420L, "ac97cc961bef71db2f12835555c2e25b482d53a815e26ff9d82a2d3ae9e49398", 898474431L),
        new Asset(2, "dt32_x36.cpk", 267567962L, "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b", 897214392L),
        new Asset(3, "dt33_x36.cpk", 43335503L, "9d84d3424795a5326be1c34e275a1bef730aafec3803d6f3ae155a1c58e18032", 897214041L),
        new Asset(4, "dt34_x36.cpk", 210993034L, "bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4", 897212015L),
        new Asset(5, "dt35_x36.cpk", 101075947L, "39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51", 897213449L),
        new Asset(6, "dt36_x36.cpk", 1720875070L, "182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347", 897201581L),
        new Asset(7, "dt40_all.cpk", 156810330L, "d47885e08f2f356f3397722fa2804fb5694d93975369afc936ba63b5fed61f7b", 897200603L),
        new Asset(8, "dt41_bra_all.cpk", 429123742L, "50f8a1f40e4481bd6c873f4c7dbd0a377569ad01b90ca19394bbcf3a29e570c7", 897198317L),
        new Asset(9, "dt41_eng_all.cpk", 564536076L, "fb5acc5f17c96b8b23ce0215cbc1ecf62750c4ee7b0c95b1a4c74876aa7b44cb", 897195604L),
        new Asset(10, "dt42_x36.cpk", 68122L, "caf501f13f72f86cec5be8a56abb70ad5912a5c287b156e8d2cb80bec86a2807", 897195454L),
        new Asset(11, "dt43_bra_x36.cpk", 230174L, "a69a372cd67a830bceb569f1b6c7e43ffc98fdec8846071c675ea06ad2e24121", 897198234L),
        new Asset(12, "dt43_eng_x36.cpk", 264302L, "bfdef6cb5b1bad2bfff78fe3fd348d92e0300daa839ba7da3495442078671629", 897195525L),
        new Asset(13, "dt44_all.cpk", 881862840L, "e4ef242f511dab103804ed4e2e62ff464840b8ba402a7e043e748568a6f5e87e", 897191478L),
        new Asset(14, "dt70_x36.cpk", 416431776L, "6bc70f45d0f3bad14b5b67c86eb5de917ccabbb7e95843944da0da4e62daa095", 897188404L),
        new Asset(15, "dt90_x36.cpk", 1819080L, "2900002264f39493102116593be050b882a8099c588d661dee216963ab39b786", 897191133L),
        new Asset(16, "MINI.PATCH.PES18.V1.zip", 2074976814L, "992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d", 895265278L),
        new Asset(17, "New.Body.Global.Model.v11.zip", 62480376L, "177d7350c27326b4b0f42c0d35ed165babb029cc16d6824985c3ed63fb6ca84a", 893780623L),
        new Asset(18, "nxeart", 729088L, "964ace6be4f0ffb757a25f4a0c957fbb138027a8b19ae471f45831ad53c20b7f", 897191271L),
        new Asset(19, "PATCH.TURF_PITCH_RUMPUT.zip", 348932442L, "2f915196c03339f6304bf4308383c95e53e6cc9213ddd3456d6593e72097f720", 898467406L),
        new Asset(20, "ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip", 62552154L, "e0c3d27f6583246f2209e8bde257263d751b7a2fb05fa82d3df63c2852268ed7", 898479012L),
        new Asset(21, "SCOREBOARD.PES2018.PORT.zip", 152328232L, "e6f7c562af6bd147a57072b38860b7fd5cbbc5eebf85f7f063e35b0c83593d19", 898481292L),
        new Asset(22, "su2008d200_00000000", 8421376L, "bf678be98ecddee752748927c59d0d86f72d920ff48efc88b2e5eaf8d9d7c8dd", 897191341L),
        new Asset(23, "dt13_x36.cpk", 25397832L, "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766", 939769838L),
        new Asset(24, "pes18-x360-face-animation-source-v1.zip", 1958880L, "77eca42058cb76c151ff6721c45d5e442938b6f9c4c6ff5c2228870ec70af303", 943953373L)
 ));
 public static final class Asset {
  public final int id; public final String name; public final long size; public final String sha256; public final long githubAssetId;
  private Asset(int i,String n,long s,String h,long g){id=i;name=n;size=s;sha256=h;githubAssetId=g;}
  public String downloadUrl(){return "https://github.com/keeyx666/Native-Project/releases/download/"+RELEASE_TAG+"/"+name;}
 }
 public interface Listener { void onProgress(Asset a,long done,long total); void onComplete(Asset a,File file); void onError(Asset a,String message); }
 private ReleaseAssetManager(){}
 public static List<Asset> assets(){return ASSETS;}
 public static Asset find(int id){for(Asset a:ASSETS)if(a.id==id)return a;return null;}
 public static Asset findByName(String n){if(n!=null)for(Asset a:ASSETS)if(a.name.equals(n))return a;return null;}
 public static File directory(Context c){return new File(c.getApplicationContext().getFilesDir(),"release-v11");}
 public static File installedFile(Context c,Asset a){return new File(directory(c),a.name);}
 public static boolean isVerified(Context c,Asset a){
  File f=installedFile(c,a);
  if(!f.isFile()||f.length()!=a.size)return false;
  try{return a.sha256.equalsIgnoreCase(hash(f));}catch(Exception ignored){return false;}
 }
 /** Download one selected asset off the UI thread; supports HTTP Range resume and SHA-256 verification. */
 public static void download(Context context,Asset asset,Listener listener){
  if(asset==null){listener.onError(null,"Aset tidak dikenal.");return;}
  final Context app=context.getApplicationContext(); final Handler main=new Handler(Looper.getMainLooper());
  new Thread(()->{File dir=directory(app),part=new File(dir,asset.name+".part"),target=installedFile(app,asset);
   try{
    if(!dir.exists()&&!dir.mkdirs())throw new IOException("Folder data tidak dapat dibuat.");
    long partial=part.isFile()?part.length():0L;
    long required=Math.max(0L,asset.size-partial)+(32L<<20);
    if(new StatFs(dir.getAbsolutePath()).getAvailableBytes()<required)
     throw new IOException("Ruang penyimpanan tidak cukup untuk aset ini dan file sementara.");
    if(target.isFile()&&target.length()==asset.size&&asset.sha256.equalsIgnoreCase(hash(target))){main.post(()->listener.onComplete(asset,target));return;}
    if(target.exists()&&!target.delete())throw new IOException("File lama tidak dapat diganti.");
    transfer(asset,part,main,listener);
    if(!part.isFile()||part.length()!=asset.size)throw new IOException("Ukuran file tidak cocok; unduhan dapat dicoba lagi.");
    if(!asset.sha256.equalsIgnoreCase(hash(part))){part.delete();throw new IOException("SHA-256 tidak cocok; file ditolak.");}
    if(!part.renameTo(target))copyMove(part,target);
    main.post(()->listener.onComplete(asset,target));
   }catch(Exception e){String m=e.getMessage()==null?e.getClass().getSimpleName():e.getMessage();main.post(()->listener.onError(asset,m));}
  },"keeyx-release-"+asset.id).start();
 }
 private static void transfer(Asset a,File part,Handler main,Listener listener)throws IOException{
  long offset=part.isFile()?part.length():0;
  if(offset>a.size){if(!part.delete())throw new IOException("Unduhan parsial tidak dapat dihapus.");offset=0;}
  HttpURLConnection c=(HttpURLConnection)new URL(a.downloadUrl()).openConnection();
  c.setConnectTimeout(30000);c.setReadTimeout(60000);c.setInstanceFollowRedirects(true);c.setRequestProperty("Accept-Encoding","identity");
  if(offset>0)c.setRequestProperty("Range","bytes="+offset+"-");
  try{
   int code=c.getResponseCode();
   if(offset>0&&code==200){try(RandomAccessFile r=new RandomAccessFile(part,"rw")){r.setLength(0);}offset=0;}
   else if(offset>0&&code!=206)throw new IOException("Server menolak resume (HTTP "+code+").");
   else if(offset==0&&code!=200)throw new IOException("Unduhan gagal (HTTP "+code+").");
   try(InputStream in=c.getInputStream();FileOutputStream out=new FileOutputStream(part,offset>0)){
    byte[] b=new byte[256*1024];int n;long count=offset;
    while((n=in.read(b))!=-1){out.write(b,0,n);count+=n;final long progress=count;main.post(()->listener.onProgress(a,progress,a.size));}
    out.getFD().sync();
   }
  }finally{c.disconnect();}
 }
 private static String hash(File f)throws Exception{
  MessageDigest d=MessageDigest.getInstance("SHA-256");
  try(InputStream in=new FileInputStream(f)){byte[] b=new byte[256*1024];int n;while((n=in.read(b))!=-1)d.update(b,0,n);}
  StringBuilder s=new StringBuilder(64);for(byte b:d.digest())s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();
 }
 private static void copyMove(File from,File to)throws IOException{
  try(InputStream in=new FileInputStream(from);FileOutputStream out=new FileOutputStream(to)){byte[] b=new byte[256*1024];int n;while((n=in.read(b))!=-1)out.write(b,0,n);out.getFD().sync();}
  if(!from.delete())throw new IOException("File sementara tidak dapat dibersihkan.");
 }
}
