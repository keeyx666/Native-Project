/* Layar awal FULL NATIVE: saat belum ada file dibuka, seluruh isi di bawah header (Buka file save, Save di folder, ubin fitur,
   Cara pakai, pemutar mini, Folder simpan, kredit) disusun, digulir, dan disentuh oleh View Android (NativeWelcome.java).
   Halaman web hanya jadi sumber data dan logika: isinya dikirim sebagai data, aksinya dijalankan lewat __nhAct().
   Ada dialog / panel terbuka -> native disembunyikan. Gagal -> __nwOff() mengembalikan web. */
(function(){
var A=window.AndroidWelcome,R=document.documentElement,V=document.getElementById('view'),SC=document.getElementById('scr'),
 SH=document.getElementById('sheet'),last='',shown=false,t=0,dead=false,dot=null,mo=null,iv=0;
if(!A||!A.sync||!V)return;
function $(q,r){return(r||document).querySelector(q)}
function all(q,r){return Array.prototype.slice.call((r||document).querySelectorAll(q))}
function txt(e){return(e&&e.textContent||'').replace(/\s+/g,' ').trim()}
function vis(e){return !!e&&!e.hidden&&e.style.display!=='none'}
function col(v,def){try{if(!dot){dot=document.createElement('i');dot.style.display='none';document.body.appendChild(dot)}
 dot.style.color=def;dot.style.color='var(--'+v+','+def+')';return getComputedStyle(dot).color}catch(e){return def}}
function busy(){return all('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden]),#setPanel:not([hidden]),#muPanel:not([hidden])').some(function(e){return e.getBoundingClientRect().height>0})}
/* lembar/lapisan lain yang tidak ada di daftar busy(): periksa apa yang paling atas di tengah layar */
function covered(top,bot){var w=window.innerWidth,i,j,e;
 for(i=1;i<4;i++)for(j=1;j<4;j++){e=document.elementFromPoint(w*i/4,top+(bot-top)*j/4);
  if(!e||e===document.body||e===R||(SC&&SC.contains(e))||V.contains(e)||(e.closest&&e.closest('#btnMusic,#toast,header,#keeyx-credit,#saveDir')))continue;
  return true}
 return false}
function off(){
 if(shown){shown=false;R.classList.remove('nwc')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__nwOff()}}}
function btn(q){var e=$(q);return e?{t:txt(e),dis:e.disabled?1:0}:null}
function data(){
 var d=V.querySelector(':scope>.drop.dz'),o={},fs=$('#folderSaves'),sd=$('#saveDir'),mp=$('#mpCard'),g=$('.hguide',V),cr=$('#keeyx-credit');
 o.drop={logo:(window.dkLogo&&window.dkLogo())||'',ico:txt($('.dz-ico',d)),title:txt($('h2',d)),hint:txt($('.hint',d)),btn:txt($('#btnOpen2',d)),priv:txt($('.dz-priv span',d))};
 if(vis(fs)){var all_=all('.fsbar button',fs);
  o.files={title:txt($('h2',fs)),mode:window.__fsMode?1:0,
   rows:all('.fsr',fs).map(function(r){var b=$('.fsv',r);return{id:b.getAttribute('data-fsid'),name:txt($('b',b)),meta:txt($('span',b)),on:r.classList.contains('on')?1:0}}),
   bar:all_.map(function(b){return{a:b.getAttribute('data-fsx'),t:txt(b),dis:b.disabled?1:0}}),
   delall:btn('#folderSaves .fsall'),trash:btn('#folderSaves .fstr'),note:txt($(':scope>.hint',fs))}}
 o.tiles=all(':scope>.hfeat>.hf',V).map(function(h){return{k:h.getAttribute('data-hf'),ico:txt($(':scope>b',h)),t:txt($('strong',h)),s:txt($('span',h))}});
 if(g)o.guide={title:txt($('h2',g)),steps:all('li',g).map(txt)};
 if(mp&&!mp.hidden&&!R.classList.contains('nomu')){var sk=$('#mpcSeek');
  o.mp={title:txt($('.mpc-t small',mp)),now:txt($('#mpcNow')),cur:txt($('#mpcCur')),dur:txt($('#mpcDur')),max:+sk.max||1,val:+sk.value||0,seek:sk.disabled?0:1,
   playing:(window.__kxCass&&window.__kxCass.playing)?1:0,
   dis:['#mpcPrev','#mpcTog','#mpcNext','#mpcStop'].map(function(q){return $(q).disabled?1:0}),list:txt($('#mpcList'))}}
 if(vis(sd))o.dir={label:txt($('.sdir-lbl',sd)),name:txt($('#saveDirName')),pick:txt($('#saveDirPick')),
  game:vis($('#launchGame'))?(txt($('#openGame'))+' 73eFootball'):''};
 o.credit=cr?all(':scope>*',cr).map(txt).filter(Boolean).join('\n'):'';
 return o}
function send(){
 t=0;if(dead)return;
 try{
  var d=V.querySelector(':scope>.drop.dz');
  if(!d||(SH&&!SH.hidden)||busy())return off();
  if(!shown){window.scrollTo(0,0);if(SC)SC.scrollTop=0}
  var top=0,bot=window.innerHeight,hd=$('header'),N=$('#tabs'),pb=$('#promoBn'),r;
  if(hd){r=hd.getBoundingClientRect();if(r.height>0)top=Math.max(top,r.bottom)}
  if(pb){r=pb.getBoundingClientRect();if(r.height>0)top=Math.max(top,r.bottom)}
  if(N&&!N.hidden){r=N.getBoundingClientRect();if(r.height>0)bot=Math.min(bot,r.top)}
  if(bot-top<40||covered(top,bot))return off();
  var o=data();o.v=1;o.iw=window.innerWidth;o.top=top;o.h=bot-top;
  /* tombol Buka di header dipakai untuk membuka pemilih file sebagai sentuhan asli */
  var ob=$('#btnOpen');if(ob){r=ob.getBoundingClientRect();o.open={x:r.left+r.width/2,y:r.top+r.height/2}}
  o.th={card:col('card','#1a2238'),tx:col('tx','#eef3ff'),mut:col('mut','#93a4c6'),ac:col('ac','#5aa2ff'),ac2:col('ac2','#2f6fd6'),line:col('line','#2b3a5e'),bad:col('bad','#e5606b'),inp:col('inp','#121a2e')};
  var j=JSON.stringify(o);
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('nwc')}
 }catch(e){window.__nwOff()}}
