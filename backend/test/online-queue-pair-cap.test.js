import test from 'node:test';
import assert from 'node:assert/strict';
import fs from 'node:fs';

// Regresi anti-kolusi: antrean acak tidak mempertemukan pasangan akun yang sama lebih dari 3x/24 jam
// (laga liga terjadwal dikecualikan). Pemeriksaan teks karena tes ini tidak memakai database.
const src = fs.readFileSync(new URL('../src/server.js', import.meta.url), 'utf8');
test('antrean online membatasi pasangan akun yang sama', () => {
  const i = src.indexOf('async function onlineQueueJoin');
  const body = src.slice(i, i + 5000);
  assert.match(body, /interval '24 hours'/);
  assert.match(body, /\)\s*<\s*3/);
  assert.match(body, /pm\.status<>'void'/);
});

test('antrean online hanya menerima dan menyimpan roster resmi hasil canonicalization', () => {
  const i = src.indexOf('async function onlineQueueJoin');
  const body = src.slice(i, i + 12000);
  assert.match(body, /buildCanonicalOnlineMatchTeam\(input\.team,source\.rows\[0\]\)/);
  assert.match(body, /buildCanonicalOnlineMatchTeam\(opp\.rows\[0\]\.team,opponentProfile\.rows\[0\]\)/);
  assert.match(body, /official_online_roster_required/);
  assert.doesNotMatch(body, /sanitizeTeam\(input\.team\)/);
});
