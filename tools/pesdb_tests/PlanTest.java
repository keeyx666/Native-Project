package com.keey.x;
import java.util.*;
public class PlanTest {
  static int fail=0;
  static void eq(String w,Object a,Object b){boolean ok=String.valueOf(a).equals(String.valueOf(b));if(!ok)fail++;System.out.println((ok?"OK   ":"FAIL ")+w+" = "+a+(ok?"":"  (harap "+b+")"));}
  public static void main(String[] x){
    PesdbParser.Result r=PesdbParser.parse("https://pesdb.net/efootball/players/test-player-111222333444\nNationality Argentina\nHeight 170\nWeight 72\nPrimary Position RWF\nSecondary Positions AMF SS (B)\nPlaying Style Classic No. 10\nPlayer Skills\nThrough Passing\nRabona\nOne-touch Pass\nAdditional Skills\nSpeed 87\nFinishing 93");
    Set<String> known=new HashSet<>(Arrays.asList("throughPassing","oneTouchPass"));
    PesdbPlan p=PesdbPlan.build(r,known,new HashSet<>(Arrays.asList(5)),new HashSet<>(Arrays.asList(9)),new HashSet<>(Arrays.asList(144)));
    eq("skill didukung",p.skills,"[oneTouchPass, throughPassing]"); eq("skill dilewati",p.skippedSkills,"[rabona]");
    eq("negara",p.natId,144); eq("gaya serang",p.attackStyle,5); eq("gaya bertahan",p.defenceStyle,"null");
    eq("tinggi",p.height,170); eq("berat",p.weight,72);
    eq("fit AMF",p.fits.get("AMF"),2); eq("fit SS (B)",p.fits.get("SS"),1); eq("fit CB",p.fits.get("CB"),0); eq("utama tak ikut",p.fits.containsKey("RWF"),false);
    eq("ada data",p.hasData(),true);
    PesdbPlan q=PesdbPlan.build(PesdbParser.parse("halo ini bukan halaman pemain"),known,new HashSet<>(),new HashSet<>(),new HashSet<>());
    eq("bukan halaman pemain",q.hasData(),false);
    PesdbPlan z=PesdbPlan.build(PesdbParser.parse("Nationality Argentina"),known,new HashSet<>(),new HashSet<>(),new HashSet<>());
    eq("negara tak dikenal dicatat",z.natSkipped,"Argentina");
    eq("link pesdb",PesdbFetcher.looksLikeUrl("https://pesdb.net/efootball/players/a-12345"),true);
    eq("link bukan pesdb",PesdbFetcher.looksLikeUrl("https://evil.com/pesdb.net/x"),false);
    eq("host mirip ditolak",PesdbFetcher.allowed("https://pesdb.net.evil.com/a"),false);
    eq("http dinaikkan https",PesdbFetcher.normalize("http://pesdb.net/x"),"https://pesdb.net/x");
    eq("tanpa skema",PesdbFetcher.normalize("pesdb.net/x"),"https://pesdb.net/x");
    System.out.println(fail==0?"SEMUA LULUS":"GAGAL: "+fail);System.exit(fail==0?0:1);
  }
}
