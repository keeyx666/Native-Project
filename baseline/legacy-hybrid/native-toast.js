/* Toast native (tahap A): toast() di halaman tetap jadi sumber pesan, tapi #toast tidak digambar.
   Teks + warna dikirim ke NativeToast.java (AndroidToast.show). Gagal -> __ntOff() mengembalikan toast web. */
(function(){
var A=window.AndroidToast,T=document.getElementById('toast');
if(!A||!A.show||!T)return;
var R=document.documentElement,probe=null,lastKey='';
function col(v){
 if(!probe){probe=document.createElement('i');probe.style.cssText='position:absolute;width:0;height:0;visibility:hidden;pointer-events:none';(document.body||R).appendChild(probe)}
 probe.style.color='';probe.style.color=v;return getComputedStyle(probe).color}
function send(){
 try{
  if(!/(^|\s)on(\s|$)/.test(T.className)){lastKey='';return}
  var m=(T.textContent||'').trim();if(!m)return;
  var err=/(^|\s)err(\s|$)/.test(T.className)?1:0,r=T.getBoundingClientRect(),
   id=(typeof toast==='function'&&toast.t)||0,key;
  /* toast baru (teks sama pun) dikenali dari timer toast.t: tiap pemanggilan membuat id baru */
  key=m+'|'+err+'|'+id;
  if(key===lastKey)return;lastKey=key;
  A.show(JSON.stringify({m:m,err:err,ms:2600,iw:window.innerWidth,
   bot:Math.max(0,Math.round(window.innerHeight-r.bottom)),
   bg:col('var(--ovsolid,var(--card-o,var(--card,#18233b)))'),ac:col('var(--ac,#5aa2ff)'),
   bad:col('var(--bad,#e5484d)'),tx:col('var(--tx,#fff)')}));
 }catch(e){window.__ntOff()}}
var st=document.createElement('style');st.id='ntoastCss';
st.textContent='html.ntoast #toast{visibility:hidden!important;animation:none!important;transition:none!important}';
document.head.appendChild(st);R.classList.add('ntoast');
window.__ntOff=function(){R.classList.remove('ntoast');try{mo.disconnect()}catch(e){}};
var mo=new MutationObserver(send);
mo.observe(T,{attributes:true,attributeFilter:['class'],childList:true,characterData:true,subtree:true});
})();
