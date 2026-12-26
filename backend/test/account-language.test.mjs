import test from 'node:test';
import assert from 'node:assert/strict';
import { syncLanguage } from '../src/account-language.mjs';

test('rejects invalid languages and malformed write flags before storage', async () => {
  for (const value of [null, {}, {language:'fr', replace:true}, {language:'id', replace:'false'}])
    assert.equal(await syncLanguage(null, 'session', value), null);
});

test('binds session owner and distinguishes login from explicit edits', async () => {
  for (const replace of [false, true]) {
    for (const language of ['system', 'id', 'en']) {
      const db = {query(sql, args) {
        assert.deepEqual(args, ['session', language, replace]);
        assert.match(sql, /WHERE id = \$1/);
        return {rows:[{app_language:replace ? language : 'en'}]};
      }};
      assert.equal(await syncLanguage(db, 'session', {account_id:'other', language, replace}),
        replace ? language : 'en');
    }
  }
});
