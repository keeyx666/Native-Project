/* Lapangan XI native (tahap L): di mode XI, lapangan hijau + 11 kartu pemain (.gpitch) digambar View Android (NativePitch.java).
   Lapangan web tetap hidup sebagai sumber data & logika, hanya disembunyikan (visibility) dan tetap memakai ruangnya;
   posisinya dikirim tiap gulir lewat AndroidPitch.pos(). Ketukan native menekan elemen aslinya (__xpTap);
   geser-tukar native memanggil __xpDrop (pilih sumber lalu ketuk sasaran, jadi logika tukar/tempatkan tetap milik halaman).
   Gagal -> __xpOff() mengembalikan tampilan web. */
(function(){
var A=window.AndroidPitch,R=document.documentElement,V=document.getElementById('view'),SC=document.getElementById('scr'),
 last='',shown=false,t=0,cd=null,mo=null,raf=0,lp='',dead=false,P0=null;
if(!A||!A.sync||!V||!SC)return;
var TH=['bg','card','tx','ac','ac2','line','sf','mut','bg2','warn','inp2'];
function col(v){
 try{if(!cd){cd=document.createElement('i');cd.style.cssText='display:none';document.body.appendChild(cd)}
  cd.style.color='';cd.style.color='var(--'+v+')';return getComputedStyle(cd).color}catch(e){return''}}
function theme(){var o={},i;for(i=0;i<TH.length;i++)o[TH[i]]=col(TH[i]);return o}
function txt(e){return(e&&e.textContent||'').replace(/\s+/g,' ').trim()}
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden]),#sheet:not([hidden]),#setPanel:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function gm(){return document.body.classList.contains('gm')&&!!V.querySelector('.gwrap .gpitch')}
function region(){
 var r=SC.getBoundingClientRect(),bot=r.bottom,b=document.querySelector('.gbar');
 if(b){var q=b.getBoundingClientRect();if(q.height>0)bot=Math.min(bot,q.top)}
 return{x:r.left,y:r.top,w:r.width,h:bot-r.top}}
function num(v,d){var n=parseFloat(v);return isNaN(n)?d:n}
function cropOf(im){
 if(!im)return null;var s=im.style,z=s.getPropertyValue('--fz'),x=s.getPropertyValue('--fx'),y=s.getPropertyValue('--fy');
 if(!z&&!x&&!y)return null;
 return{z:num(z,1),x:num(x,50),y:num(y,0)}}
function inis(n){return String(n||'').split(' ').map(function(w){return w[0]||''}).join('').slice(0,2)}
function toks(p){
 return Array.prototype.map.call(p.querySelectorAll(':scope>.gtok'),function(e){
  var st=e.getAttribute('style')||'',m1=/left:\s*(-?[\d.]+)%/.exec(st),m2=/bottom:\s*(-?[\d.]+)%/.exec(st),
   emp=e.classList.contains('gempty')?1:0,
   key=emp?'s'+e.getAttribute('data-gslot'):'g'+e.getAttribute('data-gsel'),
   gp=e.querySelector('.gpos'),im=e.querySelector('.face img'),nm=e.querySelector('.gnm'),fc=e.querySelector('.face'),
   o={k:key,x:m1?+m1[1]:50,y:m2?+m2[1]:50,rc:(e.style.getPropertyValue('--rc')||'').trim(),pos:txt(gp),nm:txt(nm),emp:emp,
    cap:e.querySelector('.gcap')?1:0,sel:e.classList.contains('gsel')?1:0};
  if(!emp){
   o.img=im?(im.getAttribute('src')||''):'';
   o.ini=im?'':txt(fc);
   if(!o.ini)o.ini=inis(o.nm);
   var c=cropOf(im);if(c)o.cr=c}
  return o})}
function off(){
 if(shown){shown=false;R.classList.remove('xpn')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__xpOff()}}}