function soon(){if(!t)t=setTimeout(send,60)}
function tap(q){var e=$(q);if(e&&!e.disabled)e.click()}
window.__nhAct=function(a,v){
 var id=String(v),q='[data-fsid="'+id.replace(/["\\]/g,'\\$&')+'"]';
 if(a==='file')tap('#folderSaves '+q);
 else if(a==='hold'){if(!window.__fsMode&&window.__fsSel){window.__fsMode=true;window.__fsSel.add(id);window.__folderSaves()}}
 else if(a==='del')tap('#folderSaves [data-fsdel="'+id.replace(/["\\]/g,'\\$&')+'"]');
 else if(a==='sel')tap('#folderSaves [data-fsk="'+id.replace(/["\\]/g,'\\$&')+'"]');
 else if(a==='bar')tap('#folderSaves [data-fsx="'+id+'"]');
 else if(a==='trash')tap('#folderSaves [data-fstrash]');
 else if(a==='tile')tap('#view .hf[data-hf="'+id+'"]');
 else if(a==='dir')tap('#saveDirPick');
 else if(a==='game')tap('#launchGame');
 else if(a==='mp')tap('#'+['mpcPrev','mpcTog','mpcNext','mpcStop','mpcList'][+v]);
 else if(a==='seek'){var sk=$('#mpcSeek');if(sk&&!sk.disabled){sk.value=v;sk.dispatchEvent(new Event('input',{bubbles:true}));sk.dispatchEvent(new Event('change',{bubbles:true}))}}
 soon()};
var st=document.createElement('style');st.id='nwcCss';
st.textContent='html.nwc :is(#view>.drop.dz,#view>.hfeat,#view>.hguide,#folderSaves,#saveDir,#mpCard,#keeyx-credit),html.nwc :is(#view>.drop.dz,#view>.hfeat,#view>.hguide,#folderSaves,#saveDir,#mpCard,#keeyx-credit) *{visibility:hidden!important;animation:none!important;transition:none!important}';document.head.appendChild(st);
window.__nwOff=function(){dead=true;R.classList.remove('nwc');shown=false;clearInterval(iv);try{mo.disconnect()}catch(e){}};
mo=new MutationObserver(soon);
/* hanya bagian yang relevan yang dipantau, supaya animasi di tempat lain tidak memicu kirim ulang */
mo.observe(V,{childList:true,subtree:true,attributes:true,attributeFilter:['class','hidden','disabled']});
mo.observe(document.body,{childList:true,attributes:true,attributeFilter:['class']});
all('#sheet,#muPanel,#setPanel,#proBack,#saveDir').forEach(function(e){mo.observe(e,{attributes:true,attributeFilter:['class','hidden','style']})});
document.addEventListener('click',function(){setTimeout(soon,0)},true);
window.addEventListener('resize',soon);
iv=setInterval(function(){if(!document.hidden)send()},1000);
soon();
})();
