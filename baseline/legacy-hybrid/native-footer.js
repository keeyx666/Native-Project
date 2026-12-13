/* Footer kredit native (tahap 13): versi (pil) + dua tagline di #keeyx-credit digambar View Android (NativeFooter.java).
   Footer web tetap hidup sebagai pengambil ruang (anak-anaknya disembunyikan lewat visibility), posisi teks dikirim tiap
   gulir / perubahan. Ada dialog / lembar terbuka atau splash -> native disembunyikan. Gagal -> __nfOff() mengembalikan web. */
(function(){
var A=window.AndroidFooter,R=document.documentElement,F=document.getElementById('keeyx-credit'),SC=document.getElementById('scr'),
 SH=document.getElementById('sheet'),last='',shown=false,raf=0,until=0,mo=null,dead=false;
if(!A||!A.sync||!F)return;
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden]),#setPanel:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function off(){
 if(shown){shown=false;R.classList.remove('nft')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__nfOff()}}}
function item(e,fo){
 var q=e.getBoundingClientRect(),s=getComputedStyle(e),op=parseFloat(s.opacity),bi=s.backgroundImage||'',
  clip=(s.webkitBackgroundClip||s.backgroundClip||'')==='text',g=(clip&&bi.indexOf('linear-gradient(')>=0)?(bi.match(/(rgba?\([^)]*\)|color\([^)]*\))/g)||[]):[],
  bw=parseFloat(s.borderTopWidth)||0,fs=parseFloat(s.fontSize)||12,ls=parseFloat(s.letterSpacing);
 return{t:(e.textContent||'').replace(/\s+/g,' ').trim(),x:q.left,y:q.top,w:q.width,h:q.height,fs:fs,fw:parseInt(s.fontWeight,10)||400,
  ls:isNaN(ls)?0:ls/fs,c:(g.length<2&&s.webkitTextFillColor)?s.webkitTextFillColor:s.color,op:(isNaN(op)?1:op)*fo,g:g.length>=2?g:[],
  bg:bw?s.backgroundColor:'',bc:bw?s.borderTopColor:'',bw:bw,r:parseFloat(s.borderTopLeftRadius)||0}}
function send(){
 raf=0;if(dead)return;
 try{
  var q=F.getBoundingClientRect();
  if(q.height<=0||q.width<=0||(SH&&!SH.hidden)||busy())return off();
  var top=0,bot=window.innerHeight,hd=document.querySelector('header'),N=document.getElementById('tabs');
  if(SC&&SC.contains(F)){var v=SC.getBoundingClientRect();top=Math.max(top,v.top);bot=Math.min(bot,v.bottom)}
  if(hd){var hr=hd.getBoundingClientRect();if(hr.height>0)top=Math.max(top,hr.bottom)}
  if(N&&!N.hidden){var nr=N.getBoundingClientRect();if(nr.height>0)bot=Math.min(bot,nr.top)}
  if(q.bottom<=top+1||q.top>=bot-1)return off();
  var fo=parseFloat(getComputedStyle(F).opacity);if(isNaN(fo))fo=1;
  var items=[],ch=F.children;
  for(var i=0;i<ch.length;i++){var it=item(ch[i],fo);if(it.h>0&&it.w>0&&it.t)items.push(it)}
  if(!items.length)return off();
  var j=JSON.stringify({v:1,iw:window.innerWidth,cx:0,cy:top,cw:window.innerWidth,ch:bot-top,items:items});
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('nft')}
 }catch(e){window.__nfOff()}}
function soon(){if(!raf)raf=requestAnimationFrame(send)}
function burst(){until=performance.now()+700;(function l(){soon();if(!dead&&performance.now()<until)requestAnimationFrame(l)})()}
var st=document.createElement('style');st.id='nftCss';
st.textContent='html.nft #keeyx-credit>*{visibility:hidden!important}';document.head.appendChild(st);
window.__nfOff=function(){dead=true;R.classList.remove('nft');shown=false;try{mo.disconnect()}catch(e){}
 document.removeEventListener('scroll',soon,true);window.removeEventListener('resize',soon)};
document.addEventListener('scroll',soon,{capture:true,passive:true});
window.addEventListener('resize',soon);
mo=new MutationObserver(function(){burst()});
mo.observe(F,{childList:true,subtree:true,attributes:true,characterData:true});
if(SH)mo.observe(SH,{attributes:true,attributeFilter:['hidden']});
mo.observe(document.body,{childList:true,attributes:true,attributeFilter:['class']});
mo.observe(R,{attributes:true,attributeFilter:['style','class']});
burst();
})();
