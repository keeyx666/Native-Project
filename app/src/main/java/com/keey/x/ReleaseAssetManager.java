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
/** Verified on-demand downloader for the 34 catalogued assets in Release leeyx-body-v11. */
public final class ReleaseAssetManager {
 public static final String RELEASE_TAG="leeyx-body-v11";
 public static final long TOTAL_BYTES=10039807224L;
 private static final List<Asset> ASSETS=Collections.unmodifiableList(Arrays.asList(
        new Asset(1, "COACH-MANAGER.MASTERLEAGUE.zip", 237506420L, "ac97cc961bef71db2f12835555c2e25b482d53a815e26ff9d82a2d3ae9e49398", 898474431L),
        new Asset(2, "dt32_x36.cpk", 267567962L, "4e073f19b0e4faaa34cb87f1dfe5f135b89ba122fb926b5f63383ba7c2f3897b", 939779253L),
        new Asset(3, "dt33_x36.cpk", 43335503L, "9d84d3424795a5326be1c34e275a1bef730aafec3800d3f6ae155a1c58e18032", 939781501L),
        new Asset(4, "dt34_x36.cpk", 210993034L, "bbddf961362c7984a7301b4baa58aa17eb80a719bfec3aeac057c974e58a80f4", 939781858L),
        new Asset(5, "dt35_x36.cpk", 101075947L, "39facce84f3c92eb4e59d317291b47cc5843d0253d0829079bf8f9dd2304fd51", 939783462L),
        new Asset(6, "dt36_x36.cpk", 1720875070L, "182b30bb61f809f7ba70878afb45dbde122b8b177bf4d92b4ccee172bceac347", 939784351L),
        new Asset(7, "dt40_all.cpk", 156810330L, "d47885e08f2f356f3397722fa2804fb5694d93975369afc936ba63b5fed61f7b", 939795443L),
        new Asset(8, "dt41_bra_all.cpk", 429123742L, "50f8a1f40e4481bd6c873f4c7dbd0a377569ad01b90ca19394bbcf3a29e570c7", 939797302L),
        new Asset(9, "dt41_eng_all.cpk", 564536076L, "fb5acc5f17c96b8b23ce0215cbc1ecf62750c4ee7b0c95b1a4c74876aa7b44cb", 939799521L),
        new Asset(10, "dt42_x36.cpk", 68122L, "caf501f13f72f86cec5be8a56abb70ad5912a5c287b156e8d2cb80bec86a2807", 939803911L),
        new Asset(11, "dt43_bra_x36.cpk", 230174L, "a69a372cd67a830bceb569f1b6c7e43ffc98fdec8846071c675ea06ad2e24121", 939804053L),
        new Asset(12, "dt43_eng_x36.cpk", 264302L, "bfdef6cb5b1bad2bfff78fe3fd348d92e0300daa839ba7da3495442078671629", 939804176L),
        new Asset(13, "dt44_all.cpk", 881862840L, "e4ef242f511dab103804ed4e2e62ff464840b8ba402a7e043e748568a6f5e87e", 939804321L),
        new Asset(14, "dt70_x36.cpk", 416431776L, "6bc70f45d0f3bad14b5b67c86eb5de917ccabbb7e95843944da0da4e62daa095", 939814039L),
        new Asset(15, "dt90_x36.cpk", 1819080L, "2900002264f39493102116593be050b882a8099c588d661dee216963ab39b786", 939818863L),
        new Asset(16, "MINI.PATCH.PES18.V1.zip", 2074976814L, "992fad397b15a97729b64dc69d4ae2413da05d164caa45aba91ff6e122644f2d", 895265278L),
        new Asset(18, "nxeart", 729088L, "964ace6be4f0ffb757a25f4a0c957fbb138027a8b19ae471f45831ad53c20b7f", 939819319L),
        new Asset(19, "PATCH.TURF_PITCH_RUMPUT.zip", 348932442L, "2f915196c03339f6304bf4308383c95e53e6cc9213ddd3456d6593e72097f720", 898467406L),
        new Asset(20, "ROOM.PRESS.CONFERENCE.MASTERLEAGUE.zip", 62552154L, "e0c3d27f6583246f2209e8bde257263d751b7a2fb05fa82d3df63c2852268ed7", 898479012L),
        new Asset(21, "SCOREBOARD.PES2018.PORT.zip", 152328232L, "e6f7c562af6bd147a57072b38860b7fd5cbbc5eebf85f7f063e35b0c83593d19", 898481292L),
        new Asset(22, "su2008d200_00000000", 8421376L, "bf678be98ecddee752748927c59d0d86f72d920ff48efc88b2e5eaf8d9d7c8dd", 897191341L),
        new Asset(23, "dt00_x36.cpk", 11581824L, "67bdef571a72bf8b958a494855b1475aa42d8ead6a5b213633388adba204aacd", 939762377L),
        new Asset(24, "dt10_x36.cpk", 1105920L, "c28ff1ca2f850205c36bb1655c94a687afeb5e96e5402ae122b0ce58cc6e965c", 939762961L),
        new Asset(25, "dt11_x36.cpk", 179945660L, "a8ea0c28d44407d3ae44d8230ff856e8b43885a1f0773d628de412e112b8b331", 939763065L),
        new Asset(26, "dt12_x36.cpk", 591418168L, "5e376d93b4c6c64156508b79709e93990e9a9cb27e202ac0e3b653ba46b7bfc3", 939764390L),
        new Asset(27, "dt13_x36.cpk", 25397832L, "83b1d65d8d36508f925846d25a0f696b8354e63b0f86b8de55e77a00b07eb766", 939769838L),
        new Asset(28, "dt15_x36.cpk", 148499140L, "642aef76920722452ca1c8e139f5349c688b71ff4d614dc54bfb1983cf5faf54", 939771456L),
        new Asset(29, "dt16_x36.cpk", 5007580L, "8fc413f5578d2eb3f1e403d3014317643801cc96962ab9a89fef79f3e1238a31", 939773641L),
        new Asset(30, "dt17_x36.cpk", 124013L, "8992a38e99eca016d108b9ec0b4d351cc0179d7f28a43220e3c2dabd816f0a28", 939773873L),
        new Asset(31, "dt18_x36.cpk", 13800088L, "6bf5a4c33b66853558c44468964e1ad7bc4f5d3cd2e1f1aa609dd13e0c7467fa", 939773998L),
        new Asset(32, "dt19_x36.cpk", 1258570L, "967c5c39531ded4b74e5265687f8ffbf845a5c28bc4fba1e5415f533609021c5", 939774214L),
        new Asset(33, "dt20_bra_x36.cpk", 443143L, "6c7046150dba25ca22be77c3e8aa2c32d54088c7c86b4eebe966645670928e84", 939774487L),
        new Asset(34, "dt20_use_x36.cpk", 439047L, "b7b8312108cb3e79c56f30ac9f110c3129a1d2240c48152c378410ef6c455975", 939774673L),
        new Asset(35, "dt30_x36.cpk", 292232034L, "6e2099f7322df8931ea14697804902e5c06a1401df020f139ac1dd586aa52f46", 939774783L),
        new Asset(36, "GRAFICOS.cpk", 213413888L, "86e97e77f387cefb3fb047a9648d93ca2954db3f94088f6e9a28732df495a133", 940185947L),
        new Asset(37, "GRAMADOS.zip", 23939184L, "4736c3f27c54f83eb4ebf800f406d91c04616328b8e6cb4cdfd6acb681dda0a5", 940188696L),
        new Asset(38, "KeeyX-NonVIP-Soundtrack-Pack.zip", 40367204L, "b8479104fff4e1cad41a284d4066474f6d80eab343a47840adc298204fb455ab", 910989527L),
        new Asset(39, "bahasa_indo.zip", 442197L, "38823c4d46f95286823ba593c384045533b9e254fe149c54f64a98f9fff0c07a", 926668361L),
        new Asset(40, "pes18-x360-face-animation-source-v1.zip", 1958880L, "77eca42058cb76c151ff6721c45d5e442938b6f9c4c6ff5c2228870ec70af303", 943953373L),
        new Asset(41, "pes18_elitevippatch_upd2627_callname.1.zip", 807992368L, "d837a165edfe96986b4586605269c99205b3000b6be66971ad28e0a35b9cb4ab", 926657623L)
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
