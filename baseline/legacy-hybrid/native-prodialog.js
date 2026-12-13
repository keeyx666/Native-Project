/* (tahap 12: dialog isian (uiPrompt) native penuh lewat NativeMenu, ditandai data-nmu -> dilewati di sini)
   (tahap L: lembar pilihan (.selsheet, termasuk kolom cari dan pilihan klub ber-logo) juga native penuh, ditandai data-npd)
   (tahap K: #numPop dan #failOv juga native penuh, sama ditandai data-npd)
   (tahap J: dialog konfirmasi/peringatan tanpa kolom isian kini sepenuhnya native lewat PopPanel, ditandai data-npd -> dilewati di sini)
   Tombol dialog native (tahap G + H): tombol di dalam dialog web (popup Pro, konfirmasi, angka, pilihan, gagal)
   digambar View Android selama dialog terbuka. Yang digambar native: tombol yang punya teks dan tanpa ikon SVG.
   Tombol ikon-saja atau ikon+teks tetap web. Kolom isian tetap web. Ketukan diteruskan sebagai sentuhan asli.
   Gagal -> __nprOff() mengembalikan tampilan web.
   Panel Transparan #glPanel kini popup native penuh lewat PopPanel (tahap I), bukan lagi lewat file ini. */
(function(){
var A=window.AndroidProDlg,R=document.documentElement,last='',shown=false,raf=0,sched=0,mo=null;
if(!A||!A.sync)return;
var SEL=['#proBack.on #proDlg','.uidlg:not([data-npd]):not([data-nmu])','#numPop:not([data-npd])','.selsheet:not([data-npd]) .selcard','#failOv:not([data-npd]) .failcard','#ovAsk'];   /* #glPanel kini popup native penuh (tahap I) */
function grad(s){var i=s.backgroundImage.indexOf('linear-gradient(');if(i<0)return[];
 return s.backgroundImage.slice(i).match(/(rgba?\([^)]*\)|color\([^)]*\))/g)||[]}
function st(e,r){
 var q=e.getBoundingClientRect(),s=getComputedStyle(e),g=grad(s),bw=parseFloat(s.borderTopWidth)||0;
 return{x:q.left-r.left,y:q.top-r.top,w:q.width,h:q.height,f:s.backgroundColor,f2:g[0]||'',g:g[g.length-1]||'',
  r:parseFloat(s.borderTopLeftRadius)||0,bc:bw?s.borderTopColor:'',bw:bw}}
/* dialog yang benar-benar tampil (punya ukuran di layar) */
function dialogs(){
 var out=[];
 SEL.forEach(function(q){document.querySelectorAll(q).forEach(function(d){
  if(d.getBoundingClientRect().height>0)out.push(d)})});
 return out}
/* tombol yang tertutup dialog lain di atasnya -> tidak digambar native */
function onTop(el,q){var m=document.elementFromPoint(q.left+q.width/2,q.top+q.height/2);return !!m&&(m===el||el.contains(m))}
function clearMarks(){document.querySelectorAll('[data-npr]').forEach(function(e){e.removeAttribute('data-npr')})}
function off(){
 if(shown){shown=false;R.classList.remove('npr')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__nprOff()}}}
function send(){
 try{
  var ds=dialogs(),items=[],seen=new Set();
  for(var ci=0;ci<ds.length;ci++){
   var bs=ds[ci].querySelectorAll('button');
   for(var bi=0;bi<bs.length;bi++){
    if(seen.has(bs[bi]))continue;seen.add(bs[bi]);var b=bs[bi],q=b.getBoundingClientRect(),s=getComputedStyle(b),t=(b.textContent||'').trim();
    var ok=t.length>0&&!b.querySelector('svg')&&q.height>0&&s.display!=='none'&&s.visibility!=='hidden'&&onTop(b,q);
    if(!ok){b.removeAttribute('data-npr');continue}
    b.setAttribute('data-npr','1');
    var p=st(b,{left:0,top:0}),op=parseFloat(s.opacity);
    p.k='c'+ci+'b'+bi;p.t=t;p.op=isNaN(op)?1:op;p.dis=b.disabled?1:0;
    p.cx=q.left+q.width/2;p.cy=q.top+q.height/2;
    p.c=s.color;p.fs=parseFloat(s.fontSize)||13;p.fw=parseInt(s.fontWeight,10)||400;
    items.push(p);
   }
  }
  if(!items.length)return off();
  var j=JSON.stringify({v:1,iw:window.innerWidth,items:items});
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('npr')}
 }catch(e){window.__nprOff()}
}
/* selama ada dialog tampil, posisi dikirim tiap frame (dialog punya animasi buka/tutup) */
function loop(){send();raf=dialogs().length?requestAnimationFrame(loop):0}
function onState(){
 if(dialogs().length){if(!raf)raf=requestAnimationFrame(loop)}
 else{if(raf){cancelAnimationFrame(raf);raf=0}clearMarks();send()}
}
function soon(){if(!sched)sched=setTimeout(function(){sched=0;onState()},0)}
var css=document.createElement('style');css.id='nprCss';
css.textContent='html.npr button[data-npr]{color:transparent!important;-webkit-text-fill-color:transparent!important;background:transparent!important;background-image:none!important;border-color:transparent!important;box-shadow:none!important;text-shadow:none!important;animation:none!important;transition:none!important}'
 +'html.npr button[data-npr] *{color:transparent!important;-webkit-text-fill-color:transparent!important;background:none!important;text-shadow:none!important}';
document.head.appendChild(css);
window.__nprOff=function(){R.classList.remove('npr');shown=false;
 try{mo.disconnect()}catch(e){}
 if(raf){cancelAnimationFrame(raf);raf=0}
 if(sched){clearTimeout(sched);sched=0}
 window.removeEventListener('resize',soon);clearMarks()};
window.addEventListener('resize',soon);
mo=new MutationObserver(soon);
mo.observe(document.body,{childList:true,subtree:true,attributes:true,attributeFilter:['class','hidden']});
onState();
})();
