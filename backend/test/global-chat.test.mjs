import test from "node:test";
import assert from "node:assert/strict";
import {
  normalizeChatRoom, normalizeChatBody, normalizeChatReport, isChatAccountId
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
