// From repository root with jsdom 26 available in NODE_PATH: node tools/moderation/admin-check.cjs
const {JSDOM}=require('jsdom'), fs=require('node:fs'), assert=require('node:assert/strict');
const read=f=>fs.readFileSync('backend/admin/'+f,'utf8');
const dom=new JSDOM(read('index.html'),{runScripts:'outside-only'});
const w=dom.window;
const sel=s=>w.document.querySelector(s), tick=()=>new Promise(r=>setImmediate(r));
const posts=[];
const row={id:31,body:'<b id="unsafe">sample</b>',reason:'spam',details:'msg',reported_message:'msg',appeal_reason:'appeal',expires_at:new Date().toISOString()};
w.confirm=()=>true;
w.fetch=async(url,options)=>{
  if(options.method==='POST') posts.push([url,JSON.parse(options.body)]);
  return {ok:true,json:async()=>({reports:[row],appeals:[{...row,id:'case-1'}]})};
};
w.eval(read('admin.js'));
(async()=>{
  sel('[data-tab=moderation]').click();await tick();
  assert.ok(!sel('#tab-moderation').hidden);
  assert.ok(!sel('#unsafe'));
  const set=(s,v)=>{const el=sel(s);el.value=v;el.dispatchEvent(new w.Event('change'));};
  set('.moderation-case select','remove');
  sel('.moderation-case input').value='10';
  set('.moderation-case select','dismiss');
  assert.equal(sel('.moderation-case input').value,'0');
  sel('.moderation-case button').click();await tick();
  assert.deepEqual(posts[0],['/v1/admin/chat/reports/31/review',{action:'dismiss',mute_minutes:0}]);
  set('#moderationQueue','appeals');await tick();
  set('.moderation-case select','revoked');
  sel('.moderation-case textarea').value='short';
  sel('.moderation-case button').click();await tick();
  assert.equal(posts.length,1);
  sel('.moderation-case textarea').value='Review completed';
  sel('.moderation-case button').click();await tick();
  assert.deepEqual(posts[1],['/v1/admin/chat/appeals/review',{restriction_id:'case-1',decision:'revoked',reason:'Review completed'}]);
  sel('#moderationRefresh').click();sel('#clearToken').click();await tick();
  assert.equal(sel('#moderationList').childElementCount,0);
  console.log('PASS moderation UI: text rendering, dismiss, validation, revocation, stale response after logout');
  w.close();
})().catch(e=>{console.error(e);process.exitCode=1;});
