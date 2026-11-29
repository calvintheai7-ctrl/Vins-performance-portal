BRICH Performance Portal

LIVE APPLICATION
- Frontend: Vercel deployment.
- Shared state: Supabase table public.portal_state, using row id=1 and a JSONB data column.
- Shared writes use the merge_portal_state RPC defined in supabase/concurrent-save-fix.sql.
- The merge function combines records and nested report/entry keys to reduce lost updates from simultaneous users.
- The app refreshes shared data periodically and keeps a local browser cache for continuity.

REPORTING RULES
- Each month is divided into four reporting blocks: days 1-7, 8-14, 15-21, and 22-to-month-end.
- Collector collection targets are divided by four for each reporting block.
- Administrators can close/reopen weekly blocks and monthly appraisals.
- Activator performance uses a smooth curve: 28 sign-ups = 82.0%; 70 or more = 100.0%. Scores display one decimal place.
- The admin weekly view shows only the current reporting block; the monthly view shows the current month.

MAINTENANCE
- The service worker cache version must be incremented when frontend assets change.
- The PWA icon currently uses the repository's root-level icon-192.png.

SECURITY LIMITATION — IMPORTANT
- Current PIN checks are performed in frontend JavaScript, and the shared merge RPC is callable by anonymous visitors.
- Staff PINs are stored in the shared JSONB record. This is not secure authentication.
- Do not treat the current portal as protected against deliberate access, data extraction, or malicious writes.
- Before storing sensitive employee information or relying on the portal for access control, migrate login and database permissions to server-verified Supabase Auth/RLS or an equivalent trusted backend.
