/* Kartu atas editor pemain native (tahap K): kartu pahlawan (.add-hero) + kartu "Identitas & pesdb.net" di
   #sheet > .body digambar View Android (NativeCards.java). Kartu web tetap hidup sebagai sumber logika tapi disembunyikan
   (visibility) dan diberi tinggi sama dengan kartu native; posisinya dikirim tiap gulir lewat AndroidCards.pos().
   Ketukan native menekan elemen aslinya (__nkTap / __nkLock / __nkLink / __nkName). Gagal -> __nkOff() mengembalikan web. */
(function(){
var A=window.AndroidCards,SH=document.getElementById('sheet'),R=document.documentElement,
 last='',shown=false,t=0,NID=0,cd=null,mo=null,raf=0,lp='',dead=false,E0=null,H1=0,H2=0,H3=0,H4=0,H5=0,H6=0,H7=0,H8=0,H9=0,H10=0,H11=0,H12=0,H13=0,H14=0,H15=0,H16=0,iv=0;
if(!A||!A.sync||!SH)return;
var TH=['bg','card','tx','ac','ac2','line','sf','mut','bg2','warn','inp'];
function dot(){if(!cd){cd=document.createElement('i');cd.style.cssText='display:none';document.body.appendChild(cd)}return cd}
function rgbOf(v){try{var d=dot();d.style.color='';d.style.color=v;return getComputedStyle(d).color}catch(e){return''}}
function col(v){return rgbOf('var(--'+v+')')}
function theme(){var o={},i;for(i=0;i<TH.length;i++)o[TH[i]]=col(TH[i]);return o}
function txt(e){return(e&&e.textContent||'').replace(/\s+/g,' ').trim()}
function nid(e){var n=e.getAttribute('data-nkid');if(!n){n=++NID;e.setAttribute('data-nkid',n)}return +n}
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden]),#setPanel:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function els(){
 if(SH.hidden)return null;
 var b=SH.querySelector(':scope>.body');if(!b)return null;
 /* layar Tambah pemain (openAdd): semua kartu + judul seksi native (tahap K1-K5) */
 var ah=b.classList.contains('add-editor')?b.querySelector(':scope>.add-hero'):null;
 if(ah&&b.querySelector('#aName')){
  /* tahap K2: kartu Profil (#aPosP), Data utama ([data-af]) dan Gaya bermain (#aPs1) = kisi yang sama dengan editor */
  var cardOf=function(q){var e=b.querySelector(':scope>section.card>.grid '+q),c=e&&e.closest('section.card');return(c&&c.parentNode===b)?c:null};
  var akx=b.querySelector(':scope>section.card>#aSk'),ak2=akx&&akx.parentNode,sv2=b.querySelector(':scope>section.card.add-save');
  var pcc=b.querySelector(':scope>section.card>.pdb-wrap'),pc2=pcc&&pcc.parentNode;if(pc2&&(pc2.parentNode!==b||!pc2.querySelector('.pdb-pitch')))pc2=null;
  return{b:b,h:ah,add:1,c:null,inp:null,dp:cardOf('input#aCard'),p:cardOf('select#aPosP'),d:cardOf('input[data-af]'),k:null,g:cardOf('select#aPs1'),x:null,q:null,a:cardOf('input[data-aattr]'),pc:pc2||null,sk:null,im:b.querySelector(':scope>details.add-import'),bl:cardOf('input[data-build-level]'),ak:ak2||null,sv:sv2||null}}
 var h=b.querySelector(':scope>.add-hero'),inp=b.querySelector(':scope>.card input[data-name]'),c=inp&&inp.closest('.card');
 if(!h||!inp||!c||c.parentNode!==b)return null;
 var ps=b.querySelector(':scope>.card>.grid select[data-pp="0"]'),p=ps&&ps.closest('.card'),d=b.querySelector(':scope>#dataCard');
 /* kartu Kondisi (kolom kelelahan) dan Gaya bermain (pilihan gaya menyerang/bertahan): kisi yang sama dengan Profil */
 var ki=b.querySelector(':scope>.card>.grid input[data-hf="fatigue"]'),kc=ki&&ki.closest('.card'),
  gs=b.querySelector(':scope>.card>.grid select[data-ps="0"]'),gc=gs&&gs.closest('.card');
 if(kc&&kc.parentNode!==b)kc=null;if(gc&&gc.parentNode!==b)gc=null;
 /* Hapus pemain, Atribut cepat, dan daftar Kemampuan (atribut): kartu terakhir editor */
 var db=b.querySelector(':scope>.card>button[data-act="delPlayer"]'),dc=db&&db.closest('.card'),
  qi=b.querySelector(':scope>.card #bt'),qc=qi&&qi.closest('.card'),
  pg=b.querySelector(':scope>details .pgrid'),ac=pg&&pg.closest('details');
 if(dc&&dc.parentNode!==b)dc=null;if(qc&&qc.parentNode!==b)qc=null;if(ac&&ac.parentNode!==b)ac=null;
 var pcd=b.querySelector(':scope>#posCard');if(pcd&&!pcd.querySelector('.pdb-pitch'))pcd=null;
 /* kartu Skill (bawaan + tambahan): kartu terakhir sebelum Atribut cepat */
 var skc=b.querySelector(':scope>#skillsCard');if(skc&&(!skc.querySelector(':scope>.chips,:scope>.hint')||!skc.querySelector(':scope>.skgrid')))skc=null;
 return{b:b,h:h,c:c,inp:inp,p:p||null,d:d||null,k:kc||null,g:gc||null,x:dc||null,q:qc||null,a:ac||null,pc:pcd||null,sk:skc||null}}
