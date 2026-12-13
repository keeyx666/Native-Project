/* Daftar native (tahap H + I): tab Ringkasan, Pemain, Keuangan, Pelatih, dan Sejarah digambar ListView Android (NativeList.java).
   Isi #view tetap dibuat halaman (sumber data & logika), hanya disembunyikan (#scr visibility:hidden) lalu dibaca ulang
   dan dikirim sebagai JSON lewat AndroidList.sync(). Ketukan native menekan elemen aslinya (__nlTap / __nlSel).
   Gagal -> __nlOff() mengembalikan tampilan web. */
(function(){
var A=window.AndroidList,R=document.documentElement,V=document.getElementById('view'),SC=document.getElementById('scr'),
 last='',lastGeo='',shown=false,t=0,NID=0,cd=null,iv=0,mo=null,KIND='';
if(!A||!A.sync||!V||!SC)return;
var TH=['bg','card','tx','ac','ac2','line','sf','mut','bg2','warn'];
function col(v){
 try{if(!cd){cd=document.createElement('i');cd.style.cssText='display:none';document.body.appendChild(cd)}
  cd.style.color='';cd.style.color='var(--'+v+')';return getComputedStyle(cd).color}catch(e){return''}}
function theme(){var o={},i;for(i=0;i<TH.length;i++)o[TH[i]]=col(TH[i]);return o}
function g1(s){var i=s.backgroundImage.indexOf('linear-gradient(');if(i<0)return[];
 return s.backgroundImage.slice(i).match(/(rgba?\([^)]*\)|color\([^)]*\))/g)||[]}
function bst(e){var s=getComputedStyle(e),g=g1(s),bw=parseFloat(s.borderTopWidth)||0;
 return{f:s.backgroundColor,f2:g[0]||'',g:g[g.length-1]||'',c:s.color,bc:bw?s.borderTopColor:'',bw:bw,
  r:parseFloat(s.borderBottomLeftRadius)||0,fs:parseFloat(s.fontSize)||14}}
function txt(e){return(e&&e.textContent||'').replace(/\s+/g,' ').trim()}
function nid(e){var n=++NID;e.setAttribute('data-nid',n);return n}
function kids(e,out){for(var c=e.firstElementChild,n;c;c=c.nextElementSibling){n=ser(c);if(n)out.push(n)}return out}
function pl(e){
 var q=function(s){return e.querySelector(s)},qa=function(s){return Array.prototype.slice.call(e.querySelectorAll(s))},
  im=q('.thumb img'),nm=q('.nm'),pc=q('.poschip'),l1=q('.l1'),ag=l1&&l1.children[2],nt=q('.nat'),sh=q('.shirt'),
  shb=sh&&sh.querySelector('b'),ft=q('.shirt small'),fr=q('.frm'),del=q('button[data-act="delPlayer"]'),inf=q('.plinfo'),
  plt=q('.plinfo .plt'),pls=q('.plinfo .pls'),plc=q('.plinfo .plc'),th=q('.thumb');
 return{k:'pl',
  img:im?(im.getAttribute('src')||''):'',ini:im?'':txt(th),
  n:txt(nm),pos:txt(pc),pbg:pc?getComputedStyle(pc).backgroundColor:'',
  age:ag?txt(ag):'',ar:ag&&ag.querySelector('.age-red')?1:0,nat:txt(nt),
  tags:qa('.l2 .tag').map(function(x){var s=getComputedStyle(x);return{x:txt(x),f:s.backgroundColor,c:s.color}}),
  ps:qa('.lps .ps').map(function(x){return{x:txt(x),none:x.classList.contains('none')?1:0,id:nid(x)}}),
  st:qa('.st span').map(function(x){var b=x.querySelector('b'),v=txt(b),a=txt(x);return{l:a.slice(0,a.length-v.length).trim(),v:v}}),
  sn:shb?txt(shb):'',sid:sh&&sh.tagName==='BUTTON'?nid(sh):0,ft:ft?txt(ft):'',
  frm:fr?txt(fr):'',fc:fr?getComputedStyle(fr).color:'',fid:fr?nid(fr):0,
  del:del?txt(del):'',did:del?nid(del):0,
  il:txt(plt),ir:txt(pls),ic:txt(plc),iid:inf?nid(inf):nid(e)}}
function lblOf(e){
 var n=e,i,p;
 for(i=0;i<3&&n&&n.tagName!=='BODY';i++){p=n.previousElementSibling;if(p&&p.tagName==='LABEL')return txt(p);n=n.parentNode}
 return''}
function inp(e){
 if(KIND!=='money'&&KIND!=='coach')return null;
 var ty=(e.getAttribute('type')||'text').toLowerCase();
 if(ty!=='number'&&ty!=='text')return null;
 var s=getComputedStyle(e),bw=parseFloat(s.borderTopWidth)||0;
 return{k:'inp',ty:ty,v:String(e.value),lb:lblOf(e),id:nid(e),f:s.backgroundColor,c:s.color,bc:bw?s.borderTopColor:'',bw:bw,
  r:parseFloat(s.borderBottomLeftRadius)||0,fs:parseFloat(s.fontSize)||14}}
