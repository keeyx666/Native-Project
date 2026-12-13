/* Tombol kaset musik native (tahap 13): #btnMusic digambar CassetteView (NativeCassette.java), sama dengan piringan melayang.
   Tombol web tetap hidup untuk geser / ketuk (dibuat tak terlihat, bukan disembunyikan, supaya tetap menerima sentuhan);
   posisinya dikirim tiap frame saat digeser / beranimasi. Ada dialog / panel Pengaturan -> native disembunyikan dan versi web
   tampil. Gagal -> __ncOff() mengembalikan web. */
(function(){
var A=window.AndroidCass,R=document.documentElement,B=document.getElementById('btnMusic'),
 last='',sent='',cjC='',cjT=0,shown=false,raf=0,until=0,mo=null,dead=false,down=false;
if(!A||!A.sync||!B||typeof window.__kxCass!=='function'||R.classList.contains('basic'))return;
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden]),#setPanel:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function state(){var n=performance.now();if(cjC&&n-cjT<400)return cjC;cjT=n;try{cjC=window.__kxCass()}catch(e){}return cjC}
function off(){
 if(shown){shown=false;R.classList.remove('ncs')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__ncOff()}}}
function send(){
 raf=0;if(dead)return;
 try{
  if(B.hidden||busy())return off();
  var q=B.getBoundingClientRect(),s=getComputedStyle(B);
  if(q.width<=0||q.height<=0||s.display==='none'||s.visibility==='hidden')return off();
  var o={v:1,iw:window.innerWidth,x:q.left,y:q.top,w:q.width,h:q.height},cj=state();
  if(cj&&cj!==sent){o.cj=cj;sent=cj}
  var j=JSON.stringify(o);
  if(j!==last||o.cj){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('ncs')}
 }catch(e){window.__ncOff()}}
function soon(){if(!raf)raf=requestAnimationFrame(send)}
function burst(ms){until=performance.now()+(ms||900);(function l(){soon();if(!dead&&(down||performance.now()<until))requestAnimationFrame(l)})()}
var st=document.createElement('style');st.id='ncsCss';
st.textContent='html.ncs #btnMusic{opacity:0!important;transition:none!important}';document.head.appendChild(st);
window.__ncOff=function(){dead=true;R.classList.remove('ncs');shown=false;try{mo.disconnect()}catch(e){}
 window.removeEventListener('resize',soon)};
B.addEventListener('pointerdown',function(){down=true;burst()},true);
window.addEventListener('pointerup',function(){down=false;burst()},true);
window.addEventListener('pointercancel',function(){down=false;burst()},true);
window.addEventListener('resize',soon);
mo=new MutationObserver(function(){cjT=0;burst()});
mo.observe(B,{attributes:true,attributeFilter:['style','class','hidden','data-side']});
mo.observe(R,{attributes:true,attributeFilter:['style','class']});
mo.observe(document.body,{childList:true,attributes:true,attributeFilter:['class']});
setInterval(function(){if(!dead){cjT=0;soon()}},700);
burst();
})();
