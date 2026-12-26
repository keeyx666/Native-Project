export const GLOBAL_CHAT_ROOMS = Object.freeze(["global", "indonesia"]);

export function normalizeChatRoom(value) {
  return GLOBAL_CHAT_ROOMS.includes(value) ? value : null;
}

export function normalizeChatBody(value) {
  if (typeof value !== "string") return null;
  const body = value.replace(/\r\n?/g, "\n").trim();
  if (!body || body.length > 500 || /[\u0000-\u0008\u000b\u000c\u000e-\u001f\u007f]/u.test(body)) return null;
  return body;
}

export function normalizeChatReport(value) {
  const allowed = new Set(["spam", "harassment", "hate", "inappropriate", "other"]);
  if (typeof value !== "string") return null;
  const reason = value.trim().toLowerCase();
  return allowed.has(reason) ? reason : null;
}

export function isChatAccountId(value) {
  return typeof value === "string"
    && /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i.test(value);
}
