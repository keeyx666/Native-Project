/* Header native (tahap E + F): tombol ID/XI/Buka/Simpan, judul KeeyX, lencana VIP, ikon Transparan dan Pengaturan
   tetap hidup di web sebagai sumber logika, hanya tak tampak (warna dan latar transparan; opacity asli tetap terbaca).
   Posisi, gaya, dan isi dikirim ke NativeHeader.java (AndroidHeader.sync). Gagal -> __nhdOff() mengembalikan tampilan web. */
(function(){
var A=window.AndroidHeader,H=document.querySelector('header'),R=document.documentElement,last='',shown=false,t=0,mo=null,mb=null,tmr=0;
if(!A||!A.sync||!H)return;
var SPEC=[['btnLang','text'],['btnMode','text'],['btnOpen','text'],['btnSave','text'],['btnGlass','icon'],['btnSet','icon'],['','title'],['','badge'],['btnOpen2','text']];
function grad(s){var i=s.backgroundImage.indexOf('linear-gradient(');if(i<0)return[];
 return s.backgroundImage.slice(i).match(/(rgba?\([^)]*\)|color\([^)]*\))/g)||[]}
function st(e,r){
 var q=e.getBoundingClientRect(),s=getComputedStyle(e),g=grad(s),bw=parseFloat(s.borderTopWidth)||0;
 return{x:q.left-r.left,y:q.top-r.top,w:q.width,h:q.height,f:s.backgroundColor,f2:g[0]||'',g:g[g.length-1]||'',
  r:parseFloat(s.borderTopLeftRadius)||0,bc:bw?s.borderTopColor:'',bw:bw}}
/* dialog web yang harus terlihat di atas header (view native ada di atas WebView) */
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
/* elemen tertutup lembar/dialog -> jangan digambar native */
function onTop(el,q){var m=document.elementFromPoint(q.left+q.width/2,q.top+q.height/2);return !!m&&(m===el||el.contains(m))}
function off(){
 if(shown){shown=false;R.classList.remove('nhd')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__nhdOff()}}}
function inView(q){var vw=window.innerWidth||0,vh=window.innerHeight||0;return q.right>0&&q.bottom>0&&q.left<vw&&q.top<vh}
function el(id,type){return id?document.getElementById(id):H.querySelector(type==='title'?'h1 .ttl':'h1 .kxPro')}
/* path dan lingkaran SVG ikon -> daftar path d + opacity */
function icons(b){
 var out=[],sv=b.querySelector('svg');if(!sv)return out;
 sv.querySelectorAll('path,circle').forEach(function(e){
  var d;
  if(e.tagName.toLowerCase()==='circle'){
   var cx=+e.getAttribute('cx')||0,cy=+e.getAttribute('cy')||0,r=+e.getAttribute('r')||0;
   d='M'+(cx-r)+' '+cy+'a'+r+' '+r+' 0 1 0 '+(2*r)+' 0a'+r+' '+r+' 0 1 0 '+(-2*r)+' 0';
  }else d=e.getAttribute('d')||'';
  if(d)out.push({d:d,a:parseFloat(e.getAttribute('opacity'))||1});
 });
 return out}
function pack(id,type){
 var b=el(id,type);if(!b)return null;
 var q=b.getBoundingClientRect(),s=getComputedStyle(b);
 if(q.height<=0||s.display==='none'||s.visibility==='hidden')return null;
 if(!inView(q)||!onTop(b,q))return null;
 var p=st(b,{left:0,top:0}),op=parseFloat(s.opacity);
 p.k=id||type;p.type=type==='icon'?'icon':'text';
 p.op=isNaN(op)?1:op;
 p.cx=q.left+q.width/2;p.cy=q.top+q.height/2;
 p.dis=b.disabled?1:0;
 p.c=s.color;if(type==='icon'){/* web disembunyikan dengan color:transparent, jadi warna ikon diambil dari variabel tema (--ac saat aktif, selain itu --tx) */var _cs=getComputedStyle(R),_v=(_cs.getPropertyValue(b.classList.contains('on')?'--ac':'--tx')||'').trim();if(_v)p.c=_v;}p.fs=parseFloat(s.fontSize)||13;p.fw=parseInt(s.fontWeight,10)||400;
 p.pl=parseFloat(s.paddingLeft)||0;p.ga=type==='title'?'l':'c';
 p.t=(b.textContent||'').trim();
 if(type==='title'){
  var ml=b.querySelector('.ml'),mq=ml.getBoundingClientRect(),mg=grad(getComputedStyle(ml));
  p.t=b.firstChild&&b.firstChild.nodeType===3?b.firstChild.textContent.trim():'Keey';
  p.t2=(ml.textContent||'').trim();p.c2=mg[0]||getComputedStyle(ml).color;
  p.w=mq.right-q.left; /* lebar judul = teks "Keey" + "X", tanpa lencana */
 }
 if(type==='icon'){
  var sv=b.querySelector('svg'),sq=sv.getBoundingClientRect();
  p.sx=sq.left-q.left;p.sy=sq.top-q.top;p.sw=sq.width;p.sh=sq.height;
  p.sk=parseFloat(getComputedStyle(sv).strokeWidth)||2;
  p.paths=icons(b);
 }
 return p}
