/* Bar lembar (#sheet > .bar) native (tahap C): bar web tetap hidup sebagai sumber logika tapi tak digambar.
   Posisi + gaya + teks dikirim ke NativeSheetBar.java (AndroidSheetBar.sync); ketukan native menekan tombol asli
   lewat __nsbAct. Gagal -> __nsbOff() mengembalikan bar web. */
(function(){
var A=window.AndroidSheetBar,SH=document.getElementById('sheet'),R=document.documentElement,last='',shown=false,t=0;
if(!A||!A.sync||!SH)return;
function lin(s){var i=s.backgroundImage.indexOf('linear-gradient(');if(i<0)return[];
 return s.backgroundImage.slice(i).match(/(rgba?\([^)]*\)|color\([^)]*\))/g)||[]}
function st(e,r){
 var q=e.getBoundingClientRect(),s=getComputedStyle(e),g=lin(s),bw=parseFloat(s.borderTopWidth)||0;
 return{x:q.left-r.left,y:q.top-r.top,w:q.width,h:q.height,f:s.backgroundColor,f2:g[0]||'',g:g[g.length-1]||'',
  c:s.color,bc:bw?s.borderTopColor:'',bw:bw,r:parseFloat(s.borderBottomLeftRadius)||0,fs:parseFloat(s.fontSize)||14,pl:parseFloat(s.paddingLeft)||0}}
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function off(){
 if(shown){shown=false;R.classList.remove('nsb')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__nsbOff()}}}
function send(){
 t=0;
 try{
  var B=!SH.hidden&&SH.querySelector(':scope>.bar'),b=B&&B.querySelector('[data-act="closeP"]'),h=B&&B.querySelector('h3'),
   p=B&&B.querySelector('button.pri'),r=B&&B.getBoundingClientRect();
  if(!B||!b||!h||!p||r.height<=0||getComputedStyle(B).visibility==='hidden'||busy())return off();
  var bar=st(B,r),bk=st(b,r),ti=st(h,r),sv=st(p,r);
  bk.t=(b.textContent||'').trim();bk.a='closeP';
  ti.t=(h.textContent||'').trim();
  sv.t=(p.textContent||'').trim();sv.a=p.getAttribute('data-act')||'saveP';sv.dis=p.disabled?1:0;
  var j=JSON.stringify({v:1,iw:window.innerWidth,x:r.left,y:r.top,w:r.width,h:r.height,bar:bar,back:bk,title:ti,save:sv});
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('nsb')}
 }catch(e){window.__nsbOff()}}
function soon(){if(!t)t=setTimeout(send,30)}
var css=document.createElement('style');css.id='nsbCss';
css.textContent='html.nsb #sheet>.bar{opacity:0!important;pointer-events:none!important;animation:none!important}html.nsb #sheet>.bar>*{animation:none!important}';
document.head.appendChild(css);
window.__nsbAct=function(a){var b=SH.querySelector(':scope>.bar [data-act="'+a+'"]');if(b)b.click();soon()};
window.__nsbOff=function(){R.classList.remove('nsb');shown=false;try{mo.disconnect()}catch(e){}try{clearInterval(iv)}catch(e){}};
var mo=new MutationObserver(soon);
mo.observe(SH,{childList:true,subtree:true,attributes:true,attributeFilter:['hidden','class','disabled'],characterData:true});
mo.observe(document.body,{childList:true,attributes:true,attributeFilter:['class','hidden']});
mo.observe(R,{attributes:true,attributeFilter:['class','style']});
window.addEventListener('resize',soon);document.addEventListener('visibilitychange',soon);
var iv=setInterval(send,500);
soon();
})();
