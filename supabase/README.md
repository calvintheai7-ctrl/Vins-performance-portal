# BRICH Portal Supabase backend

This folder is the server-side foundation for PIN sessions. It deliberately does not expose PIN hashes or portal data to browser SQL access.

## Files
- `migrations/001_pin_backend.sql`: private tables and RLS.
- `functions/portal-api/index.ts`: Edge Function for PIN verification and admin-only state load/save.

## Important setup still required
1. Apply the SQL migration in Supabase SQL Editor.
2. Deploy the Edge Function `portal-api`.
3. Set its server secret `SUPABASE_SERVICE_ROLE_KEY` through Supabase Function secrets. Never put this key in website code.
4. Create initial admin/collector/activator rows in `portal_users`. For each user, generate a random salt and set `pin_hash = SHA256(salt + ":" + PIN)`. The browser must never receive PIN hashes.
5. Connect the existing website's login and persistence code to this API, then migrate existing local browser data.

## Current status
This commit only adds the backend foundation. The live website frontend has not yet been switched to this API. Do not assume data is syncing until the frontend migration is completed and tested.

## Security note
The current website has a hard-coded admin PIN and browser-local PINs. Those are prototype credentials, not secure authentication. Replace them with individually assigned PINs before production use. The API currently permits state load/save only to an authenticated admin session; staff-scoped read/write endpoints must be added before enabling collector and activator data access.