function send(){
 t=0;
 try{
  if(busy())return off();
  var items=[];
  /* atribut data-* tidak dipantau pengamat mutasi (hanya class/style), jadi tidak memicu kirim ulang berantai */
  R.setAttribute('data-nhr','');
  try{
   for(var i=0;i<SPEC.length;i++){
    var p=pack(SPEC[i][0],SPEC[i][1]);
    if(p)items.push(p);
   }
  }finally{R.removeAttribute('data-nhr')}
  if(!items.length)return off();
  var j=JSON.stringify({v:1,iw:window.innerWidth,items:items});
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('nhd')}
 }catch(e){window.__nhdOff()}
}
function soon(){if(!t)t=setTimeout(send,16)}
/* sembunyikan tampilan web: warna, latar, dan teks dibuat transparan; opacity tidak diubah supaya terbaca asli */
var css=document.createElement('style');css.id='nhdCss';
css.textContent=
 /* sembunyikan tampilan web: warna, latar, dan garis tepi dibuat transparan. Saat membaca gaya (html[data-nhr]) bagian ini
    dilepas sebentar supaya latar, garis, dan warna asli tombol tetap terbaca dan digambar native. */
 'html.nhd:not([data-nhr]) #btnLang,html.nhd:not([data-nhr]) #btnMode,html.nhd:not([data-nhr]) #btnOpen,html.nhd:not([data-nhr]) #btnSave,html.nhd:not([data-nhr]) #btnGlass,html.nhd:not([data-nhr]) #btnSet,html.nhd:not([data-nhr]) #btnOpen2{color:transparent!important;-webkit-text-fill-color:transparent!important;background:transparent!important;background-image:none!important;border-color:transparent!important}'
 +'html.nhd #btnLang,html.nhd #btnMode,html.nhd #btnOpen,html.nhd #btnSave,html.nhd #btnGlass,html.nhd #btnSet,html.nhd #btnOpen2{box-shadow:none!important;text-shadow:none!important;animation:none!important;transition:none!important}'
 +'html.nhd:not([data-nhr]) #btnLang *,html.nhd:not([data-nhr]) #btnMode *,html.nhd:not([data-nhr]) #btnOpen *,html.nhd:not([data-nhr]) #btnSave *,html.nhd:not([data-nhr]) #btnOpen2 *{color:transparent!important;-webkit-text-fill-color:transparent!important;background:none!important}'
 +'html.nhd #btnLang *,html.nhd #btnMode *,html.nhd #btnOpen *,html.nhd #btnSave *,html.nhd #btnOpen2 *{text-shadow:none!important}'
 +'html.nhd:not([data-nhr]) #btnGlass svg,html.nhd:not([data-nhr]) #btnSet svg{stroke:transparent!important}'
 +'html.nhd:not([data-nhr]) header h1 .ttl,html.nhd:not([data-nhr]) header h1 .ttl *{color:transparent!important;-webkit-text-fill-color:transparent!important;background:transparent!important;background-image:none!important}'
 +'html.nhd header h1 .ttl,html.nhd header h1 .ttl *{text-shadow:none!important;animation:none!important}'
 +'html.nhd:not([data-nhr]) header h1 .kxPro{border-color:transparent!important}'
 +'html.nhd header h1 .kxPro{box-shadow:none!important}'
 +'html.nhd header h1 .kxPro::before,html.nhd header h1 .kxPro::after{display:none!important}'
 /* sisa tampilan web yang tadinya masih menyembul di bawah view native: garis kotak judul (jadi dobel), isi tombol (teks/lencana VIP), kilau tombol XI */
 +'html.nhd:not([data-nhr]) header h1 .ttl{border-color:transparent!important;box-shadow:none!important}'
 +'html.nhd:not([data-nhr]) #btnLang *,html.nhd:not([data-nhr]) #btnMode *,html.nhd:not([data-nhr]) #btnOpen *,html.nhd:not([data-nhr]) #btnSave *,html.nhd:not([data-nhr]) #btnOpen2 *{visibility:hidden!important}'
 +'html.nhd #btnMode::before,html.nhd #btnMode::after{display:none!important;animation:none!important}';
document.head.appendChild(css);
window.__nhdOff=function(){R.classList.remove('nhd');shown=false;
 try{mo.disconnect()}catch(e){}try{mb.disconnect()}catch(e){}try{clearInterval(tmr)}catch(e){}
 document.removeEventListener('scroll',send,true)};
window.addEventListener('resize',soon);document.addEventListener('visibilitychange',soon);
/* header ikut tergulir: kirim ulang langsung, jangan ditunda */
document.addEventListener('scroll',send,true);
mo=new MutationObserver(soon);
mo.observe(H,{childList:true,subtree:true,characterData:true,attributes:true,attributeFilter:['hidden','class','disabled','style']});
mb=new MutationObserver(soon);
mb.observe(document.body,{childList:true,attributes:true,attributeFilter:['class','hidden']});
mb.observe(R,{attributes:true,attributeFilter:['class','style']});
tmr=setInterval(send,500);
soon();
})();
