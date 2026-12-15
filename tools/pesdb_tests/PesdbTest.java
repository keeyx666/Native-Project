import com.keey.x.PesdbParser;
public class PesdbTest {
  static int fail=0;
  static void eq(String what,Object a,Object b){boolean ok=String.valueOf(a).equals(String.valueOf(b));if(!ok)fail++;System.out.println((ok?"OK   ":"FAIL ")+what+" = "+a+(ok?"":"  (harap "+b+")"));}
  public static void main(String[] x){
    String html="<html><body><h1>Lionel Messi</h1><table>"
     +"<tr><th>Card Type:</th><td>Standard</td></tr>"
     +"<tr><th>Player Name:</th><td>Lionel Messi</td></tr>"
     +"<tr><th>Nationality:</th><td>Argentina</td></tr>"
     +"<tr><th>Height:</th><td>170 cm</td></tr><tr><th>Weight:</th><td>72 kg</td></tr>"
     +"<tr><th>Foot:</th><td>Left</td></tr><tr><th>Overall Rating:</th><td>99</td></tr>"
     +"<tr><th>Attacking Awareness</th><td>95</td></tr><tr><th>Finishing</th><td>93</td></tr>"
     +"<tr><th>Speed</th><td>87</td></tr><tr><th>Stamina</th><td>78</td></tr>"
     +"<tr><th>Playing Style:</th><td>Classic No. 10</td></tr></table>"
     +"<div>Primary Position <a>RWF</a></div><div>Secondary Positions <a>AMF</a><a>SS</a><a>CF</a></div>"
     +"<div>Player Skills</div><ul><li>Through Passing</li><li>One-touch Pass</li><li>Long-range Curler</li><li>Weighted Pass</li></ul>"
     +"<div>Additional Skills</div><ul><li>Fighting Spirit</li></ul>"
     +"<a href='https://pesdb.net/efootball/players/lionel-messi-123456789012'>link</a></body></html>";
    PesdbParser.Result r=PesdbParser.parse(html);
    eq("card",r.card,"123456789012"); eq("nama",r.name,"Lionel Messi");
    eq("negara",r.country,"Argentina"); eq("nat id",r.nat,144);
    eq("tinggi",r.height,"170"); eq("berat",r.weight,"72"); eq("kaki(1=kiri)",r.foot,1);
    eq("posisi utama",r.mainPos(),"RWF"); eq("posisi tambahan",r.secondary,"[AMF, SS, CF]");
    eq("ovr",r.ovr,99); eq("jenis kartu",r.type,"Standard"); eq("ps1",r.ps1,5);
    eq("attr14",r.attrs.get(14),95); eq("attr20",r.attrs.get(20),93); eq("attr34",r.attrs.get(34),87); eq("attr40",r.attrs.get(40),78);
    eq("skill",r.skills,"[oneTouchPass, throughPassing, weightedPass, longRangeCurler]");
    // link saja
    PesdbParser.Result l=PesdbParser.parse("https://pesdb.net/efootball/players/kylian-mbappe-987654321098");
    eq("link: card",l.card,"987654321098"); eq("link: nama",l.name,"Kylian Mbappe");
    // teks salinan dgn tingkat B
    PesdbParser.Result t=PesdbParser.parse("Primary Position CF\nSecondary Positions SS (A) LWF (B)\nHeight 185\nWeight 80\nRight Foot");
    eq("teks: sec",t.secondary,"[SS, LWF]"); eq("teks: posLv",t.posLv,"{SS=2, LWF=1}"); eq("teks: kaki",t.foot,0);
    // kosong
    PesdbParser.Result e=PesdbParser.parse("");
    eq("kosong aman",e.card.isEmpty()&&e.skills.isEmpty(),true);
    System.out.println(fail==0?"SEMUA LULUS":"GAGAL: "+fail);
    System.exit(fail==0?0:1);
  }
}