function rng(e){
 var r=e.querySelector(':scope > input[type=range]'),lb=e.querySelector('label'),mn=+r.min||0,mx=+r.max||100;
 return{k:'rng',l:txt(lb),v:String(r.value),mn:mn,mx:mx,id:nid(r)}}
function tbl(e){
 var rows=[],tr=e.rows,i,j,q;
 for(i=0;i<tr.length;i++){
  var cs=tr[i].cells,r=[];
  for(j=0;j<cs.length;j++){
   var c=cs[j],sl=c.querySelectorAll('.trslot');
   if(sl.length){var a=[];
    for(q=0;q<sl.length;q++){var f=sl[q].querySelector('[fill]:not([fill="none"])');
     a.push({on:sl[q].classList.contains('off')?0:1,c:f?(f.getAttribute('fill')||''):''})}
    r.push({sl:a})}
   else r.push({x:txt(c),th:c.tagName==='TH'?1:0})}
  rows.push(r)}
 return{k:'tbl',rows:rows}}
function ser(e){
 var tg=e.tagName,cl=e.classList,b,o,i;
 if(e.hidden||tg==='STYLE'||tg==='SCRIPT'||tg==='TEXTAREA'||tg==='IMG'||tg==='svg'||tg==='SVG'||tg==='CODE')return null;
 if(tg==='INPUT')return inp(e);
 if(tg==='TABLE'&&KIND==='hist')return tbl(e);
 if(tg==='B'&&KIND==='coach')return txt(e)?{k:'val',x:txt(e)}:null;
 if(KIND==='coach'&&tg==='DIV'&&!cl.contains('card')&&e.querySelector(':scope > input[type=range]'))return rng(e);
 if(tg==='BUTTON'){b=bst(e);b.k='btn';b.x=txt(e);b.id=nid(e);b.dis=e.disabled?1:0;b.sm=cl.contains('sm')?1:0;return b}
 if(tg==='SELECT'){o=[];for(i=0;i<e.options.length;i++){var op=e.options[i],pn=op.parentNode;
   o.push({v:op.value,l:txt(op),d:op.disabled?1:0,g:pn&&pn.tagName==='OPTGROUP'?pn.label:''})}
  b=bst(e);b.k='sel';b.id=nid(e);b.t=e.selectedOptions&&e.selectedOptions[0]?txt(e.selectedOptions[0]):'';b.opts=o;b.cur=e.value;return b}
 if(tg==='LABEL'){if(KIND==='hist'&&e.hasAttribute('data-act')){b=bst(e);b.k='btn';b.x=txt(e);b.id=nid(e);b.dis=0;b.sm=1;return b}
  return{k:'lbl',x:txt(e)}}
 if(tg==='H2'||tg==='H3')return{k:'h2',x:txt(e),s:tg==='H3'?1:0};
 if(tg==='P')return{k:'p',x:cl.contains('trtot')?Array.prototype.map.call(e.children,txt).join('   \u00B7   '):txt(e),h:cl.contains('hint')?1:0,w:cl.contains('warn')?1:0};
 if(tg==='LI')return{k:'p',x:'\u2022 '+txt(e),h:0,w:0};
 if(cl.contains('pl'))return pl(e);
 if(cl.contains('sech'))return{k:'sec',x:txt(e)};
 if(cl.contains('row')&&cl.contains('tb'))return null; /* toolbar sudah dipindah ke #tbBar (native tahap B) */
 if(cl.contains('card')){var lg=e.querySelector('#clubLogoBox img');
  return{k:'card',st:bst(e),logo:lg?(lg.getAttribute('src')||''):'',kids:kids(e,[])}}
 if(cl.contains('grid')){var cs=getComputedStyle(e).gridTemplateColumns||'';
  return{k:'grid',cols:Math.max(1,cs.split(' ').filter(function(x){return x}).length),kids:kids(e,[])}}
 if(cl.contains('stat')){var sp=e.querySelector('span'),bb=e.querySelector('b'),ks=[];
  for(var c=e.firstElementChild,n;c;c=c.nextElementSibling)if(c.classList.contains('row')||c.classList.contains('qa')){n=ser(c);if(n)ks.push(n)}
  return{k:'stat',st:bst(e),l:txt(sp),v:txt(bb),kids:ks}}
 if(cl.contains('qa')||(KIND==='hist'&&cl.contains('chips')))return{k:'qa',kids:kids(e,[])};
 if(cl.contains('row'))return{k:'row',kids:kids(e,[])};
 if(tg==='SPAN'){var s=getComputedStyle(e);
  if((parseFloat(s.borderTopWidth)||0)>0&&txt(e))return{k:'chip',x:txt(e),c:s.color,bc:s.borderTopColor,f:s.backgroundColor,fs:parseFloat(s.fontSize)||13};
  return txt(e)?{k:'p',x:txt(e),h:0,w:0}:null}
 if(tg==='UL'||tg==='OL'||tg==='DIV'||tg==='SECTION'||tg==='MAIN'){
  if(!e.firstElementChild)return txt(e)?{k:'p',x:txt(e),h:cl.contains('hint')?1:0,w:0}:null;
  var ch=kids(e,[]);return ch.length===1?ch[0]:(ch.length?{k:'box',kids:ch}:null)}
 return null}