function sendPos(){
 raf=0;if(!shown||!P0)return;
 var r=P0.getBoundingClientRect(),s=Math.round(r.left*10)+'|'+Math.round(r.top*10);
 if(s!==lp){lp=s;try{A.pos(r.left,r.top)}catch(e){}}}
function posSoon(){if(!raf)raf=requestAnimationFrame(sendPos)}
function send(){
 t=0;if(dead)return;
 try{
  if(!gm()||busy())return off();
  var p=V.querySelector('.gwrap .gpitch');if(!p)return off();
  P0=p;
  var g=region();if(g.h<60||g.w<100)return off();
  if(!shown){shown=true;R.classList.add('xpn')}
  var pr=p.getBoundingClientRect(),lg=p.querySelector(':scope>.glogo'),dr=p.querySelector('.gdir'),
   tk=p.querySelector('.gtok'),av=p.querySelector('.gav');
  var j=JSON.stringify({v:1,iw:window.innerWidth,rx:g.x,ry:g.y,rw:g.w,rh:g.h,x:pr.left,w:p.offsetWidth,h:p.offsetHeight,
   sz:av?av.offsetWidth:64,tw:tk?tk.offsetWidth:0,th:theme(),logo:lg?(lg.getAttribute('src')||''):'',dir:txt(dr),toks:toks(p)});
  if(j!==last){last=j;A.sync(j)}
  lp='';posSoon();
 }catch(e){window.__xpOff()}}
function soon(){if(!t)t=setTimeout(send,40)}
var st0=document.createElement('style');st0.id='xpCss';
st0.textContent='html.xpn .gwrap .gpitch{visibility:hidden!important}';
document.head.appendChild(st0);
function tokEl(k){
 var n=k.slice(1);
 return k.charAt(0)==='s'?V.querySelector('.gpitch .gtok[data-gslot="'+n+'"]'):V.querySelector('.gpitch .gtok[data-gsel="'+n+'"]')}
window.__xpTap=function(k){var e=tokEl(k);if(!e)return;e.click();soon()};
/* geser-tukar: pilih sumber (ketuk), lalu ketuk sasaran. Sasaran dicari ulang setelah pilihan karena halaman menggambar ulang. */
window.__xpDrop=function(src,kind,dst){
 try{
  var sel='',r,a;
  if(kind==='r'){
   r=V.querySelector('[data-nid="'+dst+'"]');if(!r)return;
   a=r.getAttribute('data-gsel');
   sel=a!=null?'.grow[data-gsel="'+a+'"]':'.grow[data-gslot="'+r.getAttribute('data-gslot')+'"]'}
  else{
   var n=dst.slice(1);
   sel=dst.charAt(0)==='s'?'.gpitch .gtok[data-gslot="'+n+'"]':'.gpitch .gtok[data-gsel="'+n+'"]'}
  var si=src.slice(1),cur=V.querySelector('[data-gsel].gsel');
  if(cur&&cur.getAttribute('data-gsel')!==si)cur.click();
  cur=V.querySelector('[data-gsel].gsel');
  if(!cur||cur.getAttribute('data-gsel')!==si){var s2=tokEl(src);if(s2)s2.click()}
  var te=V.querySelector(sel);if(te)te.click();
 }catch(e){}
 soon()};
window.__xpScroll=function(d){
 try{var y0=SC.scrollTop;SC.scrollTop=y0+d;if(SC.scrollTop===y0)window.scrollBy(0,d)}catch(e){}
 posSoon()};
window.__xpOff=function(){
 dead=true;R.classList.remove('xpn');shown=false;
 try{mo.disconnect()}catch(e){}};
mo=new MutationObserver(soon);
mo.observe(V,{childList:true,subtree:true,characterData:true,attributes:true,attributeFilter:['class','hidden','style','src']});
mo.observe(document.body,{attributes:true,attributeFilter:['class']});
window.addEventListener('scroll',posSoon,true);
window.addEventListener('resize',function(){lp='';soon()});
document.addEventListener('visibilitychange',soon);
soon();
})();
