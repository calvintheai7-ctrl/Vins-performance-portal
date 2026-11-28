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
function publicState(input: any) {
  const state = structuredClone(input);
  for (const s of state.staff || []) delete s.pin;
  for (const a of state.activators || []) delete a.pin;
  return state;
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
          typeof actorId !== "string" || typeof pin !== "string" || pin.length < 4 || pin.length > 12)
        return json({ error: "Invalid login details" }, 400);
      const { data: user, error } = await supabase.from("portal_users")
        .select("id,role,actor_id,display_name,pin_salt,pin_hash,active")
        .eq("role", role).eq("actor_id", actorId).eq("active", true).maybeSingle();
      if (error) throw error;
      if (!user || await sha256(user.pin_salt + ":" + pin) !== user.pin_hash)
        return json({ error: "Incorrect PIN" }, 401);
      const token = hex(crypto.getRandomValues(new Uint8Array(32)));
      const { error: se } = await supabase.from("portal_sessions").insert({
        token_hash: await sha256(token), user_id: user.id,
        expires_at: new Date(Date.now() + 12 * 60 * 60 * 1000).toISOString(),
      });
      if (se) throw se;
      const { data: portalData, error: portalError } = await supabase.from("portal_state")
        .select("state").eq("id", 1).maybeSingle();
      if (portalError) throw portalError;
      return json({ token, user: { role: user.role, actorId: user.actor_id, name: user.display_name }, state: portalData?.state ?? null });
    }
    const auth = req.headers.get("authorization") || "";
    const token = auth.startsWith("Bearer ") ? auth.slice(7) : "";
    if (!token) return json({ error: "Sign-in required" }, 401);
    const { data: session, error: se } = await supabase.from("portal_sessions")
      .select("user_id,expires_at,portal_users(role,actor_id,active)")
      .eq("token_hash", await sha256(token)).maybeSingle();
    if (se) throw se;
    const user: any = session?.portal_users;
    if (!session || new Date(session.expires_at).getTime() <= Date.now() || !user?.active)
      return json({ error: "Session expired" }, 401);

    if (body.action === "delete_account") {
      if (user.role !== "admin") return json({ error: "Administrator access required" }, 403);
      const { role: accountRole, actorId } = body;
      if (!["collector", "activator"].includes(accountRole) ||
          typeof actorId !== "string" || !actorId)
        return json({ error: "Invalid account details" }, 400);
      const { data, error } = await supabase.from("portal_state")
        .select("state").eq("id", 1).maybeSingle();
      if (error) throw error;
      if (!data?.state) return json({ error: "Portal state not found" }, 404);
      const state: any = data.state;
      const collection = accountRole === "collector" ? "staff" : "activators";
      const before = (state[collection] || []).length;
      state[collection] = (state[collection] || []).filter((account: any) => String(account.id) !== actorId);
      if (state[collection].length === before) return json({ error: "Account not found" }, 404);
      const { error: saveError } = await supabase.from("portal_state")
        .upsert({ id: 1, state, updated_at: new Date().toISOString() });
      if (saveError) throw saveError;
      const { error: deleteError } = await supabase.from("portal_users")
        .delete().eq("role", accountRole).eq("actor_id", actorId);
      if (deleteError) throw deleteError;
      return json({ deleted: true });
    }
    if (body.action === "load") {
      const { data, error } = await supabase.from("portal_state").select("state").eq("id", 1).maybeSingle();
      if (error) throw error;
      return json({ state: data?.state ?? null });
    }
    if (body.action === "bootstrap" || body.action === "save") {
      if (user.role !== "admin") return json({ error: "Administrator access required" }, 403);
      if (!body.state || typeof body.state !== "object" || Array.isArray(body.state))
        return json({ error: "Invalid portal state" }, 400);
      const incoming = structuredClone(body.state);
      const accounts = [
        { role: "admin", actor_id: "admin", display_name: "Administrator", pin: "1234" },
        ...(incoming.staff || []).filter((x: any) => x.pin).map((x: any) => ({ role: "collector", actor_id: String(x.id), display_name: String(x.name), pin: String(x.pin) })),
        ...(incoming.activators || []).filter((x: any) => x.pin).map((x: any) => ({ role: "activator", actor_id: String(x.id), display_name: String(x.name), pin: String(x.pin) })),
      ];
      for (const account of accounts) {
        const salt = hex(crypto.getRandomValues(new Uint8Array(16)));
        const { error } = await supabase.from("portal_users").upsert({
          role: account.role, actor_id: account.actor_id, display_name: account.display_name,
          pin_salt: salt, pin_hash: await sha256(salt + ":" + account.pin), active: true,
        }, { onConflict: "role,actor_id" });
        if (error) throw error;
      }
      const clean = publicState(incoming);
      const { error } = await supabase.from("portal_state").upsert({
        id: 1, state: clean, updated_at: new Date().toISOString(),
      });
      if (error) throw error;
      return json({ saved: true, accounts: accounts.length });
    }
    if (body.action === "report") {
      if (user.role !== "collector") return json({ error: "Collector access required" }, 403);
      const { date, report } = body;
      if (typeof date !== "string" || !report || typeof report !== "object") return json({ error: "Invalid report" }, 400);
      const { data, error } = await supabase.from("portal_state").select("state").eq("id", 1).maybeSingle();
      if (error) throw error;
      const state: any = data?.state;
      if (!state) return json({ error: "Portal has not been initialized by the administrator" }, 409);
      const staff = (state.staff || []).find((x: any) => x.id === user.actor_id);
      if (!staff) return json({ error: "Collector account not found" }, 404);
      staff.reports = staff.reports || {};
      staff.reports[date] = report;
      const { error: saveError } = await supabase.from("portal_state").upsert({ id: 1, state, updated_at: new Date().toISOString() });
      if (saveError) throw saveError;
      return json({ saved: true });
    }
    if (body.action === "activator_report") {
      if (user.role !== "activator") return json({ error: "Activator access required" }, 403);
      const { date, count } = body;
      if (typeof date !== "string" || !Number.isInteger(count) || count < 0) return json({ error: "Invalid activator report" }, 400);
      const { data, error } = await supabase.from("portal_state").select("state").eq("id", 1).maybeSingle();
      if (error) throw error;
      const state: any = data?.state;
      const activator = (state?.activators || []).find((x: any) => x.id === user.actor_id);
      if (!activator) return json({ error: "Activator account not found" }, 404);
      activator.entries = activator.entries || {};
      activator.entries[date] = count;
      const { error: saveError } = await supabase.from("portal_state").upsert({ id: 1, state, updated_at: new Date().toISOString() });
      if (saveError) throw saveError;
      return json({ saved: true });
    }
    return json({ error: "Unknown action" }, 400);
  } catch (error) {
    console.error(error);
    return json({ error: "Server error" }, 500);
  }
});