/* Pengaturan native (tahap 1; popup Mode tampilan = tahap I): panel #setPanel tetap hidup sebagai sumber status/logika tapi tak terlihat.
   Isinya dikirim ke SettingsPanel.java (AndroidSettings.sync); ketukan tombol native menekan tombol asli lewat __nsAct. */
(function(){
var N=window.AndroidSettings,NP=window.AndroidPop;if(!N||!N.sync)return;
if(NP&&!NP.sync)NP=null;
var P=document.getElementById('setPanel');if(!P)return;
var R=document.documentElement,last='',t=0,probe=null;
/* baris yang membuka popup/lembar web sendiri: panel Pengaturan ditutup setelah ditekan */
var POP={auRow:1,setProRow:1,setVolRow:1,setMbRow:1,kxAccRow:1,kxThRow:1,kxAeqRow:1,kxUpdRow:1};
function en(){try{return localStorage.getItem('lang_v2')==='en'}catch(e){return false}}
function txt(e){return e?(e.textContent||'').replace(/\s+/g,' ').trim():''}
function col(v){
 if(!probe){probe=document.createElement('i');probe.style.cssText='position:absolute;width:0;height:0;visibility:hidden;pointer-events:none';(document.body||R).appendChild(probe)}
 probe.style.color='';probe.style.color=v;return getComputedStyle(probe).color}
function rows(){
 var o=[],k=0,c=P.children,i,e,b,s,bt,r,dot;
 for(i=0;i<c.length;i++){
  e=c[i];if(!e.classList||!e.classList.contains('setr'))continue;
  if(getComputedStyle(e).display==='none')continue;
  b=e.querySelector('b');s=e.querySelector('span');bt=e.querySelector(':scope > button')||e.querySelector('button');
  if(!b||!bt)continue;
  if(e.getAttribute('data-ns')!==String(k))e.setAttribute('data-ns',k);
  r={i:k,n:txt(b),s:txt(s),b:txt(bt),p:bt.classList.contains('pri')?1:0,d:(e.querySelector('#setMu')&&!bt.classList.contains('pri'))?1:0,w:POP[e.id]?1:0};
  dot=s&&s.querySelector('i');if(dot)r.c=getComputedStyle(dot).backgroundColor;
  o.push(r);k++}
 return o}
/* dialog / lembar web yang harus terlihat di atas (konfirmasi, kode VIP, popup lain) */
function ovl(){return !!document.querySelector('.uidlg,#proBack.on,.kxa,#volPanel:not([hidden]):not(.out),#mbPanel:not([hidden])')}
/* latar kartu: nilai variabel CSS dicek dulu (harus warna sah & pekat). Bila tidak sah, var() membuat warna "mewarisi" warna teks
   (putih keunguan) sehingga kartu jadi terang dan tulisan tak terbaca. */
function bgCol(){
 var s=getComputedStyle(document.documentElement),n=['--bg2-o','--bg2','--bg'],i,v,c,m;
 for(i=0;i<n.length;i++){
  v=(s.getPropertyValue(n[i])||'').trim();
  if(!v||/gradient|url\(|var\(|transparent/i.test(v))continue;
  probe_();probe.style.color='';probe.style.color=v;
  if(!probe.style.color)continue;
  c=getComputedStyle(probe).color;m=c.match(/[\d.]+/g);
  if(m&&(m.length<4||parseFloat(m[3])>=.9))return c}
 return 'rgb(18, 26, 46)'}
function probe_(){if(!probe){probe=document.createElement('i');probe.style.cssText='position:absolute;width:0;height:0;visibility:hidden;pointer-events:none';(document.body||R).appendChild(probe)}}
function pal(){return {tx:col('var(--tx)'),ac:col('var(--ac)'),ac2:col('var(--ac2)'),bg:bgCol(),mut:col('var(--mut)')}}
function snap(){
 if(P.hidden)return '{"v":0}';
 return JSON.stringify({v:1,en:en()?1:0,title:txt(document.getElementById('setTitle')),dlg:ovl()?1:0,pal:pal(),rows:rows()})}

/* ---- popup native (Warna aksen, Tombol volume): daftar item dari DOM popup ---- */
var V=document.getElementById('volPanel'),M=document.getElementById('mbPanel'),GL=document.getElementById('glPanel'),lastP='',SENT={};
function popRoot(){
 var ds=document.querySelectorAll('.uidlg'),dl=ds.length?ds[ds.length-1]:null;
 if(dl&&dl.hasAttribute('data-npd'))return{k:'dlg',e:dl,box:dl};
 var sl=document.querySelectorAll('.selsheet[data-npd]');
 if(sl.length)return{k:'sel',e:sl[sl.length-1],box:sl[sl.length-1]};
 var nl=document.querySelectorAll('#numPop[data-npd],#failOv[data-npd]');
 if(nl.length){var f=nl[nl.length-1];return{k:f.id==='numPop'?'np':'fail',e:f,box:f}}
 var a=document.querySelector('.kxa');if(a)return{k:'acc',e:a,box:a.querySelector('.sh')||a};
 if(M&&!M.hidden&&!M.classList.contains('out'))return{k:'mb',e:M,box:M};
 if(V&&!V.hidden&&!V.classList.contains('out'))return{k:'vol',e:V,box:V};
 if(GL&&!GL.hidden)return{k:'gl',e:GL,box:GL};
 return null}
/* gambar SVG (model piringan / equalizer) -> PNG kecil, dikirim sekali ke native lewat AndroidPop.img */
function rast(key,svg){
 if(SENT[key])return;SENT[key]=1;
 try{var a=pal().ac,x=new XMLSerializer().serializeToString(svg).replace(/var\(--ac[^)]*\)/g,a);
  if(!/xmlns=/.test(x))x=x.replace('<svg','<svg xmlns="http://www.w3.org/2000/svg"');
  var im=new Image();
  im.onload=function(){try{var c=document.createElement('canvas');c.width=c.height=96;c.getContext('2d').drawImage(im,0,0,96,96);NP.img(key,c.toDataURL('image/png'))}catch(e){SENT[key]=0}};
  im.onerror=function(){SENT[key]=0};
  im.src='data:image/svg+xml;charset=utf-8,'+encodeURIComponent(x)}catch(e){SENT[key]=0}}
/* Mode tampilan: slider & label di grup .glc diredupkan saat mode Biasa (#glPanel[data-off]) */
function dimmed(el){return el.closest&&el.closest('.glc')&&el.closest('[data-off]')?1:0}
function popItems(box){
 var els=box.querySelectorAll('h3,h4,.sub,.vhint,.vl,.lb,.glr,.gldk,.vseg,.glseg,.vsw,.vmd,.gd,.sl,.au,.vfoot,.ft,.mbfoot,input[type=range]'),o=[],k=0,title='',i,j,e,x,bs,op,m,c;
 function idx(el){if(el.getAttribute('data-ns2')!==String(k))el.setAttribute('data-ns2',k);return k++}
 function rng(el,label){return {t:'rng',x:label,k:idx(el),min:+el.min||0,max:+el.max||100,step:+el.step||1,val:parseFloat(el.value)||0,off:dimmed(el)}}
 for(i=0;i<els.length;i++){
  e=els[i];
  if(e.matches('h3,h4')){if(!title)title=txt(e);continue}
  if(e.matches('.sub,.vhint')){o.push({t:'s',x:txt(e)});continue}
  if(e.matches('.vl')){o.push({t:'l',x:txt(e.querySelector('span')||e),v:txt(e.querySelector('b'))});continue}
  if(e.matches('.lb')){o.push({t:'l',x:txt(e),v:''});continue}
  if(e.matches('.vseg,.glseg')){op=[];bs=e.querySelectorAll('button');for(j=0;j<bs.length;j++)op.push({x:txt(bs[j]),on:bs[j].classList.contains('on')?1:0,k:idx(bs[j])});o.push({t:'seg',o:op});continue}
  if(e.matches('.vsw,.gd')){op=[];bs=e.children;for(j=0;j<bs.length;j++)op.push({c:bs[j].dataset.c||'',on:bs[j].classList.contains('on')?1:0,k:idx(bs[j])});o.push({t:'sw',o:op});continue}
  if(e.matches('.vmd')){op=[];bs=e.querySelectorAll('[data-md]');
   for(j=0;j<bs.length;j++){m=bs[j].querySelector('i');c=m?m.className:'';
    op.push({b:+((/b(\d)/.exec(c)||[0,0])[1]),y:+((/y(\d)/.exec(c)||[0,0])[1]),on:bs[j].classList.contains('on')?1:0,k:idx(bs[j])})}
   o.push({t:'md',p1:col(e.style.getPropertyValue('--p1')||'var(--ac)'),p2:col(e.style.getPropertyValue('--p2')||'var(--ac2)'),o:op});continue}
  if(e.matches('.sl')){x=e.querySelector('input');if(x)o.push(rng(x,txt(e.querySelector('span'))));continue}
  if(e.matches('input[type=range]')){if(!e.closest('.sl'))o.push(rng(e,''));continue}
  if(e.matches('.glr')){x=e.querySelector('input[type=checkbox]');
   if(x)o.push({t:'chk',x:txt(e.querySelector('span')),on:x.checked?1:0,k:idx(x)});
   else o.push({t:'l',x:txt(e.querySelector('span')||e),v:txt(e.querySelector('b')),off:dimmed(e)});continue}
  if(e.matches('.gldk')){op=[];bs=e.querySelectorAll('button');
   for(j=0;j<bs.length;j++){m=bs[j].querySelector('svg');c=(e.id||'g')+'|'+j+'|'+pal().ac;if(m)rast(c,m);
    op.push({im:c,on:bs[j].classList.contains('on')?1:0,k:idx(bs[j])})}
   o.push({t:'img',o:op});continue}
  if(e.matches('.au')){o.push({t:'opt',x:txt(e.querySelector('span span')||e),sub:txt(e.querySelector('small')),on:e.classList.contains('on')?1:0,k:idx(e)});continue}
  if(e.matches('.vfoot,.ft,.mbfoot')){op=[];bs=e.querySelectorAll('button');for(j=0;j<bs.length;j++)op.push({x:txt(bs[j]),p:/\b(pri|ok)\b/.test(bs[j].className)?1:0,d:bs[j].classList.contains('voff')?1:0,k:idx(bs[j])});o.push({t:'btns',o:op});continue}
 }
 return {title:title,items:o}}
/* Tahap J: dialog konfirmasi / peringatan (uiConfirm, uiAlert): pesan + tombol (+ tombol silang). Dialog dengan kolom isian
   (uiPrompt) atau isi lain tetap web. */
function eqDlg(d){return !!d.querySelector('input[type=range][data-b]')&&!!d.querySelector('[data-x]')}
function clDlg(d){return d.id==='kxClDlg'&&!!d.querySelector('[data-clx]')}
function dlgOk(d){
 if(eqDlg(d)||clDlg(d))return true;
 if(!d.querySelector('.uimsg')||d.querySelector('input,textarea,select'))return false;
 var row=d.querySelectorAll('.row button').length;
 return row>0&&d.querySelectorAll('button:not(.xbtn)').length===row}
/* Equalizer musik: preset (seg) + 5 slider pita + Tutup. Status preset dibaca dari data-on yang diberi halaman. */
function eqItems(d){
 var o=[],op=[],ps=d.querySelectorAll('[data-pre],[data-cu]'),k=0,j,b,rs=d.querySelectorAll('input[type=range][data-b]'),x,bb,cl=d.querySelector('[data-x]');
 for(j=0;j<ps.length;j++){b=ps[j];if(b.getAttribute('data-ns2')!==String(k))b.setAttribute('data-ns2',k);
  op.push({x:txt(b),on:b.getAttribute('data-on')==='1'?1:0,k:k});k++}
 o.push({t:'seg',o:op});
 for(j=0;j<rs.length;j++){x=rs[j];if(x.getAttribute('data-ns2')!==String(k))x.setAttribute('data-ns2',k);
  bb=x.parentNode.querySelector('span');
  o.push({t:'rng',x:txt(bb)+' · '+txt(x.nextElementSibling),k:k,min:+x.min||0,max:+x.max||100,step:+x.step||1,val:parseFloat(x.value)||0,off:0});k++}
 if(cl.getAttribute('data-ns2')!==String(k))cl.setAttribute('data-ns2',k);
 o.push({t:'btns',o:[{x:txt(cl),p:1,d:0,k:k}]});
 return {title:txt(d.querySelector('h2')),xk:-1,items:o}}
/* Changelog: judul + tiap rilis (label tanggal) + butir sebagai pesan + tombol (Jangan tampilkan lagi / Tutup). */
function clItems(d){
 var o=[],es=d.querySelectorAll('h3,li'),op=[],k=0,i,e,sm,nm,no=d.querySelector('[data-clno]'),cx=d.querySelector('[data-clx]');
 for(i=0;i<es.length;i++){e=es[i];
  if(e.tagName==='H3'){sm=e.querySelector('small');nm=(e.firstChild&&e.firstChild.textContent||'').trim();
   o.push({t:'l',x:nm,v:sm?txt(sm).replace(/^\u00b7\s*/,''):''})}
  else o.push({t:'msg',x:'\u2022 '+txt(e)})}
 if(no){if(no.getAttribute('data-ns2')!==String(k))no.setAttribute('data-ns2',k);op.push({x:txt(no),p:0,d:0,k:k});k++}
 if(cx.getAttribute('data-ns2')!==String(k))cx.setAttribute('data-ns2',k);
 op.push({x:txt(cx),p:1,d:0,k:k});
 o.push({t:'btns',o:op});
 return {title:txt(d.querySelector('h2')),xk:-1,items:o}}
function dlgItems(d){
 if(eqDlg(d))return eqItems(d);
 if(clDlg(d))return clItems(d);
 var m=d.querySelector('.uimsg'),bs=d.querySelectorAll('.row button'),xb=d.querySelector('.xbtn'),op=[],j,b;
 for(j=0;j<bs.length;j++){b=bs[j];if(b.getAttribute('data-ns2')!==String(j))b.setAttribute('data-ns2',j);
  op.push({x:txt(b),p:b.hasAttribute('data-yes')?1:0,d:0,k:j})}
 if(xb&&xb.getAttribute('data-ns2')!=='99')xb.setAttribute('data-ns2','99');
 return {title:'',xk:xb?99:-1,items:[{t:'msg',x:m.textContent||''},{t:'btns',o:op}]}}
/* Tahap K: popup Pergantian nomor (#numPop) dan kartu gagal (#failOv): judul, baris, tombol; ketuk di luar kartu = tutup */
function fcItems(d,k){
 var o=[],title='',bs=d.querySelectorAll('button:not(.xbtn)'),xb=d.querySelector('.xbtn'),op=[],es,j,b;
 if(k==='np'){title=txt(d.querySelector('h2'));es=d.querySelectorAll('.kv');
  for(j=0;j<es.length;j++)o.push({t:'l',x:txt(es[j].querySelector('span')),v:txt(es[j].querySelector('b'))})}
 else{title=txt(d.querySelector('.failcard b'));es=d.querySelectorAll('.failcard p,.failcard small');
  for(j=0;j<es.length;j++)o.push(es[j].tagName==='P'&&!es[j].classList.contains('hint')?{t:'msg',x:txt(es[j])}:{t:'s',x:txt(es[j])})}
 for(j=0;j<bs.length;j++){b=bs[j];if(b.getAttribute('data-ns2')!==String(j))b.setAttribute('data-ns2',j);
  op.push({x:txt(b),p:b.classList.contains('pri')?1:0,d:0,k:j})}
 if(xb&&xb.getAttribute('data-ns2')!=='99')xb.setAttribute('data-ns2','99');
 o.push({t:'btns',o:op});
 return {title:title,xk:xb?99:-1,items:o}}
/* Tahap L: lembar pilihan (<select>): judul, grup, baris radio (+ logo klub, tahap M2) */
function selOk(d){var c=d.querySelector('.selcard');return !!c&&(!c.querySelector('.selq')||!window.__nsNoSrch)&&c.querySelectorAll('.selrow').length>0}
/* Tahap M2: lembar pilihan klub (baris ber-logo) juga native. Logo diminta langsung ke window.__clubLogo (sama dengan yang dipakai halaman):
   {src} -> gambar dari aset (logos/N.webp), {svg} -> perisai cadangan (warna + inisial dibaca dari SVG-nya). Hasil di-cache per klub. */
var lgC={},lgD=null;
function lgRgb(c){try{if(!/^(#|rgb|hsl)/i.test(c||''))return'';if(!lgD){lgD=document.createElement('i');lgD.style.cssText='display:none';document.body.appendChild(lgD)}
 lgD.style.color='';lgD.style.color=c;return getComputedStyle(lgD).color}catch(e){return''}}
function lgOf(sp){
 var id=sp.getAttribute('data-id'),nm=sp.getAttribute('data-nm')||'';
 if(!id||id==='0'||!window.__clubLogo)return{};
 var k=id+'|'+nm,c=lgC[k];if(c)return c;
 try{var r=window.__clubLogo(id,nm);
  if(r&&r.src)c={img:r.src};
  else if(r&&r.svg){var h=document.createElement('div');h.innerHTML=r.svg;var ps=h.querySelectorAll('path'),tx=h.querySelector('text');
   c={f1:ps[0]?lgRgb(ps[0].getAttribute('fill')||''):'',f2:ps[1]?lgRgb(ps[1].getAttribute('fill')||''):'',ini:txt(tx)}}
  else c={}}catch(e){c={}}
 return lgC[k]=c}
function selItems(d){
 var t=d.querySelector('.selttl'),xb=d.querySelector('.selttl .xbtn'),ls=d.querySelector('.sellist'),o=[],k=0,c=ls?ls.children:[],i,e,x;
 for(i=0;i<c.length;i++){e=c[i];
  if(e.classList.contains('selgrp')){o.push({t:'grp',x:txt(e)});continue}
  if(!e.classList.contains('selrow'))continue;
  if(e.getAttribute('data-ns2')!==String(k))e.setAttribute('data-ns2',k);
  x=e.querySelector('.seltx');
  var rw={t:'row',x:txt(x||e),on:e.classList.contains('on')?1:0,cu:e.classList.contains('cur')?1:0,dis:e.classList.contains('dis')?1:0,k:k},lgs=e.querySelector('.sellogo');
  if(lgs)rw.lg=lgOf(lgs);
  o.push(rw);k++}
 if(xb&&xb.getAttribute('data-ns2')!=='99')xb.setAttribute('data-ns2','99');
 var q=d.querySelector('.selq');
 return {title:t?txt(t.querySelector('span')||t):'',xk:xb?99:-1,items:o,search:q?1:0,ph:q?(q.placeholder||''):''}}
function popSnap(){
 var r=popRoot();if(!r)return '{"v":0}';
 var it=r.k==='dlg'?dlgItems(r.e):(r.k==='np'||r.k==='fail')?fcItems(r.e,r.k):r.k==='sel'?selItems(r.e):popItems(r.box);
 var o={v:1,kind:r.k,title:it.title,pal:pal(),items:it.items};
 /* popup tidak modal, menempel di bawah header (sama seperti posisi panel web) */
 if(r.k==='dlg'){o.tc=0;o.w=380;o.xk=it.xk}
 if(r.k==='sel'){o.sheet=1;o.tc=1;o.xk=it.xk;if(it.search){o.search=1;o.ph=it.ph}}
 if(r.k==='np'){o.tc=1;o.w=340;o.xk=it.xk}
 if(r.k==='fail'){o.tc=1;o.w=340;o.xk=-1}
 if(r.k==='gl'){var h=document.querySelector('header');o.modal=0;o.top=Math.round(Math.max(8,(h?h.getBoundingClientRect().bottom:0)+8))}
 return JSON.stringify(o)}
function sendPop(){
 if(!NP)return;var j;try{j=popSnap()}catch(e){return}
 if(j===lastP)return;lastP=j;
 try{NP.sync(j)}catch(e){window.__nsOff()}}
function send(){
 t=0;var j;try{j=snap()}catch(e){j=null}
 if(j!==null&&j!==last){last=j;try{N.sync(j)}catch(e){window.__nsOff();return}}
 sendPop()}
function q(){if(!t)t=setTimeout(send,30)}

/* panel web tetap "terbuka" secara logika, tapi tidak digambar */
var st=document.createElement('style');st.id='nsetCss';
st.textContent='html.nset #setPanel,html.nset #setBack,html.nsetp #volPanel,html.nsetp #volBack,html.nsetp #mbPanel,html.nsetp #mbBack,html.nsetp #glPanel,html.nsetp .kxa,html.nsetp [data-npd]{visibility:hidden!important;pointer-events:none!important;animation:none!important;transition:none!important}';
document.head.appendChild(st);
R.classList.add('nset');if(NP)R.classList.add('nsetp');

window.__nsAct=function(i){
 var e=P.querySelector('[data-ns="'+i+'"]');if(!e)return;
 var b=e.querySelector(':scope > button')||e.querySelector('button');if(!b)return;
 b.click();
 if(POP[e.id])setTimeout(function(){P.hidden=true},80);
 q()};
window.__nsClose=function(){P.hidden=true};
/* native gagal: kembalikan panel web seperti semula */
window.__nsPop=function(a,k,v){
 var r=popRoot();if(!r)return;var e=r.e.querySelector('[data-ns2="'+k+'"]');if(!e)return;
 if(a==='c')e.click();else if(a==='r'){e.value=v;e.dispatchEvent(new Event('input',{bubbles:true}))}
 q()};
window.__nsPopClose=function(){
 var r=popRoot();if(!r)return;
 if(r.k==='np'||r.k==='fail'){r.e.remove();return}
 if(r.k==='sel'){r.e.click();return}
 var b=r.k==='vol'?r.e.querySelector('.vdone'):r.k==='mb'?r.e.querySelector('.mbfoot button'):r.e.querySelector('[data-no],[data-clx],[data-x]');
 if(b)b.click();else if(r.k!=='acc')r.e.hidden=true};
window.__nsOff=function(){R.classList.remove('nset');R.classList.remove('nsetp');
 try{[].forEach.call(document.querySelectorAll('[data-npd]'),function(e){e.removeAttribute('data-npd')});mo3.disconnect()}catch(e){}try{mo1.disconnect();mo2.disconnect()}catch(e){}};

var mo1=new MutationObserver(q);mo1.observe(P,{attributes:true,childList:true,subtree:true,characterData:true});
var mo2=new MutationObserver(q);mo2.observe(document.body,{childList:true,subtree:true,attributes:true,attributeFilter:['class','hidden']});
/* dialog baru dari uiDialog: ditandai & dikirim seketika (sebelum frame digambar) supaya dialog web tak sempat terlihat */
var mo3=new MutationObserver(function(ms){var hit=false,i,j,n;
 for(i=0;i<ms.length;i++)for(j=0;j<ms[i].addedNodes.length;j++){n=ms[i].addedNodes[j];
  if(NP&&n.nodeType===1&&((n.classList.contains('uidlg')&&dlgOk(n))||n.id==='numPop'||n.id==='failOv'||(n.classList.contains('selsheet')&&selOk(n)))){n.setAttribute('data-npd','1');hit=true}}
 if(hit){clearTimeout(t);send()}});
mo3.observe(document.body,{childList:true});
document.addEventListener('visibilitychange',q);
q();
})();
