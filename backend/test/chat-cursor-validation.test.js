import test from 'node:test';
import assert from 'node:assert/strict';
import { readFile } from 'node:fs/promises';

const server = await readFile(new URL('../src/server.js', import.meta.url), 'utf8');

test('chat after_id cursor validates decimal digits with a single-escaped digit class', () => {
  assert.ok(server.includes("if(!/^\\d{1,15}$/.test(afterRaw))"));
  assert.ok(!server.includes("if(!/^\\\\d{1,15}$/.test(afterRaw))"));
  const cursorPattern = /^\d{1,15}$/;
  assert.equal(cursorPattern.test('0'), true);
  assert.equal(cursorPattern.test('123456789'), true);
  assert.equal(cursorPattern.test('abc'), false);
  assert.equal(cursorPattern.test('\\\\0'), false);
});
