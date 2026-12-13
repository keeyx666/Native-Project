/* Toolbar Pemain native (tahap B): elemen di #tbBar tetap hidup sebagai sumber status/logika tapi tak digambar.
   Posisi + gaya + isi dikirim ke NativeToolbar.java (AndroidToolbar.sync); ketikan/ketukan native memicu elemen asli
   lewat __ntbType / __ntbAct / __ntbSort. Gagal -> __ntbOff() mengembalikan toolbar web. */
(function(){
var A=window.AndroidToolbar,B=document.getElementById('tbBar'),R=document.documentElement,last='',shown=false,t=0;
if(!A||!A.sync||!B)return;
function grad(s){return(s.backgroundImage.indexOf('linear-gradient')===0&&s.backgroundImage.match(/(rgba?\([^)]*\)|color\([^)]*\))/g))||[]}
function st(e,r){
 var q=e.getBoundingClientRect(),s=getComputedStyle(e),g=grad(s),bw=parseFloat(s.borderTopWidth)||0;
 return{x:q.left-r.left,y:q.top-r.top,w:q.width,h:q.height,f:s.backgroundColor,f2:g[0]||'',g:g[g.length-1]||'',
  c:s.color,bc:bw?s.borderTopColor:'',bw:bw,r:parseFloat(s.borderBottomLeftRadius)||0,fs:parseFloat(s.fontSize)||14,pl:parseFloat(s.paddingLeft)||0}}
/* dialog web yang harus terlihat di atas toolbar (view native ada di atas WebView) */
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function off(){
 if(shown){shown=false;R.classList.remove('ntb')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__ntbOff()}}}
function send(){
 t=0;
 try{
  var T=B.querySelector(':scope>.row.tb'),i=T&&T.querySelector('input#q'),a=T&&T.querySelector('button[data-act="addPlayer"]'),
   s=T&&T.querySelector('select#sortBy'),d=T&&T.querySelector('button[data-act="sortDir"]'),r=B.getBoundingClientRect();
  if(!T||!i||!a||!s||!d||B.hidden||r.height<=0||getComputedStyle(B).visibility==='hidden'||busy())return off();
  var o=[],k,op=s.options;
  for(k=0;k<op.length;k++)o.push({v:op[k].value,l:(op[k].textContent||'').trim()});
  var sel=st(s,r);sel.t=(s.selectedOptions&&s.selectedOptions[0]?s.selectedOptions[0].textContent:'').trim();sel.opts=o;sel.cur=s.value;
  var add=st(a,r);add.t=(a.textContent||'').trim();add.a='addPlayer';
  var dir=st(d,r);dir.t=(d.textContent||'').trim();dir.a='sortDir';
  var q=st(i,r);q.ph=i.placeholder||'';q.val=i.value||'';
  var j=JSON.stringify({v:1,iw:window.innerWidth,x:r.left,y:r.top,w:r.width,h:r.height,q:q,add:add,sel:sel,dir:dir});
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('ntb')}
 }catch(e){window.__ntbOff()}}
function soon(){if(!t)t=setTimeout(send,30)}
var st0=document.createElement('style');st0.id='ntbCss';
st0.textContent='html.ntb #tbBar>.row.tb{opacity:0!important;pointer-events:none!important}';
document.head.appendChild(st0);
/* dari native */
window.__ntbType=function(v){var i=B.querySelector('input#q');if(!i)return;i.value=v;i.dispatchEvent(new Event('input',{bubbles:true}))};
window.__ntbAct=function(a){var b=B.querySelector('button[data-act="'+a+'"]');if(b)b.click();soon()};
window.__ntbSort=function(v){var s=B.querySelector('select#sortBy');if(!s)return;s.value=v;s.dispatchEvent(new Event('change',{bubbles:true}));soon()};
window.__ntbOff=function(){R.classList.remove('ntb');shown=false;try{mo.disconnect()}catch(e){}try{clearInterval(iv)}catch(e){}};
var mo=new MutationObserver(soon);
mo.observe(B,{childList:true,subtree:true,attributes:true,attributeFilter:['hidden','class','style','value']});
mo.observe(document.body,{childList:true,attributes:true,attributeFilter:['class','hidden']});
mo.observe(R,{attributes:true,attributeFilter:['class','style']});
window.addEventListener('resize',soon);document.addEventListener('visibilitychange',soon);
var iv=setInterval(send,500); /* geometri bisa berubah tanpa mutasi (putar layar, font) */
soon();
})();
