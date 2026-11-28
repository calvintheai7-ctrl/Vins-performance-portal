import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const cors = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, apikey, content-type",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
};
const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { ...cors, "Content-Type": "application/json" } });

const hex = (bytes: Uint8Array) => [...bytes].map((b) => b.toString(16).padStart(2, "0")).join("");
async function sha256(value: string) {
  return hex(new Uint8Array(await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value))));
}
Deno.serve(async (req) => {
  if (req.method === "OPTIONS") return new Response("ok", { headers: cors });
  if (req.method !== "POST") return json({ error: "POST required" }, 405);

  const url = Deno.env.get("SUPABASE_URL");
  const serviceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY");
  if (!url || !serviceKey) return json({ error: "Server configuration missing" }, 500);
  const supabase = createClient(url, serviceKey, { auth: { persistSession: false } });

  try {
    const body = await req.json();
    if (body.action === "login") {
      const { role, actorId, pin } = body;
      if (!["admin", "collector", "activator"].includes(role) ||
          typeof actorId !== "string" || typeof pin !== "string" || pin.length < 4 || pin.length > 12) {
        return json({ error: "Invalid login details" }, 400);
      }
      const { data: user, error } = await supabase.from("portal_users")
        .select("id,role,actor_id,display_name,pin_salt,pin_hash,active")
        .eq("role", role).eq("actor_id", actorId).eq("active", true).maybeSingle();
      if (error) throw error;
      if (!user || await sha256(user.pin_salt + ":" + pin) !== user.pin_hash) {
        return json({ error: "Incorrect PIN" }, 401);
      }
      const token = hex(crypto.getRandomValues(new Uint8Array(32)));
      const tokenHash = await sha256(token);
      const { error: sessionError } = await supabase.from("portal_sessions").insert({
        token_hash: tokenHash, user_id: user.id,
        expires_at: new Date(Date.now() + 12 * 60 * 60 * 1000).toISOString(),
      });
      if (sessionError) throw sessionError;
      return json({ token, user: { role: user.role, actorId: user.actor_id, name: user.display_name } });
    }

    const auth = req.headers.get("authorization") || "";
    const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
    if (!token) return json({ error: "Sign-in required" }, 401);
    const tokenHash = await sha256(token);
    const { data: session, error: sessionError } = await supabase.from("portal_sessions")
      .select("user_id,expires_at,portal_users(role,actor_id,active)")
      .eq("token_hash", tokenHash).maybeSingle();
    if (sessionError) throw sessionError;
    if (!session || new Date(session.expires_at).getTime() <= Date.now() ||
        !session.portal_users?.active || session.portal_users.role !== "admin") {
      return json({ error: "Session expired or not authorised" }, 401);
    }

    if (body.action === "load") {
      const { data, error } = await supabase.from("portal_state").select("state").eq("id", 1).maybeSingle();
      if (error) throw error;
      return json({ state: data?.state ?? null });
    }
    if (body.action === "save") {
      if (!body.state || typeof body.state !== "object" || Array.isArray(body.state)) {
        return json({ error: "Invalid portal state" }, 400);
      }
      const { error } = await supabase.from("portal_state").upsert({
        id: 1, state: body.state, updated_at: new Date().toISOString(),
      });
      if (error) throw error;
      return json({ saved: true });
    }
    return json({ error: "Unknown action" }, 400);
  } catch (error) {
    console.error(error);
    return json({ error: "Server error" }, 500);
  }
});
