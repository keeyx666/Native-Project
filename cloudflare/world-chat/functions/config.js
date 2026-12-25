export async function onRequest({ request, env }) {
  if (request.method !== "GET") return new Response("Method not allowed", { status: 405 });
  return new Response(JSON.stringify({
    googleWebClientId: env.GOOGLE_WEB_CLIENT_ID || null,
    appName: "KeeyX World Chat"
  }), {
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
      "X-Content-Type-Options": "nosniff"
    }
  });
}
