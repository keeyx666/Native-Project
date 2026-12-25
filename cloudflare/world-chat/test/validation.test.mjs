import test from "node:test";
import assert from "node:assert/strict";
import {
  normalizeChatRoom, normalizeChatBody, normalizeChatReport,
  isChatAccountId, clampInt, safeEmail
} from "../functions/lib/validation.js";

test("only Global and Indonesia chat rooms are selectable", () => {
  assert.equal(normalizeChatRoom("global"), "global");
  assert.equal(normalizeChatRoom("indonesia"), "indonesia");
  assert.equal(normalizeChatRoom("division:1"), null);
  assert.equal(normalizeChatRoom("admin"), null);
});

test("message validation trims text and caps it at 500 characters", () => {
  assert.equal(normalizeChatBody("  Halo KeeyX  "), "Halo KeeyX");
  assert.equal(normalizeChatBody(" \n "), null);
  assert.equal(normalizeChatBody("x".repeat(500)), "x".repeat(500));
  assert.equal(normalizeChatBody("x".repeat(501)), null);
  assert.equal(normalizeChatBody("baris 1\r\nbaris 2"), "baris 1\nbaris 2");
  assert.equal(normalizeChatBody("teks\u0001terlarang"), null);
  assert.equal(normalizeChatBody({ body: "Halo" }), null);
});

test("report reasons are restricted to the server allow-list", () => {
  assert.equal(normalizeChatReport("SPAM"), "spam");
  assert.equal(normalizeChatReport("harassment"), "harassment");
  assert.equal(normalizeChatReport("unknown"), null);
});

test("account IDs must be UUIDs before block operations", () => {
  assert.equal(isChatAccountId("123e4567-e89b-12d3-a456-426614174000"), true);
  assert.equal(isChatAccountId("not-a-uuid"), false);
});

test("integer configuration is clamped and invalid input falls back", () => {
  assert.equal(clampInt("500", 50, 1, 100), 100);
  assert.equal(clampInt("-3", 50, 1, 100), 1);
  assert.equal(clampInt("invalid", 50, 1, 100), 50);
  assert.equal(clampInt(null, 50, 1, 100), 50);
});

test("email input is normalized and validated", () => {
  assert.equal(safeEmail("  Test.User@example.com "), "test.user@example.com");
  assert.equal(safeEmail("not-an-email"), null);
  assert.equal(safeEmail("x".repeat(255)), null);
});
