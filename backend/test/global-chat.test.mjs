import test from "node:test";
import assert from "node:assert/strict";
import {
  normalizeChatRoom, normalizeChatBody, normalizeChatReport, isChatAccountId, reviewChatReport
} from "../src/global-chat.mjs";

test("hanya room Global dan Indonesia yang dapat dipilih pada v1", () => {
  assert.equal(normalizeChatRoom("global"), "global");
  assert.equal(normalizeChatRoom("indonesia"), "indonesia");
  assert.equal(normalizeChatRoom("admin"), null);
  assert.equal(normalizeChatRoom("division:1"), null);
});

test("pesan dipangkas, mendukung baris baru, dan dibatasi 500 karakter", () => {
  assert.equal(normalizeChatBody("  Halo KeeyX  "), "Halo KeeyX");
  assert.equal(normalizeChatBody("   "), null);
  assert.equal(normalizeChatBody("x".repeat(500)), "x".repeat(500));
  assert.equal(normalizeChatBody("x".repeat(501)), null);
  assert.equal(normalizeChatBody("halo\nspam"), "halo\nspam");
  assert.equal(normalizeChatBody("halo\u0001spam"), null);
  assert.equal(normalizeChatBody({ body: "halo" }), null);
});

test("alasan laporan memakai daftar yang diizinkan", () => {
  assert.equal(normalizeChatReport("SPAM"), "spam");
  assert.equal(normalizeChatReport("harassment"), "harassment");
  assert.equal(normalizeChatReport("unknown"), null);
});

test("ID akun harus UUID sebelum dipakai untuk blokir", () => {
  assert.equal(isChatAccountId("123e4567-e89b-12d3-a456-426614174000"), true);
  assert.equal(isChatAccountId("not-an-id"), false);
});

function reviewFixture(status, failAudit = false) {
  const calls = [];
  const client = {
    async query(sql, params) {
      calls.push(sql.split(" ")[0]);
      if (sql.startsWith("SELECT")) {
        assert.match(sql, /FOR UPDATE OF r,m/);
        return {rowCount: 1, rows: [{status, message_account_id: "author"}]};
      }
      if (sql.startsWith("INSERT")) assert.deepEqual(params, ["author", 60, 7, "operator"]);
    },
    release() { calls.push("release"); }
  };
  async function audit(admin, event, table, id, details, db) {
    assert.equal(db, client);
    assert.deepEqual([admin, event, table, id], ["operator", "chat.report.reviewed", "global_chat_reports", "7"]);
    assert.equal(details.previous_status, status);
    calls.push("audit");
    if (failAudit) throw new Error("audit unavailable");
  }
  const pool = {connect: async () => client};
  return { calls, run: input => reviewChatReport(pool, audit, "operator", 7, input) };
}

test("dismiss tidak boleh menghukum dan durasi harus valid", async () => {
  const {calls, run} = reviewFixture("open");
  for (const input of [{action:"dismiss", mute_minutes:1}, ...[true, [1], 10081, -1, 2.5].map(mute_minutes => ({mute_minutes}))]) {
    assert.equal((await run(input)).code, 400);
  }
  assert.deepEqual(calls, []);
  assert.equal((await run({action:"dismiss"})).payload.status, "dismissed");
  assert.deepEqual(calls, ["BEGIN","SELECT","UPDATE","audit","COMMIT","release"]);
});

test("laporan final tidak dapat memperpanjang mute", async () => {
  for (const status of ["resolved", "dismissed"]) {
    const {calls, run} = reviewFixture(status);
    assert.equal((await run({action:"remove", mute_minutes:60})).code, 409);
    assert.deepEqual(calls, ["BEGIN","SELECT","ROLLBACK","release"]);
  }
});

test("mute dan penghapusan atomik dengan audit admin", async () => {
  for (const fail of [false, true]) {
    const {calls, run} = reviewFixture("reviewing", fail);
    const review = run({action:"remove", mute_minutes:"60"});
    if (fail) await assert.rejects(review, /audit unavailable/);
    else assert.equal((await review).payload.status, "resolved");
    assert.deepEqual(calls, ["BEGIN","SELECT","UPDATE","UPDATE","INSERT","audit",fail ? "ROLLBACK" : "COMMIT","release"]);
  }
});