/* kartu berisi kisi kolom angka / pilihan (Profil, Data utama) */
function gridData(card,gq,ttl,tx,hn){
 var g=gq?card.querySelector(gq):card.querySelector(':scope>.grid');if(!g)return null;
 var gs=getComputedStyle(g),h2=card.querySelector(':scope>h2'),hint=card.querySelector(':scope>.hint');
 return{h:ttl!=null?ttl:txt(h2),hint:hn!=null?hn:txt(hint),cols:(gs.gridTemplateColumns||'').split(' ').filter(Boolean).length||2,
  cg:parseFloat(gs.columnGap)||10,rg:parseFloat(gs.rowGap)||10,
  f:Array.prototype.map.call(g.children,function(w){
   var lb=w.querySelector('label'),e=w.querySelector('input,select');if(!e)return null;
   var s=cs(e),sel=e.tagName==='SELECT',o=sel?e.options[e.selectedIndex]:null;
   return{mod:w.classList.contains('mod')?1:0,id:nid(e),l:txt(lb),lc:lb?getComputedStyle(lb).color:'',lfs:lb?parseFloat(getComputedStyle(lb).fontSize)||12:12,
    sel:sel?1:0,v:sel?txt(o):e.value,off:e.disabled?1:0,dec:e.getAttribute('inputmode')==='decimal'?1:0,
    span:w.classList.contains('span2')?1:0,ph:e.getAttribute('placeholder')||'',tx:(tx&&!sel&&e.getAttribute('inputmode')!=='numeric')?1:0,uri:e.id==='aImg'?1:0,
    f:s.f,c:s.c,bc:s.bc,r:s.r,fs:s.fs,hh:e.offsetHeight||0}}).filter(Boolean)}}
function cs(e){var s=getComputedStyle(e),bw=parseFloat(s.borderTopWidth)||0;
 return{f:s.backgroundColor,c:s.color,bc:bw?s.borderTopColor:'',bw:bw,r:parseFloat(s.borderBottomLeftRadius)||0,fs:parseFloat(s.fontSize)||14,
  bold:(+s.fontWeight||400)>=600?1:0,pl:parseFloat(s.paddingLeft)||0,pt:parseFloat(s.paddingTop)||0}}
function badge(e){
 if(!e)return null;
 var im=e.querySelector('img');
 if(im)return{img:im.getAttribute('src')||''};
 var ps=e.querySelectorAll('svg path'),tx=e.querySelector('svg text');
 return{f1:ps[0]?rgbOf(ps[0].getAttribute('fill')||''):'',f2:ps[1]?rgbOf(ps[1].getAttribute('fill')||''):'',ini:txt(tx)}}
function heroData(h){
 var av=h.querySelector('.add-avatar'),ai=av&&av.querySelector('img'),nm=txt(h.querySelector('.hero-name')),
  sub=h.querySelector('.add-sub'),cm=sub&&sub.querySelector('.clubmini'),pc=sub&&sub.querySelector('.poschip'),nat=sub&&sub.querySelector('.nat'),
  tg=h.querySelector('.add-tags>.tag'),pss=h.querySelectorAll('#heroPs .ps'),sk=h.querySelectorAll('#cardSkills .tag'),
  lg=h.querySelector('#clubLogoBox'),ageEl=null,i,o={};
 if(sub)for(i=0;i<sub.children.length;i++){var k=sub.children[i],x=txt(k);
  if(k===cm||k===pc||k===nat||k.className||!x||x==='·')continue;ageEl=k;break}
 o.name=nm;
 var ini=ai?nm.split(' ').map(function(w){return w[0]||''}).join('').slice(0,2):txt(av&&av.querySelector('.thumb'));
 o.av={img:ai?(ai.getAttribute('src')||''):'',ini:ini};
 o.club=badge(cm);
 if(pc)o.pos={t:txt(pc),c:getComputedStyle(pc).backgroundColor};
 if(ageEl)o.age={t:txt(ageEl),red:ageEl.querySelector('.age-red')?1:0};
 o.nat=txt(nat);
 if(tg){var s=cs(tg);o.type={t:txt(tg),f:s.f,c:s.c,bc:s.bc}}
 o.ps=Array.prototype.map.call(pss,function(e){return{id:nid(e),k:+e.getAttribute('data-cps')||0,t:txt(e),none:e.classList.contains('none')?1:0,ico:e.querySelector('svg')?1:0}});
 if(sk.length){o.sk=Array.prototype.map.call(sk,txt);o.skc=getComputedStyle(sk[0]).color}
 else{var hn=h.querySelector('#cardSkills .hint');if(hn)o.sk0=txt(hn)}
 var lb=badge(lg);if(lb)o.logo=lb;
 return o}
