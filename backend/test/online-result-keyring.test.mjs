import test from 'node:test';
import assert from 'node:assert/strict';
import { loadOnlineResultHmacKeyring } from '../src/online-result-keyring.mjs';

const keyA = '11'.repeat(32);
const keyB = '22'.repeat(32);

test('loads a stable active key and retains prior key IDs for historical receipts', () => {
  const keyring = loadOnlineResultHmacKeyring({
    keyringJson: JSON.stringify({
      'online-result-hmac-v1': keyA,
      'online-result-hmac-v2': keyB
    }),
    activeKeyId: 'online-result-hmac-v2'
  });
  assert.equal(keyring.activeKeyId, 'online-result-hmac-v2');
  assert.equal(keyring.activeKey.toString('hex'), keyB);
  assert.equal(keyring.keys.get('online-result-hmac-v1').toString('hex'), keyA);
});

test('rejects malformed JSON, non-object keyrings, invalid IDs and non-32-byte keys', () => {
  assert.throws(() => loadOnlineResultHmacKeyring({ keyringJson: '{', activeKeyId: 'x' }), /JSON object/);
  assert.throws(() => loadOnlineResultHmacKeyring({ keyringJson: '[]', activeKeyId: 'x' }), /JSON object/);
  assert.throws(() => loadOnlineResultHmacKeyring({ keyringJson: JSON.stringify({ '../bad': keyA }), activeKeyId: '../bad' }), /safe key IDs/);
  assert.throws(() => loadOnlineResultHmacKeyring({ keyringJson: JSON.stringify({ good: 'abc' }), activeKeyId: 'good' }), /64-character hex keys/);
});

test('requires the active key ID to exist when a keyring is configured', () => {
  assert.throws(() => loadOnlineResultHmacKeyring({
    keyringJson: JSON.stringify({ 'online-result-hmac-v1': keyA }),
    activeKeyId: 'missing'
  }), /must reference a key/);
});

test('an empty keyring does not invent a random signing key', () => {
  const keyring = loadOnlineResultHmacKeyring({});
  assert.equal(keyring.activeKey, null);
  assert.equal(keyring.keys.size, 0);
});
