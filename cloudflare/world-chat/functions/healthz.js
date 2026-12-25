import { neon } from "@neondatabase/serverless";

export async function onRequest({ request, env }) {
  if (request.method !== "GET") return new Response("Method not allowed", { status: 405 });
  if (!env.DATABASE_URL) return json({ status: "configuration_required", missing: ["DATABASE_URL"] }, 503);
  try {
    const sql = neon(env.DATABASE_URL);
    await sql`SELECT 1 AS ready`;
    return json({ status: "ok", service: "keeyx-world-chat" }, 200);
  } catch {
    return json({ status: "database_unavailable" }, 503);
  }
}

function json(value, status) {
  return new Response(JSON.stringify(value), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store", "X-Content-Type-Options": "nosniff" }
  });
}
