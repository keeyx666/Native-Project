import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";

const html = await readFile(new URL("../public/index.html", import.meta.url), "utf8");

test("World Chat exposes the complete current MVP screen structure", () => {
  for (const id of [
    "serviceStatus", "loginCard", "googleButton", "chatPanel",
    "roomTitle", "signedInAs", "logoutButton", "feed",
    "composer", "messageInput", "sendButton", "toast"
  ]) {
    assert.match(html, new RegExp(`id=["']${id}["']`), `Missing #${id}`);
  }
});

test("Global and Indonesia are the only visible room tabs", () => {
  assert.match(html, /data-room="global"/);
  assert.match(html, /data-room="indonesia"/);
  assert.equal((html.match(/class="tab"/g) || []).length, 2);
});

test("mobile layout and keyboard accessibility affordances exist", () => {
  assert.match(html, /@media\s*\(max-width:\s*520px\)/);
  assert.match(html, /@media\s*\(max-width:\s*380px\)/);
  assert.match(html, /class="skip-link"/);
  assert.match(html, /role="status" aria-live="polite"/);
  assert.match(html, /:focus-visible/);
});

test("session refresh and retry UI are wired", () => {
  assert.match(html, /scheduleSessionRefresh/);
  assert.match(html, /\/v1\/auth\/refresh/);
  assert.match(html, /className = "retry"/);
  assert.match(html, /loadMessages\(true\)/);
});

test("report, block, and send controls are wired", () => {
  assert.match(html, /\/v1\/chat\/reports/);
  assert.match(html, /\/v1\/chat\/blocks/);
  assert.match(html, /\/v1\/chat\/messages/);
  assert.match(html, /Blokir pemain/);
  assert.match(html, /Laporkan/);
});
