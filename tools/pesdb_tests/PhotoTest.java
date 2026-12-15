package com.keey.x;
public class PhotoTest {
  static int fail=0;
  static void eq(String w,Object a,Object b){boolean ok=String.valueOf(a).equals(String.valueOf(b));if(!ok)fail++;System.out.println((ok?"OK   ":"FAIL ")+w+" = "+a+(ok?"":"  (harap "+b+")"));}
  public static void main(String[] x)throws Exception{
    String base="https://pesdb.net/efootball/players/foo-123456789012";
    eq("img memuat ID kartu",PlayerPhotoFetcher.findImageUrl("<img src=\"/assets/img/logo.png\"><img class='c' src='/assets/img/card/f123456789012.png'>","123456789012",base),"https://pesdb.net/assets/img/card/f123456789012.png");
    eq("srcset terbesar",PlayerPhotoFetcher.findImageUrl("<img src=\"/assets/img/card/f123456789012.png\" srcset=\"/assets/img/card/f123456789012.png 1x, /assets/img/card/hd/f123456789012.png 2x\">","123456789012",base),"https://pesdb.net/assets/img/card/hd/f123456789012.png");
    eq("data-src (lazy)",PlayerPhotoFetcher.findImageUrl("<img src=\"data:image/gif;base64,AAA\" data-src=\"/assets/img/card/f55.png\">","123456789012",base),"https://pesdb.net/assets/img/card/f55.png");
    eq("tanpa ID: pakai /card/",PlayerPhotoFetcher.findImageUrl("<img src=\"/assets/img/card/zzz.png\">","",base),"https://pesdb.net/assets/img/card/zzz.png");
    eq("cadangan URL standar",PlayerPhotoFetcher.findImageUrl("<html>tanpa gambar</html>","123456789012",base),"https://pesdb.net/assets/img/card/f123456789012.png");
    eq("tanpa apa-apa",PlayerPhotoFetcher.findImageUrl("kosong","",base),"null");
    eq("gambar situs lain diabaikan",PlayerPhotoFetcher.findImageUrl("<img src=\"https://evil.com/card/f123456789012.png\">","123456789012",base),"https://pesdb.net/assets/img/card/f123456789012.png");
    eq("markdown",PlayerPhotoFetcher.findImageUrl("![k](https://pesdb.net/assets/img/card/f777.png)","777",base),"https://pesdb.net/assets/img/card/f777.png");
    eq("host mirip ditolak",PlayerPhotoFetcher.allowed("https://pesdb.net.evil.com/a.png"),false);
    eq("http ditolak",PlayerPhotoFetcher.allowed("http://pesdb.net/a.png"),false);
    boolean bad=false;try{PlayerPhotoFetcher.fetchTo(new java.io.File("/tmp/x"),"../etc","","1",base);}catch(java.io.IOException e){bad=true;}
    eq("ID game tak valid ditolak",bad,true);
    System.out.println(fail==0?"SEMUA LULUS":"GAGAL: "+fail);System.exit(fail==0?0:1);
  }
}
