/* Daftar XI native (tahap J): di mode XI, daftar Substitutes / Reserves + bilah urutan digambar View Android (NativeXi.java).
   Lapangan tetap web. Kolom daftar di halaman disembunyikan (visibility) dan diberi tinggi sama dengan daftar native;
   posisinya dikirim tiap gulir lewat AndroidXi.pos(). Ketukan native menekan elemen aslinya (__xiTap / __xiSel).
   Gagal -> __xiOff() mengembalikan tampilan web. */
(function(){
var A=window.AndroidXi,R=document.documentElement,V=document.getElementById('view'),SC=document.getElementById('scr'),
 last='',shown=false,t=0,NID=0,cd=null,mo=null,HH=0,raf=0,lp='',col2=null,dead=false;
if(!A||!A.sync||!V||!SC)return;
var TH=['bg','card','tx','ac','ac2','line','sf','mut','bg2','warn'];
function col(v){
 try{if(!cd){cd=document.createElement('i');cd.style.cssText='display:none';document.body.appendChild(cd)}
  cd.style.color='';cd.style.color='var(--'+v+')';return getComputedStyle(cd).color}catch(e){return''}}
function theme(){var o={},i;for(i=0;i<TH.length;i++)o[TH[i]]=col(TH[i]);return o}
function txt(e){return(e&&e.textContent||'').replace(/\s+/g,' ').trim()}
function nid(e){var n=++NID;e.setAttribute('data-nid',n);return n}
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden]),#sheet:not([hidden]),#setPanel:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function gm(){return document.body.classList.contains('gm')&&!!V.querySelector('.gwrap')}
function row(e){
 var chip=e.querySelector('.gchip'),im=e.querySelector('.gp img'),nm=e.querySelector('.gwho b'),st=e.querySelector('.gst'),fa=e.querySelector('.gfa');
 var emp=e.classList.contains('gempty-row');
 return{id:nid(e),chip:txt(chip),rc:chip?getComputedStyle(chip).backgroundColor:'',
  img:im?(im.getAttribute('src')||''):'',ini:emp?'?':(im?'':txt(e.querySelector('.gp .face'))),
  name:txt(nm),st:txt(st),stc:st?getComputedStyle(st).color:'',fa:fa?(fa.firstChild?String(fa.firstChild.textContent||'').trim():''):'',
  hi:fa&&fa.classList.contains('hi')?1:0,inj:e.querySelector('.ginj')?1:0,sel:e.classList.contains('gsel')?1:0,emp:emp?1:0}}
function lists(c2){
 return Array.prototype.map.call(c2.querySelectorAll('.glist'),function(g){
  var h3=g.querySelector('h3'),sp=h3&&h3.querySelector('span'),rs=g.querySelectorAll('.grow'),hd=g.querySelectorAll('.ghead span'),p=g.querySelector('p.hint'),
   tt=h3?String(h3.firstChild&&h3.firstChild.textContent||'').trim():'';
  return{t:tt,c:txt(sp),hint:p?txt(p):'',h0:txt(hd[0])||'POS',h1:txt(hd[1])||'PEMAIN',h2:txt(hd[2])||'STATUS',h3:txt(hd[3])||'LELAH',
   rows:Array.prototype.map.call(rs,row)}})}
function sortBar(c2){
 var s=c2.querySelector('select#gSortBy'),d=c2.querySelector('button[data-act="gSortDir"]');
 if(!s)return null;
 var o=[],i;for(i=0;i<s.options.length;i++)o.push({v:s.options[i].value,l:txt(s.options[i])});
 return{id:nid(s),opts:o,cur:s.value,t:s.selectedOptions&&s.selectedOptions[0]?txt(s.selectedOptions[0]):'',
  dir:d?{id:nid(d),x:txt(d)}:null}}
function region(){
 var r=SC.getBoundingClientRect(),bot=r.bottom,b=document.querySelector('.gbar');
 if(b){var q=b.getBoundingClientRect();if(q.height>0)bot=Math.min(bot,q.top)}
 return{x:r.left,y:r.top,w:r.width,h:bot-r.top}}
function off(){
 if(shown){shown=false;R.classList.remove('xin');if(col2)col2.style.height=''}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__xiOff()}}}
function sendPos(){
 raf=0;if(!shown||!col2)return;
 var r=col2.getBoundingClientRect(),s=Math.round(r.left*10)+'|'+Math.round(r.top*10);
 if(s!==lp){lp=s;try{A.pos(r.left,r.top)}catch(e){}}}
function posSoon(){if(!raf)raf=requestAnimationFrame(sendPos)}
function send(){
 t=0;if(dead)return;
 try{
  if(!gm()||busy())return off();
  var w=V.querySelector('.gwrap');col2=w&&w.children[1];
  if(!col2)return off();
  var g=region();if(g.h<60||g.w<100)return off();
  var cr=col2.getBoundingClientRect();
  if(!shown){shown=true;R.classList.add('xin')}
  if(HH>0)col2.style.height=HH+'px';
  cr=col2.getBoundingClientRect();
  var j=JSON.stringify({v:1,iw:window.innerWidth,rx:g.x,ry:g.y,rw:g.w,rh:g.h,x:cr.left,y:0,w:cr.width,th:theme(),sort:sortBar(col2),lists:lists(col2)});
  if(j!==last){last=j;A.sync(j)}
  lp='';posSoon();
 }catch(e){window.__xiOff()}}
function soon(){if(!t)t=setTimeout(send,40)}
var st0=document.createElement('style');st0.id='xiCss';
st0.textContent='html.xin .gwrap>div:nth-child(2){visibility:hidden!important;overflow:hidden!important}';
document.head.appendChild(st0);
function tgt(n){return V.querySelector('[data-nid="'+n+'"]')}
window.__xiH=function(h){var n=Math.ceil(h);if(n!==HH){HH=n;if(col2&&shown)col2.style.height=HH+'px';posSoon()}};
window.__xiTap=function(n){var e=tgt(n);if(!e)return;e.click();soon()};
window.__xiSel=function(n,v){var e=tgt(n);if(!e)return;e.value=v;e.dispatchEvent(new Event('change',{bubbles:true}));soon()};
window.__xiOff=function(){dead=true;R.classList.remove('xin');shown=false;try{if(col2)col2.style.height=''}catch(e){}try{mo.disconnect()}catch(e){}};
mo=new MutationObserver(soon);
mo.observe(V,{childList:true,subtree:true,characterData:true,attributes:true,attributeFilter:['class','hidden','disabled','value','src']});
mo.observe(document.body,{attributes:true,attributeFilter:['class']});
window.addEventListener('scroll',posSoon,true);
window.addEventListener('resize',function(){lp='';soon()});
document.addEventListener('visibilitychange',soon);
soon();
})();
