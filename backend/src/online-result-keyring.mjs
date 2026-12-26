const KEY_ID = /^[a-zA-Z0-9._-]{1,64}$/;
const KEY_HEX = /^[0-9a-fA-F]{64}$/;

export function loadOnlineResultHmacKeyring({ keyringJson, activeKeyId } = {}) {
  const keys = new Map();
  if (keyringJson !== undefined && keyringJson !== null && keyringJson !== '') {
    let configured;
    try {
      configured = JSON.parse(keyringJson);
    } catch {
      throw new Error('ONLINE_RESULT_HMAC_KEYRING must be a JSON object of key IDs to 64-character hex keys');
    }
    if (!configured || typeof configured !== 'object' || Array.isArray(configured)) {
      throw new Error('ONLINE_RESULT_HMAC_KEYRING must be a JSON object');
    }
    for (const [keyId, hex] of Object.entries(configured)) {
      if (!KEY_ID.test(keyId) || typeof hex !== 'string' || !KEY_HEX.test(hex)) {
        throw new Error('ONLINE_RESULT_HMAC_KEYRING entries require safe key IDs and 64-character hex keys');
      }
      keys.set(keyId, Buffer.from(hex, 'hex'));
    }
  }
  const selectedId = String(activeKeyId || '');
  if (keys.size && !keys.has(selectedId)) {
    throw new Error('ONLINE_RESULT_HMAC_ACTIVE_KEY_ID must reference a key in ONLINE_RESULT_HMAC_KEYRING');
  }
  return {
    keys,
    activeKeyId: selectedId,
    activeKey: keys.get(selectedId) || null
  };
}