/* ===== tahap K4: kartu-kartu bawah layar Tambah pemain ===== */
function fobj(e,tx,uri,lab){
 var s=cs(e),sel=e.tagName==='SELECT',o=sel?e.options[e.selectedIndex]:null;
 return{mod:0,id:nid(e),l:lab||'',lc:'',lfs:12,sel:sel?1:0,v:sel?txt(o):e.value,off:e.disabled?1:0,dec:0,span:0,ph:e.getAttribute('placeholder')||'',tx:tx?1:0,uri:uri?1:0,f:s.f,c:s.c,bc:s.bc,r:s.r,fs:s.fs,hh:e.offsetHeight||0}}
/* tahap K5: judul seksi (.add-section-title) tepat di atas sebuah kartu layar Tambah pemain. Digambar native di ruang jarak
   antar kartu (tinggi jarak tetap sama); versi web disembunyikan lewat kelas nkh. y/h = posisi judul terhadap bawah kartu sebelumnya */
function ttl(c){
 var t=c&&c.previousElementSibling;
 if(!t||!t.classList.contains('add-section-title'))return null;
 var pe=t.previousElementSibling,tr=t.getBoundingClientRect(),sp=t.querySelector(':scope>span'),sm=t.querySelector(':scope>small'),
  a=getComputedStyle(t),b=sm?getComputedStyle(sm):null;
 if(!t.classList.contains('nkh'))t.classList.add('nkh');
 return{t:txt(sp),s:sm?txt(sm):'',y:pe?tr.top-pe.getBoundingClientRect().bottom:0,h:tr.height,fs:parseFloat(a.fontSize)||15,c:a.color,
  sfs:b?(parseFloat(b.fontSize)||11):11,sc:b?b.color:'',ml:parseFloat(a.marginLeft)||0}}
/* Impor dari PESDB: judul, label, kolom link + tombol Baca build, catatan */
function impData(c){
 var inp=c.querySelector('#addBuildLink'),b=c.querySelector('button[data-act="readBuildLink"]');
 return{h:txt(c.querySelector('summary')),nl:txt(c.querySelector('label')),inp:inp?fobj(inp,1,1):null,btn:b?btn(b):null,note:txt(c.querySelector('.add-card-note'))}}
/* Progresi / build: penghitung, kontrol (Reset, Position, Max Level), petunjuk, kisi level, dua tombol */
function bldData(c){
 var u=c.querySelector('#bpUsed'),r=c.querySelector('#bpRem'),ctl=c.querySelector('.bp-ctl'),
  rb=ctl&&ctl.querySelector(':scope>button'),sel=c.querySelector('#bPos'),mx=c.querySelector('#bMax'),
  ab=c.querySelector('button[data-act="applyManualBuild"]'),rl=c.querySelector(':scope>.row button[data-act="resetManualBuild"]'),
  gd=gridData(c,'.add-build','',0,'');
 return{grid:gd,hint:txt(c.querySelector(':scope>.hint')),used:txt(u),rem:txt(r),over:(parseInt(txt(r),10)||0)<0?1:0,
  rb:rb?btn(rb):null,pos:sel?fobj(sel,0,0,'Position'):null,max:mx?fobj(mx,0,0,'Max Level'):null,ab:ab?btn(ab):null,rl:rl?btn(rl):null}}
/* Skill bawaan: kotak cari (disaring lokal di native), tombol Kosongkan, chip centang, petunjuk */
function askData(c){
 var q=c.querySelector('#addSkillSearch'),cl=c.querySelector('button[data-act="addClearSkills"]'),ls=c.querySelectorAll('#aSk label'),L=[],i;
 for(i=0;i<ls.length;i++){var cb=ls[i].querySelector('input');if(cb)L.push({id:nid(cb),t:txt(ls[i]),on:cb.checked?1:0})}
 return{q:q?fobj(q,1,0):null,ph:q?(q.getAttribute('placeholder')||''):'',clr:cl?btn(cl):null,chips:L,hint:txt(c.querySelector(':scope>.hint'))}}
