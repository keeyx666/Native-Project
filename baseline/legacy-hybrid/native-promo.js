/* Banner promo / VIP native (tahap M): kartu #promoBn .pbc digambar View Android (NativePromo.java).
   Banner web tetap hidup sebagai sumber logika dan pengambil ruang (disembunyikan lewat visibility), posisinya dikirim
   tiap gulir / perubahan. Ketukan native menekan elemen aslinya (__nbTap = buka dialog Pro, __nbClose = tutup hari ini).
   Ada dialog / lembar terbuka -> native disembunyikan dan versi web tampil. Gagal -> __nbOff() mengembalikan web. */
(function(){
var A=window.AndroidPromo,R=document.documentElement,B=document.getElementById('promoBn'),SC=document.getElementById('scr'),
 SH=document.getElementById('sheet'),last='',shown=false,raf=0,until=0,mo=null,dead=false;
if(!A||!A.sync||!B)return;
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden]),#setPanel:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function txt(e){return(e&&e.textContent||'').replace(/\s+/g,' ').trim()}
function off(){
 if(shown){shown=false;R.classList.remove('nbn')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__nbOff()}}}
function send(){
 raf=0;if(dead)return;
 try{
  var c=B.classList.contains('on')?B.querySelector('.pbc'):null;
  if(!c||(SH&&!SH.hidden)||busy())return off();
  var q=c.getBoundingClientRect();
  if(q.height<=0||q.width<=0)return off();
  /* area terlihat: area gulir (kalau banner ada di dalamnya) dikurangi header dan menu bawah */
  var top=0,bot=window.innerHeight,hd=document.querySelector('header'),N=document.getElementById('tabs');
  if(SC&&SC.contains(B)){var v=SC.getBoundingClientRect();top=Math.max(top,v.top);bot=Math.min(bot,v.bottom)}
  if(hd){var hr=hd.getBoundingClientRect();if(hr.height>0)top=Math.max(top,hr.bottom)}
  if(N&&!N.hidden){var nr=N.getBoundingClientRect();if(nr.height>0)bot=Math.min(bot,nr.top)}
  if(q.bottom<=top+1||q.top>=bot-1)return off();
  var s=getComputedStyle(c),gs=(s.backgroundImage.match(/rgba?\([^)]*\)/g)||[]),
   i=c.querySelector('.pbi'),b=c.querySelector('.pbt>b'),sp=c.querySelector('.pbt>span'),em=c.querySelector('.pbt>em'),
   op=parseFloat(getComputedStyle(B).opacity);
  var j=JSON.stringify({v:1,iw:window.innerWidth,cx:0,cy:top,cw:window.innerWidth,ch:bot-top,x:q.left,y:q.top,w:q.width,h:q.height,
   op:isNaN(op)?1:op,g:gs,bc:s.borderTopColor,r:parseFloat(s.borderTopLeftRadius)||16,i:txt(i),t:txt(b),s:sp?sp.innerHTML:'',
   e:em?txt(em):''});
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('nbn')}
 }catch(e){window.__nbOff()}}
function soon(){if(!raf)raf=requestAnimationFrame(send)}
/* animasi masuk banner (0,5 dtk): posisi dikirim tiap frame sebentar */
function burst(){until=performance.now()+700;(function l(){soon();if(!dead&&performance.now()<until)requestAnimationFrame(l)})()}
var st=document.createElement('style');st.id='nbnCss';
st.textContent='html.nbn #promoBn .pbc{visibility:hidden!important}';document.head.appendChild(st);
window.__nbTap=function(){var c=B.querySelector('.pbc');if(c)c.click();soon()};
window.__nbClose=function(){var x=B.querySelector('.pbx');if(x)x.click();soon()};
window.__nbOff=function(){dead=true;R.classList.remove('nbn');shown=false;try{mo.disconnect()}catch(e){}
 document.removeEventListener('scroll',soon,true);window.removeEventListener('resize',soon)};
document.addEventListener('scroll',soon,{capture:true,passive:true});
window.addEventListener('resize',soon);
mo=new MutationObserver(function(){burst()});
mo.observe(B,{childList:true,subtree:true,attributes:true,attributeFilter:['class']});
if(SH)mo.observe(SH,{attributes:true,attributeFilter:['hidden']});
mo.observe(document.body,{childList:true,attributes:true,attributeFilter:['class']});
burst();
})();
