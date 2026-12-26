(()=>{'use strict';let accessToken='';let otpChallengeId='';let plans=[];let totpCode='';let backupAlertRows=[];const $=id=>document.getElementById(id);const money=n=>'Rp '+Number(n||0).toLocaleString('id-ID');const esc=s=>String(s??'').replace(/[&<>"']/g,c=>({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));const message=(s,bad=false)=>{$('status').textContent=s;$('status').className='message'+(bad?' error':'')};async function api(path,options={}){const r=await fetch(path,{...options,headers:{Authorization:`Bearer ${accessToken}`,'Content-Type':'application/json','X-KeeyX-Admin-TOTP':totpCode,...(options.headers||{})},cache:'no-store'});let data={};try{data=await r.json()}catch{}if(!r.ok)throw Error(data.error||`HTTP ${r.status}`);return data}async function authPost(path,payload){const r=await fetch(path,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(payload),cache:'no-store'});let data={};try{data=await r.json()}catch{}if(!r.ok)throw Error(data.error||`HTTP ${r.status}`);return data}function table(rows,cols){if(!rows?.length)return '<p class="muted">Belum ada data.</p>';return `<table><thead><tr>${cols.map(c=>`<th>${c[0]}</th>`).join('')}</tr></thead><tbody>${rows.map(row=>`<tr>${cols.map(c=>`<td>${c[1](row)}</td>`).join('')}</tr>`).join('')}</tbody></table>`}async function overview(){const d=await api('/v1/admin/overview');const o=d.overview;$('stats').innerHTML=[['Total akun',o.accounts],['VIP aktif',o.active_vip],['Transaksi pending',o.pending_orders],['Transaksi berhasil',o.paid_orders],['Pembayaran tercatat',money(o.paid_idr)],['Top-up manual menunggu',o.pending_topups]].map(x=>`<div class="stat"><small>${x[0]}</small><strong>${esc(x[1])}</strong></div>`).join('')}async function orders(){const d=await api('/v1/admin/orders'+($('orderStatus').value?'?status='+encodeURIComponent($('orderStatus').value):''));$('orders').innerHTML=table(d.orders,[['Email',x=>esc(x.email)],['Paket',x=>esc(x.plan_id)],['Nominal',x=>money(x.amount)],['Status',x=>`<span class="pill ${esc(x.status)}">${esc(x.status)}</span>`],['Provider',x=>esc(x.provider)],['Dibuat',x=>esc(new Date(x.created_at).toLocaleString('id-ID'))]])}async function walletTopups(){
 const status=$('walletTopupStatus').value;
 const d=await api('/v1/admin/wallet/topups'+(status?'?status='+encodeURIComponent(status):''));
 $('walletTopups').innerHTML=table(d.topups,[
 ['Akun',x=>esc(x.email)],['Nominal',x=>money(x.amount)],['Nama pengirim',x=>esc(x.manual_payer_name)],
 ['Referensi bank',x=>esc(x.manual_payment_reference)],['Diajukan',x=>esc(new Date(x.created_at).toLocaleString('id-ID'))],
 ['Status',x=>'<span class="pill '+esc(x.status)+'">'+esc(x.status)+'</span>'],
 ['Catatan',x=>esc(x.review_note||x.manual_note||'—')],
 ['Tindakan',x=>x.status==='pending'?'<button type="button" data-wallet-approve="'+esc(x.id)+'">Setujui</button> <button type="button" class="secondary" data-wallet-reject="'+esc(x.id)+'">Tolak</button>':'—']
 ]);
 document.querySelectorAll('[data-wallet-approve]').forEach(button=>button.addEventListener('click',async()=>{
  const row=d.topups.find(x=>x.id===button.dataset.walletApprove);
  if(!row||!confirm('Setujui top-up '+money(row.amount)+' untuk '+row.email+'? Pastikan dana benar-benar masuk ke rekening.'))return;
  try{await api('/v1/admin/wallet/topups/'+encodeURIComponent(row.id)+'/approve',{method:'POST',body:JSON.stringify({note:''})});message('Top-up disetujui dan saldo dikreditkan.');await walletTopups();await overview()}catch(e){message(e.message,true)}
 }));
 document.querySelectorAll('[data-wallet-reject]').forEach(button=>button.addEventListener('click',async()=>{
  const row=d.topups.find(x=>x.id===button.dataset.walletReject);if(!row)return;
  const note=prompt('Alasan penolakan (wajib, minimal 3 karakter):');if(note===null||note.trim().length<3)return;
  if(!confirm('Tolak permintaan top-up '+row.id+'?'))return;
  try{await api('/v1/admin/wallet/topups/'+encodeURIComponent(row.id)+'/reject',{method:'POST',body:JSON.stringify({note:note.trim()})});message('Permintaan top-up ditolak.');await walletTopups();await overview()}catch(e){message(e.message,true)}
 }));
}
async function searchAccounts(){const q=$('emailQuery').value.trim();if(q.length<3)throw Error('Masukkan minimal 3 karakter email.');const d=await api('/v1/admin/accounts?email='+encodeURIComponent(q));$('accounts').innerHTML=table(d.accounts,[['Email',x=>esc(x.email)],['VIP',x=>x.vip_active?'<span class="active-vip">Aktif</span>':'Tidak aktif'],['Kedaluwarsa',x=>x.vip_expires_at?esc(new Date(Number(x.vip_expires_at)*1000).toLocaleString('id-ID')):'—'],['Dibuat',x=>esc(new Date(x.created_at).toLocaleDateString('id-ID'))]])}async function catalog(){const d=await api('/v1/admin/catalog');plans=d.plans;$('plans').innerHTML=plans.map(p=>`<div class="plan"><label>${esc(p.plan_id)} · ${p.days} hari<input type="number" min="1000" max="${p.plan_id==='vip-365d'?1200000:100000000}" step="1000" data-plan="${esc(p.plan_id)}" value="${Number(p.amount)}" required></label></div>`).join('');$('promoPlan').innerHTML=plans.map(p=>`<option value="${esc(p.plan_id)}">${esc(p.plan_id)} · ${p.days} hari</option>`).join('')}async function promotions(){const d=await api('/v1/admin/promotions');$('promotions').innerHTML=table(d.promotions,[['Paket',x=>esc(x.plan_id)],['Diskon',x=>`${esc(x.discount_percent)}%`],['Status',x=>x.enabled?'Aktif':'Nonaktif'],['Mulai',x=>esc(new Date(x.starts_at).toLocaleString('id-ID'))],['Berakhir',x=>esc(new Date(x.ends_at).toLocaleString('id-ID'))]])}async function approvals(){const d=await api('/v1/admin/approvals');$('approvals').innerHTML=table(d.approvals,[['Aksi',x=>esc(x.action)],['Target',x=>esc(x.target_account_id)],['Alasan',x=>esc(x.reason)],['Status',x=>esc(x.status)],['Pengaju',x=>esc(x.requested_by)],['Tindakan',x=>x.status==='pending'?`<button type="button" data-approve="${esc(x.id)}">Setujui</button>`:'—']]);document.querySelectorAll('[data-approve]').forEach(b=>b.addEventListener('click',async()=>{if(!confirm('Setujui perubahan VIP ini? Pastikan permintaan dan alasannya sudah diperiksa.'))return;try{await api(`/v1/admin/approvals/${b.dataset.approve}/approve`,{method:'POST',body:'{}'});message('Persetujuan dicatat.');await approvals()}catch(e){message(e.message,true)}}))}async function audit(){const d=await api('/v1/admin/audit?limit=50');$('audit').innerHTML=table(d.entries,[['Waktu',x=>esc(new Date(x.created_at).toLocaleString('id-ID'))],['Admin',x=>esc(x.admin_email)],['Aksi',x=>esc(x.action)],['Target',x=>esc(`${x.target_type} ${x.target_id||''}`)],['Detail',x=>esc(JSON.stringify(x.details))]])}async function securityAlerts(){const d=await api('/v1/admin/security/alerts');$('alertConfig').innerHTML=table(d.config,[['Level',x=>esc(x.severity)],['Ambang',x=>esc(x.threshold)],['Jendela',x=>`${esc(x.window_minutes)} menit`],['Status',x=>x.enabled?'Aktif':'Nonaktif']]);for(const x of d.config){if(x.severity==='warning'){$('warningThreshold').value=x.threshold;$('warningWindow').value=x.window_minutes;$('warningEnabled').checked=x.enabled}else{$('criticalThreshold').value=x.threshold;$('criticalWindow').value=x.window_minutes;$('criticalEnabled').checked=x.enabled}}const inc=await api('/v1/admin/security/incidents');$('incidents').innerHTML=table(inc.incidents,[['Waktu',x=>esc(new Date(x.last_event_at).toLocaleString('id-ID'))],['Level',x=>esc(x.severity)],['Insiden',x=>esc(x.title)],['Jumlah',x=>esc(x.event_count)],['Status',x=>esc(x.status)],['Tindak lanjut',x=>x.status==='open'?`<button type="button" data-incident-ack="${x.id}">Akui</button>`:x.status==='acknowledged'?`<button type="button" data-incident-resolve="${x.id}">Selesaikan</button>`:'—']]);document.querySelectorAll('[data-incident-ack],[data-incident-resolve]').forEach(b=>b.addEventListener('click',async()=>{const id=b.dataset.incidentAck||b.dataset.incidentResolve;const action=b.dataset.incidentAck?'acknowledge':'resolve';try{await api(`/v1/admin/security/incidents/${id}/${action}`,{method:'POST',body:'{}'});message('Status insiden diperbarui.');await securityAlerts()}catch(e){message(e.message,true)}}))}async function securityEvents(){const d=await api('/v1/admin/security/events?limit=75');$('securitySummary').innerHTML=(d.summary||[]).map(x=>`<div class="stat"><small>${esc(x.severity)}</small><strong>${esc(x.count)}</strong></div>`).join('')||'<p class="muted">Tidak ada peringatan 24 jam terakhir.</p>';$('securityEvents').innerHTML=table(d.events,[['Waktu',x=>esc(new Date(x.created_at).toLocaleString('id-ID'))],['Level',x=>esc(x.severity)],['Peristiwa',x=>esc(x.event)],['Akun',x=>esc(x.account_email||'Tidak diketahui')],['Detail',x=>esc(JSON.stringify(x.details))]])}function renderBackupAlertRows(rows){const filter=$('backupAlertFilter')?.value||'all';const visible=filter==='all'?rows:rows.filter(x=>x.status===filter);$('backupAlertEvents').innerHTML=table(visible,[['Waktu',x=>esc(new Date(x.at).toLocaleString('id-ID'))],['Proses',x=>esc(x.type)],['Status',x=>`<span class="pill ${esc(x.status)}">${esc(x.status)}</span>`],['Percobaan',x=>esc(x.attempts)],['Terkirim',x=>x.sent_at?esc(new Date(x.sent_at).toLocaleString('id-ID')):'—'],['Referensi',x=>esc(x.reference||'—')],['Pesan',x=>esc(x.message||'—')],['Error terakhir',x=>esc(x.last_error||'—')]])}async function backupStorage(){const [d,ops,alerts]=await Promise.all([api('/v1/admin/backup/storage'),api('/v1/admin/backup/status'),api('/v1/admin/backup/alerts')]);const r=d.report,m=r.metrics;const fmtBytes=n=>{if(n===null||n===undefined)return 'Belum dikonfigurasi';const units=['B','KiB','MiB','GiB','TiB'];let v=Number(n),i=0;while(v>=1024&&i<units.length-1){v/=1024;i++}return `${v.toFixed(2)} ${units[i]}`};const cards=[['Backup lokal',r.local.backup_count],['Ukuran lokal',fmtBytes(r.local.bytes)],['Total terpantau',fmtBytes(m.tracked_bytes)],['Kapasitas',m.capacity_bytes===null?'Belum dikonfigurasi':fmtBytes(m.capacity_bytes)],['Pemakaian',m.utilization_percent===null?'—':`${m.utilization_percent}%`],['Proyeksi',m.projected_utilization_percent===null?'—':`${m.projected_utilization_percent}%`],['Estimasi biaya/bulan',m.estimated_monthly_cost===null?'Belum dikonfigurasi':`${esc(m.cost_currency)} ${Number(m.estimated_monthly_cost).toLocaleString('id-ID')}`],['Status kapasitas',m.capacity_status]];$('backupStats').innerHTML=cards.map(x=>`<div class="stat"><small>${esc(x[0])}</small><strong>${esc(x[1])}</strong></div>`).join('');$('backupDetails').innerHTML=table([{name:'Backup tertua',value:r.local.oldest_backup_at?new Date(r.local.oldest_backup_at).toLocaleString('id-ID'):'—'},{name:'Backup terbaru',value:r.local.newest_backup_at?new Date(r.local.newest_backup_at).toLocaleString('id-ID'):'—'},{name:'Offsite',value:r.offsite.status==='unknown'?'Belum ada metrik':fmtBytes(r.offsite.bytes)},{name:'Forecast',value:`${m.forecast_days} hari`},{name:'Sumber',value:r.source}], [['Komponen',x=>esc(x.name)],['Nilai',x=>esc(x.value)]]);const latest=ops.status.latest||{};const types=[['scheduler','Backup'],['verification','Verifikasi'],['recovery','Recovery'],['recovery_scheduler','Recovery Scheduler']];$('backupOpsStats').innerHTML=types.map(([k,label])=>{const x=latest[k];return `<div class="stat"><small>${label}</small><strong>${x?esc(x.status):'Belum ada data'}</strong><small>${x?esc(new Date(x.at).toLocaleString('id-ID')):'—'}</small></div>`}).join('');$('backupOpsEvents').innerHTML=table(ops.status.recent_events,[['Waktu',x=>esc(new Date(x.at).toLocaleString('id-ID'))],['Proses',x=>esc(x.type)],['Status',x=>esc(x.status)],['Durasi',x=>x.duration_ms===null?'—':`${esc(x.duration_ms)} ms`],['Pesan',x=>esc(x.message||'—')]]);const a=alerts.alerts;backupAlertRows=a;$('backupAlertStats').innerHTML=[['Menunggu',a.summary.pending],['Terkirim',a.summary.sent],['Retry habis',a.summary.exhausted]].map(x=>`<div class="stat"><small>${esc(x[0])}</small><strong>${esc(x[1])}</strong></div>`).join('');$('backupAlertMeta').textContent=`Diperbarui: ${new Date(alerts.generated_at).toLocaleString('id-ID')} · Menampilkan maksimal 100 peringatan terbaru.`;renderBackupAlertRows(backupAlertRows);$('backupNotes').textContent=(r.notes||[]).join(' ')}async function staff(){const d=await api('/v1/admin/staff');$('staff').innerHTML=table(d.staff,[['Email',x=>esc(x.email)],['Peran',x=>esc(x.role)],['Status',x=>x.active?'Aktif':'Nonaktif'],['Diperbarui',x=>x.updated_at?esc(new Date(x.updated_at).toLocaleString('id-ID')):'Konfigurasi server']])}async function refreshAll(){message('Memuat data…');try{await Promise.all([overview(),orders(),walletTopups(),catalog(),promotions(),approvals(),audit(),staff(),securityEvents(),securityAlerts(),backupStorage()]);message('Data berhasil diperbarui.')}catch(e){message(e.message,true);if(/admin_forbidden|session|unauthorized/i.test(e.message))disconnect()}}function disconnect(){clearModeration();accessToken='';otpChallengeId='';totpCode='';$('totp').value='';$('emailOtp').value='';$('otpMsg').textContent='';$('app').hidden=true;$('authPanel').hidden=false;$('token').value='';$('authMsg').textContent='Sesi dashboard ditutup.'}function tab(name){
  if (name==='moderation') loadModeration();
  else clearModeration();
  document.querySelectorAll('.tabs button').forEach(b=>b.classList.toggle('active',b.dataset.tab===name));document.querySelectorAll('.tab').forEach(s=>s.hidden=s.id!=='tab-'+name)}$('requestEmailOtp').addEventListener('click',async()=>{const email=$('adminEmail').value.trim();if(!email){$('otpMsg').textContent='Masukkan email akun admin terlebih dahulu.';return}try{const d=await authPost('/v1/auth/email/otp/request',{email});otpChallengeId=d.challenge_id;$('otpMsg').textContent='OTP dikirim ke email yang dimasukkan. Berlaku sesuai masa aktif kode.';}catch(e){$('otpMsg').textContent='Gagal meminta OTP: '+e.message;}});$('verifyEmailOtp').addEventListener('click',async()=>{const code=$('emailOtp').value.trim();if(!otpChallengeId){$('otpMsg').textContent='Minta kode OTP terlebih dahulu.';return}if(!/^\d{6}$/.test(code)){$('otpMsg').textContent='Masukkan kode OTP 6 digit.';return}try{const d=await authPost('/v1/auth/email/otp/verify',{challenge_id:otpChallengeId,code});if(!d.access_token)throw Error('session_token_missing');accessToken=d.access_token;otpChallengeId='';$('token').value='';$('otpMsg').textContent='Email terverifikasi. Sesi siap di memori halaman. Siapkan MFA atau masukkan kode authenticator, lalu hubungkan dashboard.';}catch(e){$('otpMsg').textContent='Verifikasi OTP gagal: '+e.message;}});$('connect').addEventListener('click',async()=>{accessToken=$('token').value.trim()||accessToken;totpCode=$('totp').value.trim();if(!accessToken){$('authMsg').textContent='Token wajib diisi.';return}try{await api('/v1/admin/overview');$('authPanel').hidden=true;$('app').hidden=false;$('authMsg').textContent='';await refreshAll()}catch(e){$('authMsg').textContent='Akses ditolak: '+e.message;accessToken=''}});$('mfaSetup').addEventListener('click',async()=>{accessToken=$('token').value.trim()||accessToken;try{const d=await api('/v1/admin/mfa/setup',{method:'POST',body:'{}'});$('mfaSecret').textContent='Simpan secret ini di aplikasi authenticator: '+d.secret+' — lalu masukkan kode 6 digit dan pilih Aktifkan MFA.';}catch(e){$('mfaSecret').textContent='MFA: '+e.message;}});$('mfaConfirm').addEventListener('click',async()=>{accessToken=$('token').value.trim()||accessToken;totpCode=$('totp').value.trim();try{await api('/v1/admin/mfa/confirm',{method:'POST',body:JSON.stringify({code:totpCode})});$('mfaSecret').textContent='MFA aktif. Gunakan kode authenticator saat masuk dashboard.';}catch(e){$('mfaSecret').textContent='MFA: '+e.message;}});$('clearToken').addEventListener('click',disconnect);$('refresh').addEventListener('click',refreshAll);$('backupAlertFilter').addEventListener('change',()=>renderBackupAlertRows(backupAlertRows));$('backupAlertRefresh').addEventListener('click',async()=>{try{const d=await api('/v1/admin/backup/alerts');backupAlertRows=d.alerts.alerts;const a=d.alerts;$('backupAlertStats').innerHTML=[['Menunggu',a.summary.pending],['Terkirim',a.summary.sent],['Retry habis',a.summary.exhausted]].map(x=>`<div class="stat"><small>${esc(x[0])}</small><strong>${esc(x[1])}</strong></div>`).join('');$('backupAlertMeta').textContent=`Diperbarui: ${new Date(a.generated_at).toLocaleString('id-ID')} · Menampilkan maksimal 100 peringatan terbaru.`;renderBackupAlertRows(backupAlertRows);message('Peringatan backup diperbarui.')}catch(e){message(e.message,true)}});document.querySelectorAll('[data-tab]').forEach(b=>b.addEventListener('click',()=>tab(b.dataset.tab)));$('orderStatus').addEventListener('change',()=>orders().catch(e=>message(e.message,true)));$('walletTopupStatus').addEventListener('change',()=>walletTopups().catch(e=>message(e.message,true)));$('walletTopupRefresh').addEventListener('click',()=>walletTopups().catch(e=>message(e.message,true)));$('accountSearch').addEventListener('submit',e=>{e.preventDefault();searchAccounts().catch(e=>message(e.message,true))});$('catalogForm').addEventListener('submit',async e=>{e.preventDefault();try{const next=[...document.querySelectorAll('[data-plan]')].map(i=>({id:i.dataset.plan,days:plans.find(p=>p.plan_id===i.dataset.plan).days,amount:Number(i.value)}));await api('/v1/admin/catalog',{method:'PUT',body:JSON.stringify({plans:next})});message('Harga paket berhasil disimpan.');await catalog()}catch(err){message(err.message,true)}});$('alertForm').addEventListener('submit',async e=>{e.preventDefault();try{await api('/v1/admin/security/alerts/config',{method:'PUT',body:JSON.stringify({rules:[{severity:'warning',threshold:Number($('warningThreshold').value),window_minutes:Number($('warningWindow').value),enabled:$('warningEnabled').checked},{severity:'critical',threshold:Number($('criticalThreshold').value),window_minutes:Number($('criticalWindow').value),enabled:$('criticalEnabled').checked}]})});message('Ambang peringatan diperbarui.');await securityAlerts()}catch(err){message(err.message,true)}});$('staffForm').addEventListener('submit',async e=>{e.preventDefault();try{await api('/v1/admin/staff',{method:'PUT',body:JSON.stringify({email:$('staffEmail').value.trim(),role:$('staffRole').value,action:$('staffAction').value})});message('Akses staf diperbarui.');await staff()}catch(err){message(err.message,true)}});$('promoForm').addEventListener('submit',async e=>{e.preventDefault();try{await api('/v1/admin/promotions',{method:'POST',body:JSON.stringify({plan_id:$('promoPlan').value,discount_percent:Number($('discount').value),enabled:$('promoEnabled').checked,starts_at:new Date($('promoStart').value).toISOString(),ends_at:new Date($('promoEnd').value).toISOString()})});message('Promosi berhasil disimpan.');await promotions()}catch(err){message(err.message,true)}});
let moderationVersion = 0;

function clearModeration() {
  moderationVersion++;
  $('moderationList').replaceChildren();
  $('moderationStatus').textContent = '';
}

async function loadModeration() {
  clearModeration();
  const version = moderationVersion;
  const appeals = $('moderationQueue').value === 'appeals';
  $('moderationStatus').textContent = 'Memuat antrean…';
  try {
    const data = await api(appeals ? '/v1/admin/chat/appeals' : '/v1/admin/chat/reports?status=open');
    if (version !== moderationVersion) return;
    const rows = appeals ? data.appeals : data.reports;
    $('moderationStatus').textContent = rows.length
      ? 'Ditampilkan: ' + rows.length + '. Tinjau bukti sebelum mengambil keputusan.'
      : 'Tidak ada pengajuan yang dapat Anda tinjau.';
    for (const row of rows) {
      const form = document.createElement('form');
      form.className = 'moderation-case';
      const field = (tag, text) => {
        const node = document.createElement(tag);
        node.textContent = text;
        form.append(node);
        return node;
      };
      field('h3', (appeals ? 'Banding ' : 'Laporan ') + row.id);
      field('p', 'Kategori: ' + row.reason);
      field('p', 'Pesan: ' + ((appeals ? row.reported_message : row.body) || 'Tidak tersedia'));
      field('p', (appeals ? 'Alasan banding: ' : 'Detail: ') + ((appeals ? row.appeal_reason : row.details) || '—'));
      if (appeals) field('p', 'Batas waktu pembatasan: ' + new Date(row.expires_at).toLocaleString('id-ID'));
      const choice = field('select', '');
      choice.setAttribute('aria-label', 'Keputusan');
      choice.required = true;
      choice.add(new Option('Pilih keputusan', ''));
      const actions = appeals
        ? [['revoked','Cabut pembatasan'],['upheld','Pertahankan pembatasan']]
        : [['dismiss','Tolak laporan'],['resolve','Selesaikan laporan'],['remove','Hapus pesan']];
      for (const [value, label] of actions) choice.add(new Option(label, value));
      const detail = field('label', appeals ? 'Alasan untuk pemain (10–500 karakter)' : 'Pembatasan chat dalam menit (0 jika tanpa pembatasan)');
      const input = document.createElement(appeals ? 'textarea' : 'input');
      detail.append(input);
      input.required = true;
      if (appeals) {
        input.rows = 3;
      } else {
        input.type = 'number';
        input.min = '0';
        input.max = '10080';
        input.value = '0';
        input.disabled = true;
        choice.onchange = () => {
          input.disabled = !choice.value || choice.value === 'dismiss';
          if (input.disabled) input.value = '0';
        };
      }
      const submit = field('button', 'Simpan keputusan');
      submit.type = 'submit';
      const feedback = field('p', '');
      feedback.setAttribute('role','status');
      form.onsubmit = async event => {
        event.preventDefault();
        if (submit.disabled || version !== moderationVersion || !choice.value) return;
        const reason = input.value.trim();
        if (appeals && (Array.from(reason).length < 10 || Array.from(reason).length > 500)) {
          feedback.textContent = 'Tuliskan alasan sepanjang 10–500 karakter.';
          return;
        }
        const payload = appeals
          ? {restriction_id:row.id, decision:choice.value, reason}
          : {action:choice.value, mute_minutes:Number(input.value)};
        if (!confirm('Simpan keputusan untuk ' + row.id + '?')) return;
        submit.disabled = true;
        try {
          await api(appeals ? '/v1/admin/chat/appeals/review'
              : '/v1/admin/chat/reports/' + encodeURIComponent(row.id) + '/review',
            {method:'POST',body:JSON.stringify(payload)});
          if (version !== moderationVersion) return;
          form.remove();
          $('moderationStatus').textContent = 'Keputusan disimpan. Sisa di layar: ' + $('moderationList').childElementCount;
        } catch (error) {
          feedback.textContent = 'Keputusan belum tersimpan. Muat ulang antrean. ' + error.message;
          submit.disabled = false;
        }
      };
      $('moderationList').append(form);
    }
  } catch (error) {
    if (version === moderationVersion) $('moderationStatus').textContent = 'Gagal memuat antrean. ' + error.message;
  }
}
$('moderationQueue').addEventListener('change', loadModeration);
$('moderationRefresh').addEventListener('click', loadModeration);
})();