/* Penempatan pemain: judul, dua petunjuk (kedua = peringatan), tombol Buat pemain selebar kartu */
function savData(c){
 var hs=c.querySelectorAll(':scope>.hint'),b=c.querySelector(':scope>button[data-act="addCreate"]');
 return{h:txt(c.querySelector(':scope>h2')),hint:hs[0]?txt(hs[0]):'',warn:hs[1]?txt(hs[1]):'',f:[],btn:b?btn(b):null,wide:1,cols:1}}
/* kartu pahlawan layar Tambah pemain: nama = kolom #aName (diketik native lewat nid), gaya = [data-aps] (ketuk membuka pilihan) */
function heroAdd(h){
 var av=h.querySelector('#addAvatar'),ai=av&&av.querySelector('img'),ni=h.querySelector('#aName'),nm=ni?ni.value.trim():'',
  cm=h.querySelector('.add-sub .clubmini'),pc=h.querySelector('#addHeroPos .poschip'),ae=h.querySelector('#addHeroAge'),
  nat=h.querySelector('#addHeroNation'),tg=h.querySelector('#addHeroType .tag'),pss=h.querySelectorAll('#addHeroStyle .ps'),
  sk=h.querySelectorAll('#addHeroSkills .tag'),lg=h.querySelector('#clubLogoBox'),o={};
 o.name=nm;if(ni){o.nid=nid(ni);o.nph=ni.getAttribute('placeholder')||''}
 o.av={img:ai?(ai.getAttribute('src')||''):'',ini:ai?nm.split(' ').map(function(w){return w[0]||''}).join('').slice(0,2):txt(av)};
 o.club=badge(cm);
 if(pc)o.pos={t:txt(pc),c:getComputedStyle(pc).backgroundColor};
 if(ae)o.age={t:txt(ae),red:0};
 o.nat=txt(nat);
 if(tg){var s=cs(tg);o.type={t:txt(tg),f:s.f,c:s.c,bc:s.bc}}
 o.ps=Array.prototype.map.call(pss,function(e){return{id:nid(e),k:+e.getAttribute('data-aps')||0,t:txt(e),none:e.classList.contains('none')?1:0,ico:e.querySelector('svg')?1:0}});
 if(sk.length){o.sk=Array.prototype.map.call(sk,txt);o.skc=getComputedStyle(sk[0]).color}
 else{var hn=h.querySelector('#addHeroSkills .hint');if(hn)o.sk0=txt(hn)}
 var lb=badge(lg);if(lb)o.logo=lb;
 return o}
/* kartu Posisi pemain: legenda, baris posisi, pilihan posisi utama, lapangan zona (ketuk = geser tingkat mahir), tombol */
function posData(c,add){
 var w=c.querySelector('.pdb-wrap'),pit=c.querySelector('.pdb-pitch'),sel=c.querySelector('select[data-pp="0"]')||(add?c.querySelector('select#aPos'):null),o={},ws=w?getComputedStyle(w):null;
 if(!w||!pit)return null;
 var pr=pit.getBoundingClientRect(),ps=getComputedStyle(pit),lb=c.querySelectorAll('.pdb-leg span'),rw=c.querySelectorAll('.pdb-row'),bs=add?c.querySelectorAll('button'):c.querySelectorAll(':scope>.row>button');
 o.h=txt(c.querySelector(':scope>h2'));o.hint=txt(c.querySelector(':scope>.hint'))||(add?txt(c.querySelector('.pdb-wrap .hint')):'');
 o.pw=pr.width;o.ph=pr.height;o.cg=parseFloat(ws.columnGap)||14;o.pf=ps.backgroundColor;o.pb=ps.borderTopColor;o.pbw=parseFloat(ps.borderTopWidth)||2;
 o.leg=Array.prototype.map.call(lb,function(s){var i=s.querySelector('i');return{c:i?getComputedStyle(i).backgroundColor:'',t:txt(s)}});
 o.rows=Array.prototype.map.call(rw,function(r){var a=r.querySelector('span'),b=r.querySelector('b');var sl=b&&b.querySelector('select');return{l:txt(a),v:sl?txt(sl.options[sl.selectedIndex]):txt(b),lc:a?getComputedStyle(a).color:'',bc:getComputedStyle(r).borderTopColor}});
 if(sel){var s=cs(sel),op=sel.options[sel.selectedIndex];o.sel={id:nid(sel),sel:1,v:txt(op),off:sel.disabled?1:0,f:s.f,c:s.c,bc:s.bc,r:s.r,fs:s.fs,hh:sel.offsetHeight||0}}
 o.z=Array.prototype.map.call(pit.querySelectorAll('.pdb-z'),function(e){
  var st=e.getAttribute('style')||'',g=function(k){var m=new RegExp(k+':\\s*(-?[\\d.]+)%').exec(st);return m?+m[1]:0},lv=e.classList.contains('v2')?2:e.classList.contains('v1')?1:0;
  return{id:nid(e),n:e.getAttribute('aria-label')||'',v:lv,x:g('left'),y:g('top'),w:g('width'),h:g('height'),f:lv?getComputedStyle(e).backgroundColor:''}});
 o.b=Array.prototype.map.call(bs,function(e){return btn(e)});
 return o}
