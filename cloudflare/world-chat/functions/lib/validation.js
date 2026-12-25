export const CHAT_ROOMS = Object.freeze(["global", "indonesia"]);
export const CHAT_REPORT_REASONS = Object.freeze(["spam", "harassment", "hate", "inappropriate", "other"]);

export function normalizeChatRoom(value) {
  return CHAT_ROOMS.includes(value) ? value : null;
}

export function normalizeChatBody(value) {
  if (typeof value !== "string") return null;
  const body = value.replace(/\r\n?/g, "\n").trim();
  if (!body || body.length > 500 || /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/u.test(body)) return null;
  return body;
}

export function normalizeChatReport(value) {
  if (typeof value !== "string") return null;
  const reason = value.trim().toLowerCase();
  return CHAT_REPORT_REASONS.includes(reason) ? reason : null;
}

export function isChatAccountId(value) {
  return typeof value === "string"
    && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
}

export function clampInt(value, fallback, min, max) {
  if (value === null || value === undefined || value === "") return fallback;
  const parsed = Number(value);
  if (!Number.isSafeInteger(parsed)) return fallback;
  return Math.max(min, Math.min(max, parsed));
}

export function safeEmail(value) {
  if (typeof value !== "string") return null;
  const email = value.trim().toLowerCase();
  if (email.length > 254 || !/^[A-Z0-9.!#$%&'*+/=?^_`{|}~-]+@[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?(?:\.[A-Z0-9](?:[A-Z0-9-]{0,61}[A-Z0-9])?)+$/i.test(email)) return null;
  return email;
}