function items(){
 var out=[],c,n;NID=0;
 for(c=V.firstElementChild;c;c=c.nextElementSibling){n=ser(c);if(!n)continue;
  if(n.k==='box'){for(var j=0;j<n.kids.length;j++)out.push(n.kids[j])}else out.push(n)}
 return out}
function activeKind(){
 if(document.body.classList.contains('gm')||R.classList.contains('gm'))return'';
 var N=document.getElementById('tabs');if(!N||N.hidden)return'';
 var b=N.querySelector('button[data-tab].on'),k=b&&b.getAttribute('data-tab');
 return(k==='home'||k==='players'||k==='money'||k==='coach'||k==='hist')?k:''}
function busy(){return !!Array.prototype.some.call(document.querySelectorAll('#splash,.uidlg,#proBack.on,#ovAsk,.selsheet,#numPop:not([hidden]),.selcard,.failcard,#auSheet:not([hidden]),#sheet:not([hidden]),#setPanel:not([hidden])'),function(e){return e.getBoundingClientRect().height>0})}
function vis(e){if(!e||e.hidden)return false;var r=e.getBoundingClientRect();return r.height>0&&getComputedStyle(e).visibility!=='hidden'}
function region(){
 var r=SC.getBoundingClientRect(),top=r.top,bot=r.bottom,N=document.getElementById('tabs'),T=document.getElementById('tbBar');
 if(N&&!N.hidden){var q=N.getBoundingClientRect();if(q.height>0)bot=Math.min(bot,q.top)}
 if(T&&!T.hidden){var w=T.getBoundingClientRect();if(w.height>0)top=Math.max(top,w.bottom)}
 return{x:r.left,y:top,w:r.width,h:bot-top}}
function off(){
 if(shown){shown=false;R.classList.remove('nls')}
 if(last!=='{"v":0}'){last='{"v":0}';try{A.sync(last)}catch(e){window.__nlOff()}}}
function send(){
 t=0;
 try{
  var k=activeKind();KIND=k;
  if(!k||busy()||!V.firstElementChild)return off();
  var g=region();if(g.h<60||g.w<100)return off();
  var cl=V.querySelector('.clubmini img'),
   j=JSON.stringify({v:1,kind:k,iw:window.innerWidth,x:g.x,y:g.y,w:g.w,h:g.h,th:theme(),cl:cl?(cl.getAttribute('src')||''):'',items:items()});
  if(j!==last){last=j;A.sync(j)}
  if(!shown){shown=true;R.classList.add('nls')}
 }catch(e){window.__nlOff()}}
function soon(){if(!t)t=setTimeout(send,40)}
function geo(){
 try{var g=region(),s=activeKind()+'|'+Math.round(g.x)+'|'+Math.round(g.y)+'|'+Math.round(g.w)+'|'+Math.round(g.h)+'|'+(busy()?1:0);
  if(s!==lastGeo){lastGeo=s;soon()}}catch(e){}}
var st0=document.createElement('style');st0.id='nlCss';
st0.textContent='html.nls #scr{visibility:hidden!important}';
document.head.appendChild(st0);
function tgt(n){return V.querySelector('[data-nid="'+n+'"]')}
window.__nlTap=function(n){var e=tgt(n);if(!e)return;try{e.scrollIntoView({block:'center'})}catch(x){}e.click();soon()};
window.__nlSel=function(n,v){var e=tgt(n);if(!e)return;e.value=v;e.dispatchEvent(new Event('change',{bubbles:true}));soon()};
window.__nlSet=function(n,v){var e=tgt(n);if(!e)return;e.value=v;e.dispatchEvent(new Event('input',{bubbles:true}));soon()};
window.__nlOff=function(){R.classList.remove('nls');shown=false;try{mo.disconnect()}catch(e){}try{clearInterval(iv)}catch(e){}};
mo=new MutationObserver(soon);
mo.observe(V,{childList:true,subtree:true,characterData:true,attributes:true,attributeFilter:['class','hidden','disabled','style','value','src']});
mo.observe(document.body,{childList:true,attributes:true,attributeFilter:['class','hidden']});
mo.observe(R,{attributes:true,attributeFilter:['class','style']});
var N0=document.getElementById('tabs');if(N0)mo.observe(N0,{childList:true,subtree:true,attributes:true,attributeFilter:['class','hidden']});
window.addEventListener('resize',soon);document.addEventListener('visibilitychange',soon);
iv=setInterval(geo,600);
soon();
})();