/* kartu Skill: chip skill bawaan (ketuk = hapus), tombol Pulihkan / Tambah, 6 slot skill tambahan, tombol Kosongkan.
   Lembar pilihan (.skpick: cari + daftar) dikirim terpisah sebagai "pick" dan digambar native sebagai dialog. */
function sklData(c){
 var kids=c.children,i,k,o={h1:'',h2:'',hint:'',chips:[],slots:[],pick:null},seenSlots=false,cs0;
 for(i=0;i<kids.length;i++){
  k=kids[i];
  if(k.tagName==='H2'){if(!seenSlots&&!o.h1)o.h1=txt(k);else o.h2=txt(k);continue}
  if(k.classList.contains('hint')&&!o.hint&&!o.chips.length&&!o.empty){o.hint=txt(k);continue}
  if(k.classList.contains('chips')){
   var cc=k.querySelectorAll('.chip');
   if(cc.length){var s0=cs(cc[0]);o.cf=s0.f;o.cc=s0.c;o.cfs=s0.fs;o.cm=getComputedStyle(cc[0]).color}
   Array.prototype.forEach.call(cc,function(e){o.chips.push({id:nid(e),t:txt(e)})});
   if(!cc.length){var hh=k.querySelector('.hint');o.empty=hh?txt(hh):''}
   continue}
  if(k.classList.contains('skgrid')){
   seenSlots=true;
   Array.prototype.forEach.call(k.querySelectorAll('.slot'),function(e){
    var n=e.querySelector('.n'),t=e.querySelector('.t'),s=cs(e),ns=n?cs(n):{},ts=t?cs(t):{};
    o.slots.push({id:nid(e),n:txt(n),t:txt(t),empty:e.classList.contains('empty')?1:0,sel:e.classList.contains('sel')?1:0,
     f:s.f,bc:s.bc,bw:s.bw,r:s.r,c:ts.c||s.c,fs:ts.fs||14,nf:ns.f,nc:ns.c,op:+getComputedStyle(e).opacity||1})});
   continue}
  if(k.tagName==='BUTTON'){
   var b=btn(k);
   if(k.hasAttribute('data-natundo'))o.und=b;
   else if(k.hasAttribute('data-natadd'))o.add=b;
   else if(k.getAttribute('data-act')==='clearAsid')o.clr=b;
   continue}
  if(k.classList.contains('skpick')){
   var q=k.querySelector('input'),its=[],list=k.querySelector('.sklist'),ttl=k.querySelector(':scope>div'),bs=[];
   if(list)Array.prototype.forEach.call(list.querySelectorAll('button.sk'),function(e){its.push({id:nid(e),t:txt(e),off:e.disabled?1:0})});
   Array.prototype.forEach.call(k.querySelectorAll(':scope>.row>button'),function(e){bs.push({id:nid(e),t:txt(e),del:e.hasAttribute('data-skdel')?1:0})});
   o.pick={kind:q&&q.id==='natQ'?'nat':'as',t:txt(ttl),q:q?q.value:'',qid:q?nid(q):0,ph:q?(q.getAttribute('placeholder')||''):'',
    items:its,none:(!its.length&&list)?txt(list):'',bs:bs}}
 }
 return o}
/* kartu Atribut cepat: kolom angka + tombol Naikkan, lalu kotak centang */
function quickData(c){
 var i=c.querySelector('#bt'),b=c.querySelector(':scope>.row>button'),k=c.querySelector('#incBase'),kl=k&&k.closest('label'),s=i?cs(i):{};
 return{h:txt(c.querySelector(':scope>h2')),inp:i?{id:nid(i),v:i.value,f:s.f,c:s.c,bc:s.bc,r:s.r,fs:s.fs}:null,btn:btn(b),
  chk:k?{id:nid(k),on:k.checked?1:0,t:txt(kl),c:kl?getComputedStyle(kl).color:''}:null}}
