/* Bar tab bawah native (tahap D): #tabs tetap hidup sebagai sumber logika tapi tak digambar.
   Posisi, gaya, dan isi tiap tombol dikirim ke NativeTabBar.java (AndroidTabs.sync). Ketukan native memanggil
   tombol asli lewat __ntbTab. Gagal -> __ntbOff() mengembalikan bar web. */
(function(){
var A=window.AndroidTabs,N=document.getElementById('tabs'),R=document.documentElement,last='',shown=false,t=0,mo=null,mb=null,tmr=0;
if(!A||!A.sync||!N)return;
function grad(s){var i=s.backgroundImage.indexOf('linear-gradient(');if(i<0)return[];
 return s.backgroundImage.slice(i).match(/(rgba?\([^)]*\)|color\([^)]*\))/g)||[]}
function st(e,r){
 var q=e.getBoundingClientRect(),s=getComputedStyle(e),g=grad(s);
 return{x:q.left-r.left,y:q.top-r.top,w:q.width,h:q.height,f:s.backgroundColor,f2:g[0]||'',g:g[g.length-1]||'',r:parseFloat(s.borderTopLeftRadius)||0}}
/* dialog web yang harus terlihat di atas bar (view native ada di atas WebView) */
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
/* bar tertutup lembar/dialog web -> tampilkan bar web saja (cek elemen teratas di tengah tombol) */
function onTop(r){var m=document.elementFromPoint(r.left+r.width/2,r.top+r.height/2);return !!m&&(m===N||N.contains(m))}
function off(){
 if(shown){shown=false;R.classList.remove('ntab')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__ntbOff()}}}
function send(){
 t=0;
 try{
  var r=N.getBoundingClientRect(),bs=N.querySelectorAll('button[data-tab]');
  if(N.hidden||r.height<=0||!bs.length||busy()||!onTop(r))return off();
  var items=[];
  for(var i=0;i<bs.length;i++){
   var b=bs[i],q=b.getBoundingClientRect(),s=getComputedStyle(b),ic=b.querySelector('b'),is=ic?getComputedStyle(ic):s,
    lb=b.lastChild&&b.lastChild.nodeType===3?b.lastChild.textContent.trim():'',
    gl=ic?(ic.querySelector('svg')?'\uD83D\uDC64':ic.textContent.trim()):'';
   items.push({k:b.dataset.tab,on:b.classList.contains('on')?1:0,i:gl,l:lb,x:q.left-r.left,y:q.top-r.top,w:q.width,h:q.height,
    f:s.backgroundColor,r:parseFloat(s.borderTopLeftRadius)||0,c:s.color,ic:is.color,fs:parseFloat(s.fontSize)||11,ifs:parseFloat(is.fontSize)||14});
  }
  var j=JSON.stringify({v:1,iw:window.innerWidth,x:r.left,y:r.top,w:r.width,h:r.height,bar:st(N,r),items:items});
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('ntab')}
 }catch(e){window.__ntbOff()}
}
function soon(){if(!t)t=setTimeout(send,30)}
var css=document.createElement('style');css.id='ntbCss';
css.textContent='html.ntab body nav#tabs:not(#_):not(#__):not(#___){background:transparent!important;background-image:none!important;box-shadow:none!important;border-color:transparent!important;-webkit-backdrop-filter:none!important;backdrop-filter:none!important}'
 +'html.ntab body nav#tabs:not(#_):not(#__):not(#___)::before{display:none!important}'
 +'html.ntab body nav#tabs:not(#_):not(#__):not(#___)>*{opacity:0!important;animation:none!important;transition:none!important}';
document.head.appendChild(css);
window.__ntbTab=function(k){var b=N.querySelector('button[data-tab="'+k+'"]');if(b)b.click();soon()};
window.__ntbOff=function(){R.classList.remove('ntab');shown=false;try{mo.disconnect()}catch(e){}try{mb.disconnect()}catch(e){}try{clearInterval(tmr)}catch(e){}};
mo=new MutationObserver(soon);
mo.observe(N,{childList:true,subtree:true,attributes:true,attributeFilter:['hidden','class','data-tab']});
mb=new MutationObserver(soon);
mb.observe(document.body,{childList:true,attributes:true,attributeFilter:['class','hidden']});
mb.observe(R,{attributes:true,attributeFilter:['class','style']});
window.addEventListener('resize',soon);document.addEventListener('visibilitychange',soon);
tmr=setInterval(send,500);
soon();
})();
