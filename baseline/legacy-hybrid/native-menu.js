/* Menu tekan-lama, bar pilih banyak, overlay memuat, dan dialog isian native (tahap 12): #lpSheet, #lpBar, #busyOv, dan
   .uidlg yang punya kolom isian (uiPrompt) digambar View Android (NativeMenu.java). Elemen web tetap hidup sebagai sumber
   logika dan sasaran ketukan tapi disembunyikan (visibility). Ketukan native memanggil __nmTap(jenis, indeks) yang menekan
   elemen aslinya; hasil dialog isian lewat __nmPrompt(nilai|null). Dialog isian ditandai data-nmu (dilewati native-prodialog,
   bukan data-npd supaya PopPanel tidak ikut menggambarnya). Gagal -> __nmOff() mengembalikan tampilan web. */
(function(){
var A=window.AndroidMenu,R=document.documentElement,B=document.body;
if(!A||!A.menu||!A.bar||!A.busy||!A.prompt||!B)return;
var probe=null,last={m:'',b:'',y:'',p:''},mo=null,tmr=0,curPrompt=null,dead=false;
function txt(e){return(e&&e.textContent||'').replace(/\s+/g,' ').trim()}
function col(v){
 try{
  if(!probe){probe=document.createElement('i');probe.style.cssText='position:absolute;width:0;height:0;visibility:hidden;pointer-events:none;transition:none!important;animation:none!important';B.appendChild(probe)}
  probe.style.color='';probe.style.color=v;return getComputedStyle(probe).color}catch(e){return''}}
function theme(){
 return{bg:col('var(--card-o,var(--card,#2a2220))'),tx:col('var(--tx,#fff)'),line:col('var(--line,#444)'),
  bad:col('#ff8a8a'),ac:col('var(--ac,#5aa2ff)'),mut:col('var(--mut,#9aa4b2)')}}
function put(k,fn,j){
 if(last[k]===j)return;last[k]=j;
 try{A[fn](j)}catch(e){window.__nmOff()}}

function menu(){
 var m=document.getElementById('lpSheet');
 if(!m)return put('m','menu','{"v":0}');
 var bs=m.querySelectorAll('[data-m]'),o=[],i;
 for(i=0;i<bs.length;i++)o.push({x:txt(bs[i]),dng:bs[i].classList.contains('dng')?1:0});
 put('m','menu',JSON.stringify({v:1,t:txt(m.querySelector('.lph')),th:theme(),b:o}))}

function bar(){
 var b=document.getElementById('lpBar');
 if(!b||b.hidden)return put('b','bar','{"v":0}');
 var bs=b.querySelectorAll('[data-lp]'),o=[],i,r=b.getBoundingClientRect();
 for(i=0;i<bs.length;i++)o.push({x:txt(bs[i]),dng:bs[i].classList.contains('dng')?1:0});
 put('b','bar',JSON.stringify({v:1,c:txt(b.querySelector('b')),iw:window.innerWidth,
  bot:Math.max(0,Math.round(window.innerHeight-r.bottom)),th:theme(),b:o}))}

function busy(){
 var v=document.getElementById('busyOv');
 if(!v)return put('y','busy','{"v":0}');
 put('y','busy',JSON.stringify({v:1,x:txt(v.lastChild),th:{bg:col('var(--bg,#0b1020)'),tx:col('var(--tx,#fff)'),ac:col('var(--ac,#5aa2ff)')}}))}

function promptDlg(){
 var ds=document.querySelectorAll('.uidlg'),d=null,i;
 for(i=ds.length-1;i>=0;i--){var x=ds[i];
  if(x.hasAttribute('data-npd'))continue;
  if(x.querySelector('.uimsg')&&x.querySelector('input:not([type=hidden])')&&x.querySelector('[data-yes]')){d=x;break}}
 if(!d){curPrompt=null;return put('p','prompt','{"v":0}')}
 d.setAttribute('data-nmu','1');curPrompt=d;
 var no=d.querySelector('[data-no]'),ok=d.querySelector('[data-yes]'),inp=d.querySelector('input');
 put('p','prompt',JSON.stringify({v:1,m:txt(d.querySelector('.uimsg')),val:String(inp.value),ok:txt(ok)||'OK',no:no?txt(no):'',th:theme()}))}

function all(){tmr=0;if(dead)return;try{menu();bar();busy();promptDlg()}catch(e){window.__nmOff()}}
function sched(){if(!tmr&&!dead)tmr=setTimeout(all,0)}

/* ketukan native -> elemen asli */
window.__nmTap=function(k,i){
 try{
  if(k==='m'){
   var m=document.getElementById('lpSheet');if(!m)return;
   if(i<0){m.click();return}
   var bs=m.querySelectorAll('[data-m]');if(bs[i])bs[i].click()}
  else if(k==='b'){
   var b=document.getElementById('lpBar'),bt=b&&b.querySelectorAll('[data-lp]');if(bt&&bt[i])bt[i].click()}
 }catch(e){}
 sched()};
window.__nmPrompt=function(v){
 try{
  var d=curPrompt;if(!d||!d.isConnected)return;
  var inp=d.querySelector('input'),b;
  if(v===null||v===undefined){b=d.querySelector('[data-no]')||d.querySelector('[data-yes]');if(b)b.click()}
  else{if(inp)inp.value=String(v);b=d.querySelector('[data-yes]');if(b)b.click()}
 }catch(e){}
 sched()};

var st=document.createElement('style');st.id='nmenuCss';
st.textContent='html.nmenu #lpSheet,html.nmenu #lpBar,html.nmenu #busyOv,html.nmenu .uidlg[data-nmu]{visibility:hidden!important}';
document.head.appendChild(st);R.classList.add('nmenu');
window.__nmOff=function(){
 dead=true;R.classList.remove('nmenu');
 try{mo.disconnect()}catch(e){}
 try{var ds=document.querySelectorAll('.uidlg[data-nmu]'),i;for(i=0;i<ds.length;i++)ds[i].removeAttribute('data-nmu')}catch(e){}
 try{A.menu('{"v":0}');A.bar('{"v":0}');A.busy('{"v":0}');A.prompt('{"v":0}')}catch(e){}};
/* pengamat ringan: anak langsung body (menu / dialog / overlay muncul & hilang) + isi #lpBar dan #busyOv saat ada */
mo=new MutationObserver(function(){watch();sched()});
mo.observe(B,{childList:true});
var wl=[];
function watch(){
 ['lpBar','busyOv'].forEach(function(id){
  var e=document.getElementById(id);if(!e||wl.indexOf(e)>=0)return;wl.push(e);
  mo.observe(e,{childList:true,subtree:true,attributes:true,attributeFilter:['hidden'],characterData:true})});
 wl=wl.filter(function(e){return e.isConnected})}
watch();all();
})();