function btn(e){if(!e)return null;var s=cs(e);s.id=nid(e);s.t=txt(e);return s}
function idData(c,inp){
 var h2=c.querySelector('h2'),lb=c.querySelector('label'),kv=c.querySelectorAll('.kv'),
  b1=c.querySelector('button[data-act="copyId"]'),b2=c.querySelector('a.link'),s=cs(inp),kvs=[];
 Array.prototype.forEach.call(kv,function(k){
  var sp=k.querySelector('span'),bb=k.querySelector('b'),ks=getComputedStyle(k);
  kvs.push({l:txt(sp),v:txt(bb),lc:sp?getComputedStyle(sp).color:'',vc:bb?getComputedStyle(bb).color:'',bc:ks.borderBottomColor})});
 return{lock:c.classList.contains('prolk')?1:0,h:txt(h2),nl:txt(lb),
  inp:{id:nid(inp),v:inp.value,ph:inp.getAttribute('placeholder')||'',f:s.f,c:s.c,bc:s.bc,r:s.r,fs:s.fs},
  kv:kvs,cid:kvs[0]?kvs[0].v:'',b1:btn(b1),b2:btn(b2)}}
function clear(){
 try{var x=SH.querySelectorAll('.nkh'),i;for(i=0;i<x.length;i++){x[i].classList.remove('nkh');x[i].style.height=''}}catch(e){}
 H1=H2=H3=H4=H5=H6=H7=H8=H9=H10=H11=H12=H13=H14=H15=H16=0}
function off(){
 if(shown){shown=false;R.classList.remove('nkc');clear()}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__nkOff()}}}
function applyH(){if(!E0)return;if(H1>0)E0.h.style.height=H1+'px';if(H2>0&&E0.c)E0.c.style.height=H2+'px';
 if(H3>0&&E0.p)E0.p.style.height=H3+'px';if(H4>0&&E0.d)E0.d.style.height=H4+'px';
 if(H5>0&&E0.k)E0.k.style.height=H5+'px';if(H6>0&&E0.g)E0.g.style.height=H6+'px';
 if(H7>0&&E0.x)E0.x.style.height=H7+'px';if(H8>0&&E0.q)E0.q.style.height=H8+'px';if(H9>0&&E0.a)E0.a.style.height=H9+'px';if(H10>0&&E0.pc)E0.pc.style.height=H10+'px';if(H11>0&&E0.sk)E0.sk.style.height=H11+'px';if(H12>0&&E0.dp)E0.dp.style.height=H12+'px';if(H13>0&&E0.im)E0.im.style.height=H13+'px';if(H14>0&&E0.bl)E0.bl.style.height=H14+'px';if(H15>0&&E0.ak)E0.ak.style.height=H15+'px';if(H16>0&&E0.sv)E0.sv.style.height=H16+'px'}
function sendPos(){
 raf=0;if(!shown||!E0)return;
 var r=E0.h.getBoundingClientRect(),s=Math.round(r.left*10)+'|'+Math.round(r.top*10);
 if(s!==lp){lp=s;try{A.pos(r.left,r.top)}catch(e){}}}
