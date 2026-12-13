/* Splash native (tahap 14): #splash digambar View Android (NativeSplash.java) sejak aplikasi dibuka. Splash web tetap hidup
   sebagai pengatur waktu (disembunyikan lewat visibility, ukurannya tetap). Saat halaman menutup splash (kelas "out"
   atau elemen dilepas) -> AndroidSplash.hide() memudarkan lapisan native. Gagal -> __nspOff() mengembalikan splash web. */
(function(){
var A=window.AndroidSplash,S=document.getElementById('splash'),R=document.documentElement,mo=null,done=false;
if(!A||!A.on||!S)return;
try{if(!A.on())return}catch(e){return}
var st=document.createElement('style');st.id='nspCss';
st.textContent='html.nsp #splash{visibility:hidden!important}';document.head.appendChild(st);
R.classList.add('nsp');
function fin(){
 if(done)return;done=true;
 try{if(mo)mo.disconnect()}catch(e){}
 try{A.hide()}catch(e){window.__nspOff()}}
function chk(){if(!S.isConnected||S.classList.contains('out'))fin()}
window.__nspOff=function(){done=true;R.classList.remove('nsp');try{if(mo)mo.disconnect()}catch(e){}};
mo=new MutationObserver(chk);
mo.observe(S,{attributes:true,attributeFilter:['class']});
if(S.parentNode)mo.observe(S.parentNode,{childList:true});
chk();
})();