function posSoon(){if(!raf)raf=requestAnimationFrame(sendPos)}
function send(){
 t=0;if(dead)return;
 try{
  var E=els();
  if(!E||busy())return off();
  var r=E.b.getBoundingClientRect(),bot=Math.min(r.bottom,window.innerHeight);
  if(bot-r.top<60||r.width<100)return off();
  E0=E;
  if(!shown){shown=true;R.classList.add('nkc')}
  if(!E.h.classList.contains('nkh'))E.h.classList.add('nkh');
  if(E.c&&!E.c.classList.contains('nkh'))E.c.classList.add('nkh');
  if(E.p&&!E.p.classList.contains('nkh'))E.p.classList.add('nkh');
  if(E.d&&!E.d.classList.contains('nkh'))E.d.classList.add('nkh');
  if(E.dp&&!E.dp.classList.contains('nkh'))E.dp.classList.add('nkh');
  if(E.im&&!E.im.classList.contains('nkh'))E.im.classList.add('nkh');
  if(E.bl&&!E.bl.classList.contains('nkh'))E.bl.classList.add('nkh');
  if(E.ak&&!E.ak.classList.contains('nkh'))E.ak.classList.add('nkh');
  if(E.sv&&!E.sv.classList.contains('nkh'))E.sv.classList.add('nkh');
  if(E.k&&!E.k.classList.contains('nkh'))E.k.classList.add('nkh');
  if(E.g&&!E.g.classList.contains('nkh'))E.g.classList.add('nkh');
  if(E.x&&!E.x.classList.contains('nkh'))E.x.classList.add('nkh');
  if(E.q&&!E.q.classList.contains('nkh'))E.q.classList.add('nkh');
  if(E.a&&!E.a.classList.contains('nkh'))E.a.classList.add('nkh');
  if(E.pc&&!E.pc.classList.contains('nkh'))E.pc.classList.add('nkh');
  if(E.sk&&!E.sk.classList.contains('nkh'))E.sk.classList.add('nkh');
  applyH();
  var hr=E.h.getBoundingClientRect(),gap=parseFloat(getComputedStyle(E.h).marginBottom)||0;
  /* layar tambah: jarak antar kartu diukur nyata (sudah termasuk judul seksi, digambar native lewat tt) */
  var dpg=0,imgap=0,blgap=0,akgap=0,svgap=0,bld=null,ask=null,sav=null,imp=null,pv=E.h;
  if(E.add){var gq=function(e){var v=e.getBoundingClientRect().top-pv.getBoundingClientRect().bottom;pv=e;return v};
   if(E.im)imgap=gq(E.im);if(E.dp)dpg=gq(E.dp);if(E.p)gap=gq(E.p)}
  /* jarak Data utama dihitung dari bawah Profil (di editor pemain: kartu Posisi ada di antaranya) */
  var dgap=gap,pgap=gap;
  if(E.pc&&!E.add)pgap=E.pc.getBoundingClientRect().top-(E.p||E.c).getBoundingClientRect().bottom;
  if(E.d)dgap=E.d.getBoundingClientRect().top-((E.add?null:E.pc)||E.p||E.c).getBoundingClientRect().bottom;
  /* Kondisi di bawah Data utama, Gaya bermain di bawahnya lagi; kartu Hapus pemain (editor pemain) ada di antaranya -> ikut jarak */
  var kgap=gap,ggap=gap,xgap=gap,qgap=gap,agap=gap,skgap=gap,skl=null,kon=null,gay=null,del=null,qk=null,att=null,prev=E.d||(E.add?null:E.pc)||E.p||E.c;
  function gp(e){var v=e.getBoundingClientRect().top-prev.getBoundingClientRect().bottom;prev=e;return v}
  if(E.k){kgap=gp(E.k);kon=gridData(E.k);
   var kb=E.k.querySelector(':scope>.row>button');if(kon&&kb)kon.btn=btn(kb)}
  if(E.x){xgap=gp(E.x);del={h:txt(E.x.querySelector(':scope>h2')),hint:txt(E.x.querySelector(':scope>.hint')),bf:1,f:[],btn:btn(E.x.querySelector(':scope>button[data-act="delPlayer"]'))}}
  if(E.g){ggap=gp(E.g);gay=gridData(E.g)}
  if(E.add&&E.pc)pgap=gp(E.pc);
  if(E.sk){skgap=gp(E.sk);skl=sklData(E.sk)}
  if(E.q){qgap=gp(E.q);qk=quickData(E.q)}
  if(E.a){agap=gp(E.a);att=E.add?gridData(E.a,'.grid.add-stats','Base Stats',0,txt(E.a.querySelector('#aAttrHelp'))):gridData(E.a,'.pgrid',txt(E.a.querySelector('summary')))}
  if(E.add){
   if(E.im)imp=impData(E.im);
   if(E.bl){blgap=gp(E.bl);bld=bldData(E.bl)}
   if(E.ak){akgap=gp(E.ak);ask=askData(E.ak)}
   if(E.sv){svgap=gp(E.sv);sav=savData(E.sv)}}
  var tt=E.add?{dp:ttl(E.dp),p:ttl(E.p),d:ttl(E.d),g:ttl(E.g),pc:ttl(E.pc),a:ttl(E.a),bl:ttl(E.bl),ak:ttl(E.ak)}:null;
  var j=JSON.stringify({v:1,iw:window.innerWidth,rx:r.left,ry:r.top,rw:r.width,rh:bot-r.top,x:hr.left,w:hr.width,gap:gap,
   th:theme(),hero:E.add?heroAdd(E.h):heroData(E.h),id:E.c?idData(E.c,E.inp):null,
   pro:E.p?gridData(E.p):null,data:E.d?gridData(E.d):null,dgap:dgap,kon:kon,kgap:kgap,gay:gay,ggap:ggap,del:del,xgap:xgap,qk:qk,qgap:qgap,att:att,agap:agap,pos:E.pc?posData(E.pc,E.add):null,pgap:pgap,add:E.add?1:0,tt:tt,dp:E.dp?gridData(E.dp,null,'',1):null,dpgap:dpg,imp:imp,imgap:imgap,bld:bld,blgap:blgap,ask:ask,akgap:akgap,sav:sav,svgap:svgap,skl:skl,skgap:skgap});
  if(j!==last){last=j;A.sync(j)}
  lp='';posSoon();
 }catch(e){window.__nkOff()}}
function soon(){if(!t)t=setTimeout(send,40)}
function relevant(ms){
 var i,m,n;
 for(i=0;i<ms.length;i++){
  m=ms[i];n=m.target;
  if(!E0||n===SH||n===E0.b||n===R||n===document.body)return true;
  if(E0.h.contains(n)||(E0.c&&E0.c.contains(n))||(E0.p&&E0.p.contains(n))||(E0.d&&E0.d.contains(n))||(E0.dp&&E0.dp.contains(n))||(E0.im&&E0.im.contains(n))||(E0.bl&&E0.bl.contains(n))||(E0.ak&&E0.ak.contains(n))||(E0.sv&&E0.sv.contains(n))||(E0.k&&E0.k.contains(n))||(E0.g&&E0.g.contains(n))||(E0.x&&E0.x.contains(n))||(E0.q&&E0.q.contains(n))||(E0.a&&E0.a.contains(n))||(E0.pc&&E0.pc.contains(n))||(E0.sk&&E0.sk.contains(n)))return true;
  var ne=n.nodeType===1?n:n.parentNode;if(ne&&ne.closest&&ne.closest('.add-section-title'))return true;
  if(!SH.contains(n))return true}
 return false}
var st0=document.createElement('style');st0.id='nkCss';
st0.textContent='html.nkc .nkh{visibility:hidden!important;overflow:hidden!important;box-sizing:border-box!important}';
document.head.appendChild(st0);
function tgt(n){return SH.querySelector('[data-nkid="'+n+'"]')}
window.__nkH=function(a,b,c,d,e,f,g,h,i,j,k,l,m,n,o,p){H12=l||0;H13=m||0;H14=n||0;H15=o||0;H16=p||0;H1=a;H2=b;H3=c||0;H4=d||0;H5=e||0;H6=f||0;H7=g||0;H8=h||0;H9=i||0;H10=j||0;H11=k||0;applyH();posSoon()};
/* kotak cari di dialog pilih skill native: isi disalin ke kolom web, lalu event input membuat daftar web dibangun ulang */
window.__nkSkQ=function(n,v){var e=tgt(n);if(!e)return;if(e.value!==v)e.value=v;e.dispatchEvent(new Event('input',{bubbles:true}));soon()};
window.__nkTap=function(n){var e=tgt(n);if(!e)return;e.click();soon()};
window.__nkLock=function(){if(E0&&E0.c)E0.c.click();soon()};
window.__nkLink=function(n){
 var a=tgt(n);if(!a)return;
 try{if(!(E0&&E0.c.classList.contains('prolk'))&&window.AndroidSave&&window.AndroidSave.openUrl&&window.AndroidSave.openUrl(a.href))return}catch(e){}
 a.click()};
window.__nkTapCopy=function(){var b=E0&&E0.c.querySelector('button[data-act="copyId"]');if(b)b.click()};
/* ketikan native disalin ke kolom web sebagai draf; event input/change baru dikirim saat selesai (atau sebelum
   ketukan apa pun, mis. Simpan / Kembali), supaya angka tidak dibatasi di tengah mengetik dan tidak hilang */
function commit(e){
 if(!e.hasAttribute('data-nkd'))return;
 e.removeAttribute('data-nkd');
 if(SH.hidden)return;
 e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))}
function flush(){Array.prototype.forEach.call(SH.querySelectorAll('[data-nkd]'),commit)}
window.addEventListener('click',flush,true);
window.__nkDraft=function(n,v){var e=tgt(n);if(!e)return;e.value=v;e.setAttribute('data-nkd','1')};
window.__nkCommit=function(n){var e=tgt(n);if(e)commit(e);last='';soon()};
window.__nkSel=function(n){var e=tgt(n);if(!e)return;flush();if(window.__openSel)window.__openSel(e);else e.click();soon()};
window.__nkReveal=function(n){
 var E=E0,e=tgt(n);if(!E||!e)return;
 var d=e.getBoundingClientRect().top-E.b.getBoundingClientRect().top-70;
 if(Math.abs(d)>8)E.b.scrollTop+=d};
window.__nkOff=function(){
 dead=true;R.classList.remove('nkc');shown=false;clear();
 try{mo.disconnect()}catch(e){}try{clearInterval(iv)}catch(e){}};
mo=new MutationObserver(function(ms){if(relevant(ms))soon()});
mo.observe(SH,{childList:true,subtree:true,attributes:true,attributeFilter:['hidden','class','disabled','src','placeholder'],characterData:true});
mo.observe(document.body,{childList:true,attributes:true,attributeFilter:['class','hidden']});
mo.observe(R,{attributes:true,attributeFilter:['class','style']});
window.addEventListener('scroll',posSoon,true);
window.addEventListener('resize',function(){lp='';soon()});
document.addEventListener('visibilitychange',soon);
iv=setInterval(send,500);
soon();
})();
